package fun.enoughvisuals.mixins.minecraft.client.render;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import fun.enoughvisuals.systems.modules.modules.visual.Animations;
import fun.enoughvisuals.systems.modules.modules.visual.FreeLook;
import fun.enoughvisuals.systems.modules.modules.visual.NoFluid;
import net.minecraft.block.enums.CameraSubmersionType;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Camera.class)
public abstract class CameraMixin {

    @WrapOperation(method = "update",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/Camera;setRotation(FF)V"))
    private void enough$wrapFreeLookRotation(Camera camera, float yaw, float pitch, Operation<Void> original) {
        if (FreeLook.isActive()) {
            original.call(camera, FreeLook.cameraYaw(), FreeLook.cameraPitch());
        } else {
            original.call(camera, yaw, pitch);
        }
    }

    @Inject(method = "update", at = @At("HEAD"))
    private void enough$updatePerspectiveAnimation(World area, Entity focusedEntity,
                                                   boolean thirdPerson, boolean inverseView,
                                                   float tickDelta, CallbackInfo ci) {
        Animations animations = Animations.active();
        if (animations != null && animations.perspectiveAnimation.get()) {
            animations.updatePerspective(thirdPerson);
        }
    }

    @ModifyArg(method = "update",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/Camera;clipToSpace(F)F"),
            index = 0)
    private float enough$animatePerspectiveDistance(float distance) {
        Animations animations = Animations.active();
        MinecraftClient client = MinecraftClient.getInstance();
        if (animations == null || !animations.perspectiveAnimation.get()
                || client == null || client.options == null
                || client.options.getPerspective().isFirstPerson()) {
            return distance;
        }
        return animations.perspectiveDistance(distance);
    }

    @Inject(method = "getSubmersionType", at = @At("RETURN"), cancellable = true)
    private void enough$rewriteSubmersionType(CallbackInfoReturnable<CameraSubmersionType> cir) {
        NoFluid mod = NoFluid.getInstance();
        if (mod == null || !mod.isEnabled()) {
            return;
        }
        CameraSubmersionType type = cir.getReturnValue();
        if (type == CameraSubmersionType.WATER && mod.shouldHideWater()) {
            cir.setReturnValue(CameraSubmersionType.NONE);
        } else if (type == CameraSubmersionType.LAVA && mod.shouldHideLava()) {
            cir.setReturnValue(CameraSubmersionType.NONE);
        }
    }
}
