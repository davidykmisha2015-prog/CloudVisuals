package fun.enoughvisuals.utils.render;

import fun.enoughvisuals.systems.cosmetic.CosmeticCatalog;
import fun.enoughvisuals.systems.cosmetic.CosmeticSyncClient;
import fun.enoughvisuals.systems.cosmetic.CosmeticWorldRenderer;
import fun.enoughvisuals.systems.modules.modules.visual.ChinaHat;
import fun.enoughvisuals.systems.modules.modules.visual.CustomHitbox;
import fun.enoughvisuals.systems.modules.modules.visual.FriendMarker;
import fun.enoughvisuals.systems.modules.modules.visual.JumpCircle;
import fun.enoughvisuals.systems.modules.modules.visual.JumpCube;
import fun.enoughvisuals.systems.modules.modules.visual.JumpEffect;
import fun.enoughvisuals.systems.modules.modules.visual.KillEffect;
import fun.enoughvisuals.systems.modules.modules.visual.ShaderHands;
import fun.enoughvisuals.systems.modules.modules.visual.Svetoch;
import fun.enoughvisuals.systems.modules.modules.visual.TargetESP;
import fun.enoughvisuals.systems.modules.modules.visual.Trails;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.render.BufferBuilderStorage;
import net.minecraft.client.render.command.RenderDispatcher;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.Map;

/**
 * Monolithic 3D world & shader render pipeline.
 *
 * <p>Consolidates all world-space GLSL shaders, 3D overlays, shared player head/body pose capture,
 * and hand shader FBO hooks into a single deterministic frame lifecycle so framebuffer binds,
 * matrix uploads, and vanilla GL state restores happen once per frame instead of per module.</p>
 */
public final class WorldRenderEngine {

    public static final class PlayerPose {
        public final Matrix4f headPos = new Matrix4f();
        public final Matrix3f headNorm = new Matrix3f();
        public final Matrix4f bodyPos = new Matrix4f();
        public final Matrix3f bodyNorm = new Matrix3f();
        public boolean hasHead;
        public boolean hasBody;
        public long frameId;
    }

    private static final Map<Integer, PlayerPose> PLAYER_POSES = new HashMap<>();
    private static boolean registered;
    private static boolean inWorldRender;
    private static long frameId;

    private WorldRenderEngine() {
    }

    public static void register() {
        if (registered) return;
        registered = true;
        WorldRenderEvents.END_MAIN.register(WorldRenderEngine::renderWorld);
    }

    /** Called at WorldRenderer.render HEAD. */
    public static void beginWorldFrame(Matrix4f positionMatrix, Matrix4f basicProjectionMatrix) {
        GlBridge.captureWorldMatrices(positionMatrix, basicProjectionMatrix);
        inWorldRender = true;
        frameId++;
    }

    /** Called at WorldRenderer.render RETURN. */
    public static void endWorldFrame() {
        inWorldRender = false;
        if ((frameId & 255L) == 0L && PLAYER_POSES.size() > 32) {
            PLAYER_POSES.entrySet().removeIf(e -> frameId - e.getValue().frameId > 120L);
        }
    }

    public static long currentFrameId() {
        return frameId;
    }

    /**
     * Captures exact head/body matrices once per visible player per frame when any consumer
     * (ChinaHat or 3D Cosmetics) needs them.
     */
    public static void capturePlayerPose(PlayerEntityRenderState state, PlayerEntityModel model, MatrixStack matrices) {
        if (!inWorldRender || state == null || model == null || matrices == null) return;
        if (state.spectator || state.invisible || state.invisibleToPlayer) return;

        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.world == null || mc.player == null) return;

        boolean isLocal = state.id == mc.player.getId();
        boolean needHead;
        boolean needBody;

        if (isLocal) {
            if (mc.options.getPerspective() == Perspective.FIRST_PERSON) return;
            needHead = ChinaHat.isActive() || CosmeticCatalog.equipped(CosmeticCatalog.Slot.HAT) != null;
            needBody = CosmeticCatalog.equipped(CosmeticCatalog.Slot.WINGS) != null;
        } else {
            if (!CosmeticSyncClient.isActive()) return;
            Entity entity = mc.world.getEntityById(state.id);
            if (!(entity instanceof AbstractClientPlayerEntity remote)) return;
            CosmeticSyncClient.RemoteLoadout loadout = CosmeticSyncClient.loadoutFor(remote);
            if (loadout == null || !loadout.hasWorn()) return;
            needHead = loadout.hatId() != null && !loadout.hatId().isEmpty();
            needBody = loadout.wingsId() != null && !loadout.wingsId().isEmpty();
        }

        if (!needHead && !needBody) return;

        PlayerPose pose = PLAYER_POSES.computeIfAbsent(state.id, k -> new PlayerPose());
        pose.frameId = frameId;
        pose.hasHead = false;
        pose.hasBody = false;

        if (needHead) {
            matrices.push();
            try {
                model.head.applyTransform(matrices);
                MatrixStack.Entry e = matrices.peek();
                pose.headPos.set(e.getPositionMatrix());
                pose.headNorm.set(e.getNormalMatrix());
                pose.hasHead = true;
            } finally {
                matrices.pop();
            }
        }

        if (needBody) {
            matrices.push();
            try {
                model.body.applyTransform(matrices);
                MatrixStack.Entry e = matrices.peek();
                pose.bodyPos.set(e.getPositionMatrix());
                pose.bodyNorm.set(e.getNormalMatrix());
                pose.hasBody = true;
            } finally {
                matrices.pop();
            }
        }
    }

    /** Returns the player's pose captured on the current frame, or null if not visible/captured. */
    public static PlayerPose playerPose(int entityId) {
        PlayerPose pose = PLAYER_POSES.get(entityId);
        return pose != null && pose.frameId == frameId ? pose : null;
    }

    /** Unified GameRenderer before-hand hook for ShaderHands. */
    public static void onBeforeHands(RenderDispatcher dispatcher, BufferBuilderStorage buffers) {
        if (ShaderHands.active() == null) return;
        dispatcher.render();
        buffers.getEntityVertexConsumers().draw();
        ShaderHandsRenderer.captureBeforeHands();
    }

    /** Unified GameRenderer after-hand hook for ShaderHands. */
    public static void onAfterHands(RenderDispatcher dispatcher, BufferBuilderStorage buffers) {
        if (ShaderHands.active() == null) return;
        dispatcher.render();
        buffers.getEntityVertexConsumers().draw();
        ShaderHandsRenderer.captureAfterHands();
        ShaderHandsRenderer.renderDirect();
    }

    /** Single deterministic WorldRenderEvents.END_MAIN pass for all 3D visual shaders & overlays. */
    private static void renderWorld(WorldRenderContext context) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.world == null || mc.player == null) return;

        GlBridge.beginWorldPass();
        try {
            // Pass 1: Depth-writing 3D meshes & custom shaders
            CosmeticWorldRenderer.renderInWorld(context);
            ChinaHat.renderInWorld(context);

            // Pass 2: Translucent / additive world shaders & visual overlays
            JumpCircle.renderInWorld(context);
            TargetESP.renderInWorld(context);
            KillEffect.renderInWorld(context);
            FriendMarker.renderInWorld(context);
            CustomHitbox.renderInWorld(context);
            JumpEffect.renderInWorld(context);
            JumpCube.renderInWorld(context);
            Svetoch.renderInWorld(context);
            Trails.renderInWorld(context);
            HitRangeCircleRenderer.renderInWorld(context);
        } finally {
            GlBridge.endWorldPass();
        }
    }
}
