package raja.songreq;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Pure-Java ASM-free classfile patcher that rewrites exact 3-byte invokevirtual (0xB6) or
 * invokestatic (0xB8) sites into 3-byte invokestatic bridge calls without altering
 * StackMapTable or branch offsets.
 */
public final class ClassPatcher {
    private static final String BRIDGE_CLASS = "raja/songreq/BeatorajaBridge";
    private static final String INGAME_MENU_CLASS = "raja/songreq/InGameMenu";

    public static final int OP_INVOKEVIRTUAL = 0xB6;
    public static final int OP_INVOKESTATIC = 0xB8;

    public static final class HookSpec {
        public final String targetMethodName;
        public final String targetMethodDesc; // nullable to match all descriptors on that name
        public final int srcOpcode;           // 0xB6 invokevirtual or 0xB8 invokestatic
        public final String srcOwner;
        public final String srcName;
        public final String srcDesc;
        public final String bridgeOwner;
        public final String bridgeMethodName;
        public final String bridgeMethodDesc;

        public HookSpec(
            String targetMethodName,
            String targetMethodDesc,
            String srcOwner,
            String srcName,
            String srcDesc,
            String bridgeMethodName,
            String bridgeMethodDesc
        ) {
            this(
                targetMethodName, targetMethodDesc, OP_INVOKEVIRTUAL,
                srcOwner, srcName, srcDesc,
                BRIDGE_CLASS, bridgeMethodName, bridgeMethodDesc
            );
        }

        public HookSpec(
            String targetMethodName,
            String targetMethodDesc,
            int srcOpcode,
            String srcOwner,
            String srcName,
            String srcDesc,
            String bridgeOwner,
            String bridgeMethodName,
            String bridgeMethodDesc
        ) {
            this.targetMethodName = targetMethodName;
            this.targetMethodDesc = targetMethodDesc;
            this.srcOpcode = srcOpcode;
            this.srcOwner = srcOwner;
            this.srcName = srcName;
            this.srcDesc = srcDesc;
            this.bridgeOwner = bridgeOwner;
            this.bridgeMethodName = bridgeMethodName;
            this.bridgeMethodDesc = bridgeMethodDesc;
        }
    }

    public static final class PatchResult {
        public final byte[] bytes;
        public final int patchCount;

        public PatchResult(byte[] bytes, int patchCount) {
            this.bytes = bytes;
            this.patchCount = patchCount;
        }
    }

    public static final List<HookSpec> MUSIC_SELECTOR_HOOKS = Arrays.asList(
        new HookSpec(
            "create", "()V",
            "bms/player/beatoraja/select/BarManager", "updateBar", "()Z",
            "onSelectCreateUpdateBar", "(Lbms/player/beatoraja/select/BarManager;)Z"
        ),
        new HookSpec(
            "render", "()V",
            "bms/player/beatoraja/select/BarManager", "getSelected", "()Lbms/player/beatoraja/select/bar/Bar;",
            "onSelectTick", "(Lbms/player/beatoraja/select/BarManager;)Lbms/player/beatoraja/select/bar/Bar;"
        )
    );

    public static final List<HookSpec> MUSIC_RESULT_HOOKS = Arrays.asList(
        new HookSpec(
            "prepare", "()V",
            "bms/player/beatoraja/result/MusicResult", "getNewScore", "()Lbms/player/beatoraja/ScoreData;",
            "onResultGetNewScore", "(Lbms/player/beatoraja/result/MusicResult;)Lbms/player/beatoraja/ScoreData;"
        )
    );

    /**
     * Hooks applied to MainController on BOTH Stock Beatoraja and Endless Dream:
     * - render(): hotkey polling + Stock LibGDX overlay right at the single System.currentTimeMillis() site
     * - render(): input/mouse suppression when in-game menu captures input
     * - render(): Stock LWJGL2 Mouse.setGrabbed(false) while menu is open (ignored on Endless Dream)
     * - setCursorCatched(J)V: Endless Dream cursor visibility while menu is open (ignored on Stock)
     * - dispose(): clean disposal of GL resources before saveConfig()
     */
    public static final List<HookSpec> MAIN_CONTROLLER_HOOKS = Arrays.asList(
        new HookSpec(
            "render", "()V", OP_INVOKESTATIC,
            "java/lang/System", "currentTimeMillis", "()J",
            INGAME_MENU_CLASS, "onMainRenderTick", "()J"
        ),
        new HookSpec(
            "render", "()V", OP_INVOKEVIRTUAL,
            "bms/player/beatoraja/MainState", "input", "()V",
            INGAME_MENU_CLASS, "onMainStateInput", "(Lbms/player/beatoraja/MainState;)V"
        ),
        new HookSpec(
            "render", "()V", OP_INVOKEVIRTUAL,
            "bms/player/beatoraja/input/BMSPlayerInputProcessor", "isMousePressed", "()Z",
            INGAME_MENU_CLASS, "onIsMousePressed", "(Lbms/player/beatoraja/input/BMSPlayerInputProcessor;)Z"
        ),
        new HookSpec(
            "render", "()V", OP_INVOKESTATIC,
            "org/lwjgl/input/Mouse", "setGrabbed", "(Z)V",
            INGAME_MENU_CLASS, "onLwjgl2SetGrabbed", "(Z)V"
        ),
        new HookSpec(
            "setCursorCatched", "(J)V", OP_INVOKESTATIC,
            "bms/player/beatoraja/modmenu/ImGuiRenderer", "getShowModMenu", "()Ljava/lang/Boolean;",
            INGAME_MENU_CLASS, "onGetShowModMenu", "()Ljava/lang/Boolean;"
        ),
        new HookSpec(
            "dispose", "()V", OP_INVOKEVIRTUAL,
            "bms/player/beatoraja/MainController", "saveConfig", "()V",
            INGAME_MENU_CLASS, "onMainDisposeSaveConfig", "(Lbms/player/beatoraja/MainController;)V"
        )
    );

    /**
     * Hooks applied ONLY to Endless Dream's ImGuiRenderer (never present on Stock Beatoraja):
     * - init(): injects crisp CJK font into ImFontAtlas right before atlas.build()
     * - render(): renders our native ImGui Host Console right before ImGuiNotify.renderNotifications()
     */
    public static final List<HookSpec> IMGUI_RENDERER_HOOKS = Arrays.asList(
        new HookSpec(
            "init", "()V", OP_INVOKEVIRTUAL,
            "imgui/ImFontAtlas", "build", "()Z",
            INGAME_MENU_CLASS, "onImGuiFontAtlasBuild", "(Ljava/lang/Object;)Z"
        ),
        new HookSpec(
            "render", "()V", OP_INVOKESTATIC,
            "bms/player/beatoraja/modmenu/ImGuiNotify", "renderNotifications", "()V",
            INGAME_MENU_CLASS, "onImGuiRenderHook", "()V"
        )
    );

    private ClassPatcher() {}

    public static PatchResult patchClass(byte[] original, List<HookSpec> specs) {
        try {
            return doPatch(original, specs);
        } catch (IOException e) {
            throw new IllegalStateException("Failed patching classfile", e);
        }
    }

    private static final class CpEntry {
        final int tag;
        final byte[] raw; // raw bytes excluding tag
        String utf8;
        int ref1;
        int ref2;

        CpEntry(int tag, byte[] raw) {
            this.tag = tag;
            this.raw = raw;
        }
    }

    private static PatchResult doPatch(byte[] original, List<HookSpec> specs) throws IOException {
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(original));
        int magic = in.readInt();
        if (magic != 0xCAFEBABE) {
            throw new IllegalArgumentException("Not a valid classfile");
        }
        int minor = in.readUnsignedShort();
        int major = in.readUnsignedShort();
        int cpCount = in.readUnsignedShort();

        List<CpEntry> cp = new ArrayList<>(cpCount + 24);
        cp.add(null); // 1-indexed
        for (int i = 1; i < cpCount; i++) {
            int tag = in.readUnsignedByte();
            CpEntry entry = readCpEntry(in, tag);
            cp.add(entry);
            if (tag == 5 || tag == 6) { // Long / Double consume two slots
                cp.add(null);
                i++;
            }
        }

        Map<String, Integer> utfIndex = new HashMap<>();
        for (int i = 1; i < cp.size(); i++) {
            CpEntry e = cp.get(i);
            if (e != null && e.tag == 1) {
                utfIndex.put(e.utf8, i);
            }
        }

        // Map source CP Methodref index -> matching HookSpecs
        Map<Integer, List<HookSpec>> matchedSrcIndices = new HashMap<>();
        for (int i = 1; i < cp.size(); i++) {
            CpEntry e = cp.get(i);
            if (e == null || e.tag != 10) continue; // CONSTANT_Methodref
            String owner = resolveClassName(cp, e.ref1);
            CpEntry nt = e.ref2 > 0 && e.ref2 < cp.size() ? cp.get(e.ref2) : null;
            if (nt == null || nt.tag != 12) continue;
            String name = resolveUtf8(cp, nt.ref1);
            String desc = resolveUtf8(cp, nt.ref2);
            for (HookSpec spec : specs) {
                if (spec.srcOwner.equals(owner) && spec.srcName.equals(name) && spec.srcDesc.equals(desc)) {
                    matchedSrcIndices.computeIfAbsent(i, k -> new ArrayList<>()).add(spec);
                }
            }
        }
        if (matchedSrcIndices.isEmpty()) {
            return new PatchResult(original, 0);
        }

        // Append bridge Methodrefs into constant pool (only for actually matched specs)
        Map<String, Integer> bridgeClassIndices = new HashMap<>();
        Map<HookSpec, Integer> bridgeIndices = new HashMap<>();
        for (List<HookSpec> list : matchedSrcIndices.values()) {
            for (HookSpec spec : list) {
                if (!bridgeIndices.containsKey(spec)) {
                    int classIdx = bridgeClassIndices.computeIfAbsent(
                        spec.bridgeOwner,
                        owner -> addClass(cp, utfIndex, owner)
                    );
                    int mRef = addMethodRef(cp, utfIndex, classIdx, spec.bridgeMethodName, spec.bridgeMethodDesc);
                    bridgeIndices.put(spec, mRef);
                }
            }
        }

        int accessFlags = in.readUnsignedShort();
        int thisClass = in.readUnsignedShort();
        int superClass = in.readUnsignedShort();
        int ifaceCount = in.readUnsignedShort();
        int[] ifaces = new int[ifaceCount];
        for (int i = 0; i < ifaceCount; i++) ifaces[i] = in.readUnsignedShort();

        byte[][] fields = readMembers(in);

        int methodCount = in.readUnsignedShort();
        byte[][] methods = new byte[methodCount][];
        int[] totalPatched = new int[1];
        for (int i = 0; i < methodCount; i++) {
            methods[i] = readAndPatchMethod(in, cp, specs, matchedSrcIndices, bridgeIndices, totalPatched);
        }

        byte[] classAttrs = in.readAllBytes();

        if (totalPatched[0] == 0) {
            return new PatchResult(original, 0);
        }

        ByteArrayOutputStream outBytes = new ByteArrayOutputStream(original.length + 512);
        DataOutputStream out = new DataOutputStream(outBytes);
        out.writeInt(magic);
        out.writeShort(minor);
        out.writeShort(major);
        out.writeShort(cp.size());
        for (int i = 1; i < cp.size(); i++) {
            CpEntry e = cp.get(i);
            if (e != null) {
                out.writeByte(e.tag);
                out.write(e.raw);
            }
        }
        out.writeShort(accessFlags);
        out.writeShort(thisClass);
        out.writeShort(superClass);
        out.writeShort(ifaceCount);
        for (int iface : ifaces) out.writeShort(iface);
        writeMembers(out, fields);
        out.writeShort(methodCount);
        for (byte[] m : methods) out.write(m);
        out.write(classAttrs);
        out.flush();
        return new PatchResult(outBytes.toByteArray(), totalPatched[0]);
    }

    private static CpEntry readCpEntry(DataInputStream in, int tag) throws IOException {
        switch (tag) {
            case 1: { // Utf8
                int len = in.readUnsignedShort();
                byte[] utfBytes = in.readNBytes(len);
                ByteArrayOutputStream b = new ByteArrayOutputStream(len + 2);
                DataOutputStream d = new DataOutputStream(b);
                d.writeShort(len);
                d.write(utfBytes);
                CpEntry e = new CpEntry(tag, b.toByteArray());
                e.utf8 = decodeModifiedUtf8(utfBytes);
                return e;
            }
            case 3:
            case 4:
            case 9:
            case 10:
            case 11:
            case 12:
            case 17:
            case 18: {
                byte[] raw = in.readNBytes(4);
                CpEntry e = new CpEntry(tag, raw);
                e.ref1 = ((raw[0] & 0xFF) << 8) | (raw[1] & 0xFF);
                e.ref2 = ((raw[2] & 0xFF) << 8) | (raw[3] & 0xFF);
                return e;
            }
            case 5:
            case 6:
                return new CpEntry(tag, in.readNBytes(8));
            case 7:
            case 8:
            case 16:
            case 19:
            case 20: {
                byte[] raw = in.readNBytes(2);
                CpEntry e = new CpEntry(tag, raw);
                e.ref1 = ((raw[0] & 0xFF) << 8) | (raw[1] & 0xFF);
                return e;
            }
            case 15:
                return new CpEntry(tag, in.readNBytes(3));
            default:
                throw new IllegalArgumentException("Unsupported CP tag: " + tag);
        }
    }

    private static String decodeModifiedUtf8(byte[] utfBytes) throws IOException {
        ByteArrayOutputStream tmp = new ByteArrayOutputStream(utfBytes.length + 2);
        DataOutputStream dos = new DataOutputStream(tmp);
        dos.writeShort(utfBytes.length);
        dos.write(utfBytes);
        return new DataInputStream(new ByteArrayInputStream(tmp.toByteArray())).readUTF();
    }

    private static int addUtf8(List<CpEntry> cp, Map<String, Integer> utfIndex, String s) {
        Integer existing = utfIndex.get(s);
        if (existing != null) return existing;
        byte[] bytes = s.getBytes(StandardCharsets.UTF_8);
        byte[] raw = new byte[2 + bytes.length];
        raw[0] = (byte) ((bytes.length >>> 8) & 0xFF);
        raw[1] = (byte) (bytes.length & 0xFF);
        System.arraycopy(bytes, 0, raw, 2, bytes.length);
        CpEntry e = new CpEntry(1, raw);
        e.utf8 = s;
        int idx = cp.size();
        cp.add(e);
        utfIndex.put(s, idx);
        return idx;
    }

    private static int addClass(List<CpEntry> cp, Map<String, Integer> utfIndex, String internalName) {
        int nameIdx = addUtf8(cp, utfIndex, internalName);
        byte[] raw = { (byte) (nameIdx >>> 8), (byte) nameIdx };
        CpEntry e = new CpEntry(7, raw);
        e.ref1 = nameIdx;
        int idx = cp.size();
        cp.add(e);
        return idx;
    }

    private static int addMethodRef(
        List<CpEntry> cp,
        Map<String, Integer> utfIndex,
        int classIdx,
        String name,
        String desc
    ) {
        int nameIdx = addUtf8(cp, utfIndex, name);
        int descIdx = addUtf8(cp, utfIndex, desc);
        byte[] ntRaw = {
            (byte) (nameIdx >>> 8), (byte) nameIdx,
            (byte) (descIdx >>> 8), (byte) descIdx
        };
        CpEntry nt = new CpEntry(12, ntRaw);
        nt.ref1 = nameIdx;
        nt.ref2 = descIdx;
        int ntIdx = cp.size();
        cp.add(nt);

        byte[] mrRaw = {
            (byte) (classIdx >>> 8), (byte) classIdx,
            (byte) (ntIdx >>> 8), (byte) ntIdx
        };
        CpEntry mr = new CpEntry(10, mrRaw);
        mr.ref1 = classIdx;
        mr.ref2 = ntIdx;
        int mrIdx = cp.size();
        cp.add(mr);
        return mrIdx;
    }

    private static String resolveUtf8(List<CpEntry> cp, int idx) {
        if (idx <= 0 || idx >= cp.size()) return "";
        CpEntry e = cp.get(idx);
        return e != null && e.utf8 != null ? e.utf8 : "";
    }

    private static String resolveClassName(List<CpEntry> cp, int classIdx) {
        if (classIdx <= 0 || classIdx >= cp.size()) return "";
        CpEntry c = cp.get(classIdx);
        return c != null ? resolveUtf8(cp, c.ref1) : "";
    }

    private static byte[][] readMembers(DataInputStream in) throws IOException {
        int count = in.readUnsignedShort();
        byte[][] out = new byte[count][];
        for (int i = 0; i < count; i++) {
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            DataOutputStream dos = new DataOutputStream(buf);
            dos.writeShort(in.readUnsignedShort()); // access
            dos.writeShort(in.readUnsignedShort()); // name
            dos.writeShort(in.readUnsignedShort()); // desc
            int attrs = in.readUnsignedShort();
            dos.writeShort(attrs);
            for (int a = 0; a < attrs; a++) {
                dos.writeShort(in.readUnsignedShort()); // attr name
                int len = in.readInt();
                dos.writeInt(len);
                dos.write(in.readNBytes(len));
            }
            out[i] = buf.toByteArray();
        }
        return out;
    }

    private static void writeMembers(DataOutputStream out, byte[][] members) throws IOException {
        out.writeShort(members.length);
        for (byte[] m : members) out.write(m);
    }

    private static byte[] readAndPatchMethod(
        DataInputStream in,
        List<CpEntry> cp,
        List<HookSpec> specs,
        Map<Integer, List<HookSpec>> matchedSrcIndices,
        Map<HookSpec, Integer> bridgeIndices,
        int[] totalPatched
    ) throws IOException {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        DataOutputStream dos = new DataOutputStream(buf);
        int access = in.readUnsignedShort();
        int nameIdx = in.readUnsignedShort();
        int descIdx = in.readUnsignedShort();
        String methodName = resolveUtf8(cp, nameIdx);
        String methodDesc = resolveUtf8(cp, descIdx);
        dos.writeShort(access);
        dos.writeShort(nameIdx);
        dos.writeShort(descIdx);

        boolean wantsMethod = false;
        for (HookSpec s : specs) {
            if (s.targetMethodName.equals(methodName)
                && (s.targetMethodDesc == null || s.targetMethodDesc.equals(methodDesc))) {
                wantsMethod = true;
                break;
            }
        }

        int attrs = in.readUnsignedShort();
        dos.writeShort(attrs);
        for (int a = 0; a < attrs; a++) {
            int attrNameIdx = in.readUnsignedShort();
            int attrLen = in.readInt();
            byte[] attrBytes = in.readNBytes(attrLen);
            dos.writeShort(attrNameIdx);
            if (wantsMethod && "Code".equals(resolveUtf8(cp, attrNameIdx))) {
                attrBytes = patchCodeAttribute(
                    attrBytes, methodName, methodDesc, matchedSrcIndices, bridgeIndices, totalPatched
                );
            }
            dos.writeInt(attrBytes.length);
            dos.write(attrBytes);
        }
        return buf.toByteArray();
    }

    private static byte[] patchCodeAttribute(
        byte[] attr,
        String methodName,
        String methodDesc,
        Map<Integer, List<HookSpec>> matchedSrcIndices,
        Map<HookSpec, Integer> bridgeIndices,
        int[] totalPatched
    ) {
        if (attr.length < 8) return attr;
        int codeLen = ((attr[4] & 0xFF) << 24)
            | ((attr[5] & 0xFF) << 16)
            | ((attr[6] & 0xFF) << 8)
            | (attr[7] & 0xFF);
        int codeStart = 8;
        int codeEnd = codeStart + codeLen;
        if (codeEnd > attr.length) return attr;

        byte[] out = attr.clone();
        int pc = 0;
        while (pc < codeLen) {
            int pos = codeStart + pc;
            int op = out[pos] & 0xFF;
            if ((op == OP_INVOKEVIRTUAL || op == OP_INVOKESTATIC) && pc + 2 < codeLen) {
                int cpIdx = ((out[pos + 1] & 0xFF) << 8) | (out[pos + 2] & 0xFF);
                List<HookSpec> candidates = matchedSrcIndices.get(cpIdx);
                if (candidates != null) {
                    for (HookSpec spec : candidates) {
                        if (spec.srcOpcode == op
                            && spec.targetMethodName.equals(methodName)
                            && (spec.targetMethodDesc == null || spec.targetMethodDesc.equals(methodDesc))) {
                            int newIdx = bridgeIndices.get(spec);
                            out[pos] = (byte) OP_INVOKESTATIC;
                            out[pos + 1] = (byte) ((newIdx >>> 8) & 0xFF);
                            out[pos + 2] = (byte) (newIdx & 0xFF);
                            totalPatched[0]++;
                            break;
                        }
                    }
                }
            }
            pc += instructionLength(out, codeStart, pc);
        }
        return out;
    }

    private static int readInt32(byte[] code, int offset) {
        return ((code[offset] & 0xFF) << 24)
            | ((code[offset + 1] & 0xFF) << 16)
            | ((code[offset + 2] & 0xFF) << 8)
            | (code[offset + 3] & 0xFF);
    }

    private static int instructionLength(byte[] code, int base, int pc) {
        int op = code[base + pc] & 0xFF;
        switch (op) {
            case 0xAA: { // tableswitch
                int pad = (4 - ((pc + 1) & 3)) & 3;
                int p = base + pc + 1 + pad;
                int low = readInt32(code, p + 4);
                int high = readInt32(code, p + 8);
                int count = Math.max(0, high - low + 1);
                return 1 + pad + 12 + count * 4;
            }
            case 0xAB: { // lookupswitch
                int pad = (4 - ((pc + 1) & 3)) & 3;
                int p = base + pc + 1 + pad;
                int npairs = Math.max(0, readInt32(code, p + 4));
                return 1 + pad + 8 + npairs * 8;
            }
            case 0xC4: { // wide
                int wideOp = code[base + pc + 1] & 0xFF;
                return wideOp == 0x84 ? 6 : 4;
            }
            case 0x10: // bipush
            case 0x12: // ldc
            case 0x15: case 0x16: case 0x17: case 0x18: case 0x19: // xload
            case 0x36: case 0x37: case 0x38: case 0x39: case 0x3A: // xstore
            case 0xA9: // ret
            case 0xBC: // newarray
                return 2;
            case 0x11: // sipush
            case 0x13: case 0x14: // ldc_w, ldc2_w
            case 0x84: // iinc
            case 0x99: case 0x9A: case 0x9B: case 0x9C: case 0x9D: case 0x9E:
            case 0x9F: case 0xA0: case 0xA1: case 0xA2: case 0xA3: case 0xA4:
            case 0xA5: case 0xA6: case 0xA7: case 0xA8:
            case 0xC6: case 0xC7:
            case 0xB2: case 0xB3: case 0xB4: case 0xB5:
            case 0xB6: case 0xB7: case 0xB8:
            case 0xBB: case 0xBD: case 0xC0: case 0xC1:
                return 3;
            case 0xC5: // multianewarray
                return 4;
            case 0xB9: // invokeinterface
            case 0xBA: // invokedynamic
            case 0xC8: // goto_w
            case 0xC9: // jsr_w
                return 5;
            default:
                return 1;
        }
    }
}
