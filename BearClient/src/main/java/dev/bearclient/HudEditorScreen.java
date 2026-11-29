package dev.bearclient;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Drag any HUD element (FPS, coordinates, minimap, radar, keystrokes...) where you want it. */
public class HudEditorScreen extends Screen {
    private final Screen parent;
    private Module dragging;
    private int grabX, grabY, lastMx, lastMy;

    public HudEditorScreen(Screen parent) {
        super(Component.literal("Move HUD"));
        this.parent = parent;
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override public void onClose() { ModuleManager.save(); G.open(parent); }

    private Module pick(double mx, double my) {
        Module found = null;
        for (Module m : ModuleManager.ALL) {
            if (!m.isEnabled() || !m.movable || m.rw <= 0) continue;
            if (mx >= m.rx - 3 && mx < m.rx + m.rw + 3 && my >= m.ry - 3 && my < m.ry + m.rh + 3) found = m;
        }
        return found;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        lastMx = mx; lastMy = my;
        G.fill(g, 0, 0, width, height, 0x50000000);
        Module hover = dragging != null ? dragging : pick(mx, my);

        for (Module m : ModuleManager.ALL) {
            if (!m.isEnabled() || !m.movable || m.rw <= 0) continue;
            boolean on = m == hover;
            G.outline(g, m.rx - 3, m.ry - 3, m.rx + m.rw + 3, m.ry + m.rh + 3, on ? BearClient.accent() : 0x99FFFFFF);
            if (on) {
                int ly = m.ry - 15 < 0 ? m.ry + m.rh + 6 : m.ry - 15;
                G.fill(g, m.rx - 3, ly - 1, m.rx + font.width(m.name) + 5, ly + 10, 0xC0000000);
                G.text(g, font, m.name, m.rx, ly, 0xFFFFFFFF);
            }
        }

        G.fill(g, 0, height - 18, width, height, 0xC0000000);
        G.centered(g, font, "Drag to move (snaps to edges and other elements)   |   R: reset one   |   T: reset all   |   Esc: done",
                width / 2, height - 13, 0xFFE0E0E8);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        Module m = pick(event.x(), event.y());
        if (m != null) {
            dragging = m;
            grabX = (int) event.x() - m.rx;
            grabY = (int) event.y() - m.ry;
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (dragging == null) return false;
        dragging.placed = true;
        dragging.px = snapX(dragging, (int) event.x() - grabX);
        dragging.py = snapY(dragging, (int) event.y() - grabY);
        return true;
    }

    private static final int SNAP = 6;

    private int nearest(int value, int... candidates) {
        int best = value, bestD = SNAP + 1;
        for (int c : candidates) {
            int d = Math.abs(c - value);
            if (d < bestD) { bestD = d; best = c; }
        }
        return best;
    }

    /** Snaps to the screen edges / center and to the edges of other HUD elements, so layouts line up neatly. */
    private int snapX(Module m, int x) {
        int[] c = new int[3 + ModuleManager.ALL.size() * 3];
        int n = 0;
        c[n++] = 4; c[n++] = (width - m.rw) / 2; c[n++] = width - m.rw - 4;
        for (Module o : ModuleManager.ALL) {
            if (o == m || !o.isEnabled() || !o.movable || o.rw <= 0) continue;
            c[n++] = o.rx; c[n++] = o.rx + o.rw - m.rw; c[n++] = o.rx + o.rw + 4;
        }
        return nearest(x, java.util.Arrays.copyOf(c, n));
    }

    private int snapY(Module m, int y) {
        int[] c = new int[3 + ModuleManager.ALL.size() * 3];
        int n = 0;
        c[n++] = 4; c[n++] = (height - m.rh) / 2; c[n++] = height - m.rh - 4;
        for (Module o : ModuleManager.ALL) {
            if (o == m || !o.isEnabled() || !o.movable || o.rh <= 0) continue;
            c[n++] = o.ry; c[n++] = o.ry + o.rh - m.rh; c[n++] = o.ry + o.rh + 3;
        }
        return nearest(y, java.util.Arrays.copyOf(c, n));
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (dragging != null) { dragging = null; ModuleManager.save(); return true; }
        return super.mouseReleased(event);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_T) { // reset everything to the default layout
            for (Module m : ModuleManager.ALL) m.placed = false;
            ModuleManager.save();
            return true;
        }
        if (event.key() == InputConstants.KEY_R) {
            Module m = dragging != null ? dragging : pick(lastMx, lastMy);
            if (m != null) { m.placed = false; ModuleManager.save(); }
            return true;
        }
        return super.keyPressed(event);
    }
}
