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

    public static List<LivingEntity> all() { return ENTITIES; }

    public static int color(LivingEntity e) {
        return e instanceof Player ? 0xFFFFFFFF
                : e instanceof Monster ? 0xFFFF4444
                : e instanceof AgeableMob ? 0xFF55FF55 : 0xFFAAAAAA;
    }

    /**
     * Draws entity dots inside the rectangle (x, y, w, h). (bx0, bz0) is the world position of the rectangle's
     * top-left corner; each cell is bpc blocks wide and cellPx GUI pixels wide.
     * labelMode: 0 = none, 1 = player names only, 2 = every entity's name (Tab view on the world map).
     * Shapes tell types apart even without color: diamond = player, square = hostile, plus = passive, dot = other.
     * @return the entity under the mouse (for a hover tooltip), or null
     */
    public static LivingEntity drawDots(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h,
                                        double bx0, double bz0, int bpc, int cellPx, int labelMode,
                                        int mouseX, int mouseY) {
        LivingEntity hovered = null;
        int best = 8 * 8, labels = 0;
        for (LivingEntity e : ENTITIES) {
            int sx = x + (int) ((e.getX() - bx0) / bpc * cellPx);
            int sy = y + (int) ((e.getZ() - bz0) / bpc * cellPx);
            if (sx < x + 3 || sx >= x + w - 3 || sy < y + 3 || sy >= y + h - 3) continue;

            int c = color(e);
            if (e instanceof Player) {
                G.fill(g, sx - 3, sy - 1, sx + 4, sy + 2, 0xC0000000);
                G.fill(g, sx - 1, sy - 3, sx + 2, sy + 4, 0xC0000000);
                G.fill(g, sx - 2, sy, sx + 3, sy + 1, c);
                G.fill(g, sx - 1, sy - 2, sx + 2, sy + 3, c);
            } else if (e instanceof Monster) {
                G.fill(g, sx - 3, sy - 3, sx + 4, sy + 4, 0xC0000000);
                G.fill(g, sx - 2, sy - 2, sx + 3, sy + 3, c);
            } else if (e instanceof AgeableMob) {
                G.fill(g, sx - 3, sy - 1, sx + 4, sy + 2, 0xC0000000);
                G.fill(g, sx - 1, sy - 3, sx + 2, sy + 4, 0xC0000000);
                G.fill(g, sx - 2, sy, sx + 3, sy + 1, c);
                G.fill(g, sx, sy - 2, sx + 1, sy + 3, c);
            } else {
                G.fill(g, sx - 2, sy - 2, sx + 3, sy + 3, 0xC0000000);
                G.fill(g, sx - 1, sy - 1, sx + 2, sy + 2, c);
            }

            if ((labelMode == 2 && labels < 70) || (labelMode == 1 && e instanceof Player)) {
                labels++;
                String name = e.getName().getString();
                G.text(g, font, name, sx - font.width(name) / 2, sy - 13, e instanceof Player ? 0xFFFFFFFF : c);
            }
            int dx = sx - mouseX, dy = sy - mouseY;
            if (dx * dx + dy * dy < best) { best = dx * dx + dy * dy; hovered = e; }
        }
        return hovered;
    }
}
