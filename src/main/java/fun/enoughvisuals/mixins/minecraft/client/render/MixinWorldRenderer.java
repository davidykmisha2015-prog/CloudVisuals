package fun.enoughvisuals.mixins.minecraft.client.render;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import fun.enoughvisuals.systems.cosmetic.CosmeticWorldRenderer;
import fun.enoughvisuals.systems.modules.modules.visual.ChinaHat;
import fun.enoughvisuals.systems.modules.modules.visual.NoRender;
import fun.enoughvisuals.systems.modules.modules.visual.WorldTweaks;
import fun.enoughvisuals.utils.render.GlBridge;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.FrameGraphBuilder;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.ObjectAllocator;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(WorldRenderer.class)
public class MixinWorldRenderer {

    @Inject(method = "render", at = @At("HEAD"))
    private void enough$captureStableWorldMatrices(ObjectAllocator allocator,
                                                    RenderTickCounter tickCounter,
                                                    boolean renderBlockOutline,
                                                    Camera camera,
                                                    Matrix4f positionMatrix,
                                                    Matrix4f basicProjectionMatrix,
                                                    Matrix4f projectionMatrix,
                                                    GpuBufferSlice fogBuffer,
                                                    Vector4f fogColor,
                                                    boolean renderSky,
                                                    CallbackInfo ci) {
        GlBridge.captureWorldMatrices(positionMatrix, basicProjectionMatrix);
        ChinaHat.beginWorldRender();
        CosmeticWorldRenderer.beginWorldRender();
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void enough$endWorldRender(ObjectAllocator allocator,
                                       RenderTickCounter tickCounter,
                                       boolean renderBlockOutline,
                                       Camera camera,
                                       Matrix4f positionMatrix,
                                       Matrix4f basicProjectionMatrix,
                                       Matrix4f projectionMatrix,
                                       GpuBufferSlice fogBuffer,
                                       Vector4f fogColor,
                                       boolean renderSky,
                                       CallbackInfo ci) {
        ChinaHat.endWorldRender();
        CosmeticWorldRenderer.endWorldRender();
    }

    @Inject(method = "renderWeather", at = @At("HEAD"), cancellable = true)
    private void onRenderWeather(FrameGraphBuilder frameGraphBuilder, GpuBufferSlice fogBuffer, CallbackInfo ci) {
        if (NoRender.INSTANCE != null && NoRender.INSTANCE.isEnabled() && NoRender.INSTANCE.weather.get()) {
            ci.cancel();
            return;
        }
        WorldTweaks wt = WorldTweaks.active();
        if (wt != null && wt.overridesWeather() && wt.shouldCancelWeatherRender()) {
            ci.cancel();
        }
    }
}
