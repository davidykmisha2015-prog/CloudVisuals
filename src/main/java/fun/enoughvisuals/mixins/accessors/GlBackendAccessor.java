package fun.enoughvisuals.mixins.accessors;

import net.minecraft.client.gl.BufferManager;
import net.minecraft.client.gl.GlBackend;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GlBackend.class)
public interface GlBackendAccessor {
    @Accessor("bufferManager")
    BufferManager enough$getBufferManager();
}
