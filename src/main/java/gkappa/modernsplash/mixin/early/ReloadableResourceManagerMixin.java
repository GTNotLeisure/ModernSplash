package gkappa.modernsplash.mixin.early;

import java.util.List;

import net.minecraft.client.resources.IResourceManager;
import net.minecraft.client.resources.IResourceManagerReloadListener;
import net.minecraft.client.resources.SimpleReloadableResourceManager;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import cpw.mods.fml.common.ProgressManager.ProgressBar;
import gkappa.modernsplash.reload.ReloadOverlay;
import gkappa.modernsplash.reload.ReloadProgress;

@Mixin(SimpleReloadableResourceManager.class)
public class ReloadableResourceManagerMixin {

    @Unique
    private final ReloadProgress modernsplash$progress = new ReloadProgress();

    @Shadow
    private List<IResourceManagerReloadListener> reloadListeners;

    @ModifyExpressionValue(
        method = "reloadResources",
        at = @At(
            value = "INVOKE",
            remap = false,
            target = "Lcpw/mods/fml/common/ProgressManager;push(Ljava/lang/String;IZ)Lcpw/mods/fml/common/ProgressManager$ProgressBar;"))
    private ProgressBar modernsplash$trackPacks(ProgressBar packs) {
        modernsplash$progress.begin(packs, reloadListeners);
        ReloadOverlay.track(modernsplash$progress);
        return packs;
    }

    @ModifyExpressionValue(
        method = "notifyReloadListeners",
        at = @At(
            value = "INVOKE",
            remap = false,
            target = "Lcpw/mods/fml/common/ProgressManager;push(Ljava/lang/String;I)Lcpw/mods/fml/common/ProgressManager$ProgressBar;"))
    private ProgressBar modernsplash$trackListeners(ProgressBar listeners) {
        modernsplash$progress.listeners(listeners);
        return listeners;
    }

    @WrapOperation(
        method = "notifyReloadListeners",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/resources/IResourceManagerReloadListener;onResourceManagerReload(Lnet/minecraft/client/resources/IResourceManager;)V"))
    private void modernsplash$measureListener(IResourceManagerReloadListener listener, IResourceManager manager,
        Operation<Void> original) {
        modernsplash$progress.enter(listener.getClass());
        original.call(listener, manager);
        modernsplash$progress.finishStage();
        ReloadOverlay.afterReloadListener();
    }
}
