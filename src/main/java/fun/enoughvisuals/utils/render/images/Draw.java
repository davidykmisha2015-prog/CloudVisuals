package fun.enoughvisuals.utils.render.images;

import com.mojang.blaze3d.opengl.GlStateManager;
import fun.enoughvisuals.utils.render.GlBridge;
import fun.enoughvisuals.utils.render.RenderUtil;
import fun.enoughvisuals.utils.render.StencilUtil;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

import java.util.HashSet;
import java.util.Set;

public class Draw {

    private static final Set<Identifier> CONFIGURED = new HashSet<>();

    public static void image(DrawContext ctx, Identifier texture, float x, float y, float w, float h, int texW, int texH, float alpha) {
        imageInternal(ctx, texture, x, y, w, h, 0xFFFFFFFF, alpha);
    }

    public static void image(DrawContext ctx, Identifier texture, float x, float y, float w, float h, float alpha) {
        imageInternal(ctx, texture, x, y, w, h, 0xFFFFFFFF, alpha);
    }

    public static void imageTinted(DrawContext ctx, Identifier texture, float x, float y, float w, float h, int color, float alpha) {
        imageInternal(ctx, texture, x, y, w, h, color, alpha);
    }

    private static void imageInternal(DrawContext ctx, Identifier texture, float x, float y, float w, float h, int color, float alpha) {
        if (alpha <= 0.005f || texture == null) return;
        alpha = Math.min(1f, alpha);
        int glTex = GlBridge.textureGlId(texture);
        if (glTex <= 0) return;
        ensureTexture(texture, glTex);

        float a = ((color >>> 24) & 0xFF) / 255f * alpha;
        float r = ((color >>> 16) & 0xFF) / 255f;
        float g = ((color >>> 8) & 0xFF) / 255f;
        float b = (color & 0xFF) / 255f;

        GlStateManager._enableBlend();
        GlStateManager._blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA,
                GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GlStateManager._disableDepthTest();
        GlStateManager._disableCull();

        Matrix4f mat = GlBridge.matrix3x2To4f(ctx != null ? ctx.getMatrices() : null);
        GlBridge.Batch.posTexColor(GlBridge.Batch.MODE_QUADS)
                .vertex(mat, x, y, 0f, 0f, 0f, r, g, b, a)
                .vertex(mat, x, y + h, 0f, 0f, 1f, r, g, b, a)
                .vertex(mat, x + w, y + h, 0f, 1f, 1f, r, g, b, a)
                .vertex(mat, x + w, y, 0f, 1f, 0f, r, g, b, a)
                .drawGui(glTex);
    }

    public static void imageCentered(DrawContext ctx, Identifier texture, float cx, float cy, float size, float alpha) {
        image(ctx, texture, cx - size / 2f, cy - size / 2f, size, size, alpha);
    }

    public static void imageCenteredRevealUp(DrawContext ctx, Identifier texture, float cx, float cy, float size, float progress, float alpha) {
        if (alpha <= 0.005f || progress <= 0.005f) return;
        progress = Math.max(0f, Math.min(1f, progress));
        float half = size / 2f;
        float x = cx - half, y = cy - half;
        float visible = size * progress;
        float clipY = y + size - visible;

        StencilUtil.enableScissor(x, clipY, size, visible);
        image(ctx, texture, x, y, size, size, alpha);
        StencilUtil.disableScissor();
    }

    public static void imageRounded(DrawContext ctx, Identifier texture, float x, float y, float w, float h, float radius, float alpha) {
        if (alpha <= 0.005f) return;
        RenderUtil.drawRoundedTextureShader(ctx, texture, x, y, w, h, radius, alpha, 0f, 0f, 1f, 1f, 1f, 1f);
    }

    public static void imagePlayerHeadRounded(DrawContext ctx, Identifier skin, float x, float y, float size, float radius, float alpha) {
        if (alpha <= 0.005f) return;
        float safeRadius = Math.min(radius, size * 0.5f);
        RenderUtil.drawRoundedTextureShaderExact(ctx, skin, x, y, size, size,
                safeRadius, alpha, 8f, 8f, 8f, 8f, 64f, 64f);
        RenderUtil.drawRoundedTextureShaderExact(ctx, skin, x, y, size, size,
                safeRadius, alpha, 40f, 8f, 8f, 8f, 64f, 64f);
    }

    private static void ensureTexture(Identifier id, int glTex) {
        if (CONFIGURED.contains(id)) return;
        try {
            GlStateManager._bindTexture(glTex);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        } catch (Exception ignored) {
        }
        CONFIGURED.add(id);
    }
}
