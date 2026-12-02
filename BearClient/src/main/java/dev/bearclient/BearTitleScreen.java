package dev.bearclient;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.network.chat.Component;

/** Custom title screen: bear in a moonlit pine forest, with normal vanilla buttons (mouse + keyboard work). */
public class BearTitleScreen extends Screen {

    public BearTitleScreen() {
        super(Component.literal(BearClient.NAME));
    }

    @Override public boolean shouldCloseOnEsc() { return false; }

    @Override
    protected void init() {
        int bx = Math.max(12, width / 4 - 100), y0 = (int) (height * 0.42f);
        addRenderableWidget(Button.builder(Component.literal("Singleplayer"),
                b -> G.open(new SelectWorldScreen(this))).bounds(bx, y0, 200, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Multiplayer"),
                b -> G.open(new JoinMultiplayerScreen(this))).bounds(bx, y0 + 24, 200, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Bear Modules").withStyle(ChatFormatting.GOLD),
                b -> G.open(new ModuleScreen(this))).bounds(bx, y0 + 48, 200, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Options"),
                b -> G.open(new OptionsScreen(this, minecraft.options))).bounds(bx, y0 + 72, 98, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Quit"),
                b -> minecraft.stop()).bounds(bx + 102, y0 + 72, 98, 20).build());
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
        ForestScene.draw(g, width, height, false, true);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        super.extractRenderState(g, mx, my, delta); // background + buttons

        // logo: gold letters with a white shimmer sweeping across, plus a soft shadow
        String title = "BEAR CLIENT";
        float time = System.currentTimeMillis() / 1000f;
        int total = 0;
        for (int i = 0; i < title.length(); i++) total += font.width(Component.literal(String.valueOf(title.charAt(i))).withStyle(ChatFormatting.BOLD));
        float sweep = (time * 4f) % (title.length() + 10) - 5f;
        G.pushScaled(g, width / 2f, height * 0.09f, 4f);
        int lx = -total / 2;
        for (int i = 0; i < title.length(); i++) {
            Component ch = Component.literal(String.valueOf(title.charAt(i))).withStyle(ChatFormatting.BOLD);
            float k = Math.max(0f, 1f - Math.abs(i - sweep) / 2.5f);
            int color = G.lerp(0xFFE8A04A, 0xFFFFFFFF, k);
            G.text(g, font, ch, lx + 1, 1, 0x80000000);
            G.text(g, font, ch, lx, 0, color);
            lx += font.width(ch);
        }
        G.pop(g);
        int pulse = (int) (150 + 70 * Math.sin(time * 2f));
        G.centered(g, font, "SURVIVAL-READY CLIENT", width / 2, (int) (height * 0.09f) + 4 * 9 + 8, (pulse << 24) | 0xC8CCE0);

        G.text(g, font, BearClient.NAME + " " + BearClient.VERSION + "  |  Minecraft " + BearClient.MC_VERSION,
                6, height - 12, 0xFF9AA0B5);
    }
}
