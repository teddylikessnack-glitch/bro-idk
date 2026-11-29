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

        G.pushScaled(g, width / 2f, height * 0.10f, 4f);
        G.centered(g, font, Component.literal("BEAR CLIENT").withStyle(ChatFormatting.BOLD), 0, 0, 0xFFE8A04A);
        G.pop(g);

        G.text(g, font, BearClient.NAME + " " + BearClient.VERSION + "  |  Minecraft " + BearClient.MC_VERSION,
                6, height - 12, 0xFF9AA0B5);
    }
}
