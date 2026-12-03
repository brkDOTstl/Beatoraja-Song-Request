package raja.songreq;

import bms.player.beatoraja.BMSPlayerMode;
import bms.player.beatoraja.ScoreData;
import bms.player.beatoraja.result.MusicResult;
import bms.player.beatoraja.select.BarManager;
import bms.player.beatoraja.select.MusicSelector;
import bms.player.beatoraja.select.bar.Bar;
import bms.player.beatoraja.select.bar.CommandBar;
import bms.player.beatoraja.select.bar.SongBar;
import bms.player.beatoraja.song.SongData;
import bms.player.beatoraja.song.SongDatabaseAccessor;
import com.badlogic.gdx.utils.Queue;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Runtime hooks invoked directly from patched Beatoraja / Endless Dream bytecode:
 * - Syncs a custom unsortable RequestFolderBar ([REQUEST]) on MusicSelector so requested songs
 *   ALWAYS stay in exact request queue order regardless of Beatoraja sort mode.
 * - Captures completed PLAY results asynchronously off the render thread without contending
 *   with Beatoraja / IR score.db writes.
 */
public final class BeatorajaBridge {
    private static final String FOLDER_KEY = "raja_songreq";
    private static final String DEFAULT_FOLDER_TITLE = "[REQUEST]";

    private static volatile RequestFolderBar requestFolderBar;
    private static volatile String activeFolderTitle = DEFAULT_FOLDER_TITLE;
    private static volatile long lastSyncTickMs = 0L;
    private static volatile boolean lastHadSongs = false;

    private static final ExecutorService RESULT_EXEC = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "RajaSongReq-ResultSync");
        t.setDaemon(true);
        return t;
    });

    private BeatorajaBridge() {}

    /**
     * Custom CommandBar subclass that:
     * 1) Extends CommandBar so BarRenderer.prepare() assigns a visible barArea value (5) instead of -1 (invisible).
     * 2) Sets isSortable = false so BarManager.updateBar NEVER applies BarSorter / LastPlayedSort.
     * 3) Returns SongBar[] directly in exact request queue order without SQLite reordering.
     */
    public static final class RequestFolderBar extends CommandBar {
        private final MusicSelector ownerSelector;
        private volatile String title;
        private volatile SongData[] orderedSongs;

        public RequestFolderBar(MusicSelector selector, String title, SongData[] songs) {
            super(selector, title, "");
            setSortable(false);
            this.ownerSelector = selector;
            this.title = title;
            this.orderedSongs = songs != null ? songs : new SongData[0];
        }

        public MusicSelector getOwnerSelector() {
            return ownerSelector;
        }

        public void updateContent(String newTitle, SongData[] songs) {
            setSortable(false);
            this.title = newTitle;
            this.orderedSongs = songs != null ? songs : new SongData[0];
        }

        @Override
        public String getTitle() {
            return title;
        }

        @Override
        public Bar[] getChildren() {
            SongData[] snap = orderedSongs;
            SongBar[] bars = new SongBar[snap.length];
            for (int i = 0; i < snap.length; i++) {
                bars[i] = new SongBar(snap[i]);
            }
            return bars;
        }

        @Override
        public void updateFolderStatus() {
            if (selector != null && selector.main != null) {
                updateFolderStatus(orderedSongs);
            }
        }
    }

    /**
     * Hook replacing BarManager.updateBar() inside MusicSelector.create().
     */
    public static boolean onSelectCreateUpdateBar(BarManager manager) {
        try {
            AgentRuntime rt = AgentRuntime.get();
            if (rt != null) {
                rt.markGameQueueDirty();
                syncFolderWithManager(manager, rt, true);
            }
        } catch (Throwable ignored) {}
        return manager.updateBar();
    }

    /**
     * Hook replacing BarManager.getSelected() inside MusicSelector.render().
     */
    public static Bar onSelectTick(BarManager manager) {
        try {
            AgentRuntime rt = AgentRuntime.get();
            long now = System.currentTimeMillis();
            if (rt != null && now - lastSyncTickMs >= 200L) {
                lastSyncTickMs = now;
                if (rt.consumeGameQueueDirty()) {
                    boolean needsUiRefresh = syncFolderWithManager(manager, rt, false);
                    if (needsUiRefresh) {
                        manager.updateBar();
                    }
                }
            }
        } catch (Throwable ignored) {}
        return manager.getSelected();
    }

    /**
     * Hook replacing MusicResult.getNewScore() inside MusicResult.prepare().
     * Offloads state recording & score.db refresh to a background daemon thread so
     * Beatoraja's render thread and IR upload threads experience zero lock contention.
     */
    public static ScoreData onResultGetNewScore(MusicResult result) {
        ScoreData newScore = result.getNewScore();
        try {
            AgentRuntime rt = AgentRuntime.get();
            if (rt != null && newScore != null && result.resource != null) {
                BMSPlayerMode playMode = result.resource.getPlayMode();
                if (playMode != null && playMode.mode == BMSPlayerMode.Mode.PLAY) {
                    SongData song = result.resource.getSongdata();
                    ScoreData oldScore = result.getOldScore();
                    if (song != null) {
                        final String sha256 = safeStr(song.getSha256());
                        final String md5 = safeStr(song.getMd5());
                        final String title = safeStr(song.getFullTitle());
                        final String artist = safeStr(song.getFullArtist());
                        final int clear = newScore.getClear();
                        final int prevClear = oldScore != null ? oldScore.getClear() : -1;
                        final int minbp = newScore.getMinbp();
                        final int prevBp = oldScore != null ? oldScore.getMinbp() : -1;
                        final int exscore = newScore.getExscore();
                        final int notes = song.getNotes() > 0 ? song.getNotes() : newScore.getNotes();
                        RESULT_EXEC.execute(() -> {
                            try {
                                rt.recordPlayResult(sha256, md5, title, artist, clear, prevClear, minbp, prevBp, exscore, notes);
                            } catch (Throwable ignored) {}
                        });
                    }
                }
            }
        } catch (Throwable ignored) {}
        return newScore;
    }

    private static boolean syncFolderWithManager(BarManager manager, AgentRuntime rt, boolean initCreate) {
        MusicSelector selector = getSelector(manager);
        if (selector == null) return false;
        SongDatabaseAccessor songDb = selector.getSongDatabase();
        if (songDb == null) return false;

        String[] hashes = rt.getQueuedSha256Order();
        if (hashes.length == 0) {
            boolean wasVisible = lastHadSongs;
            lastHadSongs = false;
            removeAppendFolderSafely(manager);
            Queue<?> dir = manager.getDirectory();
            if (dir != null && dir.size > 0 && requestFolderBar != null && dir.last() == requestFolderBar) {
                dir.clear();
                return true;
            }
            return !initCreate && wasVisible && (dir == null || dir.size == 0);
        }

        SongData[] songs = songDb.getSongDatas(hashes);
        if (songs == null) songs = new SongData[0];

        // Strictly preserve exact viewer request queue order (#1, #2, #3...)
        SongData[] ordered = reorderByHash(songs, hashes);
        if (ordered.length == 0) {
            removeAppendFolderSafely(manager);
            lastHadSongs = false;
            return false;
        }

        String desiredTitle = rt.getConfig().folderName;
        if (desiredTitle == null || desiredTitle.trim().isEmpty()) {
            desiredTitle = DEFAULT_FOLDER_TITLE;
        }
        boolean titleChanged = !desiredTitle.equals(activeFolderTitle);
        if (requestFolderBar == null || requestFolderBar.getOwnerSelector() != selector) {
            requestFolderBar = new RequestFolderBar(selector, desiredTitle, ordered);
            activeFolderTitle = desiredTitle;
        } else {
            requestFolderBar.updateContent(desiredTitle, ordered);
            activeFolderTitle = desiredTitle;
        }
        try {
            requestFolderBar.updateFolderStatus();
        } catch (Throwable ignored) {}
        manager.setAppendDirectoryBar(FOLDER_KEY, requestFolderBar);

        boolean changedPresence = !lastHadSongs || titleChanged;
        lastHadSongs = true;
        if (initCreate) return false;

        Queue<?> dir = manager.getDirectory();
        if (dir == null || dir.size == 0) {
            return changedPresence;
        }
        return dir.last() == requestFolderBar;
    }

    private static SongData[] reorderByHash(SongData[] fetched, String[] desiredHashes) {
        if (fetched.length <= 1) return fetched;
        java.util.Map<String, SongData> bySha = new java.util.HashMap<>(fetched.length * 2);
        for (SongData s : fetched) {
            if (s != null && s.getSha256() != null) {
                bySha.put(s.getSha256().toLowerCase(java.util.Locale.ROOT), s);
            }
        }
        java.util.List<SongData> out = new java.util.ArrayList<>(desiredHashes.length);
        for (String h : desiredHashes) {
            SongData s = bySha.get(h.toLowerCase(java.util.Locale.ROOT));
            if (s != null) out.add(s);
        }
        return out.toArray(new SongData[0]);
    }

    private static MusicSelector getSelector(BarManager manager) {
        try {
            Field f = BarManager.class.getDeclaredField("select");
            f.setAccessible(true);
            return (MusicSelector) f.get(manager);
        } catch (Throwable ignored) {
            return null;
        }
    }

    /**
     * Removes FOLDER_KEY cleanly across both stock Beatoraja (LibGDX ObjectMap)
     * and Endless Dream (java.util.HashMap) to prevent empty-folder recursion bugs.
     */
    private static void removeAppendFolderSafely(BarManager manager) {
        try {
            Field f = BarManager.class.getDeclaredField("appendFolders");
            f.setAccessible(true);
            Object mapObj = f.get(manager);
            if (mapObj != null) {
                Method removeMethod = mapObj.getClass().getMethod("remove", Object.class);
                removeMethod.invoke(mapObj, FOLDER_KEY);
            }
        } catch (Throwable ignored) {}
    }

    private static String safeStr(String s) {
        return s != null ? s : "";
    }
}
