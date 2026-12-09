package fun.enoughvisuals.mixins.minecraft.client.render;

import fun.enoughvisuals.systems.modules.api.ModuleManager;
import fun.enoughvisuals.systems.modules.modules.utils.Optimization;
import fun.enoughvisuals.systems.modules.modules.visual.AspectRatio;
import fun.enoughvisuals.systems.modules.modules.visual.NoRender;
import fun.enoughvisuals.systems.modules.modules.visual.ShaderHands;
import fun.enoughvisuals.systems.modules.modules.visual.Zoom;
import fun.enoughvisuals.utils.render.ShaderHandsRenderer;
import net.minecraft.client.render.BufferBuilderStorage;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.render.command.RenderDispatcher;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {

    @Shadow
    @Final
    private BufferBuilderStorage buffers;

    @Shadow
    @Final
    private RenderDispatcher entityRenderDispatcher;

    @Shadow
    public abstract float getFarPlaneDistance();

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void enough$skipOptimizedFrame(RenderTickCounter tickCounter, boolean tick, CallbackInfo ci) {
        if (!Optimization.shouldRenderFrame()) ci.cancel();
    }

    @Inject(method = "renderWorld", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/render/GameRenderer;renderHand(FZLorg/joml/Matrix4f;)V"))
    private void enough$captureBeforeHand(RenderTickCounter tickCounter, CallbackInfo ci) {
        if (ShaderHands.active() != null) {
            this.entityRenderDispatcher.render();
            this.buffers.getEntityVertexConsumers().draw();
            ShaderHandsRenderer.captureBeforeHands();
        }
    }

    @Inject(method = "renderWorld", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/render/GameRenderer;renderHand(FZLorg/joml/Matrix4f;)V",
            shift = At.Shift.AFTER))
    private void enough$captureAfterHand(RenderTickCounter tickCounter, CallbackInfo ci) {
        if (ShaderHands.active() != null) {
            this.entityRenderDispatcher.render();
            this.buffers.getEntityVertexConsumers().draw();
            ShaderHandsRenderer.captureAfterHands();
            ShaderHandsRenderer.renderDirect();
        }
    }

    @Inject(method = "tiltViewWhenHurt", at = @At("HEAD"), cancellable = true)
    private void onTiltViewWhenHurt(MatrixStack matrices, float tickDelta, CallbackInfo ci) {
        if (NoRender.INSTANCE != null && NoRender.INSTANCE.isEnabled() && NoRender.INSTANCE.hurtCam.get()) {
            ci.cancel();
        }
    }

    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
    private void onGetFov(Camera camera, float tickDelta, boolean changingFov, CallbackInfoReturnable<Float> cir) {
        float result = cir.getReturnValue();
        Zoom zoom = Zoom.getInstance();

        if (zoom != null) {
            float mult = (float) zoom.getFovMultiplier(tickDelta);
            result *= mult;
        }

        cir.setReturnValue(result);
    }

    @Inject(method = "getBasicProjectionMatrix", at = @At("HEAD"), cancellable = true)
    private void onGetBasicProjectionMatrix(float fovDegrees, CallbackInfoReturnable<Matrix4f> cir) {
        AspectRatio module = ModuleManager.getInstance().get(AspectRatio.class);

        if (module != null && module.isEnabled()) {
            Matrix4f matrix4f = new Matrix4f();
            float customRatio = module.getRatio();
            float fovRadians = fovDegrees * ((float) Math.PI / 180F);
            matrix4f.perspective(fovRadians, customRatio, 0.05F, this.getFarPlaneDistance());
            cir.setReturnValue(matrix4f);
        }
    }
}
