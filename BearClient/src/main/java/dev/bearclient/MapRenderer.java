package dev.bearclient;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Draws a window of {@link WorldMapData} as filled rectangles, using far fewer rectangles than one per block:
 * equal-colored cells are merged horizontally into runs, and identical runs on consecutive rows are merged
 * vertically. The merged rectangle list is cached, so a map that isn't moving costs almost nothing per frame.
 */
final class MapRenderer {
    private int[] rects = new int[5 * 512];   // c0, r0, c1, r1, color  (cell units)
    private int count;

    private int lastBx0 = Integer.MIN_VALUE, lastBz0, lastCols, lastRows, lastBpc, lastVersion = -1;

    // scratch arrays for the current / previous row of runs
    private int allocCols = -1;
    private int[] cx0, cx1, ccol, crow, px0, px1, pcol, prow;
    private boolean[] pmatched;

    /** @param cols,rows window size in cells; each cell = bpc blocks and cellPx GUI pixels. */
    void draw(GuiGraphicsExtractor g, int x, int y, int cols, int rows, int cellPx,
              double centerX, double centerZ, int bpc) {
        int bx0 = (int) Math.floor(centerX) - (cols / 2) * bpc;
        int bz0 = (int) Math.floor(centerZ) - (rows / 2) * bpc;

        if (bx0 != lastBx0 || bz0 != lastBz0 || cols != lastCols || rows != lastRows || bpc != lastBpc
                || WorldMapData.version() != lastVersion) {
            rebuild(cols, rows, bx0, bz0, bpc);
            lastBx0 = bx0; lastBz0 = bz0; lastCols = cols; lastRows = rows; lastBpc = bpc;
            lastVersion = WorldMapData.version();
        }

        for (int i = 0; i < count; i++) {
            int o = i * 5;
            G.fill(g, x + rects[o] * cellPx, y + rects[o + 1] * cellPx,
                    x + rects[o + 2] * cellPx, y + rects[o + 3] * cellPx, rects[o + 4]);
        }
    }

    private void emit(int c0, int r0, int c1, int r1, int color) {
        if (count * 5 + 5 > rects.length) rects = java.util.Arrays.copyOf(rects, rects.length * 2);
        int o = count++ * 5;
        rects[o] = c0; rects[o + 1] = r0; rects[o + 2] = c1; rects[o + 3] = r1; rects[o + 4] = color;
    }

    private void alloc(int cols) {
        if (cols + 2 <= allocCols) return;
        allocCols = cols + 2;
        cx0 = new int[allocCols]; cx1 = new int[allocCols]; ccol = new int[allocCols]; crow = new int[allocCols];
        px0 = new int[allocCols]; px1 = new int[allocCols]; pcol = new int[allocCols]; prow = new int[allocCols];
        pmatched = new boolean[allocCols];
    }

    private void rebuild(int cols, int rows, int bx0, int bz0, int bpc) {
        count = 0;
        alloc(cols);
        int prevN = 0;
        long lastKey = Long.MIN_VALUE;
        WorldMapData.Chunk lastChunk = null;

        for (int r = 0; r < rows; r++) {
            int bz = bz0 + r * bpc + bpc / 2; // sample the middle of each cell
            int curN = 0, runStart = 0, runColor = 0;

            for (int c = 0; c <= cols; c++) {
                int color = 0;
                if (c < cols) {
                    int bx = bx0 + c * bpc + bpc / 2;
                    long k = WorldMapData.key(bx >> 4, bz >> 4);
                    if (k != lastKey) { lastKey = k; lastChunk = WorldMapData.chunk(k); }
                    if (lastChunk != null) color = lastChunk.colors[((bz & 15) << 4) | (bx & 15)];
                }
                if (color != runColor) {
                    if (runColor != 0) { cx0[curN] = runStart; cx1[curN] = c; ccol[curN] = runColor; curN++; }
                    runStart = c;
                    runColor = color;
                }
            }

            // match this row's runs against the previous row's (both sorted by x, so one pass is enough)
            int j = 0;
            for (int i = 0; i < prevN; i++) pmatched[i] = false;
            for (int i = 0; i < curN; i++) {
                while (j < prevN && px1[j] <= cx0[i]) {
                    if (!pmatched[j]) emit(px0[j], prow[j], px1[j], r, pcol[j]);
                    j++;
                }
                if (j < prevN && px0[j] == cx0[i] && px1[j] == cx1[i] && pcol[j] == ccol[i]) {
                    crow[i] = prow[j];
                    pmatched[j] = true;
                    j++;
                } else {
                    crow[i] = r;
                }
            }
            for (; j < prevN; j++) if (!pmatched[j]) emit(px0[j], prow[j], px1[j], r, pcol[j]);

            // current row becomes the previous row
            int[] t;
            t = px0; px0 = cx0; cx0 = t;
            t = px1; px1 = cx1; cx1 = t;
            t = pcol; pcol = ccol; ccol = t;
            t = prow; prow = crow; crow = t;
            prevN = curN;
        }
        for (int i = 0; i < prevN; i++) emit(px0[i], prow[i], px1[i], rows, pcol[i]);
    }
}
