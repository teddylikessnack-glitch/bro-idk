package dev.bearclient;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.Random;

/**
 * The moonlit pine forest used behind every menu outside a world. Static layers (hills, trees) are pre-built into
 * rectangle lists once per window size; only the sky effects, fireflies and the bear are computed per frame.
 * Full scene ({@code dim == false}, title screen) adds an aurora and shooting stars.
 */
public final class ForestScene {
    private ForestScene() {}

    private static final float[][] STARS = new float[80][3];
    private static final float[][] FLIES = new float[18][4];

    static {
        Random r = new Random(42);
        for (float[] s : STARS) { s[0] = r.nextFloat(); s[1] = r.nextFloat() * 0.55f; s[2] = r.nextFloat() * 6.28f; }
        for (float[] f : FLIES) { f[0] = r.nextFloat(); f[1] = 0.55f + r.nextFloat() * 0.4f; f[2] = r.nextFloat() * 6.28f; f[3] = 0.5f + r.nextFloat(); }
    }

    private static long lastDrawMs;

    /** True if the forest was drawn within the last few frames (used to also hide the dark menu tile on top of it). */
    public static boolean drawnRecently() { return System.currentTimeMillis() - lastDrawMs < 60; }

    /** Loading / connecting style screens get the walking bear too. */
    public static boolean isLoadingScreen(Object screen) {
        String n = screen.getClass().getSimpleName();
        return n.contains("Loading") || n.contains("Receiving") || n.contains("Connect") || n.contains("Progress");
    }

    // ---------------------------------------------------------------- static layers (built once per size)

    private static int lw = -1, lh = -1, horizon;
    private static final RectList FAR = new RectList(), MID = new RectList(), FG = new RectList();

    private static int farHillY(int x, int w, int h) {
        double t = x / (double) Math.max(1, w);
        return (int) (horizon - h * (0.10 + 0.05 * Math.sin(t * 5.0 + 1.0) + 0.03 * Math.sin(t * 11.0)));
    }

    private static int midHillY(int x, int w, int h) {
        double t = x / (double) Math.max(1, w);
        return (int) (horizon - h * (0.025 + 0.03 * Math.sin(t * 4.0 + 3.0) + 0.015 * Math.sin(t * 9.0 + 1.0)));
    }

    private static void layout(int w, int h) {
        if (w == lw && h == lh) return;
        lw = w; lh = h;
        horizon = (int) (h * 0.72f);
        FAR.clear(); MID.clear(); FG.clear();

        for (int x = 0; x < w; x += 3) FAR.add(x, farHillY(x, w, h), x + 3, horizon, 0xFF16213D);
        for (int x = 0; x < w; x += 3) MID.add(x, midHillY(x, w, h), x + 3, horizon, 0xFF0F2E26);

        Random r = new Random(11);
        for (int i = 0; i < 22; i++) {
            int x = (int) (r.nextFloat() * w);
            pine(FAR, x, farHillY(x, w, h) + 4, (int) (h * (0.10f + r.nextFloat() * 0.04f)), 0xFF101A33);
        }
        for (int i = 0; i < 14; i++) {
            int x = (int) (r.nextFloat() * w);
            pine(MID, x, midHillY(x, w, h) + 4, (int) (h * (0.19f + r.nextFloat() * 0.08f)), 0xFF0B2A1E);
        }
        float[] fx = {0.02f, 0.10f, 0.92f, 0.99f};
        for (float f : fx) pine(FG, (int) (w * f), h, (int) (h * (0.6f + r.nextFloat() * 0.15f)), 0xFF06150E);
    }

    private static void pine(RectList out, int cx, int baseY, int ht, int color) {
        int trunkW = Math.max(2, ht / 16), trunkH = ht / 7;
        out.add(cx - trunkW / 2, baseY - trunkH, cx - trunkW / 2 + trunkW, baseY, 0xFF140E09);
        int foliage = ht - trunkH / 2, top = baseY - ht, layers = 4, step = Math.max(2, ht / 60);
        float maxHalf = ht * 0.27f;
        for (int r = 0; r < foliage; r += step) {
            float f = r / (float) foliage;
            float lf = (f * layers) % 1f;
            int half = (int) (maxHalf * (0.15f + 0.85f * f) * (0.6f + 0.4f * lf));
            out.add(cx - half, top + r, cx + half + 1, top + r + step, color);
        }
    }

    // ---------------------------------------------------------------- per-frame drawing

    /** dim = darken so menu text stays readable; bear = draw the bear. A non-dimmed scene gets the aurora extras. */
    public static void draw(GuiGraphicsExtractor g, int w, int h, boolean dim, boolean bear) {
        layout(w, h);
        long now = System.currentTimeMillis();
        lastDrawMs = now;
        float time = now / 1000f;

        G.gradient(g, 0, 0, w, horizon, 0xFF060A20, 0xFF2E2557);
        G.gradient(g, 0, (int) (horizon * 0.55f), w, horizon, 0x00E8884A, 0x66E8884A);

        for (float[] s : STARS) {
            int a = (int) (130 + 110 * Math.sin(time * 1.8f + s[2]));
            int sx = (int) (s[0] * w), sy = (int) (s[1] * horizon);
            G.fill(g, sx, sy, sx + 1, sy + 1, (a << 24) | 0xFFFFFF);
        }

        if (!dim) { aurora(g, w, time); shootingStar(g, w, h, time); }

        int mr = Math.max(6, h / 14), mx = (int) (w * 0.82f), my = (int) (h * 0.17f);
        circle(g, mx, my, mr * 2, 0x14F4EFD0);
        circle(g, mx, my, mr * 3 / 2, 0x18F4EFD0);
        circle(g, mx, my, mr, 0xFFF4EFD0);
        circle(g, mx - mr / 3, my - mr / 4, mr / 4, 0x18B8B49A); // crater
        circle(g, mx + mr / 3, my + mr / 3, mr / 5, 0x18B8B49A);

        FAR.emit(g);
        MID.emit(g);

        // drifting mist bands
        for (int i = 0; i < 3; i++) {
            int mw = (int) (w * 0.55f), mxp = (int) (((time * (4 + i * 3) + i * w * 0.4f) % (w + mw)) - mw);
            int my2 = horizon - (int) (h * (0.02f + i * 0.035f));
            G.gradient(g, mxp, my2 - h / 16, mxp + mw, my2, 0x00B8C8E0, 0x26B8C8E0);
            G.gradient(g, mxp, my2, mxp + mw, my2 + h / 24, 0x26B8C8E0, 0x00B8C8E0);
        }
        G.gradient(g, 0, horizon - (int) (h * 0.08f), w, horizon, 0x00B8C8E0, 0x2EB8C8E0);
        G.gradient(g, 0, horizon, w, h, 0xFF0F3322, 0xFF05140C);

        for (float[] f : FLIES) {
            int x = (int) (f[0] * w + Math.sin(time * 0.6f * f[3] + f[2]) * 18);
            int y = (int) (f[1] * h + Math.sin(time * 0.9f + f[2]) * 10);
            int a = (int) (120 + 100 * Math.sin(time * 2.5f * f[3] + f[2]));
            G.fill(g, x - 2, y - 2, x + 3, y + 3, ((a / 4) << 24) | 0xD8FF6A);
            G.fill(g, x, y, x + 1, y + 1, (a << 24) | 0xF4FFB0);
        }

        FG.emit(g);

        if (bear) drawBear(g, w, h, now, time); // last: always in front of the trees

        if (dim) G.fill(g, 0, 0, w, h, 0x88000000);
    }

    private static void aurora(GuiGraphicsExtractor g, int w, float time) {
        for (int band = 0; band < 2; band++) {
            int base = (int) (horizon * (0.14f + band * 0.13f));
            int rgb = band == 0 ? 0x4DFFB0 : 0x9B7BFF;
            float t = time * 0.22f + band * 2.1f;
            for (int x = 0; x < w; x += 6) {
                int y = base + (int) (Math.sin(x * 0.012f + t) * horizon * 0.04f + Math.sin(x * 0.031f - t * 1.3f) * horizon * 0.02f);
                int hgt = (int) (horizon * (0.17f + 0.05f * Math.sin(x * 0.02f + t * 0.7f)));
                int a = (int) (60 + 38 * Math.sin(x * 0.015f + t * 1.1f));
                G.gradient(g, x, y, x + 6, y + hgt / 3, rgb, (a << 24) | rgb);
                G.gradient(g, x, y + hgt / 3, x + 6, y + hgt, (a << 24) | rgb, rgb);
            }
        }
    }

    private static void shootingStar(GuiGraphicsExtractor g, int w, int h, float time) {
        float period = 8f;
        int cycle = (int) (time / period);
        float p = (time % period) / 1.1f; // streak lasts 1.1 s at the start of each cycle
        if (p >= 1f) return;
        Random r = new Random(cycle * 7919L);
        float sx = w * (0.10f + r.nextFloat() * 0.55f), sy = h * (0.03f + r.nextFloat() * 0.15f);
        float dx = w * 0.28f, dy = h * 0.14f;
        for (int k = 0; k < 14; k++) {
            float q = p - k * 0.018f;
            if (q < 0f) break;
            int a = (int) (255 * (1f - k / 14f) * (1f - p * 0.5f));
            int x = (int) (sx + dx * q), y = (int) (sy + dy * q);
            G.fill(g, x, y, x + 2, y + 2, (a << 24) | 0xE8F0FF);
        }
    }

    // ---------------------------------------------------------------- the bear

    /** Sprite helper: draws rectangles in sprite units and mirrors them when the bear faces left. */
    private static final class Pen {
        static final int W = 25;
        GuiGraphicsExtractor g;
        int ox, top, u;
        boolean right;

        void r(int x1, int y1, int x2, int y2, int dyPx, int color) {
            int a = right ? x1 : W - x2, b = right ? x2 : W - x1;
            G.fill(g, ox + a * u, top + y1 * u + dyPx, ox + b * u, top + y2 * u + dyPx, color);
        }
    }

    private static final int FUR = 0xFF6B4423, FUR_LIGHT = 0xFF7D5230, DARK = 0xFF55361C, PAW = 0xFF3B2412,
            EAR = 0xFFA06A4A, MUZZLE = 0xFFC9A074, BLACK = 0xFF140C08;

    /**
     * A bear on all fours that never stops: strolls right, turns around at the end of the clearing, strolls left,
     * with a gentle drift toward and away from the viewer. Legs use a diagonal gait locked to the distance walked.
     */
    private static void drawBear(GuiGraphicsExtractor g, int w, int h, long now, float time) {
        int u = Math.max(2, h / 70);
        int bw = Pen.W * u;
        int minX = (int) (w * 0.46f), maxX = Math.max(minX, (int) (w * 0.94f) - bw);

        float period = 11f;
        float c = (time % (2 * period)) / period;
        boolean right = c < 1f;
        float f = right ? c : 2f - c;
        float x = minX + (maxX - minX) * f;
        float phase = (float) (2 * Math.PI * (right ? x : -x) / (9f * u));

        Pen p = new Pen();
        p.g = g; p.u = u; p.right = right;
        p.ox = (int) x;
        int gy = (int) (h * 0.9f + Math.sin(time * 0.35f) * h * 0.02f);
        p.top = gy - 15 * u;

        G.fill(g, p.ox - u, gy - u / 2, p.ox + bw + u, gy + u / 2, 0x55000000);

        int[] legX = {1, 5, 9, 13};
        boolean[] near = {true, false, false, true};
        float[] off = {0f, (float) Math.PI, 0f, (float) Math.PI};
        for (int pass = 0; pass < 2; pass++) {
            if (pass == 1) drawBody(p, now, time, phase);
            for (int i = 0; i < 4; i++) {
                if ((pass == 0) == near[i]) continue;
                float lift = Math.max(0f, (float) Math.sin(phase + off[i]));
                int swing = Math.round((float) Math.cos(phase + off[i]));
                int lh = 5 - Math.round(lift * 2f);
                int lx = legX[i] + swing;
                p.r(lx, 10, lx + 3, 10 + lh, 0, near[i] ? FUR : DARK);
                p.r(lx, 10 + lh - 1, lx + 3, 10 + lh, 0, PAW);
            }
        }
    }

    private static void drawBody(Pen p, long now, float time, float phase) {
        int u = p.u;
        int tail = (int) Math.round(Math.sin(time * 3f) * u * 0.5);
        p.r(0, 3, 1, 5, tail, FUR);
        p.r(1, 2, 16, 10, 0, FUR);
        p.r(3, 0, 10, 2, 0, FUR);
        p.r(2, 2, 15, 3, 0, FUR_LIGHT);               // back highlight (moonlit fur)
        p.r(14, 3, 16, 9, 0, FUR);

        int dy = (int) Math.round(Math.sin(phase + 0.6f) * u * 0.4);
        p.r(15, 2, 21, 8, dy, FUR);
        p.r(20, 5, 25, 8, dy, MUZZLE);
        p.r(24, 5, 25, 6, dy, BLACK);
        p.r(15, 0, 17, 2, dy, FUR);
        p.r(18, 0, 20, 2, dy, FUR);
        p.r(16, 1, 17, 2, dy, EAR);
        p.r(19, 1, 20, 2, dy, EAR);
        boolean blink = now % 4200 < 140;
        p.r(19, 3, 20, 4, dy, blink ? FUR : BLACK);
    }

    private static void circle(GuiGraphicsExtractor g, int cx, int cy, int r, int color) {
        for (int dy = -r; dy <= r; dy++) {
            int half = (int) Math.sqrt((double) r * r - (double) dy * dy);
            G.fill(g, cx - half, cy + dy, cx + half + 1, cy + dy + 1, color);
        }
    }
}
