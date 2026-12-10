package fun.enoughvisuals.mixins.minecraft.client.render;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import fun.enoughvisuals.systems.modules.modules.visual.WorldTweaks;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.render.fog.FogRenderer;
import net.minecraft.client.world.ClientWorld;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.nio.ByteBuffer;

@Mixin(FogRenderer.class)
public class FogRendererMixin {

    @Unique
    private Camera enough$activeCamera;

    @Inject(
            method = "getFogColor",
            at = @At("RETURN"),
            cancellable = true
    )
    private void enough$customFogColor(Camera camera, float tickProgress, ClientWorld world,
                                       int viewDistance, float skyDarkness,
                                       CallbackInfoReturnable<Vector4f> cir) {
        WorldTweaks wt = WorldTweaks.active();
        if (wt != null && wt.shouldApplyFog(camera)) {
            cir.setReturnValue(wt.fogColorVector());
        }
    }

    @WrapMethod(
            method = "applyFog(Lnet/minecraft/client/render/Camera;ILnet/minecraft/client/render/RenderTickCounter;FLnet/minecraft/client/world/ClientWorld;)Lorg/joml/Vector4f;"
    )
    private Vector4f enough$wrapApplyFogCamera(Camera camera, int viewDistance, RenderTickCounter tickCounter,
                                               float skyDarkness, ClientWorld world,
                                               Operation<Vector4f> original) {
        Camera previousCamera = enough$activeCamera;
        enough$activeCamera = camera;
        try {
            return original.call(camera, viewDistance, tickCounter, skyDarkness, world);
        } finally {
            enough$activeCamera = previousCamera;
        }
    }

    @WrapOperation(
            method = "applyFog(Lnet/minecraft/client/render/Camera;ILnet/minecraft/client/render/RenderTickCounter;FLnet/minecraft/client/world/ClientWorld;)Lorg/joml/Vector4f;",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/render/fog/FogRenderer;applyFog(Ljava/nio/ByteBuffer;ILorg/joml/Vector4f;FFFFFF)V"
            )
    )
    private void enough$customFogUniforms(FogRenderer instance,
                                          ByteBuffer buffer, int bufPos, Vector4f fogColor,
                                          float environmentalStart, float environmentalEnd,
                                          float renderDistanceStart, float renderDistanceEnd,
                                          float skyEnd, float cloudEnd,
                                          Operation<Void> original) {
        WorldTweaks wt = WorldTweaks.active();
        if (wt != null && wt.shouldApplyFog(enough$activeCamera)) {
            Vector4f customColor = wt.fogColorVector();
            float start = wt.fogStart();
            float end = wt.fogEnd();
            float targetSkyEnd = wt.affectsSkyFog() ? end : Math.max(skyEnd, end * 4.0f);
            float targetCloudEnd = Math.max(cloudEnd, end);
            original.call(instance, buffer, bufPos, customColor, start, end, start, end, targetSkyEnd, targetCloudEnd);
            return;
        }
        original.call(instance, buffer, bufPos, fogColor,
                environmentalStart, environmentalEnd,
                renderDistanceStart, renderDistanceEnd,
                skyEnd, cloudEnd);
    }
}
