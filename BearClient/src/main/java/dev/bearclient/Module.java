package dev.bearclient;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Mth;

import java.util.List;

public abstract class Module {
    public final String name;
    public final String description;
    public final Category category;

    public Corner corner = Corner.TOP_LEFT;
    public boolean usesCorner;

    // --- draggable HUD support (see HudEditorScreen) ---
    public boolean movable;          // can be dragged around
    public boolean placed;           // true once the player dragged it somewhere
    public int px, py;               // placed position, GUI pixels
    public int rx, ry, rw, rh;       // rectangle drawn last frame (used by the editor)
    public int textW, textH;         // size of the current text lines (cached, not recomputed every frame)
    public float anim;               // 0..1 on/off animation used by the menu
    /** Text shown in the HUD panel. Rebuilt every few ticks (not every frame) to avoid garbage. */
    public List<String> lines = List.of();

    private boolean enabled;

    protected Module(String name, Category category, String description) {
        this.name = name;
        this.category = category;
        this.description = description;
    }

    /** Marks the module as movable between screen corners (right-click in the menu). */
    public Module at(Corner c) {
        this.corner = c;
        this.usesCorner = true;
        this.movable = true;
        return this;
    }

    /** Marks a module with its own default position as draggable. */
    public Module movable() {
        this.movable = true;
        return this;
    }

    protected int posX(int screenW, int boxW) {
        return placed ? Mth.clamp(px, 0, Math.max(0, screenW - boxW)) : corner.x(screenW, boxW, 4);
    }

    protected int posY(int screenH, int boxH) {
        return placed ? Mth.clamp(py, 0, Math.max(0, screenH - boxH)) : corner.y(screenH, boxH, 4);
    }

    public void remember(int x, int y, int w, int h) { rx = x; ry = y; rw = w; rh = h; }

    /** Sets the HUD text and caches its pixel size so rendering doesn't measure strings every frame. */
    public void setLines(List<String> newLines) {
        lines = newLines;
        int w = 0;
        var font = Minecraft.getInstance().font;
        if (font != null) for (String s : newLines) w = Math.max(w, font.width(s));
        textW = w;
        textH = newLines.size() * 10;
    }

    public boolean isEnabled() { return enabled; }

    public void toggle() { setEnabled(!enabled); }

    public void setEnabled(boolean value) {
        if (value == enabled) return;
        enabled = value;
        Minecraft mc = Minecraft.getInstance();
        if (value) onEnable(mc); else { onDisable(mc); setLines(List.of()); }
    }

    public String key() { return name.replace(' ', '_'); }

    public void onEnable(Minecraft mc) {}
    public void onDisable(Minecraft mc) {}
    /** Called every client tick while enabled. */
    public void onTick(Minecraft mc) {}
    /** Called every ~4 ticks while enabled and in a world. */
    public List<String> buildLines(Minecraft mc) { return List.of(); }
    /** Called every frame while enabled and in a world. */
    public void renderOverlay(GuiGraphicsExtractor g, Minecraft mc, int w, int h) {}
}
