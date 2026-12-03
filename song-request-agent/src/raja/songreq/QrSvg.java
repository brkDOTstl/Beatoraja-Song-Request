package raja.songreq;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * Genuine ISO/IEC 18004 Byte-mode QR Code encoder (Error Correction Level M, Versions 1..9)
 * generating clean vector SVGs without external dependencies.
 */
public final class QrSvg {
    private static final int[] EXP = new int[512];
    private static final int[] LOG = new int[256];

    static {
        int x = 1;
        for (int i = 0; i < 255; i++) {
            EXP[i] = x;
            LOG[x] = i;
            x <<= 1;
            if ((x & 0x100) != 0) {
                x ^= 0x11d;
            }
        }
        for (int i = 255; i < 512; i++) {
            EXP[i] = EXP[i - 255];
        }
    }

    // EC Level M spec for Versions 1..9:
    // {totalCodewords, ecCodewordsPerBlock, group1Blocks, group1DataCw, group2Blocks, group2DataCw}
    private static final int[][] VERSION_M = {
        null,
        {26,  10, 1, 16, 0, 0},  // V1 (21x21): max 14 bytes
        {44,  16, 1, 28, 0, 0},  // V2 (25x25): max 26 bytes
        {70,  26, 1, 44, 0, 0},  // V3 (29x29): max 42 bytes
        {100, 18, 2, 32, 0, 0},  // V4 (33x33): max 62 bytes
        {134, 24, 2, 43, 0, 0},  // V5 (37x37): max 84 bytes
        {172, 16, 4, 27, 0, 0},  // V6 (41x41): max 106 bytes
        {196, 18, 4, 31, 0, 0},  // V7 (45x45): max 122 bytes
        {242, 22, 2, 38, 2, 39}, // V8 (49x49): max 152 bytes
        {292, 22, 3, 36, 2, 37}, // V9 (53x53): max 180 bytes
    };

    private static final int[][] ALIGN_CENTERS = {
        null,
        {},
        {6, 18},
        {6, 22},
        {6, 26},
        {6, 30},
        {6, 34},
        {6, 22, 38},
        {6, 24, 42},
        {6, 26, 46},
    };

    private QrSvg() {}

    public static String generateSvg(String text, int quietZone, String fgHex, String bgHex) {
        boolean[][] matrix = encode(text != null ? text : "");
        int n = matrix.length;
        int total = n + quietZone * 2;
        StringBuilder path = new StringBuilder(n * n * 4);
        for (int y = 0; y < n; y++) {
            int runStart = -1;
            for (int x = 0; x <= n; x++) {
                boolean dark = x < n && matrix[y][x];
                if (dark && runStart < 0) {
                    runStart = x;
                } else if (!dark && runStart >= 0) {
                    int w = x - runStart;
                    path.append('M').append(runStart + quietZone).append(',').append(y + quietZone)
                        .append('h').append(w).append("v1h-").append(w).append('z');
                    runStart = -1;
                }
            }
        }
        String fg = fgHex != null && !fgHex.isEmpty() ? fgHex : "#0f172a";
        String bg = bgHex != null && !bgHex.isEmpty() ? bgHex : "#ffffff";
        return "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 " + total + " " + total
            + "\" shape-rendering=\"crispEdges\" role=\"img\" aria-label=\"QR Code\">"
            + "<rect width=\"" + total + "\" height=\"" + total + "\" fill=\"" + bg + "\"/>"
            + "<path d=\"" + path + "\" fill=\"" + fg + "\"/></svg>";
    }

    public static boolean[][] encode(String text) {
        byte[] payload = text.getBytes(StandardCharsets.UTF_8);
        int version = -1;
        for (int v = 1; v < VERSION_M.length; v++) {
            int dataBytesCap = VERSION_M[v][2] * VERSION_M[v][3] + VERSION_M[v][4] * VERSION_M[v][5];
            int overheadBits = 4 + (v <= 9 ? 8 : 16);
            int maxInputBytes = (dataBytesCap * 8 - overheadBits) / 8;
            if (payload.length <= maxInputBytes) {
                version = v;
                break;
            }
        }
        if (version < 0) {
            throw new IllegalArgumentException("QR payload too long: " + payload.length + " bytes");
        }

        int[] spec = VERSION_M[version];
        int dataCodewordsCount = spec[2] * spec[3] + spec[4] * spec[5];
        int[] dataCodewords = buildDataCodewords(payload, version, dataCodewordsCount);
        int[] allCodewords = interleaveWithEc(dataCodewords, spec);

        int size = version * 4 + 17;
        boolean[][] isFunction = new boolean[size][size];
        boolean[][] base = new boolean[size][size];

        drawFunctionPatterns(version, size, base, isFunction);
        placeCodewords(allCodewords, size, base, isFunction);

        int bestMask = 0;
        int bestPenalty = Integer.MAX_VALUE;
        boolean[][] bestMatrix = null;
        for (int mask = 0; mask < 8; mask++) {
            boolean[][] candidate = copyMatrix(base);
            applyMask(candidate, isFunction, mask);
            drawFormatInfo(candidate, mask);
            int penalty = computePenalty(candidate);
            if (penalty < bestPenalty) {
                bestPenalty = penalty;
                bestMask = mask;
                bestMatrix = candidate;
            }
        }
        if (bestMatrix == null) {
            bestMatrix = copyMatrix(base);
            applyMask(bestMatrix, isFunction, bestMask);
            drawFormatInfo(bestMatrix, bestMask);
        }
        return bestMatrix;
    }

    private static int[] buildDataCodewords(byte[] payload, int version, int capacityBytes) {
        int totalBits = capacityBytes * 8;
        boolean[] bits = new boolean[totalBits];
        int bitPos = 0;

        // Mode 0100 (Byte mode)
        bitPos = writeBits(bits, bitPos, 0b0100, 4);
        // Character count indicator (8 bits for V1..V9)
        bitPos = writeBits(bits, bitPos, payload.length, 8);
        for (byte b : payload) {
            bitPos = writeBits(bits, bitPos, b & 0xFF, 8);
        }
        // Terminator up to 4 zeros
        int terminator = Math.min(4, totalBits - bitPos);
        bitPos += terminator;
        // Pad to byte boundary
        while ((bitPos & 7) != 0) {
            bitPos++;
        }

        int[] cw = new int[capacityBytes];
        for (int i = 0; i < bitPos / 8; i++) {
            int val = 0;
            for (int b = 0; b < 8; b++) {
                val = (val << 1) | (bits[i * 8 + b] ? 1 : 0);
            }
            cw[i] = val;
        }
        int padIdx = bitPos / 8;
        boolean toggle = true;
        while (padIdx < capacityBytes) {
            cw[padIdx++] = toggle ? 0xEC : 0x11;
            toggle = !toggle;
        }
        return cw;
    }

    private static int writeBits(boolean[] bits, int pos, int value, int len) {
        for (int i = len - 1; i >= 0; i--) {
            bits[pos++] = ((value >>> i) & 1) != 0;
        }
        return pos;
    }

    private static int[] interleaveWithEc(int[] dataCw, int[] spec) {
        int ecLen = spec[1];
        int g1Blocks = spec[2];
        int g1Len = spec[3];
        int g2Blocks = spec[4];
        int g2Len = spec[5];
        int totalBlocks = g1Blocks + g2Blocks;
        int[][] dataBlocks = new int[totalBlocks][];
        int[][] ecBlocks = new int[totalBlocks][];
        int[] rsGen = rsGenerator(ecLen);

        int offset = 0;
        int maxDataLen = Math.max(g1Len, g2Len);
        for (int b = 0; b < totalBlocks; b++) {
            int len = b < g1Blocks ? g1Len : g2Len;
            dataBlocks[b] = Arrays.copyOfRange(dataCw, offset, offset + len);
            offset += len;
            ecBlocks[b] = rsRemainder(dataBlocks[b], rsGen, ecLen);
        }

        int[] out = new int[spec[0]];
        int outIdx = 0;
        for (int i = 0; i < maxDataLen; i++) {
            for (int b = 0; b < totalBlocks; b++) {
                if (i < dataBlocks[b].length) {
                    out[outIdx++] = dataBlocks[b][i];
                }
            }
        }
        for (int i = 0; i < ecLen; i++) {
            for (int b = 0; b < totalBlocks; b++) {
                out[outIdx++] = ecBlocks[b][i];
            }
        }
        return out;
    }

    private static int gfMul(int a, int b) {
        if (a == 0 || b == 0) return 0;
        return EXP[LOG[a] + LOG[b]];
    }

    private static int[] rsGenerator(int degree) {
        int[] gen = {1};
        for (int i = 0; i < degree; i++) {
            int root = EXP[i];
            int[] next = new int[gen.length + 1];
            for (int j = 0; j < gen.length; j++) {
                next[j] ^= gen[j];
                next[j + 1] ^= gfMul(gen[j], root);
            }
            gen = next;
        }
        return gen;
    }

    private static int[] rsRemainder(int[] data, int[] gen, int ecLen) {
        int[] rem = new int[ecLen];
        for (int b : data) {
            int factor = b ^ rem[0];
            System.arraycopy(rem, 1, rem, 0, ecLen - 1);
            rem[ecLen - 1] = 0;
            for (int j = 0; j < ecLen; j++) {
                rem[j] ^= gfMul(gen[j + 1], factor);
            }
        }
        return rem;
    }

    private static void drawFunctionPatterns(int version, int size, boolean[][] m, boolean[][] fn) {
        // Timing patterns
        for (int i = 0; i < size; i++) {
            setFn(m, fn, 6, i, i % 2 == 0);
            setFn(m, fn, i, 6, i % 2 == 0);
        }

        // Three 7x7 finder patterns + 1px white separator
        drawFinder(m, fn, 0, 0, size);
        drawFinder(m, fn, size - 7, 0, size);
        drawFinder(m, fn, 0, size - 7, size);

        // Alignment patterns
        int[] centers = ALIGN_CENTERS[version];
        for (int cy : centers) {
            for (int cx : centers) {
                boolean overlapsFinder = (cx < 9 && cy < 9)
                    || (cx > size - 10 && cy < 9)
                    || (cx < 9 && cy > size - 10);
                if (!overlapsFinder) {
                    drawAlignment(m, fn, cx, cy);
                }
            }
        }

        // Dark module
        setFn(m, fn, 8, 4 * version + 9, true);

        // Reserve format info strips
        for (int i = 0; i <= 8; i++) {
            if (i != 6) {
                fn[8][i] = true;
                fn[i][8] = true;
            }
        }
        for (int i = size - 8; i < size; i++) {
            fn[8][i] = true;
            fn[i][8] = true;
        }

        // Reserve version info for version >= 7
        if (version >= 7) {
            int rem = version;
            for (int i = 0; i < 12; i++) {
                rem = (rem << 1) ^ ((rem >>> 11) * 0x1F25);
            }
            int bits = (version << 12) | rem;
            for (int i = 0; i < 18; i++) {
                boolean dark = ((bits >>> i) & 1) != 0;
                int a = size - 11 + (i % 3);
                int b = i / 3;
                setFn(m, fn, a, b, dark);
                setFn(m, fn, b, a, dark);
            }
        }
    }

    private static void drawFinder(boolean[][] m, boolean[][] fn, int left, int top, int size) {
        for (int dy = -1; dy <= 7; dy++) {
            for (int dx = -1; dx <= 7; dx++) {
                int x = left + dx;
                int y = top + dy;
                if (x < 0 || y < 0 || x >= size || y >= size) continue;
                int dist = Math.max(Math.abs(dx - 3), Math.abs(dy - 3));
                boolean dark = dist != 2 && dist != 4;
                setFn(m, fn, x, y, dark);
            }
        }
    }

    private static void drawAlignment(boolean[][] m, boolean[][] fn, int cx, int cy) {
        for (int dy = -2; dy <= 2; dy++) {
            for (int dx = -2; dx <= 2; dx++) {
                int dist = Math.max(Math.abs(dx), Math.abs(dy));
                setFn(m, fn, cx + dx, cy + dy, dist != 1);
            }
        }
    }

    private static void setFn(boolean[][] m, boolean[][] fn, int x, int y, boolean dark) {
        m[y][x] = dark;
        fn[y][x] = true;
    }

    private static void placeCodewords(int[] codewords, int size, boolean[][] m, boolean[][] fn) {
        int bitIdx = 0;
        int totalBits = codewords.length * 8;
        int dirUp = -1;
        int y = size - 1;
        for (int right = size - 1; right >= 1; right -= 2) {
            if (right == 6) right = 5;
            while (y >= 0 && y < size) {
                for (int dx = 0; dx <= 1; dx++) {
                    int x = right - dx;
                    if (!fn[y][x]) {
                        boolean dark = false;
                        if (bitIdx < totalBits) {
                            int b = (codewords[bitIdx >>> 3] >>> (7 - (bitIdx & 7))) & 1;
                            dark = b != 0;
                            bitIdx++;
                        }
                        m[y][x] = dark;
                    }
                }
                y += dirUp;
            }
            dirUp = -dirUp;
            y += dirUp;
        }
    }

    private static void applyMask(boolean[][] m, boolean[][] fn, int mask) {
        int n = m.length;
        for (int r = 0; r < n; r++) {
            for (int c = 0; c < n; c++) {
                if (fn[r][c]) continue;
                boolean invert;
                switch (mask) {
                    case 0: invert = (r + c) % 2 == 0; break;
                    case 1: invert = r % 2 == 0; break;
                    case 2: invert = c % 3 == 0; break;
                    case 3: invert = (r + c) % 3 == 0; break;
                    case 4: invert = ((r / 2) + (c / 3)) % 2 == 0; break;
                    case 5: invert = ((r * c) % 2 + (r * c) % 3) == 0; break;
                    case 6: invert = (((r * c) % 2 + (r * c) % 3) % 2) == 0; break;
                    default: invert = (((r + c) % 2 + (r * c) % 3) % 2) == 0; break;
                }
                if (invert) m[r][c] = !m[r][c];
            }
        }
    }

    private static void drawFormatInfo(boolean[][] m, int mask) {
        // EC Level M indicator = 00 (2 bits) + 3-bit mask -> 5-bit data
        int data = mask; // (0 << 3) | mask
        int rem = data;
        for (int i = 0; i < 10; i++) {
            rem = (rem << 1) ^ ((rem >>> 9) * 0x537);
        }
        int bits = ((data << 10) | rem) ^ 0x5412;
        int n = m.length;
        for (int i = 0; i <= 5; i++) m[8][i] = ((bits >>> (14 - i)) & 1) != 0;
        m[8][7] = ((bits >>> 8) & 1) != 0;
        m[8][8] = ((bits >>> 7) & 1) != 0;
        m[7][8] = ((bits >>> 6) & 1) != 0;
        for (int i = 9; i < 15; i++) m[14 - i][8] = ((bits >>> (14 - i)) & 1) != 0;

        for (int i = 0; i <= 7; i++) m[n - 1 - i][8] = ((bits >>> (14 - i)) & 1) != 0;
        for (int i = 8; i < 15; i++) m[8][n - 15 + i] = ((bits >>> (14 - i)) & 1) != 0;
    }

    private static int computePenalty(boolean[][] m) {
        int n = m.length;
        int penalty = 0;
        // N1: 5+ consecutive same color in row/col
        for (int y = 0; y < n; y++) {
            int run = 1;
            for (int x = 1; x < n; x++) {
                if (m[y][x] == m[y][x - 1]) {
                    run++;
                    if (run == 5) penalty += 3;
                    else if (run > 5) penalty += 1;
                } else {
                    run = 1;
                }
            }
        }
        for (int x = 0; x < n; x++) {
            int run = 1;
            for (int y = 1; y < n; y++) {
                if (m[y][x] == m[y - 1][x]) {
                    run++;
                    if (run == 5) penalty += 3;
                    else if (run > 5) penalty += 1;
                } else {
                    run = 1;
                }
            }
        }
        // N2: 2x2 blocks
        for (int y = 0; y < n - 1; y++) {
            for (int x = 0; x < n - 1; x++) {
                boolean c = m[y][x];
                if (c == m[y][x + 1] && c == m[y + 1][x] && c == m[y + 1][x + 1]) {
                    penalty += 3;
                }
            }
        }
        // N3: finder-like 1:1:3:1:1 patterns
        for (int y = 0; y < n; y++) {
            for (int x = 0; x <= n - 11; x++) {
                if (matchesN3Row(m, y, x)) penalty += 40;
            }
        }
        for (int x = 0; x < n; x++) {
            for (int y = 0; y <= n - 11; y++) {
                if (matchesN3Col(m, x, y)) penalty += 40;
            }
        }
        // N4: dark ratio deviation from 50%
        int darkCount = 0;
        for (boolean[] row : m) {
            for (boolean b : row) if (b) darkCount++;
        }
        int total = n * n;
        int k = Math.abs(darkCount * 20 - total * 10) / total;
        penalty += k * 10;
        return penalty;
    }

    private static boolean matchesN3Row(boolean[][] m, int y, int x) {
        boolean a = m[y][x] && !m[y][x + 1] && m[y][x + 2] && m[y][x + 3] && m[y][x + 4]
            && !m[y][x + 5] && m[y][x + 6] && !m[y][x + 7] && !m[y][x + 8] && !m[y][x + 9] && !m[y][x + 10];
        boolean b = !m[y][x] && !m[y][x + 1] && !m[y][x + 2] && !m[y][x + 3] && m[y][x + 4]
            && !m[y][x + 5] && m[y][x + 6] && m[y][x + 7] && m[y][x + 8] && !m[y][x + 9] && m[y][x + 10];
        return a || b;
    }

    private static boolean matchesN3Col(boolean[][] m, int x, int y) {
        boolean a = m[y][x] && !m[y + 1][x] && m[y + 2][x] && m[y + 3][x] && m[y + 4][x]
            && !m[y + 5][x] && m[y + 6][x] && !m[y + 7][x] && !m[y + 8][x] && !m[y + 9][x] && !m[y + 10][x];
        boolean b = !m[y][x] && !m[y + 1][x] && !m[y + 2][x] && !m[y + 3][x] && m[y + 4][x]
            && !m[y + 5][x] && m[y + 6][x] && m[y + 7][x] && m[y + 8][x] && !m[y + 9][x] && m[y + 10][x];
        return a || b;
    }

    private static boolean[][] copyMatrix(boolean[][] src) {
        boolean[][] out = new boolean[src.length][];
        for (int i = 0; i < src.length; i++) {
            out[i] = src[i].clone();
        }
        return out;
    }
}
