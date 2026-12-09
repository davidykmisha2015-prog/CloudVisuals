package fun.enoughvisuals.systems.cosmetic;

import com.mojang.blaze3d.opengl.GlStateManager;
import fun.enoughvisuals.systems.cosmetic.CosmeticCatalog.Entry;
import fun.enoughvisuals.systems.cosmetic.CosmeticCatalog.Slot;
import fun.enoughvisuals.utils.render.GlBridge;
import fun.enoughvisuals.utils.render.StencilUtil;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.LightType;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Lightweight 3D world renderer for equipped hats, wings, and floating pets.
 */
public final class CosmeticWorldRenderer {

    private static final String VERT_SRC = """
            #version 150
            uniform mat4 ModelViewMat;
            uniform mat4 ProjMat;
            in vec3 Position;
            in vec2 UV0;
            in vec4 Color;
            in vec3 Normal;
            out vec2 vUv;
            out vec4 vColor;
            out vec3 vNormal;
            void main() {
                gl_Position = ProjMat * (ModelViewMat * vec4(Position, 1.0));
                vUv = UV0;
                vColor = Color;
                vNormal = normalize(Normal);
            }
            """;

    private static final String FRAG_SRC = """
            #version 150
            uniform sampler2D Sampler0;
            in vec2 vUv;
            in vec4 vColor;
            in vec3 vNormal;
            out vec4 fragColor;
            void main() {
                vec4 tex = texture(Sampler0, vUv);
                if (tex.a < 0.1) discard;
                vec3 n = normalize(vNormal);
                float shade = 0.68 + 0.32 * clamp(dot(n, normalize(vec3(0.25, 0.92, 0.28))), -0.25, 1.0);
                fragColor = vec4(tex.rgb * vColor.rgb * shade, tex.a * vColor.a);
            }
            """;

    private static final GlBridge.WorldShaderProgram SHADER =
            GlBridge.WorldShaderProgram.inline(VERT_SRC, FRAG_SRC, "cloudvisuals_cosmetic_3d");

    private static final float SIDE_OFFSET = 0.72f;
    private static final float BACK_OFFSET = -0.35f;
    private static final float HOVER_Y = 0.28f;
    private static final float SHOULDER_SIDE = 0.56f;
    private static final float SHOULDER_BACK = -0.18f;
    private static final float SHOULDER_Y = 1.48f;
    private static final float BOB_AMPLITUDE = 0.055f;
    private static final float BOB_SPEED = 2.6f;
    private static final float FOLLOW_SPEED = 8.5f;
    private static final float TURN_SPEED = 7.5f;
    private static final Set<String> SHOULDER_PETS = Set.of("ufo pet", "owl pet", "dragon pet");

    private static final long START_NANOS = System.nanoTime();
    private static final GlBridge.ShaderBatch BATCH = new GlBridge.ShaderBatch(GlBridge.ShaderBatch.MODE_QUADS, 512);

    private static final class CapturedPose {
        final Matrix4f headPos = new Matrix4f();
        final Matrix3f headNorm = new Matrix3f();
        final Matrix4f bodyPos = new Matrix4f();
        final Matrix3f bodyNorm = new Matrix3f();
        boolean capturedThisFrame;
    }

    private static final class PetMotion {
        Vec3d pos;
        float yaw;
        long lastSeenFrame;
    }

    private static final Map<Integer, CapturedPose> CAPTURED_POSES = new HashMap<>();
    private static final Map<UUID, PetMotion> PET_MOTIONS = new HashMap<>();
    private static long frameCounter;

    private static boolean inWorldRender;
    private static long lastFrameNanos;

    private CosmeticWorldRenderer() {}

    public static void beginWorldRender() {
        inWorldRender = true;
        frameCounter++;
        for (CapturedPose pose : CAPTURED_POSES.values()) {
            pose.capturedThisFrame = false;
        }
    }

    public static void endWorldRender() {
        inWorldRender = false;
    }

    public static boolean isCapturingWorld() {
        if (!inWorldRender) return false;
        if (CosmeticSyncClient.isActive()) return true;
        return CosmeticCatalog.equipped(Slot.HAT) != null || CosmeticCatalog.equipped(Slot.WINGS) != null;
    }

    public static void capturePlayerTransforms(PlayerEntityRenderState state, PlayerEntityModel model, MatrixStack matrices) {
        if (!inWorldRender || state == null || model == null || matrices == null) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.world == null || mc.player == null) return;
        if (state.spectator || state.invisible || state.invisibleToPlayer) return;

        boolean isLocal = state.id == mc.player.getId();
        if (isLocal) {
            if (mc.options.getPerspective() == Perspective.FIRST_PERSON) return;
            if (CosmeticCatalog.equipped(Slot.HAT) == null && CosmeticCatalog.equipped(Slot.WINGS) == null) return;
        } else {
            if (!CosmeticSyncClient.isActive()) return;
            Entity entity = mc.world.getEntityById(state.id);
            if (!(entity instanceof AbstractClientPlayerEntity remotePlayer)) return;
            if (!CosmeticSyncClient.hasRemoteWorn(remotePlayer)) return;
        }

        CapturedPose pose = CAPTURED_POSES.computeIfAbsent(state.id, k -> new CapturedPose());
        matrices.push();
        try {
            model.head.applyTransform(matrices);
            pose.headPos.set(matrices.peek().getPositionMatrix());
            pose.headNorm.set(matrices.peek().getNormalMatrix());
        } finally {
            matrices.pop();
        }

        matrices.push();
        try {
            model.body.applyTransform(matrices);
            pose.bodyPos.set(matrices.peek().getPositionMatrix());
            pose.bodyNorm.set(matrices.peek().getNormalMatrix());
        } finally {
            matrices.pop();
        }

        pose.capturedThisFrame = true;
    }

    public static void renderInWorld(WorldRenderContext context) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.world == null || mc.player == null) return;

        float seconds = (float) ((System.nanoTime() - START_NANOS) / 1.0e9);
        float dt = frameSeconds();

        // 1. Local player cosmetics
        ClientPlayerEntity localPlayer = mc.player;
        Entry localHat = CosmeticCatalog.equipped(Slot.HAT);
        Entry localWings = CosmeticCatalog.equipped(Slot.WINGS);
        Entry localPet = CosmeticCatalog.equipped(Slot.PET);
        if (!localPlayer.isSpectator() && !localPlayer.isInvisible()
                && (localHat != null || localWings != null || localPet != null)) {
            int lightRgb = sampleLightBrightness(mc, localPlayer.getEntityPos());
            boolean thirdPerson = mc.options.getPerspective() != Perspective.FIRST_PERSON;
            CapturedPose localPose = CAPTURED_POSES.get(localPlayer.getId());
            if (thirdPerson && localPose != null && localPose.capturedThisFrame) {
                localPose.capturedThisFrame = false;
                if (localHat != null) drawWorn(localHat, localPose.headPos, localPose.headNorm, seconds, lightRgb);
                if (localWings != null) drawWorn(localWings, localPose.bodyPos, localPose.bodyNorm, seconds, lightRgb);
            }
            if (localPet != null) {
                drawPet(mc, localPlayer, localPet, seconds, dt, lightRgb);
            }
        }

        // 2. Synced remote players' cosmetics (only when CosmeticSync is manually enabled)
        if (CosmeticSyncClient.isActive()) {
            for (AbstractClientPlayerEntity other : mc.world.getPlayers()) {
                if (other == localPlayer || other.isSpectator() || other.isInvisible()) continue;
                CosmeticSyncClient.RemoteLoadout loadout = CosmeticSyncClient.loadoutFor(other);
                if (loadout == null || !loadout.hasAny()) continue;

                int lightRgb = sampleLightBrightness(mc, other.getEntityPos());
                CapturedPose pose = CAPTURED_POSES.get(other.getId());
                if (pose != null && pose.capturedThisFrame) {
                    pose.capturedThisFrame = false;
                    Entry hat = CosmeticCatalog.resolve(Slot.HAT, loadout.hatId());
                    Entry wings = CosmeticCatalog.resolve(Slot.WINGS, loadout.wingsId());
                    if (hat != null) drawWorn(hat, pose.headPos, pose.headNorm, seconds, lightRgb);
                    if (wings != null) drawWorn(wings, pose.bodyPos, pose.bodyNorm, seconds, lightRgb);
                }
                Entry pet = CosmeticCatalog.resolve(Slot.PET, loadout.petId());
                if (pet != null) {
                    drawPet(mc, other, pet, seconds, dt, lightRgb);
                }
            }
        }

        // Prune stale pet motion entries occasionally
        if ((frameCounter & 127L) == 0L && !PET_MOTIONS.isEmpty()) {
            Iterator<Map.Entry<UUID, PetMotion>> it = PET_MOTIONS.entrySet().iterator();
            while (it.hasNext()) {
                if (frameCounter - it.next().getValue().lastSeenFrame > 120L) {
                    it.remove();
                }
            }
        }
    }

    private static void drawWorn(Entry entry, Matrix4f posMat, Matrix3f normMat, float seconds, int lightRgb) {
        BedrockCosmeticModel model = entry.model();
        if (model == null) return;
        int texId = entry.textureGlId();
        if (texId == 0) return;

        BATCH.reset();
        model.emitWorn(BATCH, posMat, normMat, seconds, lightRgb, lightRgb, lightRgb, 255);
        flushBatch(texId);
    }

    private static void drawPet(MinecraftClient mc, AbstractClientPlayerEntity player, Entry pet,
                                float seconds, float dt, int lightRgb) {
        BedrockCosmeticModel model = pet.model();
        if (model == null) return;
        int texId = pet.textureGlId();
        if (texId == 0) return;

        float tickDelta = mc.getRenderTickCounter().getTickProgress(true);
        double px = MathHelper.lerp(tickDelta, player.lastX, player.getX());
        double py = MathHelper.lerp(tickDelta, player.lastY, player.getY());
        double pz = MathHelper.lerp(tickDelta, player.lastZ, player.getZ());
        Vec3d playerPos = new Vec3d(px, py, pz);
        Vec3d cam = mc.gameRenderer.getCamera().getCameraPos();

        BedrockCosmeticModel.Bounds b = model.petBounds;
        boolean shoulder = SHOULDER_PETS.contains(pet.name.trim().toLowerCase(java.util.Locale.ROOT));
        float bob = BOB_AMPLITUDE * (1f + MathHelper.sin(seconds * BOB_SPEED));
        float lx = (shoulder ? SHOULDER_SIDE : SIDE_OFFSET) - (b != null ? b.centerX() : 0f);
        float ly = shoulder
                ? SHOULDER_Y + bob - (b != null ? b.centerY() : 0f)
                : HOVER_Y + bob - (b != null ? b.minY() : 0f);
        float lz = (shoulder ? SHOULDER_BACK : BACK_OFFSET) - (b != null ? b.centerZ() : 0f);

        float targetYaw = MathHelper.lerpAngleDegrees(tickDelta, player.lastYaw, player.getYaw());
        double rad = Math.toRadians(-targetYaw);
        double sin = Math.sin(rad);
        double cos = Math.cos(rad);
        Vec3d anchor = playerPos.add(lx * cos + lz * sin, ly, -lx * sin + lz * cos);

        PetMotion motion = PET_MOTIONS.computeIfAbsent(player.getUuid(), k -> new PetMotion());
        motion.lastSeenFrame = frameCounter;
        if (motion.pos == null || motion.pos.squaredDistanceTo(anchor) > 64.0) {
            motion.pos = anchor;
            motion.yaw = targetYaw;
        } else {
            float posAlpha = MathHelper.clamp(1f - (float) Math.exp(-FOLLOW_SPEED * dt), 0f, 1f);
            float yawAlpha = MathHelper.clamp(1f - (float) Math.exp(-TURN_SPEED * dt), 0f, 1f);
            motion.pos = motion.pos.lerp(anchor, posAlpha);
            motion.yaw = MathHelper.lerpAngleDegrees(yawAlpha, motion.yaw, targetYaw);
        }

        float yawRad = (float) Math.toRadians(-motion.yaw);
        Matrix4f worldMat = new Matrix4f()
                .translate((float) (motion.pos.x - cam.x),
                        (float) (motion.pos.y - cam.y),
                        (float) (motion.pos.z - cam.z))
                .rotateY(yawRad);
        Matrix3f worldNorm = new Matrix3f().rotateY(yawRad);

        BATCH.reset();
        model.emitPet(BATCH, worldMat, worldNorm, seconds, lightRgb, lightRgb, lightRgb, 255);
        flushBatch(texId);
    }

    private static void flushBatch(int texId) {
        if (BATCH.isEmpty()) return;
        GlStateManager._enableBlend();
        GlStateManager._blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
        GlStateManager._disableCull();
        GlStateManager._enableDepthTest();
        GlStateManager._depthFunc(GL11.GL_LEQUAL);
        GlStateManager._depthMask(true);
        try {
            BATCH.drawWorld(SHADER, texId, true);
        } finally {
            GlStateManager._enableCull();
            GlStateManager._disableBlend();
        }
    }

    /** Renders a crisp live 3D rotating preview of a cosmetic model inside a GUI card. */
    public static void renderGuiPreview(DrawContext ctx, Entry entry,
                                        float boxX, float boxY, float boxW, float boxH,
                                        float yawDeg, float pitchDeg, float timeSeconds, float alpha) {
        if (entry == null || alpha <= 0.01f) return;
        BedrockCosmeticModel model = entry.model();
        if (model == null) return;
        int texId = entry.textureGlId();
        if (texId == 0) return;

        BedrockCosmeticModel.Bounds b = model.previewBounds;
        float span = Math.max(0.25f, Math.max(b.maxX() - b.minX(), Math.max(b.maxY() - b.minY(), b.maxZ() - b.minZ())));
        float fit = Math.min(boxW, boxH) * 0.78f / span;
        float cx = boxX + boxW * 0.5f;
        float cy = boxY + boxH * 0.5f;

        float yawRad = (float) Math.toRadians(yawDeg);
        float pitchRad = (float) Math.toRadians(pitchDeg);

        Matrix4f guiMat = GlBridge.matrix3x2To4f(ctx.getMatrices());
        Matrix4f modelMat = new Matrix4f()
                .translate(cx, cy, 0f)
                .scale(fit, -fit, fit)
                .rotateX(pitchRad)
                .rotateY(yawRad)
                .translate(-b.centerX(), -b.centerY(), -b.centerZ());
        Matrix3f normMat = new Matrix3f()
                .rotateX(pitchRad)
                .rotateY(yawRad);

        int a = Math.max(0, Math.min(255, Math.round(alpha * 255f)));
        BATCH.reset();
        model.emitPreview(BATCH, modelMat, normMat, timeSeconds, a);
        if (BATCH.isEmpty()) return;

        GlBridge.flushGui();
        StencilUtil.enableScissor(boxX, boxY, boxW, boxH);
        GlStateManager._enableDepthTest();
        GlStateManager._depthFunc(GL11.GL_LEQUAL);
        GlStateManager._depthMask(true);
        GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);
        GlStateManager._enableBlend();
        GlStateManager._blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA,
                GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GlStateManager._disableCull();
        try {
            BATCH.drawGui(SHADER, guiMat, texId, true);
        } finally {
            GlStateManager._disableDepthTest();
            GlStateManager._depthMask(false);
            GlStateManager._enableCull();
            StencilUtil.disableScissor();
        }
    }

    private static float frameSeconds() {
        long now = System.nanoTime();
        long prev = lastFrameNanos;
        lastFrameNanos = now;
        if (prev == 0L) return 1f / 60f;
        return MathHelper.clamp((float) ((now - prev) / 1.0e9), 0f, 0.25f);
    }

    private static int sampleLightBrightness(MinecraftClient mc, Vec3d pos) {
        if (mc.world == null) return 255;
        BlockPos bp = BlockPos.ofFloored(pos.x, pos.y + 1.0, pos.z);
        int block = mc.world.getLightLevel(LightType.BLOCK, bp);
        int sky = mc.world.getLightLevel(LightType.SKY, bp);
        int level = Math.max(block, sky);
        float factor = 0.35f + 0.65f * (level / 15f);
        return Math.max(85, Math.min(255, Math.round(factor * 255f)));
    }
}
