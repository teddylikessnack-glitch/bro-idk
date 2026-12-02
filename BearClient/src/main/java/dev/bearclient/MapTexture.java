package dev.bearclient;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.function.Supplier;

/**
 * The map as ONE texture instead of tens of thousands of rectangles: drawing costs a single blit however detailed
 * the map is. The texture holds a window of cells slightly larger than the screen, so panning just slides the
 * visible part around and only needs a rebuild when you leave the margin or the map data changes.
 *
 * Texture writes happen only in {@link #update} (called from the client tick / input handlers), never while the GUI
 * is being drawn, which the 26.x render pipeline doesn't allow. If anything fails, {@link #draw} returns false and
 * callers fall back to {@link MapRenderer}.
 */
final class MapTexture {
    /** Flip to true if map colors ever show up with red and blue swapped. */
    private static final boolean SWAP_RB = false;
    private static final int UNKNOWN_A = 0xFF0B0D14, UNKNOWN_B = 0xFF0E1119;

    private final Identifier id;
    private final String name;
    private final int texW, texH;

    private NativeImage image;
    private DynamicTexture texture;
    private boolean ready, failed;

    private int wx0, wz0, wCols, wRows, wBpc;
    private boolean windowValid, wGrid;
    private int builtVersion = -1, lastBuildTick = -100, tick;

    MapTexture(String name, int texW, int texH) {
        this.name = name;
        this.texW = texW;
        this.texH = texH;
        this.id = Identifier.fromNamespaceAndPath(BearClient.MOD_ID, name);
    }

    boolean ready() { return ready && !failed && windowValid; }

    // ---------- creation (reflection keeps constructor-signature changes from breaking the build) ----------

    private static NativeImage newImage(int w, int h) throws ReflectiveOperationException {
        for (Constructor<?> c : NativeImage.class.getDeclaredConstructors()) {
            Class<?>[] p = c.getParameterTypes();
            if (p.length == 3 && p[0] == int.class && p[1] == int.class && p[2] == boolean.class) {
                c.setAccessible(true);
                return (NativeImage) c.newInstance(w, h, true);
            }
        }
        for (Constructor<?> c : NativeImage.class.getDeclaredConstructors()) {
            Class<?>[] p = c.getParameterTypes();
            if (p.length == 4 && p[0].isEnum() && p[1] == int.class && p[2] == int.class && p[3] == boolean.class) {
                Object rgba = null;
                for (Object k : p[0].getEnumConstants()) if (((Enum<?>) k).name().equals("RGBA")) rgba = k;
                if (rgba == null) continue;
                c.setAccessible(true);
                return (NativeImage) c.newInstance(rgba, w, h, true);
            }
        }
        throw new NoSuchMethodException("NativeImage constructor");
    }

    private static DynamicTexture newTexture(String label, NativeImage img) throws ReflectiveOperationException {
        for (Constructor<?> c : DynamicTexture.class.getDeclaredConstructors()) {
            Class<?>[] p = c.getParameterTypes();
            c.setAccessible(true);
            if (p.length == 2 && Supplier.class.isAssignableFrom(p[0]) && p[1] == NativeImage.class) {
                Supplier<String> s = () -> label;
                return (DynamicTexture) c.newInstance(s, img);
            }
            if (p.length == 1 && p[0] == NativeImage.class) return (DynamicTexture) c.newInstance(img);
        }
        throw new NoSuchMethodException("DynamicTexture constructor");
    }

    private void create() {
        if (ready || failed) return;
        try {
            image = newImage(texW, texH);
            texture = newTexture("bearclient_" + name, image);
            try { // crisp pixels if the texture supports choosing a filter
                Method m = texture.getClass().getMethod("setFilter", boolean.class, boolean.class);
                m.invoke(texture, false, false);
            } catch (ReflectiveOperationException | RuntimeException ignored) {}
            Minecraft.getInstance().getTextureManager().register(id, texture);
            ready = true;
        } catch (Throwable t) {
            failed = true;
        }
    }

    // ---------- updating (call from tick / input handlers only) ----------

    /**
     * @param viewCols,viewRows number of cells the screen will show; each cell = bpc blocks
     * @param margin extra cells kept around the view so panning doesn't need a rebuild every frame
     */
    void update(double centerX, double centerZ, int viewCols, int viewRows, int bpc, int margin, boolean grid) {
        create();
        if (!ready || failed) return;
        tick++;

        viewCols = Math.min(viewCols, texW - 2);
        viewRows = Math.min(viewRows, texH - 2);
        double left = centerX / bpc - viewCols / 2.0, top = centerZ / bpc - viewRows / 2.0;
        int need0x = (int) Math.floor(left), need0z = (int) Math.floor(top);
        int needCols = viewCols + 2, needRows = viewRows + 2;

        boolean covers = windowValid && wBpc == bpc && wGrid == grid
                && need0x >= wx0 && need0z >= wz0
                && need0x + needCols <= wx0 + wCols && need0z + needRows <= wz0 + wRows;
        boolean dataStale = builtVersion != WorldMapData.version() && tick - lastBuildTick >= 4;
        if (!covers || dataStale) {
            try {
                rebuild(need0x, need0z, needCols, needRows, bpc, margin, grid);
            } catch (Throwable t) {
                failed = true;
                windowValid = false;
            }
        }
    }

    private void rebuild(int need0x, int need0z, int needCols, int needRows, int bpc, int margin, boolean grid) {
        wCols = Math.min(texW, needCols + 2 * margin);
        wRows = Math.min(texH, needRows + 2 * margin);
        wx0 = need0x - (wCols - needCols) / 2;
        wz0 = need0z - (wRows - needRows) / 2;
        wBpc = bpc;
        wGrid = grid;

        long lastKey = Long.MIN_VALUE;
        WorldMapData.Chunk chunk = null;
        for (int j = 0; j < wRows; j++) {
            int cellZ = (wz0 + j) * bpc, bz = cellZ + bpc / 2;
            for (int i = 0; i < wCols; i++) {
                int cellX = (wx0 + i) * bpc, bx = cellX + bpc / 2;
                long k = WorldMapData.key(bx >> 4, bz >> 4);
                if (k != lastKey) { lastKey = k; chunk = WorldMapData.chunk(k); }

                int c = chunk == null ? 0 : chunk.colors[((bz & 15) << 4) | (bx & 15)];
                if (c == 0) c = (((bx >> 4) + (bz >> 4)) & 1) == 0 ? UNKNOWN_A : UNKNOWN_B; // faint chunk checkerboard
                if (grid && bpc <= 4 && ((cellX & 15) < bpc || (cellZ & 15) < bpc)) c = G.lerp(c, 0xFFFFFFFF, 0.16f);

                if (SWAP_RB) c = (c & 0xFF00FF00) | ((c & 0xFF) << 16) | ((c >> 16) & 0xFF);
                image.setPixel(i, j, c); // ARGB
            }
        }
        texture.upload();
        builtVersion = WorldMapData.version();
        lastBuildTick = tick;
        windowValid = true;
    }

    // ---------- drawing (safe during GUI extraction: just one blit) ----------

    /** @return false if the texture isn't usable (caller should draw with the fallback renderer). */
    boolean draw(GuiGraphicsExtractor g, int sx, int sy, int viewCols, int viewRows, int cellPx,
                 double centerX, double centerZ, int bpc) {
        if (!ready() || wBpc != bpc) return false;
        viewCols = Math.min(viewCols, wCols);
        viewRows = Math.min(viewRows, wRows);
        double left = centerX / bpc - viewCols / 2.0, top = centerZ / bpc - viewRows / 2.0;
        float u = (float) Math.max(0, Math.min(wCols - viewCols, left - wx0));
        float v = (float) Math.max(0, Math.min(wRows - viewRows, top - wz0));
        g.blit(RenderPipelines.GUI_TEXTURED, id, sx, sy, u, v, viewCols * cellPx, viewRows * cellPx,
                viewCols, viewRows, texW, texH);
        return true;
    }
}
