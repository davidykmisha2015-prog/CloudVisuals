package fun.enoughvisuals.mixins.minecraft.client.world;

import fun.enoughvisuals.systems.modules.modules.utils.FakePlayer;
import fun.enoughvisuals.systems.modules.modules.utils.HitSound;
import fun.enoughvisuals.systems.modules.modules.visual.NoRender;
import net.minecraft.block.BlockState;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientWorld.class)
public class MixinClientWorld {

    @Inject(method = "addBlockBreakParticles", at = @At("HEAD"), cancellable = true)
    private void onAddBlockBreakParticles(BlockPos pos, BlockState state, CallbackInfo ci) {
        if (NoRender.INSTANCE != null && NoRender.INSTANCE.isEnabled() && NoRender.INSTANCE.breakParticles.get()) {
            ci.cancel();
        }
    }

    @Inject(method = "playSound(DDDLnet/minecraft/sound/SoundEvent;Lnet/minecraft/sound/SoundCategory;FFZJ)V", at = @At("HEAD"), cancellable = true)
    private void onPlaySound(double x, double y, double z, SoundEvent sound, net.minecraft.sound.SoundCategory category, float volume, float pitch, boolean useDistance, long seed, CallbackInfo ci) {
        if (FakePlayer.shouldSuppressLocalAttackSound() && isAttackSound(sound)) {
            ci.cancel();
            return;
        }

        if (HitSound.INSTANCE != null
                && HitSound.INSTANCE.isEnabled()
                && HitSound.INSTANCE.shouldReplaceCrit()
                && isAttackSound(sound)) {
            ci.cancel();
        }
    }

    private static boolean isAttackSound(SoundEvent sound) {
        return sound == SoundEvents.ENTITY_PLAYER_ATTACK_CRIT
                || sound == SoundEvents.ENTITY_PLAYER_ATTACK_KNOCKBACK
                || sound == SoundEvents.ENTITY_PLAYER_ATTACK_NODAMAGE
                || sound == SoundEvents.ENTITY_PLAYER_ATTACK_STRONG
                || sound == SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP
                || sound == SoundEvents.ENTITY_PLAYER_ATTACK_WEAK;
    }
}
