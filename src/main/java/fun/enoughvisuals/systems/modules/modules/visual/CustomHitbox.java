package fun.enoughvisuals.systems.modules.modules.visual;

import com.mojang.blaze3d.opengl.GlStateManager;
import fun.enoughvisuals.systems.modules.Module;
import fun.enoughvisuals.systems.modules.api.Category;
import fun.enoughvisuals.systems.modules.api.Register;
import fun.enoughvisuals.systems.modules.settings.BooleanSetting;
import fun.enoughvisuals.systems.modules.settings.ColorSetting;
import fun.enoughvisuals.systems.modules.settings.SliderSetting;
import fun.enoughvisuals.utils.render.GlBridge;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

@Register(name = "HitBox Customizer", id = "custom_hitbox", description = "Настраивает отображение хитбоксов сущностей", category = Category.VISUAL)
public class CustomHitbox extends Module {

    private static CustomHitbox INSTANCE;

    public final BooleanSetting playersOnly = add(new BooleanSetting("Только игроки", "players_only", "Рисовать только игроков", false));
    public final ColorSetting hitboxColor = add(new ColorSetting("Цвет хитбокса", "hitbox_color", "Цвет линий хитбокса", 0xFFFFFFFF));
    public final ColorSetting reachColor = add(new ColorSetting("Цвет при наведении", "reach_color", "Цвет, когда цель в радиусе атаки под прицелом", 0xFFFF3030));
    public final SliderSetting outlineThickness = add(new SliderSetting("Толщина обводки", "outline_thickness", "Толщина линий хитбокса", 1.0, 1.0, 6.0, 0.5));
    public final BooleanSetting showLookLine = add(new BooleanSetting("Линия взгляда", "show_look_line", "Показывать направление взгляда существа", true));
    public final BooleanSetting redInReach = add(new BooleanSetting("Подсветка в радиусе", "red_in_reach", "Менять цвет на красный в радиусе удара", false));

    public CustomHitbox() {
        INSTANCE = this;
        reachColor.visibleWhen(redInReach::get);
    }

    public static void renderInWorld(WorldRenderContext context) {
        if (INSTANCE == null || !INSTANCE.isEnabled()) return;
        if (mc.player == null || mc.world == null) return;
        INSTANCE.renderHitboxes(context);
    }

    private void renderHitboxes(WorldRenderContext context) {
        if (context.matrices() == null || mc.gameRenderer.getCamera() == null) return;

        float tickDelta = mc.getRenderTickCounter().getTickProgress(true);
        Vec3d camPos = mc.gameRenderer.getCamera().getCameraPos();
        Matrix4f matrix = context.matrices().peek().getPositionMatrix();

        GlStateManager._enableBlend();
        GlStateManager._blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
        GlStateManager._disableCull();
        GlStateManager._depthMask(false);
        GlStateManager._enableDepthTest();

        float thickness = outlineThickness.get().floatValue();
        double viewDistanceChunks = mc.options.getViewDistance().getValue();
        double maxDist = Math.max(24.0, viewDistanceChunks * 16.0 + 8.0);
        double maxDistSq = maxDist * maxDist;

        Box searchBox = mc.player.getBoundingBox().expand(maxDist + 2.0);
        for (Entity entity : mc.world.getOtherEntities(mc.player, searchBox, this::canConsiderEntity)) {
            Box box = interpolateBox(entity, tickDelta);
            if (camPos.squaredDistanceTo(box.getCenter()) > maxDistSq) continue;

            int color = hitboxColor.get();
            if (redInReach.get() && isCrosshairTarget(entity)) {
                color = reachColor.get();
            }

            drawOutlineBox(matrix, camPos, box, color, thickness);

            if (showLookLine.get()) {
                Vec3d eyePos = new Vec3d(entity.getX(), entity.getStandingEyeHeight() + entity.getY(), entity.getZ());
                Vec3d lookVec = entity.getRotationVec(tickDelta).multiply(2.0);
                drawVector(matrix, camPos, eyePos, lookVec, color, thickness);
            }
        }

        GL11.glLineWidth(1.0f);
        GlStateManager._depthMask(true);
        GlStateManager._enableCull();
        GlStateManager._enableDepthTest();
        GlStateManager._disableBlend();
        GlBridge.resetVanillaGlState();
    }

    private boolean canConsiderEntity(Entity entity) {
        if (entity == null || entity.isRemoved()) return false;
        if (entity == mc.player) return false;
        if (playersOnly.get() && !(entity instanceof PlayerEntity)) return false;

        if (entity instanceof LivingEntity livingEntity && !livingEntity.isAlive()) {
            return false;
        }

        return !entity.isInvisible();
    }

    private boolean isCrosshairTarget(Entity entity) {
        if (mc.crosshairTarget instanceof EntityHitResult ehr && ehr.getEntity() == entity) {
            double reach = 3.0;
            try {
                reach = mc.player.getEntityInteractionRange();
            } catch (Throwable ignored) {}
            return mc.player.getCameraPosVec(1.0f).squaredDistanceTo(ehr.getPos()) <= reach * reach;
        }
        return false;
    }

    private Box interpolateBox(Entity entity, float tickDelta) {
        double x = MathHelper.lerp(tickDelta, entity.lastX, entity.getX());
        double y = MathHelper.lerp(tickDelta, entity.lastY, entity.getY());
        double z = MathHelper.lerp(tickDelta, entity.lastZ, entity.getZ());
        Box box = entity.getBoundingBox();
        double w = box.getLengthX() / 2.0;
        double h = box.getLengthY();
        double d = box.getLengthZ() / 2.0;
        return new Box(x - w, y, z - d, x + w, y + h, z + d);
    }

    private void drawOutlineBox(Matrix4f matrix, Vec3d cam, Box box, int color, float width) {
        float[] c = rgba(color);
        if (c[3] <= 0.002f) return;

        float x1 = (float) (box.minX - cam.x);
        float y1 = (float) (box.minY - cam.y);
        float z1 = (float) (box.minZ - cam.z);
        float x2 = (float) (box.maxX - cam.x);
        float y2 = (float) (box.maxY - cam.y);
        float z2 = (float) (box.maxZ - cam.z);

        GL11.glLineWidth(Math.max(1.0f, width));
        GlBridge.Batch bb = GlBridge.Batch.posColor(GL11.GL_LINES);

        line(bb, matrix, x1, y1, z1, x2, y1, z1, c);
        line(bb, matrix, x2, y1, z1, x2, y1, z2, c);
        line(bb, matrix, x2, y1, z2, x1, y1, z2, c);
        line(bb, matrix, x1, y1, z2, x1, y1, z1, c);

        line(bb, matrix, x1, y2, z1, x2, y2, z1, c);
        line(bb, matrix, x2, y2, z1, x2, y2, z2, c);
        line(bb, matrix, x2, y2, z2, x1, y2, z2, c);
        line(bb, matrix, x1, y2, z2, x1, y2, z1, c);

        line(bb, matrix, x1, y1, z1, x1, y2, z1, c);
        line(bb, matrix, x2, y1, z1, x2, y2, z1, c);
        line(bb, matrix, x2, y1, z2, x2, y2, z2, c);
        line(bb, matrix, x1, y1, z2, x1, y2, z2, c);

        bb.drawWorld();
    }

    private void drawVector(Matrix4f matrix, Vec3d cam, Vec3d start, Vec3d dir, int color, float thickness) {
        float[] c = rgba(color);
        if (c[3] <= 0.002f) return;

        GL11.glLineWidth(Math.max(1.0f, thickness));
        GlBridge.Batch bb = GlBridge.Batch.posColor(GL11.GL_LINES);

        float x1 = (float) (start.x - cam.x);
        float y1 = (float) (start.y - cam.y);
        float z1 = (float) (start.z - cam.z);

        float x2 = (float) (start.x + dir.x - cam.x);
        float y2 = (float) (start.y + dir.y - cam.y);
        float z2 = (float) (start.z + dir.z - cam.z);

        bb.vertex(matrix, x1, y1, z1).color(c[0], c[1], c[2], c[3]);
        bb.vertex(matrix, x2, y2, z2).color(c[0], c[1], c[2], c[3]);

        bb.drawWorld();
    }

    private void line(GlBridge.Batch bb, Matrix4f matrix, float x1, float y1, float z1, float x2, float y2, float z2, float[] c) {
        bb.vertex(matrix, x1, y1, z1).color(c[0], c[1], c[2], c[3]);
        bb.vertex(matrix, x2, y2, z2).color(c[0], c[1], c[2], c[3]);
    }

    private float[] rgba(int color) {
        return new float[]{
                ((color >> 16) & 0xFF) / 255f,
                ((color >> 8) & 0xFF) / 255f,
                (color & 0xFF) / 255f,
                ((color >> 24) & 0xFF) / 255f
        };
    }
}
