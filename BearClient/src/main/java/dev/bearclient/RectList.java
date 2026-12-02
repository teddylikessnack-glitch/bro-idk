package dev.bearclient;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.Arrays;

/** Growable list of colored rectangles, built once and replayed every frame (no per-frame math). */
final class RectList {
    private int[] a = new int[5 * 256];
    private int n;

    void clear() { n = 0; }

    void add(int x1, int y1, int x2, int y2, int color) {
        if (n * 5 + 5 > a.length) a = Arrays.copyOf(a, a.length * 2);
        int o = n++ * 5;
        a[o] = x1; a[o + 1] = y1; a[o + 2] = x2; a[o + 3] = y2; a[o + 4] = color;
    }

    void emit(GuiGraphicsExtractor g) {
        for (int i = 0; i < n; i++) {
            int o = i * 5;
            G.fill(g, a[o], a[o + 1], a[o + 2], a[o + 3], a[o + 4]);
        }
    }
}
