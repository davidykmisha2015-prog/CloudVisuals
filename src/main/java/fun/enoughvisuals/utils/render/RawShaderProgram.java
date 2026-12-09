package fun.enoughvisuals.utils.render;

import com.mojang.blaze3d.opengl.GlStateManager;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import java.nio.FloatBuffer;
import java.util.HashMap;
import java.util.Map;

/**
 * A GLSL program outside vanilla's shader pipeline, drawn as one fullscreen
 * quad. Uniform locations are cached so per-frame updates do not allocate.
 */
public final class RawShaderProgram implements AutoCloseable {
    private static int quadVao;
    private static int quadVbo;

    private final int program;
    private final Map<String, Integer> uniforms = new HashMap<>();

    public RawShaderProgram(String vertexPath, String fragmentPath) {
        this.program = GlBridge.compileProgram(vertexPath, fragmentPath, "Position");
    }

    public void bind() {
        GlStateManager._glUseProgram(program);
    }

    public void unbind() {
        GlBridge.resetVanillaGlState();
    }

    public void set(String name, int value) {
        GL20.glUniform1i(location(name), value);
    }

    public void set(String name, float value) {
        GL20.glUniform1f(location(name), value);
    }

    public void set(String name, float x, float y) {
        GL20.glUniform2f(location(name), x, y);
    }

    public void setColor(String name, int argb, float alpha) {
        GL20.glUniform4f(location(name),
                ((argb >> 16) & 0xFF) / 255.0F, ((argb >> 8) & 0xFF) / 255.0F, (argb & 0xFF) / 255.0F, alpha);
    }

    public void drawFullscreen() {
        ensureQuad();
        GlStateManager._glBindVertexArray(quadVao);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 6);
        GlStateManager._glBindVertexArray(0);
    }

    @Override
    public void close() {
        GL20.glDeleteProgram(program);
        uniforms.clear();
    }

    private int location(String name) {
        Integer cached = uniforms.get(name);
        if (cached != null) return cached;
        int location = GL20.glGetUniformLocation(program, name);
        uniforms.put(name, location);
        return location;
    }

    private static void ensureQuad() {
        if (quadVao != 0) return;
        quadVao = GL30.glGenVertexArrays();
        quadVbo = GL15.glGenBuffers();
        FloatBuffer buf = BufferUtils.createFloatBuffer(6 * 3);
        buf.put(-1f).put(-1f).put(0f);
        buf.put(1f).put(-1f).put(0f);
        buf.put(1f).put(1f).put(0f);
        buf.put(-1f).put(-1f).put(0f);
        buf.put(1f).put(1f).put(0f);
        buf.put(-1f).put(1f).put(0f);
        buf.flip();
        GlStateManager._glBindVertexArray(quadVao);
        GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, quadVbo);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, buf, GL15.GL_STATIC_DRAW);
        GL20.glEnableVertexAttribArray(0);
        GL20.glVertexAttribPointer(0, 3, GL11.GL_FLOAT, false, 3 * Float.BYTES, 0L);
        GlBridge.resetVanillaGlState();
    }
}
