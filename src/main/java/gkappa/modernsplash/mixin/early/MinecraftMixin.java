package gkappa.modernsplash.mixin.early;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.LWJGLException;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import gkappa.modernsplash.CustomSplash;
import gkappa.modernsplash.reload.ReloadOverlay;

@Mixin(Minecraft.class)
public class MinecraftMixin {

    @Inject(method = "startGame", at = @At("RETURN"))
    private void modernsplash$enableReloadOverlay(CallbackInfo ci) {
        ReloadOverlay.enable();
    }

    @WrapMethod(method = "refreshResources")
    private void modernsplash$showReloadOverlay(Operation<Void> original) {
        ReloadOverlay.duringReload(() -> original.call());
    }

    @Inject(method = "func_147120_f", at = @At("HEAD"))
    private void modernsplash$fadeToGame(CallbackInfo ci) {
        ReloadOverlay.drawTransition();
    }

    @WrapOperation(
        method = "runTick",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiScreen;handleInput()V"))
    private void modernsplash$handleVisibleScreen(GuiScreen screen, Operation<Void> original) {
        if (ReloadOverlay.hidesPauseMenu(screen)) {
            while (Mouse.next()) {}
            while (Keyboard.next()) {}
        } else original.call(screen);
    }

    @Redirect(
        method = "startGame",
        at = @At(value = "INVOKE", remap = false, target = "Lcpw/mods/fml/client/SplashProgress;drawVanillaScreen()V"))
    private void rdDrawVanillaScreen() throws LWJGLException {
        CustomSplash.drawVanillaScreen();
    }

    @Redirect(
        method = "startGame",
        at = @At(
            value = "INVOKE",
            remap = false,
            target = "Lcpw/mods/fml/client/SplashProgress;clearVanillaResources(Lnet/minecraft/client/renderer/texture/TextureManager;Lnet/minecraft/util/ResourceLocation;)V"))
    private void rdClear(TextureManager renderEngine, ResourceLocation mojangLogo) {
        CustomSplash.clearVanillaResources(renderEngine, mojangLogo);
    }

}
