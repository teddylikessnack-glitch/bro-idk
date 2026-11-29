package dev.bearclient;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Mth;

import java.util.List;

public final class HudRenderer {
    private static final int[] cursor = new int[Corner.ALL.length];

    private HudRenderer() {}

    /** Registered with Fabric's HudElementRegistry (runs only while the vanilla HUD is shown). */
    public static void extract(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        BearClient.recordFrame();
        if (mc.player == null || mc.level == null) return;

        int w = g.guiWidth(), h = g.guiHeight();
        Font font = mc.font;

        // Pass 1: free-form overlays (tints, minimap, radar, keystrokes...)
        for (Module m : ModuleManager.ALL) if (m.isEnabled()) m.renderOverlay(g, mc, w, h);

        // Pass 2: classic plain text (white with shadow), stacked per corner unless the player placed it
        for (Corner c : Corner.ALL) cursor[c.ordinal()] = c.bottom ? h - 4 : 4;
        for (Module m : ModuleManager.ALL) {
            if (!m.isEnabled()) continue;
            List<String> lines = m.lines;
            if (lines.isEmpty()) continue;

            int pw = 0;
            for (String s : lines) pw = Math.max(pw, font.width(s));
            int ph = lines.size() * 10;

            int x, y;
            if (m.placed) {
                x = Mth.clamp(m.px, 0, Math.max(0, w - pw));
                y = Mth.clamp(m.py, 0, Math.max(0, h - ph));
            } else {
                int i = m.corner.ordinal();
                x = m.corner.x(w, pw, 4);
                y = m.corner.bottom ? cursor[i] - ph : cursor[i];
                cursor[i] += m.corner.bottom ? -(ph + 3) : ph + 3;
            }
            m.remember(x, y, pw, ph);

            for (int n = 0; n < lines.size(); n++) {
                G.text(g, font, lines.get(n), x, y + n * 10, 0xFFFFFFFF);
            }
        }
    }
}
