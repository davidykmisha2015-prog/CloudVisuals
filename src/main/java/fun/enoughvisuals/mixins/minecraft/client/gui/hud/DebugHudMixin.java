package fun.enoughvisuals.mixins.minecraft.client.gui.hud;

import fun.enoughvisuals.systems.modules.modules.visual.Animations;
import fun.enoughvisuals.utils.render.RenderUtil;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.DebugHud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

@Mixin(DebugHud.class)
public class DebugHudMixin {

    @Unique
    private boolean enough$lastVisible;

    @Unique
    private boolean enough$textTransform;

    @Inject(method = "shouldShowDebugHud", at = @At("RETURN"), cancellable = true)
    private void enough$keepDebugHudDuringClose(CallbackInfoReturnable<Boolean> cir) {
        boolean visible = cir.getReturnValueZ();
        if (visible != enough$lastVisible) {
            enough$lastVisible = visible;
            Animations.markDebugHudToggled(visible);
        }
        if (!visible) {
            Animations animations = Animations.active();
            if (animations != null && animations.debugHudAnimation.get() && animations.shouldRenderDebugHud()) {
                cir.setReturnValue(true);
            }
        }
    }

    @Inject(method = "drawText", at = @At("HEAD"))
    private void enough$pushDebugAnimation(DrawContext context, List<String> text, boolean left, CallbackInfo ci) {
        enough$textTransform = false;
        Animations animations = Animations.active();
        if (animations == null || !animations.debugHudAnimation.get()) return;

        float progress = RenderUtil.easeOutCubic(animations.debugHudProgress());
        if (progress >= 0.999f) return;

        float dir = left ? -1f : 1f;
        context.getMatrices().pushMatrix();
        context.getMatrices().translate((1f - progress) * dir * (context.getScaledWindowWidth() * 0.45f + 32f), 0f);
        enough$textTransform = true;
    }

    @Inject(method = "drawText", at = @At("RETURN"))
    private void enough$popDebugAnimation(DrawContext context, List<String> text, boolean left, CallbackInfo ci) {
        if (!enough$textTransform) return;
        context.getMatrices().popMatrix();
        enough$textTransform = false;
    }
}
