package fun.enoughvisuals.mixins.minecraft.client.render.item;

import fun.enoughvisuals.systems.modules.modules.utils.CustomSphereSkin;
import net.minecraft.client.render.item.model.special.PlayerHeadModelRenderer;
import net.minecraft.client.texture.PlayerSkinCache;
import net.minecraft.component.type.ProfileComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerHeadModelRenderer.class)
public class HeadModelRendererMixin {

    @Shadow @Final private PlayerSkinCache playerSkinCache;

    @Inject(method = "getData(Lnet/minecraft/item/ItemStack;)Lnet/minecraft/client/texture/PlayerSkinCache$Entry;", at = @At("RETURN"), cancellable = true)
    private void enough$customSphereSkinProfile(ItemStack stack, CallbackInfoReturnable<PlayerSkinCache.Entry> cir) {
        if (stack == null || stack.isEmpty() || stack.getItem() != Items.PLAYER_HEAD) {
            return;
        }

        ProfileComponent profile = CustomSphereSkin.getActiveProfileForRender();
        if (profile != null) {
            cir.setReturnValue(playerSkinCache.get(profile));
        }
    }
}
