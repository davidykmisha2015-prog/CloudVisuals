package fun.enoughvisuals.mixins.minecraft.client.render;

import fun.enoughvisuals.systems.cosmetic.CosmeticWorldRenderer;
import fun.enoughvisuals.systems.modules.modules.utils.CustomSphereSkin;
import fun.enoughvisuals.systems.modules.modules.visual.ChinaHat;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.model.EntityModel;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.component.type.ProfileComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntityRenderer.class)
public class LivingEntityRendererMixin {
    @Shadow
    protected EntityModel<?> model;

    @Unique
    private boolean enough$customSphereSkinChangedHead;

    @Unique
    private ProfileComponent enough$customSphereSkinOriginalHeadProfile;

    @Inject(
            method = "render(Lnet/minecraft/client/render/entity/state/LivingEntityRenderState;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;Lnet/minecraft/client/render/state/CameraRenderState;)V",
            at = @At("HEAD")
    )
    private void enough$applyCustomSphereSkin(
            LivingEntityRenderState state,
            MatrixStack matrices,
            OrderedRenderCommandQueue queue,
            CameraRenderState cameraState,
            CallbackInfo ci
    ) {
        enough$customSphereSkinChangedHead = false;
        enough$customSphereSkinOriginalHeadProfile = null;

        if (state instanceof PlayerEntityRenderState playerState) {
            MinecraftClient client = MinecraftClient.getInstance();
            if (client.player == null || playerState.id != client.player.getId() || playerState.wearingSkullType == null) {
                return;
            }

            ProfileComponent profile = CustomSphereSkin.getActiveProfileForRender();
            if (profile != null) {
                enough$customSphereSkinOriginalHeadProfile = playerState.wearingSkullProfile;
                enough$customSphereSkinChangedHead = true;
                playerState.wearingSkullProfile = profile;
            }
        }
    }

    @Inject(
            method = "render(Lnet/minecraft/client/render/entity/state/LivingEntityRenderState;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;Lnet/minecraft/client/render/state/CameraRenderState;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/util/math/MatrixStack;pop()V")
    )
    private void enough$captureChinaHatHead(
            LivingEntityRenderState state,
            MatrixStack matrices,
            OrderedRenderCommandQueue queue,
            CameraRenderState cameraState,
            CallbackInfo ci
    ) {
        if (state instanceof PlayerEntityRenderState playerState
                && this.model instanceof PlayerEntityModel playerModel) {
            if (ChinaHat.isCapturingWorld()) {
                ChinaHat.capturePlayerHead(playerState, playerModel, matrices);
            }
            if (CosmeticWorldRenderer.isCapturingWorld()) {
                CosmeticWorldRenderer.capturePlayerTransforms(playerState, playerModel, matrices);
            }
        }
    }

    @Inject(
            method = "render(Lnet/minecraft/client/render/entity/state/LivingEntityRenderState;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;Lnet/minecraft/client/render/state/CameraRenderState;)V",
            at = @At("RETURN")
    )
    private void enough$restoreCustomSphereSkin(
            LivingEntityRenderState state,
            MatrixStack matrices,
            OrderedRenderCommandQueue queue,
            CameraRenderState cameraState,
            CallbackInfo ci
    ) {
        if (!enough$customSphereSkinChangedHead || !(state instanceof PlayerEntityRenderState playerState)) {
            return;
        }

        playerState.wearingSkullProfile = enough$customSphereSkinOriginalHeadProfile;
        enough$customSphereSkinChangedHead = false;
        enough$customSphereSkinOriginalHeadProfile = null;
    }
}
