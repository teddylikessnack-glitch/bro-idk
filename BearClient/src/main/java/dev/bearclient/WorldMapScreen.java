package dev.bearclient;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;

/**
 * Full-screen world map. Drag = pan, scroll = zoom toward the cursor, C = recenter, R = toggle radar dots, M/Esc = close.
 * Zoom steps are {GUI pixels per cell, blocks per cell}; every step up to 1:1 samples every single block.
 */
public class WorldMapScreen extends Screen {
    private static final int[][] ZOOMS = {{4, 1}, {2, 1}, {2, 2}, {2, 4}, {2, 8}, {2, 16}, {2, 32}};

    private static int zoomIdx = 1;
    private final Screen parent;
    private final MapRenderer map = new MapRenderer();
    private double cx, cz;

    public WorldMapScreen(Screen parent) {
        super(Component.literal("World Map"));
        this.parent = parent;
        recenter();
    }

    private void recenter() {
        var p = net.minecraft.client.Minecraft.getInstance().player;
        if (p != null) { cx = p.getX(); cz = p.getZ(); }
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override public void onClose() { G.open(parent); }

    private int cell() { return ZOOMS[zoomIdx][0]; }
    private int bpc() { return ZOOMS[zoomIdx][1]; }
    private int cols() { return width / cell() + 1; }
    private int rows() { return height / cell() + 1; }
    private double bx0() { return Math.floor(cx) - (cols() / 2) * bpc(); }
    private double bz0() { return Math.floor(cz) - (rows() / 2) * bpc(); }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        G.fill(g, 0, 0, width, height, 0xFF0B0D14);
        int accent = BearClient.accent();

        if (ModuleManager.safe()) {
            G.centered(g, font, "World Map is hidden by Server-Safe Mode", width / 2, height / 2, 0xFFFFFFFF);
            G.centered(g, font, "Turn it off in the Bear menu (Right Shift)", width / 2, height / 2 + 12, 0xFF9AA0B5);
            return;
        }

        int cell = cell(), bpc = bpc();
        map.draw(g, 0, 0, cols(), rows(), cell, cx, cz, bpc);
        double bx0 = bx0(), bz0 = bz0();

        // radar dots (all entities the client knows about) + hover label
        LivingEntity hovered = null;
        if (ModuleManager.radarOn()) {
            hovered = RadarData.drawDots(g, font, 0, 0, width, height, bx0, bz0, bpc, cell, true, mx, my);
        }

        var p = minecraft.player;
        if (p != null) {
            int px = (int) ((p.getX() - bx0) / bpc * cell), py = (int) ((p.getZ() - bz0) / bpc * cell);
            G.fill(g, px - 3, py - 3, px + 4, py + 4, 0xFF000000);
            G.fill(g, px - 2, py - 2, px + 3, py + 3, accent);
            double yaw = Math.toRadians(p.getYRot());
            int tx = px + (int) (-Math.sin(yaw) * 9), ty = py + (int) (Math.cos(yaw) * 9);
            G.fill(g, tx - 1, ty - 1, tx + 2, ty + 2, 0xFFFFFFFF);
        }

        if (hovered != null) {
            String label = hovered.getName().getString();
            int lw = font.width(label);
            int lx = Math.min(mx + 10, width - lw - 8), ly = Math.max(16, my - 14);
            G.fill(g, lx - 3, ly - 2, lx + lw + 3, ly + 10, 0xE0000000);
            G.text(g, font, label, lx, ly, RadarData.color(hovered));
        }

        G.fill(g, 0, 0, width, 14, 0xC0000000);
        G.text(g, font, "World Map  |  Drag: pan   Scroll: zoom   C: center   R: radar " + (ModuleManager.radarOn() ? "on" : "off")
                + "   M / Esc: close", 6, 3, 0xFFFFFFFF);

        double wx = bx0 + mx / (double) cell * bpc, wz = bz0 + my / (double) cell * bpc;
        G.fill(g, 0, height - 14, width, height, 0xC0000000);
        G.text(g, font, String.format("X: %d  Z: %d     1 block = %s px     %d chunks known",
                (int) Math.floor(wx), (int) Math.floor(wz), bpc == 1 ? String.valueOf(cell) : "1/" + bpc,
                WorldMapData.knownChunks()), 6, height - 11, accent);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        cx -= dx / cell() * bpc();
        cz -= dy / cell() * bpc();
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
        int next = zoomIdx + (scrollY > 0 ? -1 : scrollY < 0 ? 1 : 0);
        if (next < 0 || next >= ZOOMS.length || next == zoomIdx) return true;

        // keep the block under the cursor in place while zooming
        double wx = bx0() + mx / cell() * bpc(), wz = bz0() + my / cell() * bpc();
        zoomIdx = next;
        cx = wx - mx / cell() * bpc() + (cols() / 2) * bpc();
        cz = wz - my / cell() * bpc() + (rows() / 2) * bpc();
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        if (key == InputConstants.KEY_M) { onClose(); return true; }
        if (key == InputConstants.KEY_C) { recenter(); return true; }
        if (key == InputConstants.KEY_R && ModuleManager.radar != null) { ModuleManager.toggle(ModuleManager.radar); return true; }
        return super.keyPressed(event);
    }
}
