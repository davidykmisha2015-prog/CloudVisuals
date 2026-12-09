package fun.enoughvisuals.mixins.minecraft.client.render;

import fun.enoughvisuals.systems.modules.modules.visual.WorldTweaks;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.SkyRendering;
import net.minecraft.client.render.state.SkyRenderState;
import net.minecraft.client.world.ClientWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SkyRendering.class)
public class SkyRenderingMixin {

    @Inject(method = "updateRenderState", at = @At("TAIL"))
    private void enough$customSkyColor(ClientWorld world, float tickProgress, Camera camera,
                                       SkyRenderState state, CallbackInfo ci) {
        WorldTweaks wt = WorldTweaks.active();
        if (wt != null && wt.overridesSkyColor()) {
            state.skyColor = wt.skyColorArgb();
        }
    }
}
