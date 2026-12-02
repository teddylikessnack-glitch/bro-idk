package dev.bearclient;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Full-screen world map drawn from a single texture (smooth at any zoom).
 * Drag = pan, scroll = zoom toward the cursor, Tab = entity legend + labels, B = add waypoint at the cursor,
 * Delete = remove hovered waypoint, G = chunk grid, R = radar dots, C = recenter, M / Esc = close.
 */
public class WorldMapScreen extends Screen {
    private static final int[][] ZOOMS = {{4, 1}, {2, 1}, {2, 2}, {2, 4}, {2, 8}, {2, 16}, {2, 32}}; // {px per cell, blocks per cell}
    private static final int[] SCALE_STEPS = {10, 25, 50, 100, 250, 500, 1000, 2500, 5000};

    private static int zoomIdx = 1;
    private static boolean legend, grid;

    private static final class Group {
        final String name; final int color; int count; double nearest = Double.MAX_VALUE;
        Group(String name, int color) { this.name = name; this.color = color; }
    }

    private final Screen parent;
    private final MapTexture tex = new MapTexture("world_map", 1024, 1024);
    private final MapRenderer fallback = new MapRenderer();
    private double cx, cz;
    private int lastMx, lastMy;
    private String toast = "";
    private long toastAt;

    private final List<Group> groups = new ArrayList<>();
    private int nPlayers, nHostile, nPassive, nOther;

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

    @Override protected void init() { pushUpdate(); }

    private int cell() { return ZOOMS[zoomIdx][0]; }
    private int bpc() { return ZOOMS[zoomIdx][1]; }
    private int cols() { return Math.min(1000, width / cell() + 2); }
    private int rows() { return Math.min(1000, height / cell() + 2); }
    private double leftCell() { return cx / bpc() - cols() / 2.0; }
    private double topCell() { return cz / bpc() - rows() / 2.0; }
    private int sx(double wx) { return (int) ((wx / bpc() - leftCell()) * cell()); }
    private int sz(double wz) { return (int) ((wz / bpc() - topCell()) * cell()); }

    /** Called every client tick (and on zoom / resize): rebuilds the map texture outside of rendering. */
    void pushUpdate() {
        if (width <= 0 || ModuleManager.safe()) return;
        tex.update(cx, cz, cols(), rows(), bpc(), 32, grid);
    }

    /** Called every client tick: refreshes the entity legend while it is open. */
    void tickUpdate() {
        pushUpdate();
        if (!legend || minecraft == null || minecraft.player == null) return;
        Map<String, Group> map = new HashMap<>();
        nPlayers = nHostile = nPassive = nOther = 0;
        for (LivingEntity e : RadarData.all()) {
            int c = RadarData.color(e);
            if (c == 0xFFFFFFFF) nPlayers++; else if (c == 0xFFFF4444) nHostile++; else if (c == 0xFF55FF55) nPassive++; else nOther++;
            Group gr = map.computeIfAbsent(e.getName().getString(), n -> new Group(n, c));
            gr.count++;
            gr.nearest = Math.min(gr.nearest, e.distanceTo(minecraft.player));
        }
        groups.clear();
        groups.addAll(map.values());
        groups.sort(Comparator.<Group>comparingInt(gr -> -gr.count).thenComparing(gr -> gr.name));
    }

    private Waypoints.Waypoint waypointAt(int mx, int my) {
        Waypoints.Waypoint best = null;
        int bd = 8 * 8;
        for (Waypoints.Waypoint w : Waypoints.here(minecraft)) {
            int dx = sx(w.x + 0.5) - mx, dy = sz(w.z + 0.5) - my;
            if (dx * dx + dy * dy < bd) { bd = dx * dx + dy * dy; best = w; }
        }
        return best;
    }

    private void say(String s) { toast = s; toastAt = System.currentTimeMillis(); }

    // ---------------------------------------------------------------- rendering

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        lastMx = mx; lastMy = my;
        G.fill(g, 0, 0, width, height, 0xFF0B0D14);
        int accent = BearClient.accent();

        if (ModuleManager.safe()) {
            G.centered(g, font, "World Map is hidden by Server-Safe Mode", width / 2, height / 2, 0xFFFFFFFF);
            G.centered(g, font, "Turn it off in the Bear menu (Right Shift)", width / 2, height / 2 + 12, 0xFF9AA0B5);
            return;
        }

        int cell = cell(), bpc = bpc(), cols = cols(), rows = rows();
        if (!tex.draw(g, 0, 0, cols, rows, cell, cx, cz, bpc)) {
            fallback.draw(g, 0, 0, cols, rows, cell, cx, cz, bpc); // texture unavailable: slower rectangle path
        }
        vignette(g);

        double bx0 = leftCell() * bpc, bz0 = topCell() * bpc;

        // waypoints
        Waypoints.Waypoint hoverWp = waypointAt(mx, my);
        for (Waypoints.Waypoint w : Waypoints.here(minecraft)) {
            int px = sx(w.x + 0.5), py = sz(w.z + 0.5);
            if (px < -40 || px > width + 40 || py < 14 || py > height) continue;
            boolean hov = w == hoverWp;
            int r = hov ? 5 : 4;
            for (int d = -r; d <= r; d++) { // diamond
                int half = r - Math.abs(d);
                G.fill(g, px - half - 1, py + d, px + half + 2, py + d + 1, 0xFF000000);
            }
            for (int d = -r + 1; d <= r - 1; d++) {
                int half = r - 1 - Math.abs(d);
                G.fill(g, px - half, py + d, px + half + 1, py + d + 1, w.color);
            }
            G.centered(g, font, w.name, px, py - 16, hov ? 0xFFFFFFFF : w.color);
        }

        // entity dots (radar)
        LivingEntity hovered = null;
        if (ModuleManager.radarOn()) {
            hovered = RadarData.drawDots(g, font, 0, 0, width, height, bx0, bz0, bpc, cell, legend ? 2 : 1, mx, my);
        }

        drawPlayer(g, accent, bx0, bz0, bpc, cell);

        if (hovered != null && hoverWp == null) tooltip(g, mx, my, hovered);
        else if (hoverWp != null) {
            String t = hoverWp.name + "  (" + hoverWp.x + ", " + hoverWp.z + ")  Del = remove";
            int tw = font.width(t), lx = Math.min(mx + 10, width - tw - 8), ly = Math.max(24, my - 14);
            G.fill(g, lx - 4, ly - 3, lx + tw + 4, ly + 11, 0xE0101018);
            G.outline(g, lx - 4, ly - 3, lx + tw + 4, ly + 11, hoverWp.color);
            G.text(g, font, t, lx, ly, 0xFFFFFFFF);
        }

        drawBars(g, accent, mx, my, bpc, cell);
        drawScaleBar(g, bpc, cell);
        drawCompass(g, accent);
        if (legend) drawLegend(g, accent);

        if (System.currentTimeMillis() - toastAt < 2200) {
            int tw = font.width(toast);
            G.fill(g, width / 2 - tw / 2 - 8, height - 52, width / 2 + tw / 2 + 8, height - 36, 0xE0101018);
            G.outline(g, width / 2 - tw / 2 - 8, height - 52, width / 2 + tw / 2 + 8, height - 36, accent);
            G.centered(g, font, toast, width / 2, height - 48, 0xFFFFFFFF);
        }
    }

    private void vignette(GuiGraphicsExtractor g) {
        G.gradient(g, 0, 0, width, 44, 0xB0000000, 0x00000000);
        G.gradient(g, 0, height - 44, width, height, 0x00000000, 0xB0000000);
        for (int i = 0; i < 28; i++) {
            float t = 1f - i / 28f;
            int c = ((int) (0x90 * t * t)) << 24;
            G.fill(g, i, 44, i + 1, height - 44, c);
            G.fill(g, width - 1 - i, 44, width - i, height - 44, c);
        }
    }

    private void drawPlayer(GuiGraphicsExtractor g, int accent, double bx0, double bz0, int bpc, int cell) {
        var p = minecraft.player;
        if (p == null) return;
        int px = sx(p.getX()), py = sz(p.getZ());

        // pulsing sonar ring
        double pulse = (System.currentTimeMillis() % 1800) / 1800.0;
        int r = 5 + (int) (pulse * 12);
        int ring = (((int) (150 * (1 - pulse))) << 24) | (accent & 0xFFFFFF);
        for (int t = 0; t <= r; t++) {
            int o = (int) Math.round(Math.sqrt((double) r * r - (double) t * t));
            G.fill(g, px - o, py - t, px - o + 1, py - t + 1, ring);
            G.fill(g, px + o, py - t, px + o + 1, py - t + 1, ring);
            G.fill(g, px - o, py + t, px - o + 1, py + t + 1, ring);
            G.fill(g, px + o, py + t, px + o + 1, py + t + 1, ring);
            G.fill(g, px - t, py - o, px - t + 1, py - o + 1, ring);
            G.fill(g, px + t, py - o, px + t + 1, py - o + 1, ring);
            G.fill(g, px - t, py + o, px - t + 1, py + o + 1, ring);
            G.fill(g, px + t, py + o, px + t + 1, py + o + 1, ring);
        }
        G.fill(g, px - 3, py - 3, px + 4, py + 4, 0xFF000000);
        G.fill(g, px - 2, py - 2, px + 3, py + 3, accent);
        double yaw = Math.toRadians(p.getYRot());
        for (int i = 1; i <= 3; i++) { // heading arrow
            int tx = px + (int) (-Math.sin(yaw) * (3 + i * 3)), ty = py + (int) (Math.cos(yaw) * (3 + i * 3));
            G.fill(g, tx - 1, ty - 1, tx + 2, ty + 2, i == 3 ? 0xFFFFFFFF : 0xCCFFFFFF);
        }
    }

    private void tooltip(GuiGraphicsExtractor g, int mx, int my, LivingEntity e) {
        String name = e.getName().getString();
        String info = "HP " + Math.round(e.getHealth()) + "/" + Math.round(e.getMaxHealth())
                + "   " + Math.round(e.distanceTo(minecraft.player)) + "m";
        int tw = Math.max(font.width(name), font.width(info));
        int lx = Math.min(mx + 12, width - tw - 10), ly = Math.max(24, my - 26);
        G.fill(g, lx - 5, ly - 4, lx + tw + 5, ly + 21, 0xE0101018);
        G.outline(g, lx - 5, ly - 4, lx + tw + 5, ly + 21, RadarData.color(e));
        G.text(g, font, name, lx, ly, RadarData.color(e));
        G.text(g, font, info, lx, ly + 11, 0xFFB5B9CC);
    }

    private void chip(GuiGraphicsExtractor g, int x, int y, String key, String label, boolean on) {
        int kw = font.width(key) + 8;
        G.fill(g, x, y, x + kw, y + 12, on ? 0xFF3FA564 : 0xFF2C2C38);
        G.text(g, font, key, x + 4, y + 2, 0xFFFFFFFF);
        G.text(g, font, label, x + kw + 4, y + 2, 0xFFB5B9CC);
    }

    private int chipW(String key, String label) { return font.width(key) + 8 + 4 + font.width(label) + 10; }

    private void drawBars(GuiGraphicsExtractor g, int accent, int mx, int my, int bpc, int cell) {
        // top bar
        G.gradient(g, 0, 0, width, 20, 0xE0181822, 0xC0101016);
        G.fill(g, 0, 20, width, 21, 0xFF2C2C38);
        G.text(g, font, Component.literal("WORLD MAP").withStyle(ChatFormatting.BOLD), 8, 6, accent);
        var p = minecraft.player;
        if (p != null) {
            String pos = String.format("X %d   Y %d   Z %d", (int) Math.floor(p.getX()), (int) Math.floor(p.getY()), (int) Math.floor(p.getZ()));
            G.centered(g, font, pos, width / 2, 6, 0xFFE0E0E8);
        }
        String right = (bpc == 1 ? cell + " px/block" : "1 px = " + bpc + " blocks") + "   |   " + WorldMapData.knownChunks() + " chunks";
        G.text(g, font, right, width - 8 - font.width(right), 6, 0xFF8A8FA8);

        // bottom bar with key chips
        int by = height - 18;
        G.gradient(g, 0, by, width, height, 0xC0101016, 0xE0181822);
        G.fill(g, 0, by, width, by + 1, 0xFF2C2C38);
        int x = 8;
        String[][] chips = {{"Tab", "Entities"}, {"B", "Waypoint"}, {"G", "Grid"}, {"R", "Radar"}, {"C", "Center"}, {"M", "Close"}};
        boolean[] on = {legend, false, grid, ModuleManager.radarOn(), false, false};
        for (int i = 0; i < chips.length; i++) {
            chip(g, x, by + 3, chips[i][0], chips[i][1], on[i]);
            x += chipW(chips[i][0], chips[i][1]);
        }
        double wx = (leftCell() + mx / (double) cell) * bpc, wz = (topCell() + my / (double) cell) * bpc;
        String cur = "Cursor  " + (int) Math.floor(wx) + ", " + (int) Math.floor(wz);
        G.text(g, font, cur, width - 8 - font.width(cur), by + 5, accent);
    }

    private void drawScaleBar(GuiGraphicsExtractor g, int bpc, int cell) {
        double pxPerBlock = (double) cell / bpc;
        int blocks = SCALE_STEPS[0];
        for (int s : SCALE_STEPS) { blocks = s; if (s * pxPerBlock >= 50) break; }
        int len = (int) (blocks * pxPerBlock), x = 12, y = height - 30;
        G.fill(g, x, y, x + len, y + 2, 0xFFFFFFFF);
        G.fill(g, x, y - 3, x + 1, y + 5, 0xFFFFFFFF);
        G.fill(g, x + len - 1, y - 3, x + len, y + 5, 0xFFFFFFFF);
        G.text(g, font, blocks + " blocks", x, y - 13, 0xFFFFFFFF);
    }

    private void drawCompass(GuiGraphicsExtractor g, int accent) {
        int x = width - 24, y = 40;
        G.fill(g, x - 12, y - 12, x + 12, y + 14, 0xC0101016);
        G.outline(g, x - 12, y - 12, x + 12, y + 14, 0xFF2C2C38);
        for (int i = 0; i < 5; i++) G.fill(g, x - i, y - 9 + i, x + i + 1, y - 8 + i, accent); // north arrow
        G.centered(g, font, "N", x, y + 2, 0xFFFFFFFF);
    }

    private void drawLegend(GuiGraphicsExtractor g, int accent) {
        int w = 176, x = width - w - 8, y = 66;
        int maxLines = Math.max(3, (height - y - 30 - 78) / 11);
        int shown = Math.min(groups.size(), maxLines);
        int h = 20 + 4 * 11 + 10 + shown * 11 + (groups.size() > shown ? 12 : 0) + 8;

        G.fill(g, x - 1, y - 1, x + w + 1, y + h + 1, 0xFF2C2C38);
        G.gradient(g, x, y, x + w, y + h, 0xF0181822, 0xF00E0E14);
        G.text(g, font, Component.literal("ENTITIES").withStyle(ChatFormatting.BOLD), x + 8, y + 6, accent);
        String tip = "Tab to hide";
        G.text(g, font, tip, x + w - 8 - font.width(tip), y + 6, 0xFF6F748A);

        String[] names = {"Players", "Hostile mobs", "Animals & villagers", "Other"};
        int[] counts = {nPlayers, nHostile, nPassive, nOther};
        int[] colors = {0xFFFFFFFF, 0xFFFF4444, 0xFF55FF55, 0xFFAAAAAA};
        int ly = y + 20;
        for (int i = 0; i < 4; i++) {
            G.fill(g, x + 8, ly + 1, x + 14, ly + 7, colors[i]);
            G.text(g, font, names[i], x + 20, ly, 0xFFE0E0E8);
            String n = String.valueOf(counts[i]);
            G.text(g, font, n, x + w - 8 - font.width(n), ly, colors[i]);
            ly += 11;
        }
        G.fill(g, x + 8, ly + 2, x + w - 8, ly + 3, 0xFF2C2C38);
        ly += 8;
        for (int i = 0; i < shown; i++) {
            Group gr = groups.get(i);
            G.fill(g, x + 8, ly + 1, x + 12, ly + 5, gr.color);
            String nm = gr.name.length() > 17 ? gr.name.substring(0, 16) + "." : gr.name;
            G.text(g, font, nm, x + 18, ly, 0xFFC4C8D8);
            String r = gr.count + "x  " + Math.round(gr.nearest) + "m";
            G.text(g, font, r, x + w - 8 - font.width(r), ly, 0xFF8A8FA8);
            ly += 11;
        }
        if (groups.size() > shown) G.text(g, font, "+" + (groups.size() - shown) + " more types", x + 8, ly + 1, 0xFF6F748A);
    }

    // ---------------------------------------------------------------- input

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
        double wx = (leftCell() + mx / cell()) * bpc(), wz = (topCell() + my / cell()) * bpc();
        zoomIdx = next;
        cx = wx - (mx / cell() - cols() / 2.0) * bpc();
        cz = wz - (my / cell() - rows() / 2.0) * bpc();
        pushUpdate();
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        if (key == InputConstants.KEY_M) { onClose(); return true; }
        if (key == InputConstants.KEY_C) { recenter(); return true; }
        if (key == InputConstants.KEY_TAB) { legend = !legend; tickUpdate(); return true; }
        if (key == InputConstants.KEY_G) { grid = !grid; pushUpdate(); return true; }
        if (key == InputConstants.KEY_R && ModuleManager.radar != null) { ModuleManager.toggle(ModuleManager.radar); return true; }
        if (key == InputConstants.KEY_B) {
            double wx = (leftCell() + lastMx / (double) cell()) * bpc(), wz = (topCell() + lastMy / (double) cell()) * bpc();
            Waypoints.Waypoint w = Waypoints.addAt(minecraft, (int) Math.floor(wx), (int) Math.floor(wz));
            if (w != null) say("Added " + w.name + " at " + w.x + ", " + w.z);
            return true;
        }
        if (key == InputConstants.KEY_DELETE) {
            Waypoints.Waypoint w = waypointAt(lastMx, lastMy);
            if (w != null) { Waypoints.remove(w); say("Removed " + w.name); }
            return true;
        }
        return super.keyPressed(event);
    }
}
