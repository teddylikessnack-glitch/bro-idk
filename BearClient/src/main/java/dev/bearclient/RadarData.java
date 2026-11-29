package dev.bearclient;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.List;

/** Entities the client currently knows about (cached every few ticks) plus drawing of their dots on a map. */
public final class RadarData {
    private static final List<LivingEntity> ENTITIES = new ArrayList<>();
    private static int ticks;

    private RadarData() {}

    public static void tick(Minecraft mc) {
        if (mc.level == null || mc.player == null) { ENTITIES.clear(); return; }
        if (++ticks % 5 != 0) return;
        ENTITIES.clear();
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof LivingEntity le && e != mc.player && !le.isInvisible()
                    && !le.getClass().getSimpleName().equals("ArmorStand")) {
                ENTITIES.add(le);
                if (ENTITIES.size() >= 400) break;
            }
        }
    }

    public static int color(LivingEntity e) {
        return e instanceof Player ? 0xFFFFFFFF
                : e instanceof Monster ? 0xFFFF4444
                : e instanceof AgeableMob ? 0xFF55FF55 : 0xFFAAAAAA;
    }

    /**
     * Draws entity dots inside the rectangle (x, y, w, h). (bx0, bz0) is the world position of the rectangle's
     * top-left corner; each cell is bpc blocks wide and cellPx GUI pixels wide.
     * @return the entity under the mouse (for a hover label), or null
     */
    public static LivingEntity drawDots(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h,
                                        double bx0, double bz0, int bpc, int cellPx, boolean labels,
                                        int mouseX, int mouseY) {
        LivingEntity hovered = null;
        int best = 7 * 7;
        for (LivingEntity e : ENTITIES) {
            int sx = x + (int) ((e.getX() - bx0) / bpc * cellPx);
            int sy = y + (int) ((e.getZ() - bz0) / bpc * cellPx);
            if (sx < x + 2 || sx >= x + w - 2 || sy < y + 2 || sy >= y + h - 2) continue;

            G.fill(g, sx - 2, sy - 2, sx + 3, sy + 3, 0xB0000000);
            G.fill(g, sx - 1, sy - 1, sx + 2, sy + 2, color(e));

            if (labels && e instanceof Player) {
                String name = e.getName().getString();
                G.text(g, font, name, sx - font.width(name) / 2, sy - 12, 0xFFFFFFFF);
            }
            int dx = sx - mouseX, dy = sy - mouseY;
            if (dx * dx + dy * dy < best) { best = dx * dx + dy * dy; hovered = e; }
        }
        return hovered;
    }
}
