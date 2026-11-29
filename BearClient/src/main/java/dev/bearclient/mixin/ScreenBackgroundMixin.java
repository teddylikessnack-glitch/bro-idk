package dev.bearclient.mixin;

import dev.bearclient.ForestScene;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Replaces the dirt / panorama menu background with the Bear forest on screens shown outside a world, and also on
 * loading screens (e.g. "Loading terrain"), which draw their panorama through the lower-level calls hooked below.
 * Every injection has require = 0, so a Minecraft update that renames something disables that hook instead of crashing.
 */
@Mixin(Screen.class)
public abstract class ScreenBackgroundMixin {

    /** Normal menus (no world loaded). */
    @Inject(method = "extractBackground", at = @At("HEAD"), cancellable = true, require = 0)
    private void bearclient$forest(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        if (Minecraft.getInstance().level != null) return; // keep the world visible in-game
        Screen self = (Screen) (Object) this;
        ForestScene.draw(graphics, self.width, self.height, true, ForestScene.isLoadingScreen(self));
        ci.cancel();
    }

    /** Loading screens call this directly (even while a world already exists, e.g. "Loading terrain"). */
    @Inject(method = "extractPanorama(Lnet/minecraft/client/gui/GuiGraphicsExtractor;F)V",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void bearclient$panorama(GuiGraphicsExtractor graphics, float partialTick, CallbackInfo ci) {
        Screen self = (Screen) (Object) this;
        ForestScene.draw(graphics, self.width, self.height, true, ForestScene.isLoadingScreen(self));
        ci.cancel();
    }

    /** Skip the dark menu tile that vanilla draws right after the panorama, so the forest stays visible. */
    @Inject(method = "extractMenuBackground(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void bearclient$menuTile(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        if (ForestScene.drawnRecently()) ci.cancel();
    }
}
