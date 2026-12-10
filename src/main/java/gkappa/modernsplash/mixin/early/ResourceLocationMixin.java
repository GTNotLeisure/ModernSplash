package gkappa.modernsplash.mixin.early;

import net.minecraft.util.ResourceLocation;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import gkappa.modernsplash.reload.ReloadOverlay;

@Mixin(ResourceLocation.class)
public class ResourceLocationMixin {

    // Pack scanners can enumerate assets for seconds between Forge progress steps.
    @Inject(method = "<init>", at = @At("RETURN"))
    private void modernsplash$serviceWindowDuringScan(CallbackInfo ci) {
        ReloadOverlay.pumpWindow();
    }
}
