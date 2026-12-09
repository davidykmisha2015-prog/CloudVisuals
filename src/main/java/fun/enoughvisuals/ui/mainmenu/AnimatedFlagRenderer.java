package fun.enoughvisuals.ui.mainmenu;

import com.mojang.blaze3d.opengl.GlStateManager;
import fun.enoughvisuals.utils.render.GlBridge;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

import java.util.HashMap;
import java.util.Map;

public final class AnimatedFlagRenderer {
    private static final int FRAME_SIZE = 96;
    private static final int COLUMNS = 10;
    private static final int FRAME_COUNT = 60;
    private static final int ATLAS_WIDTH = FRAME_SIZE * COLUMNS;
    private static final int ATLAS_HEIGHT = FRAME_SIZE * 6;
    private static final long FRAME_NANOS = 1_000_000_000L / 60L;
    private static final Map<String, Identifier> TEXTURES = new HashMap<>();
    private static final Map<String, Boolean> FILTERED = new HashMap<>();
    private static final Map<String, Long> PLAY_ONCE = new HashMap<>();

    private AnimatedFlagRenderer() {
    }

    public static void playOnce(String asset) {
        if (asset == null || asset.isBlank()) return;
        PLAY_ONCE.put(asset, System.nanoTime());
    }

    public static void draw(DrawContext context, String asset, float x, float y, float size, float alpha) {
        if (asset == null || asset.isBlank() || alpha <= 0.005f) return;
        Identifier texture = TEXTURES.computeIfAbsent(asset,
                key -> Identifier.of("enough", "textures/language_flags/" + key + ".png"));
        int glId = GlBridge.textureGlId(texture);
        if (glId <= 0) return;
        if (!FILTERED.containsKey(asset)) {
            GlStateManager._bindTexture(glId);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GlStateManager._bindTexture(0);
            FILTERED.put(asset, Boolean.TRUE);
        }
        int frame = FRAME_COUNT - 1;
        Long startedAt = PLAY_ONCE.get(asset);
        if (startedAt != null) {
            long elapsed = Math.max(0L, System.nanoTime() - startedAt);
            frame = (int) Math.min(FRAME_COUNT - 1L, elapsed / FRAME_NANOS);
            if (frame >= FRAME_COUNT - 1) PLAY_ONCE.remove(asset);
        }
        float u0 = ((frame % COLUMNS) * FRAME_SIZE) / (float) ATLAS_WIDTH;
        float v0 = ((frame / COLUMNS) * FRAME_SIZE) / (float) ATLAS_HEIGHT;
        float u1 = u0 + FRAME_SIZE / (float) ATLAS_WIDTH;
        float v1 = v0 + FRAME_SIZE / (float) ATLAS_HEIGHT;
        float a = Math.max(0f, Math.min(1f, alpha));

        GlStateManager._enableBlend();
        GlStateManager._blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA,
                GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GlStateManager._disableDepthTest();
        GlStateManager._disableCull();

        Matrix4f mat = GlBridge.matrix3x2To4f(context != null ? context.getMatrices() : null);
        GlBridge.Batch.posTexColor(GlBridge.Batch.MODE_QUADS)
                .vertex(mat, x, y, 0f, u0, v0, 1f, 1f, 1f, a)
                .vertex(mat, x, y + size, 0f, u0, v1, 1f, 1f, 1f, a)
                .vertex(mat, x + size, y + size, 0f, u1, v1, 1f, 1f, 1f, a)
                .vertex(mat, x + size, y, 0f, u1, v0, 1f, 1f, 1f, a)
                .drawGui(glId);
    }
}
