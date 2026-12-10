package fun.enoughvisuals.mixins.minecraft.client.render.entity;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import fun.enoughvisuals.systems.modules.modules.visual.ItemPhysics;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.ItemEntityRenderer;
import net.minecraft.client.render.entity.state.ItemEntityRenderState;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ItemEntityRenderer.class)
public class ItemEntityRendererMixin {

    @WrapMethod(method = "render(Lnet/minecraft/client/render/entity/state/ItemEntityRenderState;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;Lnet/minecraft/client/render/state/CameraRenderState;)V")
    private void enoughvisuals$wrapItemPhysics(ItemEntityRenderState state, MatrixStack matrices,
                                               OrderedRenderCommandQueue queue, CameraRenderState cameraState,
                                               Operation<Void> original) {
        ItemPhysics itemPhysics = ItemPhysics.INSTANCE;
        if (itemPhysics == null || !itemPhysics.isEnabled()) {
            original.call(state, matrices, queue, cameraState);
            return;
        }

        state.age = 0.0f;
        state.uniqueOffset = 0.0f;
        matrices.push();
        try {
            itemPhysics.applyTransform(matrices);
            original.call(state, matrices, queue, cameraState);
        } finally {
            matrices.pop();
        }
    }
}
