package fun.enoughvisuals.utils.render;

import net.minecraft.client.gui.DrawContext;

/**
 * 1.21.11 GUI alpha helper. In 1.21.11, DrawContext queues item/entity
 * draws into GuiRenderState; flushing before and after ensures clean ordering
 * with custom GL HUD panels while keeping item rendering crash-free.
 */
public final class GuiAlphaLayer {
    private static final float MIN_ALPHA = 0.05f;

    private GuiAlphaLayer() {
    }

    public static void render(DrawContext context, float alpha, Runnable renderer) {
        if (alpha <= MIN_ALPHA || renderer == null) return;
        GlBridge.flushGui();
        renderer.run();
        GlBridge.flushGui();
    }
}
