package dev.bearclient;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.Random;

/** The moonlit pine forest (with an optional bear) used as the background for every menu outside a world. */
public final class ForestScene {
    private ForestScene() {}

    private static long lastDrawMs;

    /** True if the forest was drawn within the last few frames (used to also hide the dark menu tile on top of it). */
    public static boolean drawnRecently() { return System.currentTimeMillis() - lastDrawMs < 60; }

    /** Loading / connecting style screens get the walking bear too. */
    public static boolean isLoadingScreen(Object screen) {
        String n = screen.getClass().getSimpleName();
        return n.contains("Loading") || n.contains("Receiving") || n.contains("Connect") || n.contains("Progress");
    }

    private static final float[][] STARS = new float[80][3];
    private static final float[][] FLIES = new float[16][4];

    static {
        Random r = new Random(42);
        for (float[] s : STARS) { s[0] = r.nextFloat(); s[1] = r.nextFloat() * 0.55f; s[2] = r.nextFloat() * 6.28f; }
        for (float[] f : FLIES) { f[0] = r.nextFloat(); f[1] = 0.55f + r.nextFloat() * 0.4f; f[2] = r.nextFloat() * 6.28f; f[3] = 0.5f + r.nextFloat(); }
    }

    // Static layers are recomputed only when the screen size changes.
    private static int lw = -1, lh = -1, horizon;
    private static int[] farHill, midHill;
    private static int[][] farTrees, midTrees, fgTrees;

    private static void layout(int w, int h) {
        if (w == lw && h == lh) return;
        lw = w; lh = h;
        horizon = (int) (h * 0.72f);
        int cols = w / 2 + 2;
        farHill = new int[cols];
        midHill = new int[cols];
        for (int i = 0; i < cols; i++) {
            double x = i * 2.0 / Math.max(1, w);
            farHill[i] = (int) (horizon - h * (0.10 + 0.05 * Math.sin(x * 5.0 + 1.0) + 0.03 * Math.sin(x * 11.0)));
            midHill[i] = (int) (horizon - h * (0.025 + 0.03 * Math.sin(x * 4.0 + 3.0) + 0.015 * Math.sin(x * 9.0 + 1.0)));
        }
        Random r = new Random(11);
        farTrees = scatter(r, 22, farHill, 0.10f, 0.14f, w, h);
        midTrees = scatter(r, 14, midHill, 0.19f, 0.27f, w, h);
        float[] fx = {0.02f, 0.10f, 0.92f, 0.99f};
        fgTrees = new int[fx.length][3];
        for (int i = 0; i < fx.length; i++) {
            fgTrees[i][0] = (int) (w * fx[i]);
            fgTrees[i][1] = h;
            fgTrees[i][2] = (int) (h * (0.6f + r.nextFloat() * 0.15f));
        }
    }

    private static int[][] scatter(Random r, int n, int[] hill, float minH, float maxH, int w, int h) {
        int[][] t = new int[n][3];
        for (int i = 0; i < n; i++) {
            int x = (int) (r.nextFloat() * w);
            t[i][0] = x;
            t[i][1] = hill[Math.min(hill.length - 1, x / 2)] + 4;
            t[i][2] = (int) (h * (minH + r.nextFloat() * (maxH - minH)));
        }
        return t;
    }

    /** dim = darken so menu text stays readable; bear = draw the bear (title screen only). */
    public static void draw(GuiGraphicsExtractor g, int w, int h, boolean dim, boolean bear) {
        layout(w, h);
        long now = System.currentTimeMillis();
        lastDrawMs = now;
        float time = now / 1000f;

        G.gradient(g, 0, 0, w, horizon, 0xFF080D26, 0xFF2E2557);
        G.gradient(g, 0, (int) (horizon * 0.55f), w, horizon, 0x00E8884A, 0x66E8884A);

        for (float[] s : STARS) {
            int a = (int) (130 + 110 * Math.sin(time * 1.8f + s[2]));
            int sx = (int) (s[0] * w), sy = (int) (s[1] * horizon);
            G.fill(g, sx, sy, sx + 1, sy + 1, (a << 24) | 0xFFFFFF);
        }

        int mr = Math.max(6, h / 14), mx = (int) (w * 0.82f), my = (int) (h * 0.17f);
        circle(g, mx, my, mr * 2, 0x14F4EFD0);
        circle(g, mx, my, mr * 3 / 2, 0x18F4EFD0);
        circle(g, mx, my, mr, 0xFFF4EFD0);

        for (int i = 0; i < farHill.length; i++) G.fill(g, i * 2, farHill[i], i * 2 + 2, horizon, 0xFF16213D);
        for (int[] t : farTrees) pine(g, t[0], t[1], t[2], 0xFF101A33);

        for (int i = 0; i < midHill.length; i++) G.fill(g, i * 2, midHill[i], i * 2 + 2, horizon, 0xFF0F2E26);
        for (int[] t : midTrees) pine(g, t[0], t[1], t[2], 0xFF0B2A1E);

        G.gradient(g, 0, horizon - (int) (h * 0.08f), w, horizon, 0x00B8C8E0, 0x2EB8C8E0);
        G.gradient(g, 0, horizon, w, h, 0xFF0F3322, 0xFF05140C);

        if (bear) drawBear(g, w, h, now, time);

        for (float[] f : FLIES) {
            int x = (int) (f[0] * w + Math.sin(time * 0.6f * f[3] + f[2]) * 18);
            int y = (int) (f[1] * h + Math.sin(time * 0.9f + f[2]) * 10);
            int a = (int) (120 + 100 * Math.sin(time * 2.5f * f[3] + f[2]));
            G.fill(g, x - 2, y - 2, x + 3, y + 3, ((a / 4) << 24) | 0xD8FF6A);
            G.fill(g, x, y, x + 1, y + 1, (a << 24) | 0xF4FFB0);
        }

        for (int[] t : fgTrees) pine(g, t[0], t[1], t[2], 0xFF06150E);

        if (dim) G.fill(g, 0, 0, w, h, 0x88000000);
    }

    /** Small helper that draws sprite rectangles (in sprite units) and mirrors them when the bear faces left. */
    private static final class Pen {
        static final int W = 25; // sprite width in units
        GuiGraphicsExtractor g;
        int ox, top, u;
        boolean right;

        void r(int x1, int y1, int x2, int y2, int dyPx, int color) {
            int a = right ? x1 : W - x2, b = right ? x2 : W - x1;
            G.fill(g, ox + a * u, top + y1 * u + dyPx, ox + b * u, top + y2 * u + dyPx, color);
        }
    }

    private static final int FUR = 0xFF6B4423, DARK = 0xFF55361C, PAW = 0xFF3B2412, EAR = 0xFFA06A4A,
            MUZZLE = 0xFFC9A074, BLACK = 0xFF140C08;

    private static float smooth(float t) { t = Math.max(0f, Math.min(1f, t)); return t * t * (3 - 2 * t); }

    /**
     * A bear on all fours that wanders: walks right, stops to sniff, turns, walks left, sniffs, repeat (24 s loop).
     * Legs use a diagonal walking gait locked to the distance travelled, so the feet don't slide.
     */
    private static void drawBear(GuiGraphicsExtractor g, int w, int h, long now, float time) {
        int u = Math.max(2, h / 70);
        int bw = Pen.W * u;
        int minX = (int) (w * 0.48f), maxX = Math.max(minX, (int) (w * 0.93f) - bw);

        float cyc = time % 24f;
        boolean right, walking;
        float x, amp;
        if (cyc < 9f)       { right = true;  walking = true;  x = minX + (maxX - minX) * smooth(cyc / 9f); }
        else if (cyc < 12f) { right = true;  walking = false; x = maxX; }
        else if (cyc < 21f) { right = false; walking = true;  x = maxX - (maxX - minX) * smooth((cyc - 12f) / 9f); }
        else                { right = false; walking = false; x = minX; }
        amp = walking ? 1f : 0f;
        if (walking) { // legs ease in/out at the start and end of each walk
            float segT = cyc < 9f ? cyc : cyc - 12f;
            amp = Math.max(0f, Math.min(1f, Math.min(segT, 9f - segT) / 0.8f));
        }

        // gait phase follows the ground distance (one stride = 9 units)
        float phase = (float) (2 * Math.PI * (right ? x : -x) / (9f * u));

        Pen p = new Pen();
        p.g = g; p.u = u; p.right = right;
        p.ox = (int) x;
        int gy = (int) (h * 0.9f);
        p.top = gy - 15 * u;

        G.fill(g, p.ox - u, gy - u / 2, p.ox + bw + u, gy + u / 2, 0x55000000); // ground shadow

        // legs: back-near, back-far, front-far, front-near
        int[] legX = {1, 5, 9, 13};
        boolean[] near = {true, false, false, true};
        float[] off = {0f, (float) Math.PI, 0f, (float) Math.PI}; // diagonal pairs move together
        for (int pass = 0; pass < 2; pass++) {          // far legs first, then body, then near legs
            if (pass == 1) drawBody(p, now, time, phase, amp, walking);
            for (int i = 0; i < 4; i++) {
                if ((pass == 0) == near[i]) continue;
                float lift = Math.max(0f, (float) Math.sin(phase + off[i])) * amp;
                int swing = Math.round((float) Math.cos(phase + off[i]) * amp);
                int lh = 5 - Math.round(lift * 2f);
                int lx = legX[i] + swing;
                p.r(lx, 10, lx + 3, 10 + lh, 0, near[i] ? FUR : DARK);
                p.r(lx, 10 + lh - 1, lx + 3, 10 + lh, 0, PAW);
            }
        }
    }

    private static void drawBody(Pen p, long now, float time, float phase, float amp, boolean walking) {
        int u = p.u;
        int tail = (int) Math.round(Math.sin(time * 3f) * u * 0.5);
        p.r(0, 3, 1, 5, tail, FUR);                       // tail
        p.r(1, 2, 16, 10, 0, FUR);                        // torso
        p.r(3, 0, 10, 2, 0, FUR);                         // shoulder hump
        p.r(14, 3, 16, 9, 0, FUR);                        // neck

        // head: bobs while walking, drops down and twitches while sniffing
        int dy = walking
                ? (int) Math.round(Math.sin(phase + 0.6f) * amp * u * 0.4)
                : (int) Math.round(u * 2 + Math.sin(time * 9f) * u * 0.5);
        p.r(15, 2, 21, 8, dy, FUR);                       // head
        p.r(20, 5, 25, 8, dy, MUZZLE);                    // snout
        p.r(24, 5, 25, 6, dy, BLACK);                     // nose
        p.r(15, 0, 17, 2, dy, FUR);                       // ears
        p.r(18, 0, 20, 2, dy, FUR);
        p.r(16, 1, 17, 2, dy, EAR);
        p.r(19, 1, 20, 2, dy, EAR);
        boolean blink = now % 4200 < 140;
        p.r(19, 3, 20, 4, dy, blink ? FUR : BLACK);       // eye
    }

    private static void pine(GuiGraphicsExtractor g, int cx, int baseY, int ht, int color) {
        int trunkW = Math.max(2, ht / 16), trunkH = ht / 7;
        G.fill(g, cx - trunkW / 2, baseY - trunkH, cx - trunkW / 2 + trunkW, baseY, 0xFF140E09);
        int foliage = ht - trunkH / 2, top = baseY - ht, layers = 4;
        float maxHalf = ht * 0.27f;
        for (int r = 0; r < foliage; r += 2) {
            float f = r / (float) foliage;
            float lf = (f * layers) % 1f;
            int half = (int) (maxHalf * (0.15f + 0.85f * f) * (0.6f + 0.4f * lf));
            G.fill(g, cx - half, top + r, cx + half + 1, top + r + 2, color);
        }
    }

    private static void circle(GuiGraphicsExtractor g, int cx, int cy, int r, int color) {
        for (int dy = -r; dy <= r; dy++) {
            int half = (int) Math.sqrt((double) r * r - (double) dy * dy);
            G.fill(g, cx - half, cy + dy, cx + half + 1, cy + dy + 1, color);
        }
    }
}
