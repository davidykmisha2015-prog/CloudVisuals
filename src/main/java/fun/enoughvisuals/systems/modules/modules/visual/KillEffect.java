package fun.enoughvisuals.systems.modules.modules.visual;

import com.mojang.blaze3d.opengl.GlStateManager;
import fun.enoughvisuals.systems.modules.Module;
import fun.enoughvisuals.systems.modules.api.Category;
import fun.enoughvisuals.systems.modules.api.Register;
import fun.enoughvisuals.systems.modules.modules.client.CustomTheme;
import fun.enoughvisuals.systems.modules.settings.ColorSetting;
import fun.enoughvisuals.systems.modules.settings.ModeSetting;
import fun.enoughvisuals.systems.modules.settings.SliderSetting;
import fun.enoughvisuals.utils.render.GlBridge;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

@Register(name = "Kill Effect", id = "kill_effect", description = "Animated light beam on player kill", category = Category.VISUAL)
public class KillEffect extends Module {
    private static final long CANDIDATE_TTL_MS = 2_600L;
    private static KillEffect INSTANCE;

    public final ModeSetting colorSource = add(new ModeSetting(
            "Источник цвета",
            "color_source",
            "Тема или свой цвет",
            "Тема",
            "Тема",
            "Свой"
    ));

    public final ColorSetting accent = add(new ColorSetting(
            "Цвет",
            "color",
            "Собственный цвет эффекта",
            0xFFE85CFF
    ));

    public final SliderSetting beamHeight = add(new SliderSetting(
            "Высота луча",
            "beam_height",
            "Высота светового столба",
            5.2,
            1.5,
            12.0,
            0.5
    ));

    public final SliderSetting beamWidth = add(new SliderSetting(
            "Ширина луча",
            "beam_width",
            "Ширина светового столба",
            0.42,
            0.08,
            1.2,
            0.02
    ));

    public final SliderSetting beamDuration = add(new SliderSetting(
            "Длительность луча",
            "beam_duration",
            "Длительность светового луча",
            2.2,
            1.0,
            5.0,
            0.1,
            "s"
    ));

    private final Map<Integer, StoredPlayer> candidates = new HashMap<>();
    private final List<KillBeam> beams = new ArrayList<>();

    public KillEffect() {
        INSTANCE = this;
        accent.visibleWhen(() -> colorSource.is("Свой"));
    }

    public int getEffectiveColor() {
        if (colorSource.is("Тема")) {
            return CustomTheme.hudAccent();
        }
        return accent.get();
    }

    public static boolean active() {
        return INSTANCE != null && INSTANCE.isEnabled();
    }

    public static void rememberCandidate(Entity target) {
        if (!active() || !(target instanceof PlayerEntity player) || player == mc.player) return;
        INSTANCE.candidates.put(player.getId(), new StoredPlayer(player.getEntityPos(), System.currentTimeMillis() + CANDIDATE_TTL_MS));
    }

    public static void onKill(Entity target, int entityId) {
        if (!active()) return;

        StoredPlayer stored;
        if (target instanceof PlayerEntity player && player != mc.player) {
            stored = new StoredPlayer(player.getEntityPos(), System.currentTimeMillis() + CANDIDATE_TTL_MS);
        } else {
            stored = INSTANCE.candidates.get(entityId);
        }

        if (stored != null) {
            INSTANCE.beams.add(new KillBeam(stored.pos, 0.65f));
            INSTANCE.candidates.remove(entityId);
        }
    }

    public static void renderInWorld(WorldRenderContext context) {
        if (!active() || mc.player == null || mc.world == null) return;
        INSTANCE.renderBeams(context);
    }

    @Override
    protected void onDisable() {
        candidates.clear();
        beams.clear();
    }

    @Override
    public void onTick() {
        if (!isInGame()) {
            candidates.clear();
            beams.clear();
            return;
        }
        long now = System.currentTimeMillis();
        candidates.entrySet().removeIf(entry -> now > entry.getValue().expiresAtMs);
    }

    private void renderBeams(WorldRenderContext context) {
        if (beams.isEmpty() || mc.player == null || mc.world == null) return;
        if (context.matrices() == null || mc.gameRenderer.getCamera() == null) return;

        long now = System.currentTimeMillis();
        long durMs = (long) (beamDuration.get() * 1000.0);

        int color = getEffectiveColor();
        int cr = (color >> 16) & 0xFF;
        int cg = (color >> 8) & 0xFF;
        int cb = color & 0xFF;

        MatrixStack matrices = context.matrices();
        Matrix4f mat = matrices.peek().getPositionMatrix();
        Vec3d cam = mc.gameRenderer.getCamera().getCameraPos();

        Iterator<KillBeam> it = beams.iterator();
        while (it.hasNext()) {
            KillBeam beam = it.next();
            float progress = (now - beam.start) / (float) durMs;
            if (progress >= 1.0F) {
                it.remove();
                continue;
            }

            float fadeIn = MathHelper.clamp(progress * 5.5F, 0.0F, 1.0F);
            float fadeOut = progress > 0.5F ? 1.0F - (progress - 0.5F) / 0.5F : 1.0F;
            beam.alpha = smooth(fadeIn) * smooth(fadeOut);
            beam.progress = progress;
        }

        if (beams.isEmpty()) return;

        GlStateManager._enableBlend();
        GlStateManager._blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ZERO);
        GlStateManager._disableCull();
        GlStateManager._enableDepthTest();
        GlStateManager._depthMask(false);

        GlBridge.Batch buf = GlBridge.Batch.posColor(GlBridge.MODE_QUADS);
        float pulse = 0.9F + 0.1F * MathHelper.sin(now % 1600L / 1600.0F * (float) (Math.PI * 2.0));
        for (KillBeam beam : beams) {
            drawBeam(buf, mat, cam, beam, cr, cg, cb, pulse);
        }
        buf.drawWorld();

        GlStateManager._depthMask(true);
        GlStateManager._enableCull();
        GlStateManager._disableBlend();
        GlBridge.resetVanillaGlState();
    }

    private void drawBeam(GlBridge.Batch buf, Matrix4f mat, Vec3d cam, KillBeam beam,
                          int r, int g, int b, float pulse) {
        if (beam.alpha <= 0.01F) return;

        float grow = smooth(Math.min(beam.progress * 3.5F, 1.0F));
        float h = beamHeight.get().floatValue() * grow;
        float base = beamWidth.get().floatValue() * beam.radius;
        float x = (float) (beam.x - cam.x);
        float y = (float) (beam.y - cam.y + 0.035F);
        float z = (float) (beam.z - cam.z);

        float spin = (System.currentTimeMillis() - beam.start) / 1000.0F * 0.85F;
        float coreAlpha = 150.0F * beam.alpha * pulse;
        float softAlpha = 54.0F * beam.alpha;

        drawVerticalPetals(buf, mat, x, y, z, h, base * 0.72F, spin, r, g, b, (int) coreAlpha, 6);
        drawVerticalPetals(buf, mat, x, y, z, h * 0.82F, base * 1.28F, -spin * 0.55F, r, g, b, (int) softAlpha, 8);

        float bloom = 0.55F + 0.45F * grow;
        drawSoftDisc(buf, mat, x, y + 0.01F, z, base * 2.25F * bloom, r, g, b, (int) (42.0F * beam.alpha));
        drawSoftDisc(buf, mat, x, y + h * 0.98F, z, base * 0.92F * beam.alpha, r, g, b, (int) (28.0F * beam.alpha));

        for (int i = 0; i < 3; i++) {
            float wave = (beam.progress + i * 0.22F) % 1.0F;
            float radius = base * (1.05F + wave * 2.25F);
            int alpha = (int) (52.0F * beam.alpha * (1.0F - wave));
            drawRing(buf, mat, x, y + i * 0.025F, z, radius, 0.035F + wave * 0.045F, r, g, b, alpha);
        }
    }

    private static void drawVerticalPetals(GlBridge.Batch buf, Matrix4f mat, float x, float y, float z,
                                           float h, float halfWidth, float spin, int r, int g, int b,
                                           int alpha, int petals) {
        if (alpha <= 0 || h <= 0.01F) return;

        float tau = (float) (Math.PI * 2.0);
        for (int i = 0; i < petals; i++) {
            float ang = spin + i / (float) petals * tau;
            float dx = MathHelper.cos(ang) * halfWidth;
            float dz = MathHelper.sin(ang) * halfWidth;
            int edgeAlpha = Math.max(0, alpha / 3);

            buf.vertex(mat, x - dx, y, z - dz).color(r, g, b, edgeAlpha);
            buf.vertex(mat, x, y + h * 0.08F, z).color(r, g, b, alpha);
            buf.vertex(mat, x, y + h, z).color(r, g, b, 0);
            buf.vertex(mat, x + dx, y, z + dz).color(r, g, b, edgeAlpha);
        }
    }

    private static void drawSoftDisc(GlBridge.Batch buf, Matrix4f mat, float x, float y, float z,
                                     float radius, int r, int g, int b, int alpha) {
        if (alpha <= 0 || radius <= 0.01F) return;

        int segments = 56;
        float tau = (float) (Math.PI * 2.0);
        for (int i = 0; i < segments; i++) {
            float a0 = i / (float) segments * tau;
            float a1 = (i + 1) / (float) segments * tau;
            buf.vertex(mat, x, y, z).color(r, g, b, alpha);
            buf.vertex(mat, x + MathHelper.cos(a0) * radius, y, z + MathHelper.sin(a0) * radius).color(r, g, b, 0);
            buf.vertex(mat, x + MathHelper.cos(a1) * radius, y, z + MathHelper.sin(a1) * radius).color(r, g, b, 0);
            buf.vertex(mat, x, y, z).color(r, g, b, alpha);
        }
    }

    private static void drawRing(GlBridge.Batch buf, Matrix4f mat, float x, float y, float z,
                                 float radius, float width, int r, int g, int b, int alpha) {
        if (alpha <= 0 || radius <= width) return;

        int segments = 64;
        float tau = (float) (Math.PI * 2.0);
        for (int i = 0; i < segments; i++) {
            float a0 = i / (float) segments * tau;
            float a1 = (i + 1) / (float) segments * tau;

            float x0 = MathHelper.cos(a0);
            float z0 = MathHelper.sin(a0);
            float x1 = MathHelper.cos(a1);
            float z1 = MathHelper.sin(a1);

            buf.vertex(mat, x + x0 * (radius - width), y, z + z0 * (radius - width)).color(r, g, b, 0);
            buf.vertex(mat, x + x0 * radius, y, z + z0 * radius).color(r, g, b, alpha);
            buf.vertex(mat, x + x1 * radius, y, z + z1 * radius).color(r, g, b, alpha);
            buf.vertex(mat, x + x1 * (radius - width), y, z + z1 * (radius - width)).color(r, g, b, 0);
        }
    }

    private static float smooth(float t) {
        t = MathHelper.clamp(t, 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    private record StoredPlayer(Vec3d pos, long expiresAtMs) {}

    private static class KillBeam {
        final double x, y, z;
        final float radius;
        final long start;
        float alpha;
        float progress;

        KillBeam(Vec3d pos, float radius) {
            this.x = pos.x;
            this.y = pos.y;
            this.z = pos.z;
            this.radius = radius;
            this.start = System.currentTimeMillis();
        }
    }
}
