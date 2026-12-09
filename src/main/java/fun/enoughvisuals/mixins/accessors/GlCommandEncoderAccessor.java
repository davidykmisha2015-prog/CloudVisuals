package fun.enoughvisuals.mixins.accessors;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.gl.GlCommandEncoder;
import net.minecraft.client.gl.ShaderProgram;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GlCommandEncoder.class)
public interface GlCommandEncoderAccessor {
    @Accessor("currentPipeline")
    void enough$setCurrentPipeline(RenderPipeline pipeline);

    @Accessor("currentProgram")
    void enough$setCurrentProgram(ShaderProgram program);
}
