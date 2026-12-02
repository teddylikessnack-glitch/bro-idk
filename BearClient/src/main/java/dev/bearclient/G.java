package dev.bearclient;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Thin wrapper around GuiGraphicsExtractor so version-specific names are in one place. */
final class G {
    private G() {}

    private static java.lang.reflect.Method showMethod;
    private static boolean showLookedUp;

    /**
     * Opens a screen (null = back to the game). 26.2+ renamed Minecraft#setScreen to setScreenAndShow, which also
     * releases the mouse cursor. Looked up by name so a rename can't break the build; falls back to gui.setScreen.
     */
    static void open(Screen screen) {
        Minecraft mc = Minecraft.getInstance();
        if (!showLookedUp) {
            showLookedUp = true;
            try { showMethod = Minecraft.class.getMethod("setScreenAndShow", Screen.class); }
            catch (ReflectiveOperationException | RuntimeException ignored) {}
        }
        if (showMethod != null) {
            try { showMethod.invoke(mc, screen); return; } catch (ReflectiveOperationException | RuntimeException ignored) {}
        }
        mc.gui.setScreen(screen);
        if (screen != null) mc.mouseHandler.releaseMouse();
    }

    static void fill(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int argb) {
        g.fill(x1, y1, x2, y2, argb);
    }

    static int lerp(int a, int b, float t) {
        t = Math.max(0f, Math.min(1f, t));
        int aa = (int) (((a >>> 24) & 255) + (((b >>> 24) & 255) - ((a >>> 24) & 255)) * t);
        int rr = (int) (((a >> 16) & 255) + (((b >> 16) & 255) - ((a >> 16) & 255)) * t);
        int gg = (int) (((a >> 8) & 255) + (((b >> 8) & 255) - ((a >> 8) & 255)) * t);
        int bb = (int) ((a & 255) + ((b & 255) - (a & 255)) * t);
        return (aa << 24) | (rr << 16) | (gg << 8) | bb;
    }

    static void outline(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int argb) {
        g.fill(x1, y1, x2, y1 + 1, argb);
        g.fill(x1, y2 - 1, x2, y2, argb);
        g.fill(x1, y1, x1 + 1, y2, argb);
        g.fill(x2 - 1, y1, x2, y2, argb);
    }

    static void gradient(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int from, int to) {
        g.fillGradient(x1, y1, x2, y2, from, to);
    }

    static void text(GuiGraphicsExtractor g, Font f, String s, int x, int y, int argb) {
        g.text(f, s, x, y, argb, true);
    }

    static void text(GuiGraphicsExtractor g, Font f, Component c, int x, int y, int argb) {
        g.text(f, c, x, y, argb, true);
    }

    static void centered(GuiGraphicsExtractor g, Font f, String s, int cx, int y, int argb) {
        g.text(f, s, cx - f.width(s) / 2, y, argb, true);
    }

    static void centered(GuiGraphicsExtractor g, Font f, Component c, int cx, int y, int argb) {
        g.text(f, c, cx - f.width(c) / 2, y, argb, true);
    }

    static void item(GuiGraphicsExtractor g, ItemStack s, int x, int y) { g.item(s, x, y); }

    static void itemDecorations(GuiGraphicsExtractor g, Font f, ItemStack s, int x, int y) {
        g.itemDecorations(f, s, x, y);
    }

    static void pushScaled(GuiGraphicsExtractor g, float tx, float ty, float scale) {
        g.pose().pushMatrix();
        g.pose().translate(tx, ty);
        g.pose().scale(scale, scale);
    }

    static void pop(GuiGraphicsExtractor g) { g.pose().popMatrix(); }

    /** "ResourceKey[minecraft:worldgen/biome / minecraft:plains]" -> "plains" (works regardless of renames). */
    static String shortKey(Object key) {
        String s = String.valueOf(key);
        int i = s.lastIndexOf(" / ");
        if (i >= 0) s = s.substring(i + 3);
        s = s.replace("]", "");
        int c = s.indexOf(':');
        return c >= 0 ? s.substring(c + 1) : s;
    }
}
