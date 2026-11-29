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
        G.centered(g, font, "Drag any HUD element to move it   |   R: reset the one under the cursor   |   Esc: done",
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
        dragging.px = (int) event.x() - grabX;
        dragging.py = (int) event.y() - grabY;
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (dragging != null) { dragging = null; ModuleManager.save(); return true; }
        return super.mouseReleased(event);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_R) {
            Module m = dragging != null ? dragging : pick(lastMx, lastMy);
            if (m != null) { m.placed = false; ModuleManager.save(); }
            return true;
        }
        return super.keyPressed(event);
    }
}
