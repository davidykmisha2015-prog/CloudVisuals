package fun.enoughvisuals.mixins.minecraft.client.render.item;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import fun.enoughvisuals.systems.modules.modules.visual.SwingAnimation;
import fun.enoughvisuals.systems.modules.modules.visual.ViewModel;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemDisplayContext;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(HeldItemRenderer.class)
public abstract class HeldItemRendererMixin {

    @Shadow
    public abstract void renderItem(LivingEntity entity, ItemStack stack, ItemDisplayContext renderMode,
                                    MatrixStack matrices, OrderedRenderCommandQueue queue, int light);

    @WrapMethod(method = "renderFirstPersonItem")
    private void enough$wrapRenderFirstPersonItem(AbstractClientPlayerEntity player, float tickDelta, float pitch,
                                                  Hand hand, float swingProgress, ItemStack item, float equipProgress,
                                                  MatrixStack matrices, OrderedRenderCommandQueue queue, int light,
                                                  Operation<Void> original) {
        boolean isMainHand = hand == Hand.MAIN_HAND;
        Arm arm = isMainHand ? player.getMainArm() : player.getMainArm().getOpposite();

        SwingAnimation swing = SwingAnimation.INSTANCE;
        boolean useCustomSwing = swing != null
                && swing.isEnabled()
                && swing.shouldApplyAnimation(item);

        ViewModel viewModel = ViewModel.INSTANCE;
        boolean useViewModel = viewModel != null && viewModel.isEnabled();

        if (useCustomSwing) {
            matrices.push();
            try {
                if (useViewModel) {
                    viewModel.applyTransform(matrices, arm);
                }

                swing.applyTransform(matrices, swingProgress, arm);
                swing.applyHandOffset(matrices, arm);
                float enough$swingScale = swing.itemScale(arm);
                matrices.scale(enough$swingScale, enough$swingScale, enough$swingScale);

                if (!item.isEmpty()) {
                    boolean isRightArm = arm == Arm.RIGHT;
                    this.renderItem(
                            player,
                            item,
                            isRightArm ? ItemDisplayContext.FIRST_PERSON_RIGHT_HAND : ItemDisplayContext.FIRST_PERSON_LEFT_HAND,
                            matrices,
                            queue,
                            light
                    );
                }
            } finally {
                matrices.pop();
            }
            return;
        }

        if (useViewModel) {
            matrices.push();
            try {
                viewModel.applyTransform(matrices, arm);
                original.call(player, tickDelta, pitch, hand, swingProgress, item, equipProgress, matrices, queue, light);
            } finally {
                matrices.pop();
            }
            return;
        }

        original.call(player, tickDelta, pitch, hand, swingProgress, item, equipProgress, matrices, queue, light);
    }
}
