package fun.enoughvisuals.systems.modules.modules.visual;

import com.mojang.blaze3d.opengl.GlStateManager;
import fun.enoughvisuals.systems.modules.Module;
import fun.enoughvisuals.systems.modules.api.Category;
import fun.enoughvisuals.systems.modules.api.Register;
import fun.enoughvisuals.systems.modules.modules.client.CustomTheme;
import fun.enoughvisuals.utils.render.GlBridge;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.List;

@Register(name = "JumpCircle", id = "jump_circle", description = "Гравитационная линза при прыжке", category = Category.VISUAL)
public final class JumpCircle extends Module {

    private static final long COOLDOWN_MS = 180L;
    private static final long LIFETIME_MS = 1500L;
    private static final long DISSOLVE_START_MS = 850L;
    private static final float BASE_SIZE = 1.95F;
    private static final float Y_OFFSET = 0.04F;

    private static final GlBridge.WorldShaderProgram SHADER = new GlBridge.WorldShaderProgram(
            "/assets/enoughfx/shaders/core/jump_circle.vsh",
            "/assets/enoughfx/shaders/core/jump_circle.fsh"
    );

    private static JumpCircle INSTANCE;

    private final List<Circle> circles = new ArrayList<>();
    private final GlBridge.ShaderBatch batch = new GlBridge.ShaderBatch(GlBridge.ShaderBatch.MODE_QUADS, 64);
    private final Matrix3f identityNormal = new Matrix3f();
    private long lastSpawnMs;

    public JumpCircle() {
        INSTANCE = this;
    }

    public static void onLocalPlayerJump() {
        JumpCircle module = INSTANCE;
        if (module == null || !module.isEnabled() || mc.player == null || mc.world == null) return;
        if (mc.player.getVelocity().y <= 0.02) return;
        long now = System.currentTimeMillis();
        if (now - module.lastSpawnMs < COOLDOWN_MS) return;
        module.lastSpawnMs = now;
        Vec3d pos = mc.player.getEntityPos().add(0.0, Y_OFFSET, 0.0);
        module.circles.add(new Circle(pos, now));
    }

    @Override
    protected void onEnable() {
        circles.clear();
        lastSpawnMs = 0L;
    }

    @Override
    protected void onDisable() {
        circles.clear();
        lastSpawnMs = 0L;
    }

    public static void renderInWorld(WorldRenderContext context) {
        JumpCircle module = INSTANCE;
        if (module == null || !module.isEnabled() || context == null || context.matrices() == null) return;
        if (mc.player == null || mc.world == null || module.circles.isEmpty()) return;
        module.render(context.matrices());
    }

    private void render(MatrixStack matrices) {
        long now = System.currentTimeMillis();
        circles.removeIf(c -> now - c.spawnMs > LIFETIME_MS);
        if (circles.isEmpty()) return;

        int accent = CustomTheme.hudAccent() & 0xFFFFFF;
        int r = (accent >> 16) & 0xFF;
        int g = (accent >> 8) & 0xFF;
        int b = accent & 0xFF;

        Vec3d cam = mc.gameRenderer.getCamera().getCameraPos();
        batch.reset();

        for (Circle circle : circles) {
            long age = now - circle.spawnMs;
            if (age >= DISSOLVE_START_MS && !circle.dissolving) {
                circle.alphaAnim.animate(0.0, 0.65, Ease.OUT_CUBIC, now);
                circle.expandAnim.animate(1.35, 0.65, Ease.OUT_CUBIC, now);
                circle.dissolving = true;
            }

            float scale = clamp01((float) circle.scaleAnim.update(now));
            float expand = (float) circle.expandAnim.update(now);
            float alpha = clamp01((float) circle.alphaAnim.update(now));
            if (alpha <= 0.002F || expand <= 0.001F) continue;

            int a = Math.max(0, Math.min(255, Math.round(alpha * scale * 255.0F)));
            float size = BASE_SIZE * expand * scale;
            float half = size * 0.5F;

            matrices.push();
            matrices.translate(circle.pos.x - cam.x, circle.pos.y - cam.y, circle.pos.z - cam.z);
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(90.0F));
            Matrix4f mat = matrices.peek().getPositionMatrix();

            batch.vertex(mat, identityNormal, -half, -half, 0.0F, 0.0F, 0.0F, r, g, b, a, 0.0F, 0.0F, 1.0F);
            batch.vertex(mat, identityNormal,  half, -half, 0.0F, 1.0F, 0.0F, r, g, b, a, 0.0F, 0.0F, 1.0F);
            batch.vertex(mat, identityNormal,  half,  half, 0.0F, 1.0F, 1.0F, r, g, b, a, 0.0F, 0.0F, 1.0F);
            batch.vertex(mat, identityNormal, -half,  half, 0.0F, 0.0F, 1.0F, r, g, b, a, 0.0F, 0.0F, 1.0F);

            matrices.pop();
        }

        if (batch.isEmpty()) return;

        GlStateManager._enableBlend();
        GlStateManager._blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ZERO);
        GlStateManager._disableCull();
        GlStateManager._enableDepthTest();
        GlStateManager._depthFunc(GL11.GL_LEQUAL);
        GlStateManager._depthMask(false);
        try {
            batch.drawWorld(SHADER);
        } finally {
            GlStateManager._depthMask(true);
            GlStateManager._enableCull();
            GlStateManager._blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
            GlStateManager._disableBlend();
        }
    }

    private static float clamp01(float v) {
        return v < 0.0F ? 0.0F : Math.min(1.0F, v);
    }

    private enum Ease {
        OUT_CUBIC,
        OUT_QUART;

        double apply(double t) {
            double inv = 1.0 - t;
            return this == OUT_CUBIC ? 1.0 - inv * inv * inv : 1.0 - inv * inv * inv * inv;
        }
    }

    private static final class ScalarAnim {
        private long startMs;
        private double durationMs;
        private double from;
        private double to;
        private double value;
        private Ease ease = Ease.OUT_CUBIC;

        void animate(double target, double durationSec, Ease ease, long nowMs) {
            this.from = this.value;
            this.to = target;
            this.durationMs = Math.max(1.0, durationSec * 1000.0);
            this.startMs = nowMs;
            this.ease = ease;
        }

        double update(long nowMs) {
            if (startMs == 0L) {
                value = to;
                return value;
            }
            double t = (nowMs - startMs) / durationMs;
            if (t >= 1.0) {
                startMs = 0L;
                value = to;
            } else {
                double clamped = Math.max(0.0, t);
                value = from + (to - from) * ease.apply(clamped);
            }
            return value;
        }
    }

    private static final class Circle {
        final Vec3d pos;
        final long spawnMs;
        final ScalarAnim scaleAnim = new ScalarAnim();
        final ScalarAnim expandAnim = new ScalarAnim();
        final ScalarAnim alphaAnim = new ScalarAnim();
        boolean dissolving;

        Circle(Vec3d pos, long nowMs) {
            this.pos = pos;
            this.spawnMs = nowMs;
            this.scaleAnim.animate(1.0, 0.28, Ease.OUT_CUBIC, nowMs);
            this.expandAnim.animate(1.0, 0.40, Ease.OUT_QUART, nowMs);
            this.alphaAnim.animate(1.0, 0.18, Ease.OUT_QUART, nowMs);
        }
    }
}
