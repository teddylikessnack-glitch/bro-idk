package dev.bearclient;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;

/**
 * One connected panel: category tabs on the left, module "widget cards" on the right.
 * Cards share thin divider lines so everything reads as a single dashboard. Click a card to toggle it.
 */
public class ModuleScreen extends Screen {
    private static final Category[] CATS = Category.values();
    private static final int SIDE_W = 112, HEADER_H = 24, CARD_H = 56, TAB_H = 28;
    private static final int BORDER = 0xFF2C2C38, PANEL = 0xFF15151C, SIDE = 0xFF111118, EMPTY = 0xFF17171E;

    private static int tab = 0;

    private final Screen parent;
    private int scroll;
    private int px, py, pw, ph, cols, cardW, rowsVisible, areaX, areaY;

    public ModuleScreen(Screen parent) {
        super(Component.literal("Bear Client"));
        this.parent = parent;
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override public void onClose() { ModuleManager.save(); G.open(parent); }

    private void layout() {
        pw = Math.min(width - 16, 540);
        ph = Math.min(height - 28, 290);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        areaX = px + SIDE_W + 1;
        areaY = py + HEADER_H;
        int areaW = pw - SIDE_W - 1, areaH = ph - HEADER_H;
        cols = Mth.clamp(areaW / 165, 1, 3);
        cardW = (areaW - (cols + 1)) / cols;
        rowsVisible = Math.max(1, (areaH - 1) / (CARD_H + 1));
    }

    private int cardX(int c) { return areaX + 1 + c * (cardW + 1); }
    private int cardY(int r) { return areaY + 1 + r * (CARD_H + 1); }
    private int tabY(int i) { return py + HEADER_H + i * (TAB_H + 1); }
    private int actionY(int i) { return py + ph - (2 - i) * (TAB_H + 1); }

    private static boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private int maxScroll(int count) {
        int rows = (count + cols - 1) / cols;
        return Math.max(0, rows - rowsVisible);
    }

    private List<String> wrap(String text, int maxW, int maxLines) {
        List<String> all = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            String t = line.length() == 0 ? word : line + " " + word;
            if (font.width(t) <= maxW) { line.setLength(0); line.append(t); }
            else { all.add(line.toString()); line.setLength(0); line.append(word); }
        }
        if (line.length() > 0) all.add(line.toString());
        if (all.size() > maxLines) {
            List<String> cut = new ArrayList<>(all.subList(0, maxLines));
            cut.set(maxLines - 1, cut.get(maxLines - 1) + "...");
            return cut;
        }
        return all;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        layout();
        int accent = BearClient.accent();
        boolean inWorld = minecraft.level != null;

        if (!inWorld) ForestScene.draw(g, width, height, true, false);
        else G.fill(g, 0, 0, width, height, 0x80000000);

        // frame + header
        G.fill(g, px - 1, py - 1, px + pw + 1, py + ph + 1, BORDER);
        G.fill(g, px, py, px + pw, py + ph, PANEL);
        G.gradient(g, px, py, px + pw, py + HEADER_H - 1, 0xFF1D1D29, 0xFF101016);
        G.fill(g, px, py + HEADER_H - 1, px + pw, py + HEADER_H, BORDER);
        G.text(g, font, Component.literal("BEAR CLIENT").withStyle(ChatFormatting.BOLD), px + 10, py + 8, accent);

        int on = 0;
        for (Module m : ModuleManager.ALL) if (m.isEnabled()) on++;
        String right = on + " on  |  v" + BearClient.VERSION;
        G.text(g, font, right, px + pw - 10 - font.width(right), py + 8, 0xFF8A8FA8);

        // sidebar: category tabs
        G.fill(g, px, py + HEADER_H, px + SIDE_W, py + ph, SIDE);
        G.fill(g, px + SIDE_W, py + HEADER_H, px + SIDE_W + 1, py + ph, BORDER);
        for (int i = 0; i < CATS.length; i++) {
            int ty = tabY(i);
            boolean sel = i == tab, hov = in(mx, my, px, ty, SIDE_W, TAB_H);
            G.fill(g, px, ty, px + SIDE_W, ty + TAB_H, sel ? 0xFF262633 : hov ? 0xFF1D1D27 : SIDE);
            G.fill(g, px, ty + TAB_H, px + SIDE_W, ty + TAB_H + 1, BORDER);
            List<Module> list = ModuleManager.in(CATS[i]);
            int enabled = 0;
            for (Module m : list) if (m.isEnabled()) enabled++;
            if (sel) {
                G.fill(g, px, ty, px + 3, ty + TAB_H, accent);
                G.gradient(g, px + 3, ty, px + SIDE_W, ty + TAB_H, 0x30000000 | (accent & 0xFFFFFF), 0x00000000 | (accent & 0xFFFFFF));
            }
            Icons.draw(g, CATS[i], px + 12, ty + 10, sel ? accent : 0xFF7C8196);
            G.text(g, font, CATS[i].label, px + 28, ty + 6, sel ? accent : 0xFFC4C8D8);
            G.text(g, font, enabled + " / " + list.size() + " on", px + 28, ty + 17, 0xFF6F748A);
        }

        // sidebar: actions (in-game only)
        String[] actions = {"Move HUD", "World Map"};
        for (int i = 0; i < 2; i++) {
            int ay = actionY(i);
            boolean hov = inWorld && in(mx, my, px, ay, SIDE_W, TAB_H);
            G.fill(g, px, ay, px + SIDE_W, ay + 1, BORDER);
            G.fill(g, px, ay + 1, px + SIDE_W, ay + TAB_H + 1, hov ? 0xFF262633 : SIDE);
            G.text(g, font, actions[i], px + 10, ay + 10, inWorld ? 0xFFE0E0E8 : 0xFF565A6C);
        }

        // module cards
        List<Module> list = ModuleManager.in(CATS[tab]);
        scroll = Mth.clamp(scroll, 0, maxScroll(list.size()));
        G.fill(g, areaX, areaY, px + pw, py + ph, BORDER);
        for (int r = 0; r < rowsVisible; r++) {
            for (int c = 0; c < cols; c++) {
                int idx = (r + scroll) * cols + c;
                int x = cardX(c), y = cardY(r);
                if (idx >= list.size()) { G.fill(g, x, y, x + cardW, y + CARD_H, EMPTY); continue; }
                drawCard(g, list.get(idx), x, y, in(mx, my, x, y, cardW, CARD_H));
            }
        }

        G.centered(g, font, "Click a card to toggle  |  Right Shift or Esc to close", width / 2, py + ph + 6, 0xFF8A8FA8);
    }

    private void drawCard(GuiGraphicsExtractor g, Module m, int x, int y, boolean hov) {
        boolean enabled = m.isEnabled();
        m.anim += ((enabled ? 1f : 0f) - m.anim) * 0.3f; // smooth on/off transition
        int bg = G.lerp(hov ? 0xFF272733 : 0xFF1C1C25, hov ? 0xFF2B3A30 : 0xFF223028, m.anim);
        G.fill(g, x, y, x + cardW, y + CARD_H, bg);
        if (m.anim > 0.04f) G.gradient(g, x, y + CARD_H - 12, x + cardW, y + CARD_H, 0x003FA564, (((int) (0x40 * m.anim)) << 24) | 0x3FA564);
        G.text(g, font, m.name, x + 8, y + 7, 0xFFFFFFFF);
        if (m.movable) G.text(g, font, "HUD", x + cardW - 8 - font.width("HUD"), y + CARD_H - 12, 0xFF565A6C);

        int descW = cardW - 16;
        List<String> desc = wrap(m.description, descW, 3);
        for (int i = 0; i < desc.size(); i++) G.text(g, font, desc.get(i), x + 8, y + 20 + i * 10, 0xFF8E93A8);

        // switch
        int sx = x + cardW - 8 - 24, sy = y + 6;
        G.fill(g, sx, sy, sx + 24, sy + 12, G.lerp(0xFF3A3A48, 0xFF3FA564, m.anim));
        int kx = sx + 1 + (int) (12 * m.anim);
        G.fill(g, kx, sy + 1, kx + 10, sy + 11, 0xFFFFFFFF);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        layout();
        double mx = event.x(), my = event.y();

        for (int i = 0; i < CATS.length; i++) {
            if (in(mx, my, px, tabY(i), SIDE_W, TAB_H)) { tab = i; scroll = 0; return true; }
        }
        if (minecraft.level != null) {
            if (in(mx, my, px, actionY(0), SIDE_W, TAB_H + 1)) { G.open(new HudEditorScreen(this)); return true; }
            if (in(mx, my, px, actionY(1), SIDE_W, TAB_H + 1)) { G.open(new WorldMapScreen(this)); return true; }
        }

        List<Module> list = ModuleManager.in(CATS[tab]);
        for (int r = 0; r < rowsVisible; r++) {
            for (int c = 0; c < cols; c++) {
                int idx = (r + scroll) * cols + c;
                if (idx >= list.size()) continue;
                if (in(mx, my, cardX(c), cardY(r), cardW, CARD_H)) {
                    ModuleManager.toggle(list.get(idx)); // any mouse button toggles
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
        layout();
        scroll = Mth.clamp(scroll - (int) Math.signum(scrollY), 0, maxScroll(ModuleManager.in(CATS[tab]).size()));
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_RSHIFT) { onClose(); return true; }
        return super.keyPressed(event);
    }
}
