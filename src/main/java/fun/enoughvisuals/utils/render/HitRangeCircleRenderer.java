package fun.enoughvisuals.utils.render;

import com.mojang.blaze3d.opengl.GlStateManager;
import fun.enoughvisuals.systems.modules.modules.visual.HitRange;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.List;

public final class HitRangeCircleRenderer {
    private static final List<Angle> angles = new ArrayList<>();

    static {
        computeAngles();
    }

    private HitRangeCircleRenderer() {
    }

    public static void renderInWorld(WorldRenderContext context) {
        HitRange config = HitRange.getInstance();
        if (config == null || !config.isEnabled() || context == null || context.matrices() == null) {
            return;
        }
        MinecraftClient mc = MinecraftClient.getInstance();
        ClientPlayerEntity self = mc.player;
        if (self == null || mc.world == null || mc.gameRenderer == null) {
            return;
        }
        Camera camera = mc.gameRenderer.getCamera();
        if (camera == null) {
            return;
        }
        Vec3d cameraPos = camera.getCameraPos();
        float tickProgress = mc.getRenderTickCounter().getTickProgress(true);
        MatrixStack matrices = context.matrices();

        for (PlayerEntity target : mc.world.getPlayers()) {
            if (target == self && !config.showSelf.get()) continue;
            if (target.deathTime > 0 || target.isInvisibleTo(self) || target.isSleeping()) continue;
            if (config.nearestOnly.get() && target != self) {
                if (config.getNearest() == null || config.getNearest().getId() != target.getId()) {
                    continue;
                }
            }
            Vec3d lerped = target.getLerpedPos(tickProgress);
            if (!lerped.isInRange(self.getEntityPos(), config.maxDistance.get())) {
                continue;
            }
            int color = resolveColor(config, self, target.getId(), target.getName().getString(), lerped);
            float dy = (target.isSneaking() ? 0.125f : 0.0f) + config.height.get().floatValue();

            matrices.push();
            matrices.translate(lerped.x - cameraPos.x, lerped.y - cameraPos.y, lerped.z - cameraPos.z);
            drawCircleGeometry(matrices, config.mode(), dy, color);
            matrices.pop();
        }
    }

    public static void drawCircle(MatrixStack matrices, OrderedRenderCommandQueue queue, PlayerEntityRenderState state) {
        drawCircle(matrices, state);
    }

    public static void drawCircle(MatrixStack matrices, VertexConsumerProvider vertexConsumers, PlayerEntityRenderState state) {
        drawCircle(matrices, state);
    }

    public static void drawCircle(MatrixStack matrices, PlayerEntityRenderState state) {
        HitRange config = HitRange.getInstance();
        if (config == null || !config.isEnabled() || matrices == null || state == null) {
            return;
        }
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player == null) {
            return;
        }

        Vec3d entityPos = new Vec3d(state.x, state.y, state.z);
        String name = state.playerName != null ? state.playerName.getString() : Integer.toString(state.id);
        int color = resolveColor(config, player, state.id, name, entityPos);
        float dy = (state.sneaking ? 0.125f : 0.0f) + config.height.get().floatValue();

        matrices.push();
        drawCircleGeometry(matrices, config.mode(), dy, color);
        matrices.pop();
    }

    private static int resolveColor(HitRange config, ClientPlayerEntity self, int entityId, String name, Vec3d entityPos) {
        int color = config.color.get();
        if (config.randomColors.get()) {
            color = (name != null ? name.hashCode() : entityId) | 0xFF000000;
        } else if (
                config.colorWhenInRange.get()
                        && entityId != self.getId()
                        && entityPos.isInRange(self.getEntityPos(), config.radius.get())
        ) {
            color = config.inRangeColor.get();
        }
        return color;
    }

    private static void drawCircleGeometry(MatrixStack matrices, HitRange.Mode mode, float dy, int color) {
        if (angles.isEmpty()) {
            computeAngles();
            if (angles.isEmpty()) return;
        }

        int batchMode = switch (mode) {
            case LINE -> GlBridge.Batch.MODE_LINES;
            case THICK -> GlBridge.Batch.MODE_QUADS;
            case FILLED -> GlBridge.Batch.MODE_TRIANGLES;
        };

        GlBridge.Batch batch = GlBridge.Batch.posColor(batchMode);
        switch (mode) {
            case LINE -> drawCircleLines(matrices, batch, dy, color);
            case THICK -> drawCircleQuad(matrices, batch, dy, color);
            case FILLED -> drawCircleTriangles(matrices, batch, dy, color);
        }

        GlStateManager._enableBlend();
        GlStateManager._blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GlStateManager._enableDepthTest();
        GlStateManager._depthFunc(GL11.GL_LEQUAL);
        GlStateManager._depthMask(false);
        GlStateManager._disableCull();

        batch.drawWorld();

        GlStateManager._enableCull();
        GlStateManager._depthMask(true);
        GlStateManager._disableBlend();
    }

    private static void drawCircleLines(MatrixStack matrices, GlBridge.Batch vertices, float dy, int argb) {
        Matrix4f positionMatrix = matrices.peek().getPositionMatrix();

        int n = angles.size();
        for (int i = 0; i < n; i++) {
            Angle a = angles.get(i);
            Angle b = angles.get((i + 1) % n);
            vertices.vertex(positionMatrix, a.dx, dy, a.dz, argb);
            vertices.vertex(positionMatrix, b.dx, dy, b.dz, argb);
        }
    }

    private static void drawCircleQuad(MatrixStack matrices, GlBridge.Batch vertices, float dy, int argb) {
        Matrix4f positionMatrix = matrices.peek().getPositionMatrix();

        for (int i = 1; i < angles.size() + 1; i++) {
            Angle angle = angles.get(i % angles.size());
            Angle prevAngle = angles.get(i - 1);

            vertices.vertex(positionMatrix, prevAngle.dx, dy, prevAngle.dz, argb);
            vertices.vertex(positionMatrix, prevAngle.farDx, dy, prevAngle.farDz, argb);
            vertices.vertex(positionMatrix, angle.farDx, dy, angle.farDz, argb);
            vertices.vertex(positionMatrix, angle.dx, dy, angle.dz, argb);
        }
    }

    private static void drawCircleTriangles(MatrixStack matrices, GlBridge.Batch vertices, float dy, int argb) {
        Matrix4f positionMatrix = matrices.peek().getPositionMatrix();

        int n = angles.size();
        for (int i = 0; i < n; i++) {
            Angle a = angles.get(i);
            Angle b = angles.get((i + 1) % n);
            vertices.vertex(positionMatrix, 0.0f, dy, 0.0f, argb);
            vertices.vertex(positionMatrix, a.dx, dy, a.dz, argb);
            vertices.vertex(positionMatrix, b.dx, dy, b.dz, argb);
        }
    }

    public static void computeAngles() {
        angles.clear();
        HitRange config = HitRange.getInstance();
        if (config == null) return;

        int segments = Math.max(3, config.circleSegments.get().intValue());
        float radius = config.radius.get().floatValue();
        HitRange.Mode mode = config.mode();

        if (mode == HitRange.Mode.THICK) {
            float thickness = Math.max(0.001f, config.thickness.get().floatValue());
            for (int i = 0; i < segments; i++) {
                float angle = 2.0f * MathHelper.PI * ((float) i / segments);
                float inner = radius - (thickness / 2.0f);
                float outer = inner + thickness;

                float dx = inner * MathHelper.sin(angle);
                float dz = inner * MathHelper.cos(angle);

                float farDx = outer * MathHelper.sin(angle);
                float farDz = outer * MathHelper.cos(angle);

                angles.add(new Angle(dx, dz, farDx, farDz));
            }
        } else {
            for (int i = 0; i < segments; i++) {
                float angle = 2.0f * MathHelper.PI * ((float) i / segments);
                float dx = radius * MathHelper.sin(angle);
                float dz = radius * MathHelper.cos(angle);

                angles.add(new Angle(dx, dz));
            }
        }
    }

    private record Angle(float dx, float dz, float farDx, float farDz) {
        Angle(float dx, float dz) {
            this(dx, dz, 0.0f, 0.0f);
        }
    }
}
