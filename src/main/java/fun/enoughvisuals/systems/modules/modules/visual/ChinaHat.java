package fun.enoughvisuals.systems.modules.modules.visual;

import com.mojang.blaze3d.opengl.GlStateManager;
import fun.enoughvisuals.systems.modules.Module;
import fun.enoughvisuals.systems.modules.api.Category;
import fun.enoughvisuals.systems.modules.api.Register;
import fun.enoughvisuals.systems.modules.modules.client.CustomTheme;
import fun.enoughvisuals.utils.render.GlBridge;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

@Register(name = "ChinaHat", id = "china_hat", description = "Декоративная конусная шляпа над головой", category = Category.VISUAL)
public final class ChinaHat extends Module {

    private static final int SEGMENTS = 96;
    private static final float TWO_PI = (float) (Math.PI * 2.0);
    private static final float HALF_DIAG = (float) Math.sqrt(0.17626953F);
    private static final float RADIUS = HALF_DIAG + 0.14F;
    private static final float CONE_HEIGHT = 0.286F;
    private static final float RIM_Y = -0.503125F;
    private static final float TIP_Y = -0.789125F;
    private static final float TOP_CAP_RADIUS = RADIUS * 0.07F;
    private static final float TOP_CAP_Y = -0.769105F;

    private static final float SPRING_STIFFNESS = 0.066F;
    private static final float SPRING_DAMPING = 0.68F;
    private static final float SPRING_EPSILON = 0.001F;

    private static final float[] SIN = new float[SEGMENTS + 1];
    private static final float[] COS = new float[SEGMENTS + 1];

    static {
        for (int i = 0; i <= SEGMENTS; i++) {
            float angle = TWO_PI * i / (float) SEGMENTS;
            SIN[i] = (float) Math.sin(angle);
            COS[i] = (float) Math.cos(angle);
        }
    }

    private static final GlBridge.WorldShaderProgram SHADER = new GlBridge.WorldShaderProgram(
            "/assets/enoughfx/shaders/core/chinahat.vsh",
            "/assets/enoughfx/shaders/core/chinahat.fsh"
    );

    private static ChinaHat INSTANCE;

    private final GlBridge.ShaderBatch glassBatch = new GlBridge.ShaderBatch(GlBridge.ShaderBatch.MODE_QUADS, SEGMENTS * 18);
    private final GlBridge.ShaderBatch bloomBatch = new GlBridge.ShaderBatch(GlBridge.ShaderBatch.MODE_QUADS, SEGMENTS * 18);
    private final Matrix4f capturedPosMat = new Matrix4f();
    private final Matrix3f capturedNormMat = new Matrix3f();

    private boolean inWorldRender;
    private boolean capturedThisFrame;

    private float springVal;
    private float springVel;
    private long lastSpringNanos;

    public ChinaHat() {
        INSTANCE = this;
    }

    @Override
    protected void onEnable() {
        springVal = 0.0F;
        springVel = 0.0F;
        lastSpringNanos = 0L;
        capturedThisFrame = false;
    }

    @Override
    protected void onDisable() {
        springVal = 0.0F;
        springVel = 0.0F;
        lastSpringNanos = 0L;
        capturedThisFrame = false;
    }

    public static void beginWorldRender() {
        ChinaHat module = INSTANCE;
        if (module != null) {
            module.inWorldRender = true;
            module.capturedThisFrame = false;
        }
    }

    public static void endWorldRender() {
        ChinaHat module = INSTANCE;
        if (module != null) {
            module.inWorldRender = false;
        }
    }

    public static boolean isCapturingWorld() {
        ChinaHat module = INSTANCE;
        return module != null && module.isEnabled() && module.inWorldRender;
    }

    public static void capturePlayerHead(PlayerEntityRenderState state, PlayerEntityModel model, MatrixStack matrices) {
        ChinaHat module = INSTANCE;
        if (module == null || !module.isEnabled() || !module.inWorldRender) return;
        if (mc == null || mc.world == null || mc.player == null || state == null || model == null || matrices == null) return;
        if (state.id != mc.player.getId()) return;
        if (mc.options.getPerspective() == Perspective.FIRST_PERSON) return;
        if (state.spectator || state.invisible || state.invisibleToPlayer) return;

        matrices.push();
        try {
            model.head.applyTransform(matrices);
            MatrixStack.Entry headEntry = matrices.peek();
            module.capturedPosMat.set(headEntry.getPositionMatrix());
            module.capturedNormMat.set(headEntry.getNormalMatrix());
            module.capturedThisFrame = true;
        } finally {
            matrices.pop();
        }
    }

    public static void renderInWorld(WorldRenderContext context) {
        ChinaHat module = INSTANCE;
        if (module == null || !module.isEnabled() || !module.capturedThisFrame) return;
        if (mc == null || mc.world == null || mc.player == null) return;
        if (mc.options.getPerspective() == Perspective.FIRST_PERSON) return;
        module.capturedThisFrame = false;
        module.render();
    }

    private void render() {
        float progress = stepSpring(1.0F);
        if (progress <= 0.001F) return;

        int rimColor = CustomTheme.hudAccent() & 0xFFFFFF;
        int topColor = lighten(rimColor, 0.18F);

        glassBatch.reset();
        emitGlassShell(glassBatch, capturedPosMat, capturedNormMat, topColor, rimColor, progress);
        emitTopBand(glassBatch, capturedPosMat, capturedNormMat, topColor, rimColor, progress, false);
        emitRimBand(glassBatch, capturedPosMat, capturedNormMat, topColor, rimColor, progress);

        bloomBatch.reset();
        emitBloomShell(bloomBatch, capturedPosMat, capturedNormMat, topColor, rimColor, progress);
        emitTopBand(bloomBatch, capturedPosMat, capturedNormMat, topColor, rimColor, progress, true);
        emitRimBloom(bloomBatch, capturedPosMat, capturedNormMat, topColor, rimColor, progress);

        GlStateManager._enableBlend();
        GlStateManager._disableCull();
        GlStateManager._enableDepthTest();
        GlStateManager._depthFunc(GL11.GL_LEQUAL);
        try {
            // Pass 1: Translucent frosted glass shell + neon bands (writes depth)
            GlStateManager._blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
            GlStateManager._depthMask(true);
            glassBatch.drawWorld(SHADER);

            // Pass 2: Additive bloom halo (no depth write)
            GlStateManager._enableBlend();
            GlStateManager._disableCull();
            GlStateManager._enableDepthTest();
            GlStateManager._depthFunc(GL11.GL_LEQUAL);
            GlStateManager._blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ZERO);
            GlStateManager._depthMask(false);
            bloomBatch.drawWorld(SHADER);
        } finally {
            GlStateManager._depthMask(true);
            GlStateManager._enableCull();
            GlStateManager._blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
            GlStateManager._disableBlend();
        }
    }

    private float stepSpring(float target) {
        long now = System.nanoTime();
        if (lastSpringNanos == 0L) {
            lastSpringNanos = now;
            springVel += (target - springVal) * SPRING_STIFFNESS - springVel * SPRING_DAMPING;
            springVal += springVel;
            return springVal;
        }
        float dt = (now - lastSpringNanos) * 1.0E-9F;
        lastSpringNanos = now;
        if (!Float.isFinite(dt) || dt <= 0.0F) dt = 1.0F / 60.0F;
        dt = Math.min(0.25F, dt);

        int steps = Math.max(1, Math.min(16, Math.round(dt * 60.0F)));
        float stepScale = (dt * 60.0F) / (float) steps;
        for (int i = 0; i < steps; i++) {
            float accel = (target - springVal) * SPRING_STIFFNESS - springVel * SPRING_DAMPING;
            springVel += accel * stepScale;
            springVal += springVel * stepScale;
        }
        if (Math.abs(target - springVal) < SPRING_EPSILON && Math.abs(springVel) < SPRING_EPSILON) {
            springVal = target;
            springVel = 0.0F;
        }
        return springVal;
    }

    private static void emitGlassShell(GlBridge.ShaderBatch batch, Matrix4f mat, Matrix3f normMat,
                                       int topColor, int rimColor, float progress) {
        int tr = red(topColor), tg = green(topColor), tb = blue(topColor);
        int rr = red(rimColor), rg = green(rimColor), rb = blue(rimColor);
        int topA = toByte(progress * 0.58F);
        int rimA = toByte(progress);

        for (int i = 0; i < SEGMENTS; i++) {
            int next = i + 1;
            float u0 = i / (float) SEGMENTS;
            float u1 = next / (float) SEGMENTS;
            float c0 = COS[i], s0 = SIN[i];
            float c1 = COS[next], s1 = SIN[next];

            batch.vertex(mat, normMat, c0 * TOP_CAP_RADIUS, TOP_CAP_Y, s0 * TOP_CAP_RADIUS, u0, 0.035F, tr, tg, tb, topA, c0 * CONE_HEIGHT, -RADIUS, s0 * CONE_HEIGHT);
            batch.vertex(mat, normMat, c1 * TOP_CAP_RADIUS, TOP_CAP_Y, s1 * TOP_CAP_RADIUS, u1, 0.035F, tr, tg, tb, topA, c1 * CONE_HEIGHT, -RADIUS, s1 * CONE_HEIGHT);
            batch.vertex(mat, normMat, c1 * RADIUS, RIM_Y, s1 * RADIUS, u1, 0.985F, rr, rg, rb, rimA, c1 * CONE_HEIGHT, -RADIUS, s1 * CONE_HEIGHT);
            batch.vertex(mat, normMat, c0 * RADIUS, RIM_Y, s0 * RADIUS, u0, 0.985F, rr, rg, rb, rimA, c0 * CONE_HEIGHT, -RADIUS, s0 * CONE_HEIGHT);
        }
    }

    private static void emitTopBand(GlBridge.ShaderBatch batch, Matrix4f mat, Matrix3f normMat,
                                    int topColor, int rimColor, float progress, boolean bloom) {
        int tr = red(topColor), tg = green(topColor), tb = blue(topColor);
        int rr = red(rimColor), rg = green(rimColor), rb = blue(rimColor);

        float t0 = bloom ? 0.055F : 0.085F;
        float t1 = bloom ? 0.235F : 0.155F;
        float r0 = RADIUS * t0;
        float r1 = RADIUS * t1;
        float y0 = TIP_Y + CONE_HEIGHT * t0;
        float y1 = TIP_Y + CONE_HEIGHT * t1;
        float passBase = bloom ? 2.0F : 1.0F;
        float baseAlpha = progress * (bloom ? 0.42F : 0.68F);
        int a0 = toByte(baseAlpha * 0.48F);
        int a1 = toByte(baseAlpha);

        for (int i = 0; i < SEGMENTS; i++) {
            int next = i + 1;
            float u0 = i / (float) SEGMENTS;
            float u1 = next / (float) SEGMENTS;
            float c0 = COS[i], s0 = SIN[i];
            float c1 = COS[next], s1 = SIN[next];

            batch.vertex(mat, normMat, c0 * r0, y0, s0 * r0, u0, passBase + 0.055F, tr, tg, tb, a0, c0 * CONE_HEIGHT, -RADIUS, s0 * CONE_HEIGHT);
            batch.vertex(mat, normMat, c1 * r0, y0, s1 * r0, u1, passBase + 0.055F, tr, tg, tb, a0, c1 * CONE_HEIGHT, -RADIUS, s1 * CONE_HEIGHT);
            batch.vertex(mat, normMat, c1 * r1, y1, s1 * r1, u1, passBase + 0.82F, rr, rg, rb, a1, c1 * CONE_HEIGHT, -RADIUS, s1 * CONE_HEIGHT);
            batch.vertex(mat, normMat, c0 * r1, y1, s0 * r1, u0, passBase + 0.82F, rr, rg, rb, a1, c0 * CONE_HEIGHT, -RADIUS, s0 * CONE_HEIGHT);
        }
    }

    private static void emitRimBand(GlBridge.ShaderBatch batch, Matrix4f mat, Matrix3f normMat,
                                    int topColor, int rimColor, float progress) {
        int tr = red(topColor), tg = green(topColor), tb = blue(topColor);
        int rr = red(rimColor), rg = green(rimColor), rb = blue(rimColor);

        float rIn = RADIUS * 0.972F;
        float rOut = RADIUS * 1.052F;
        float y = -0.500625F;
        int aIn = toByte(progress * 0.20F);
        int aOut = toByte(progress);

        for (int i = 0; i < SEGMENTS; i++) {
            int next = i + 1;
            float u0 = i / (float) SEGMENTS;
            float u1 = next / (float) SEGMENTS;
            float c0 = COS[i], s0 = SIN[i];
            float c1 = COS[next], s1 = SIN[next];

            batch.vertex(mat, normMat, c0 * rIn, y, s0 * rIn, u0, 1.18F, tr, tg, tb, aIn, 0.0F, -1.0F, 0.0F);
            batch.vertex(mat, normMat, c1 * rIn, y, s1 * rIn, u1, 1.18F, tr, tg, tb, aIn, 0.0F, -1.0F, 0.0F);
            batch.vertex(mat, normMat, c1 * rOut, y, s1 * rOut, u1, 1.92F, rr, rg, rb, aOut, c1, -0.045F, s1);
            batch.vertex(mat, normMat, c0 * rOut, y, s0 * rOut, u0, 1.92F, rr, rg, rb, aOut, c0, -0.045F, s0);
        }
    }

    private static void emitBloomShell(GlBridge.ShaderBatch batch, Matrix4f mat, Matrix3f normMat,
                                       int topColor, int rimColor, float progress) {
        int tr = red(topColor), tg = green(topColor), tb = blue(topColor);
        int rr = red(rimColor), rg = green(rimColor), rb = blue(rimColor);

        float rOut = RADIUS * 1.072F;
        float rTop = TOP_CAP_RADIUS * 1.36F;
        float yTop = -0.77210504F;
        float yRim = -0.504625F;
        float alpha = progress * 0.38F;
        int aTop = toByte(alpha * 0.10F);
        int aRim = toByte(alpha);

        for (int i = 0; i < SEGMENTS; i++) {
            int next = i + 1;
            float u0 = i / (float) SEGMENTS;
            float u1 = next / (float) SEGMENTS;
            float c0 = COS[i], s0 = SIN[i];
            float c1 = COS[next], s1 = SIN[next];

            batch.vertex(mat, normMat, c0 * rTop, yTop, s0 * rTop, u0, 2.035F, tr, tg, tb, aTop, c0 * CONE_HEIGHT, -rOut, s0 * CONE_HEIGHT);
            batch.vertex(mat, normMat, c1 * rTop, yTop, s1 * rTop, u1, 2.035F, tr, tg, tb, aTop, c1 * CONE_HEIGHT, -rOut, s1 * CONE_HEIGHT);
            batch.vertex(mat, normMat, c1 * rOut, yRim, s1 * rOut, u1, 2.325F, rr, rg, rb, aRim, c1 * CONE_HEIGHT, -rOut, s1 * CONE_HEIGHT);
            batch.vertex(mat, normMat, c0 * rOut, yRim, s0 * rOut, u0, 2.325F, rr, rg, rb, aRim, c0 * CONE_HEIGHT, -rOut, s0 * CONE_HEIGHT);
        }
    }

    private static void emitRimBloom(GlBridge.ShaderBatch batch, Matrix4f mat, Matrix3f normMat,
                                     int topColor, int rimColor, float progress) {
        int tr = red(topColor), tg = green(topColor), tb = blue(topColor);
        int rr = red(rimColor), rg = green(rimColor), rb = blue(rimColor);

        float rIn = RADIUS * 0.97F;
        float rOut = RADIUS * 1.075F;
        float y = -0.501625F;
        float alpha = progress * 0.94F;
        int aIn = toByte(alpha * 0.42F);
        int aOut = toByte(alpha);

        for (int i = 0; i < SEGMENTS; i++) {
            int next = i + 1;
            float u0 = i / (float) SEGMENTS;
            float u1 = next / (float) SEGMENTS;
            float c0 = COS[i], s0 = SIN[i];
            float c1 = COS[next], s1 = SIN[next];

            batch.vertex(mat, normMat, c0 * rIn, y, s0 * rIn, u0, 2.02F, tr, tg, tb, aIn, 0.0F, -1.0F, 0.0F);
            batch.vertex(mat, normMat, c1 * rIn, y, s1 * rIn, u1, 2.02F, tr, tg, tb, aIn, 0.0F, -1.0F, 0.0F);
            batch.vertex(mat, normMat, c1 * rOut, y, s1 * rOut, u1, 2.72F, rr, rg, rb, aOut, c1, -0.045F, s1);
            batch.vertex(mat, normMat, c0 * rOut, y, s0 * rOut, u0, 2.72F, rr, rg, rb, aOut, c0, -0.045F, s0);
        }
    }

    private static int toByte(float alpha) {
        float clamped = alpha < 0.0F ? 0.0F : Math.min(1.0F, alpha);
        return Math.max(0, Math.min(255, Math.round(clamped * 255.0F)));
    }

    private static int red(int rgb) { return (rgb >> 16) & 0xFF; }
    private static int green(int rgb) { return (rgb >> 8) & 0xFF; }
    private static int blue(int rgb) { return rgb & 0xFF; }

    private static int lighten(int rgb, float amount) {
        float t = Math.max(0.0F, Math.min(1.0F, amount));
        int r = Math.min(255, Math.round(red(rgb) + (255 - red(rgb)) * t));
        int g = Math.min(255, Math.round(green(rgb) + (255 - green(rgb)) * t));
        int b = Math.min(255, Math.round(blue(rgb) + (255 - blue(rgb)) * t));
        return (r << 16) | (g << 8) | b;
    }
}
