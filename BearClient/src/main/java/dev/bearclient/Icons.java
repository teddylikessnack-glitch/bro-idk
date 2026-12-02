package dev.bearclient;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Tiny 8x8 pixel icons for the menu categories. */
final class Icons {
    private Icons() {}

    private static final String[][] BITMAPS = {
            { // PERFORMANCE: lightning bolt
                    ".....XX.", "....XX..", "...XX...", "..XXXX..", "....XX...".substring(0, 8), "...XX...", "..XX....", "..X....."},
            { // DEBUG: bar chart
                    "......X.", "....X.X.", "..X.X.X.", "..X.X.X.", "X.X.X.X.", "X.X.X.X.", "X.X.X.X.", "XXXXXXXX"},
            { // CUSTOMIZATION: diamond
                    "...XX...", "..XXXX..", ".XXXXXX.", "XXXXXXXX", ".XXXXXX.", "..XXXX..", "...XX...", "........"},
            { // OVERLAY: stacked frames
                    "XXXXXX..", "X....X..", "X.XXXXXX", "X.X....X", "XXX....X", "..X....X", "..XXXXXX", "........"},
    };

    static void draw(GuiGraphicsExtractor g, Category c, int x, int y, int color) {
        String[] rows = BITMAPS[c.ordinal()];
        for (int r = 0; r < rows.length; r++) {
            String row = rows[r];
            int i = 0;
            while (i < row.length()) {
                if (row.charAt(i) != 'X') { i++; continue; }
                int j = i;
                while (j < row.length() && row.charAt(j) == 'X') j++;
                G.fill(g, x + i, y + r, x + j, y + r + 1, color);
                i = j;
            }
        }
    }
}
