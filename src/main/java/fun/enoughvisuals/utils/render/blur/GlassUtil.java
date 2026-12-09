package fun.enoughvisuals.utils.render.blur;

import com.mojang.blaze3d.opengl.GlStateManager;
import fun.enoughvisuals.systems.modules.api.ModuleManager;
import fun.enoughvisuals.systems.modules.modules.client.CustomTheme;
import fun.enoughvisuals.systems.modules.modules.visual.Blur;
import fun.enoughvisuals.utils.render.GlBridge;
import fun.enoughvisuals.utils.render.RenderUtil;
import fun.enoughvisuals.utils.render.StencilUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gui.DrawContext;
import org.joml.Matrix4f;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.FloatBuffer;

public class GlassUtil {

    private static final Logger LOGGER = LoggerFactory.getLogger("blurnishiy");

    private static boolean initialized = false;
    private static boolean initFailed = false;

    private static int kawaseDownProgram = 0;
    private static int kawaseUpProgram = 0;
    private static int glassPanelProgram = 0;

    private static int downProjLoc, downMvLoc, downSamplerLoc, downResLoc, downOffsetLoc;
    private static int upProjLoc, upMvLoc, upSamplerLoc, upResLoc, upOffsetLoc;
    private static int panelProjLoc, panelMvLoc, panelSamplerLoc, panelSizeLoc, panelRadiusLoc,
            panelTintLoc, panelBlurAlphaLoc, panelExpLoc;

    private static int quadVao = 0;
    private static int quadVbo = 0;
    private static final FloatBuffer QUAD_BUF = BufferUtils.createFloatBuffer(6 * 9);
    private static final Matrix4f IDENTITY = new Matrix4f();

    private static GlBridge.GlFbo[] fboChain = null;

    private static int resultTexture = 0;
    private static boolean frameReady = false;

    public static float BLUR_OFFSET = 1.0f;
    public static int CHAIN_LENGTH = 2;

    private static int lastWidth = 0;
    private static int lastHeight = 0;
    private static int lastChainLength = 0;

    private static void init() {
        if (initialized || initFailed) return;

        try {
            kawaseDownProgram = GlBridge.compileProgram(
                    "/assets/enough/shaders/core/blur/kawase_down.vsh",
                    "/assets/enough/shaders/core/blur/kawase_down.fsh",
                    "Position", "UV0", "Color");
            kawaseUpProgram = GlBridge.compileProgram(
                    "/assets/enough/shaders/core/blur/kawase_up.vsh",
                    "/assets/enough/shaders/core/blur/kawase_up.fsh",
                    "Position", "UV0", "Color");
            glassPanelProgram = GlBridge.compileProgram(
                    "/assets/enough/shaders/core/blur/glass_panel.vsh",
                    "/assets/enough/shaders/core/blur/glass_panel.fsh",
                    "Position", "UV0", "Color");

            downProjLoc = GL20.glGetUniformLocation(kawaseDownProgram, "ProjMat");
            downMvLoc = GL20.glGetUniformLocation(kawaseDownProgram, "ModelViewMat");
            downSamplerLoc = GL20.glGetUniformLocation(kawaseDownProgram, "Sampler0");
            downResLoc = GL20.glGetUniformLocation(kawaseDownProgram, "Resolution");
            downOffsetLoc = GL20.glGetUniformLocation(kawaseDownProgram, "Offset");

            upProjLoc = GL20.glGetUniformLocation(kawaseUpProgram, "ProjMat");
            upMvLoc = GL20.glGetUniformLocation(kawaseUpProgram, "ModelViewMat");
            upSamplerLoc = GL20.glGetUniformLocation(kawaseUpProgram, "Sampler0");
            upResLoc = GL20.glGetUniformLocation(kawaseUpProgram, "Resolution");
            upOffsetLoc = GL20.glGetUniformLocation(kawaseUpProgram, "Offset");

            panelProjLoc = GL20.glGetUniformLocation(glassPanelProgram, "ProjMat");
            panelMvLoc = GL20.glGetUniformLocation(glassPanelProgram, "ModelViewMat");
            panelSamplerLoc = GL20.glGetUniformLocation(glassPanelProgram, "Sampler0");
            panelSizeLoc = GL20.glGetUniformLocation(glassPanelProgram, "PanelSize");
            panelRadiusLoc = GL20.glGetUniformLocation(glassPanelProgram, "Radius");
            panelTintLoc = GL20.glGetUniformLocation(glassPanelProgram, "TintColor");
            panelBlurAlphaLoc = GL20.glGetUniformLocation(glassPanelProgram, "BlurAlpha");
            panelExpLoc = GL20.glGetUniformLocation(glassPanelProgram, "SquircleExponent");

            quadVao = GL30.glGenVertexArrays();
            quadVbo = GL15.glGenBuffers();
            GlStateManager._glBindVertexArray(quadVao);
            GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, quadVbo);
            GL15.glBufferData(GL15.GL_ARRAY_BUFFER, 6L * 9L * Float.BYTES, GL15.GL_STREAM_DRAW);
            int stride = 9 * Float.BYTES;
            GL20.glEnableVertexAttribArray(0);
            GL20.glVertexAttribPointer(0, 3, GL11.GL_FLOAT, false, stride, 0L);
            GL20.glEnableVertexAttribArray(1);
            GL20.glVertexAttribPointer(1, 2, GL11.GL_FLOAT, false, stride, 3L * Float.BYTES);
            GL20.glEnableVertexAttribArray(2);
            GL20.glVertexAttribPointer(2, 4, GL11.GL_FLOAT, false, stride, 5L * Float.BYTES);
            GlBridge.resetVanillaGlState();

            initialized = true;
        } catch (Exception e) {
            LOGGER.error("failed to init blur", e);
            initFailed = true;
        }
    }

    public static boolean isReady() {
        return initialized && frameReady;
    }

    public static int getResultTexture() {
        return resultTexture;
    }

    public static void skipFrame() {
        frameReady = false;
    }

    public static void beginFrame() {
        if (CustomTheme.blurDisabled() || BLUR_OFFSET <= 0.01f) {
            frameReady = false;
            cleanup();
            return;
        }

        if (!initialized) init();
        if (!initialized) return;

        try {
            GlBridge.flushGui();
            MinecraftClient mc = MinecraftClient.getInstance();
            Framebuffer mainFbo = mc.getFramebuffer();
            if (mainFbo == null) return;

            int w = mainFbo.textureWidth;
            int h = mainFbo.textureHeight;
            if (w <= 0 || h <= 0) return;

            int screenTex = GlBridge.colorTexId(mainFbo);
            if (screenTex <= 0) {
                frameReady = false;
                return;
            }

            ensureFBOs(w, h);

            boolean wasDepthTest = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
            boolean wasBlend = GL11.glIsEnabled(GL11.GL_BLEND);
            boolean wasScissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);

            GlStateManager._disableDepthTest();
            GlStateManager._disableBlend();
            GlStateManager._disableScissorTest();
            GlStateManager._disableCull();
            GlStateManager._colorMask(true, true, true, true);

            Matrix4f proj = GlBridge.guiProjectionMatrix();
            int scaledWidth = mc.getWindow().getScaledWidth();
            int scaledHeight = mc.getWindow().getScaledHeight();

            int sourceTexture = screenTex;
            int sourceWidth = w;
            int sourceHeight = h;
            int passes = Math.max(1, CHAIN_LENGTH);

            for (int i = 0; i < passes; i++) {
                fboChain[0].bind();
                GlStateManager._glUseProgram(kawaseDownProgram);
                GlBridge.uploadMatrix4f(downProjLoc, proj);
                GlBridge.uploadMatrix4f(downMvLoc, IDENTITY);
                GL20.glUniform1i(downSamplerLoc, 0);
                GL20.glUniform2f(downResLoc, 1.0f / sourceWidth, 1.0f / sourceHeight);
                GL20.glUniform1f(downOffsetLoc, BLUR_OFFSET);
                GlBridge.bindTexture2D(0, sourceTexture);
                drawQuadImmediate(0f, 0f, scaledWidth, scaledHeight, 0f, 1f, 1f, 0f, false);

                fboChain[1].bind();
                GlStateManager._glUseProgram(kawaseUpProgram);
                GlBridge.uploadMatrix4f(upProjLoc, proj);
                GlBridge.uploadMatrix4f(upMvLoc, IDENTITY);
                GL20.glUniform1i(upSamplerLoc, 0);
                GL20.glUniform2f(upResLoc, 1.0f / fboChain[0].width(), 1.0f / fboChain[0].height());
                GL20.glUniform1f(upOffsetLoc, BLUR_OFFSET);
                GlBridge.bindTexture2D(0, fboChain[0].colorTexId());
                drawQuadImmediate(0f, 0f, scaledWidth, scaledHeight, 0f, 1f, 1f, 0f, false);

                sourceTexture = fboChain[1].colorTexId();
                sourceWidth = fboChain[1].width();
                sourceHeight = fboChain[1].height();
            }

            resultTexture = fboChain[1].colorTexId();
            frameReady = true;

            GlBridge.bindMainFramebuffer();
            if (wasDepthTest) GlStateManager._enableDepthTest();
            else GlStateManager._disableDepthTest();
            if (wasBlend) GlStateManager._enableBlend();
            else GlStateManager._disableBlend();
            if (wasScissor) StencilUtil.reapplyScissor();
            GlBridge.resetVanillaGlState();
        } catch (Exception e) {
            LOGGER.error("beginFrame() failed", e);
            frameReady = false;
            initFailed = true;
            initialized = false;
            cleanup();
        }
    }

    public static void drawBlurPanel(DrawContext ctx, float x, float y, float w, float h, float radius) {
        drawBlurPanel(ctx, x, y, w, h, radius, 1f);
    }

    public static void drawBlurPanel(DrawContext ctx, float x, float y, float w, float h,
                                     float radius, float blurAlpha) {
        drawGlassPanel(ctx, x, y, w, h, radius, 0x000000, 0f, blurAlpha);
    }

    public static void drawScreenBackgroundBlur(DrawContext ctx, float width, float height) {
        if (width <= 0f || height <= 0f) return;

        if (Blur.isActiveForGameMenus()) {
            drawScreenBackgroundBlur(ctx, width, height, Blur.blurStrength(), Blur.dimAlpha(), 1f);
            return;
        }

        float blurOffset = screenBackgroundBlurLevel();
        float tintAlpha = 0.12f * CustomTheme.clickGuiOpacity();
        drawScreenBackgroundBlur(ctx, width, height, blurOffset, tintAlpha, 1f);
    }

    public static void drawScreenBackgroundBlur(DrawContext ctx, float width, float height,
                                                float blurOffset, float dimAlpha, float blurAlpha) {
        if (width <= 0f || height <= 0f) return;

        float clampedBlurAlpha = Math.max(0f, Math.min(1f, blurAlpha));
        float clampedDim = Math.max(0f, Math.min(1f, dimAlpha));
        boolean blurEnabled = !CustomTheme.blurDisabled() && blurOffset > 0.01f && clampedBlurAlpha > 0.005f;
        BLUR_OFFSET = Math.max(0.1f, blurOffset);

        if (blurEnabled) {
            beginFrame();
        } else {
            skipFrame();
        }

        drawGlassPanel(ctx, 0f, 0f, width, height, 0f,
                0x000000, clampedDim, blurEnabled ? clampedBlurAlpha : 0f);
    }

    private static float screenBackgroundBlurLevel() {
        CustomTheme theme = ModuleManager.getInstance().get(CustomTheme.class);
        if (theme == null || !theme.isEnabled()) {
            return 1.25f;
        }
        return CustomTheme.clickGuiBlurLevel();
    }

    public static void drawGlassPanel(DrawContext ctx, float x, float y, float w, float h,
                                      float radius, int tintColor, float tintAlpha) {
        drawGlassPanel(ctx, x, y, w, h, radius, tintColor, tintAlpha, 1f);
    }

    public static void drawGlassPanel(DrawContext ctx, float x, float y, float w, float h,
                                      float radius, int tintColor, float tintAlpha, float blurAlpha) {
        float blur = Math.max(0f, Math.min(1f, blurAlpha));
        if (blur <= 0.001f && tintAlpha <= 0.001f) return;

        if (CustomTheme.blurDisabled()) {
            drawStaticPanel(ctx, x, y, w, h, radius, tintColor, tintAlpha, blur);
            return;
        }

        if (!frameReady || resultTexture == 0) {
            drawFallbackPanel(ctx, x, y, w, h, radius, tintColor, tintAlpha, blur);
            return;
        }

        MinecraftClient mc = MinecraftClient.getInstance();
        float guiScale = (float) mc.getWindow().getScaleFactor();
        float texW = Math.max(1f, lastWidth);
        float texH = Math.max(1f, lastHeight);

        Matrix4f mat = GlBridge.matrix3x2To4f(ctx != null ? ctx.getMatrices() : null);
        float x1 = x + w;
        float y1 = y + h;
        float p0x = mat.m00() * x + mat.m10() * y + mat.m30();
        float p0y = mat.m01() * x + mat.m11() * y + mat.m31();
        float p1x = mat.m00() * x1 + mat.m10() * y + mat.m30();
        float p1y = mat.m01() * x1 + mat.m11() * y + mat.m31();
        float p2x = mat.m00() * x1 + mat.m10() * y1 + mat.m30();
        float p2y = mat.m01() * x1 + mat.m11() * y1 + mat.m31();
        float p3x = mat.m00() * x + mat.m10() * y1 + mat.m30();
        float p3y = mat.m01() * x + mat.m11() * y1 + mat.m31();
        float minX = Math.min(Math.min(p0x, p1x), Math.min(p2x, p3x));
        float minY = Math.min(Math.min(p0y, p1y), Math.min(p2y, p3y));
        float maxX = Math.max(Math.max(p0x, p1x), Math.max(p2x, p3x));
        float maxY = Math.max(Math.max(p0y, p1y), Math.max(p2y, p3y));
        float px = minX * guiScale;
        float py = minY * guiScale;
        float pw = (maxX - minX) * guiScale;
        float ph = (maxY - minY) * guiScale;

        float u0 = px / texW;
        float u1 = (px + pw) / texW;
        float v0 = 1.0f - py / texH;
        float v1 = 1.0f - (py + ph) / texH;

        GlStateManager._enableBlend();
        GlStateManager._blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA,
                GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GlStateManager._disableDepthTest();
        GlStateManager._disableCull();

        if (radius > 0.5f && glassPanelProgram != 0) {
            if (blur > 0.001f) {
                GlBridge.flushGui();
                GlBridge.bindMainFramebuffer();
                GlStateManager._glUseProgram(glassPanelProgram);
                GlBridge.uploadMatrix4f(panelProjLoc, GlBridge.guiProjectionMatrix());
                GlBridge.uploadMatrix4f(panelMvLoc, mat);
                GL20.glUniform1i(panelSamplerLoc, 0);
                GL20.glUniform2f(panelSizeLoc, w, h);
                GL20.glUniform1f(panelRadiusLoc, radius);
                GL20.glUniform1f(panelBlurAlphaLoc, blur);
                GL20.glUniform1f(panelExpLoc, RenderUtil.squircleExponent());
                float cr = ((tintColor >> 16) & 0xFF) / 255f;
                float cg = ((tintColor >> 8) & 0xFF) / 255f;
                float cb = (tintColor & 0xFF) / 255f;
                GL20.glUniform4f(panelTintLoc, cr, cg, cb, tintAlpha);

                GlBridge.bindTexture2D(0, resultTexture);
                drawQuadImmediate(x, y, w, h, u0, v0, u1, v1, true);
                GlBridge.resetVanillaGlState();
            }
            if (tintAlpha > 0.001f) {
                RenderUtil.drawRoundedRect(ctx, x, y, w, h, radius,
                        RenderUtil.withAlpha(tintColor, tintAlpha));
            }
            restoreOverlayState();
            return;
        }

        if (blur > 0.001f) {
            GlBridge.Batch.posTexColor(GlBridge.Batch.MODE_QUADS)
                    .vertex(mat, x, y, 0f, u0, v0, 1f, 1f, 1f, blur)
                    .vertex(mat, x, y + h, 0f, u0, v1, 1f, 1f, 1f, blur)
                    .vertex(mat, x + w, y + h, 0f, u1, v1, 1f, 1f, 1f, blur)
                    .vertex(mat, x + w, y, 0f, u1, v0, 1f, 1f, 1f, blur)
                    .drawGui(resultTexture);
        }
        if (tintAlpha > 0.001f) {
            RenderUtil.drawRect(ctx, x, y, w, h, RenderUtil.withAlpha(tintColor, tintAlpha));
        }
        restoreOverlayState();
    }

    public static void drawGlassRingSector(DrawContext ctx, float cx, float cy,
                                           float innerRadius, float outerRadius,
                                           float startAngle, float endAngle,
                                           int tintColor, float tintAlpha, float blurAlpha) {
        float blur = Math.max(0f, Math.min(1f, blurAlpha));
        float tint = Math.max(0f, Math.min(1f, tintAlpha));
        if (outerRadius <= innerRadius || endAngle <= startAngle || (blur <= 0.001f && tint <= 0.001f)) {
            return;
        }

        if (!CustomTheme.blurDisabled() && frameReady && resultTexture != 0 && blur > 0.001f) {
            Matrix4f matrix = GlBridge.matrix3x2To4f(ctx != null ? ctx.getMatrices() : null);
            int segments = Math.max(8, (int) Math.ceil((endAngle - startAngle) * outerRadius / 90f));
            MinecraftClient mc = MinecraftClient.getInstance();
            float guiScale = (float) mc.getWindow().getScaleFactor();
            float uvScaleX = guiScale / Math.max(1f, lastWidth);
            float uvScaleY = guiScale / Math.max(1f, lastHeight);

            GlStateManager._enableBlend();
            GlStateManager._blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA,
                    GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);

            GlBridge.Batch batch = GlBridge.Batch.posTexColor(GlBridge.Batch.MODE_TRIANGLES);
            for (int i = 0; i < segments; i++) {
                float a0 = (float) Math.toRadians(startAngle + (endAngle - startAngle) * i / segments);
                float a1 = (float) Math.toRadians(startAngle + (endAngle - startAngle) * (i + 1) / segments);
                float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
                float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
                float ix0 = cx + c0 * innerRadius, iy0 = cy + s0 * innerRadius;
                float ox0 = cx + c0 * outerRadius, oy0 = cy + s0 * outerRadius;
                float ix1 = cx + c1 * innerRadius, iy1 = cy + s1 * innerRadius;
                float ox1 = cx + c1 * outerRadius, oy1 = cy + s1 * outerRadius;
                addScreenSampledVertex(batch, matrix, ix0, iy0, blur, uvScaleX, uvScaleY);
                addScreenSampledVertex(batch, matrix, ox0, oy0, blur, uvScaleX, uvScaleY);
                addScreenSampledVertex(batch, matrix, ox1, oy1, blur, uvScaleX, uvScaleY);
                addScreenSampledVertex(batch, matrix, ix0, iy0, blur, uvScaleX, uvScaleY);
                addScreenSampledVertex(batch, matrix, ox1, oy1, blur, uvScaleX, uvScaleY);
                addScreenSampledVertex(batch, matrix, ix1, iy1, blur, uvScaleX, uvScaleY);
            }
            batch.drawGui(resultTexture);
        }

        if (tint > 0.001f) {
            RenderUtil.drawRingSector(ctx, cx, cy, innerRadius, outerRadius,
                    startAngle, endAngle, RenderUtil.withAlpha(tintColor, tint));
        }
        restoreOverlayState();
    }

    public static void drawGlassCircle(DrawContext ctx, float cx, float cy, float radius,
                                       int tintColor, float tintAlpha, float blurAlpha) {
        float blur = Math.max(0f, Math.min(1f, blurAlpha));
        float tint = Math.max(0f, Math.min(1f, tintAlpha));
        if (radius <= 0f || (blur <= 0.001f && tint <= 0.001f)) return;

        if (!CustomTheme.blurDisabled() && frameReady && resultTexture != 0 && blur > 0.001f) {
            Matrix4f matrix = GlBridge.matrix3x2To4f(ctx != null ? ctx.getMatrices() : null);
            int segments = Math.max(32, (int) Math.ceil(radius * 1.25f));
            MinecraftClient mc = MinecraftClient.getInstance();
            float guiScale = (float) mc.getWindow().getScaleFactor();
            float uvScaleX = guiScale / Math.max(1f, lastWidth);
            float uvScaleY = guiScale / Math.max(1f, lastHeight);

            GlStateManager._enableBlend();
            GlStateManager._blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA,
                    GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);

            GlBridge.Batch batch = GlBridge.Batch.posTexColor(GlBridge.Batch.MODE_TRIANGLE_FAN);
            addScreenSampledVertex(batch, matrix, cx, cy, blur, uvScaleX, uvScaleY);
            for (int i = 0; i <= segments; i++) {
                float angle = (float) (Math.PI * 2.0 * i / segments);
                addScreenSampledVertex(batch, matrix,
                        cx + (float) Math.cos(angle) * radius,
                        cy + (float) Math.sin(angle) * radius, blur, uvScaleX, uvScaleY);
            }
            batch.drawGui(resultTexture);
        }

        if (tint > 0.001f) {
            RenderUtil.drawCrispCircle(ctx, cx, cy, radius, RenderUtil.withAlpha(tintColor, tint));
        }
        restoreOverlayState();
    }

    private static void addScreenSampledVertex(GlBridge.Batch batch, Matrix4f matrix,
                                               float x, float y, float alpha,
                                               float uvScaleX, float uvScaleY) {
        float screenX = matrix.m00() * x + matrix.m10() * y + matrix.m30();
        float screenY = matrix.m01() * x + matrix.m11() * y + matrix.m31();
        float u = screenX * uvScaleX;
        float v = 1f - screenY * uvScaleY;
        batch.vertex(matrix, x, y, 0f, u, v, 1f, 1f, 1f, alpha);
    }

    private static void restoreOverlayState() {
        GlStateManager._enableBlend();
        GlStateManager._blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA,
                GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
    }

    private static void drawFallbackPanel(DrawContext ctx, float x, float y, float w, float h,
                                          float radius, int tintColor, float tintAlpha, float blurAlpha) {
        float adjustedAlpha = Math.min(1f, (tintAlpha + 0.15f) * blurAlpha);
        if (adjustedAlpha <= 0.001f) return;
        RenderUtil.drawRoundedRect(ctx, x, y, w, h, radius, RenderUtil.withAlpha(tintColor, adjustedAlpha));
    }

    private static void drawStaticPanel(DrawContext ctx, float x, float y, float w, float h,
                                        float radius, int tintColor, float tintAlpha, float blurAlpha) {
        float alpha = tintAlpha > 0.001f ? tintAlpha : Math.min(0.18f, blurAlpha * 0.14f);
        if (alpha <= 0.001f) return;
        RenderUtil.drawRoundedRect(ctx, x, y, w, h, radius, RenderUtil.withAlpha(tintColor, alpha));
    }

    private static void drawQuadImmediate(float x, float y, float w, float h,
                                          float u0, float v0, float u1, float v1,
                                          boolean encodeLocalCoord) {
        float r00 = encodeLocalCoord ? 0f : 1f, g00 = encodeLocalCoord ? 0f : 1f;
        float r01 = encodeLocalCoord ? 0f : 1f, g01 = 1f;
        float r11 = 1f, g11 = 1f;
        float r10 = 1f, g10 = encodeLocalCoord ? 0f : 1f;

        QUAD_BUF.clear();
        // Triangle 1: (0,0), (0,1), (1,1)
        QUAD_BUF.put(x).put(y).put(0f).put(u0).put(v0).put(r00).put(g00).put(1f).put(1f);
        QUAD_BUF.put(x).put(y + h).put(0f).put(u0).put(v1).put(r01).put(g01).put(1f).put(1f);
        QUAD_BUF.put(x + w).put(y + h).put(0f).put(u1).put(v1).put(r11).put(g11).put(1f).put(1f);
        // Triangle 2: (0,0), (1,1), (1,0)
        QUAD_BUF.put(x).put(y).put(0f).put(u0).put(v0).put(r00).put(g00).put(1f).put(1f);
        QUAD_BUF.put(x + w).put(y + h).put(0f).put(u1).put(v1).put(r11).put(g11).put(1f).put(1f);
        QUAD_BUF.put(x + w).put(y).put(0f).put(u1).put(v0).put(r10).put(g10).put(1f).put(1f);
        QUAD_BUF.flip();

        GlStateManager._glBindVertexArray(quadVao);
        GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, quadVbo);
        GL15.glBufferSubData(GL15.GL_ARRAY_BUFFER, 0L, QUAD_BUF);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 6);
    }

    private static void ensureFBOs(int w, int h) {
        if (lastWidth == w && lastHeight == h
                && lastChainLength == CHAIN_LENGTH && fboChain != null) return;

        cleanup();
        lastWidth = w;
        lastHeight = h;
        lastChainLength = CHAIN_LENGTH;

        fboChain = new GlBridge.GlFbo[2];
        int fbW = Math.max(1, w / 2);
        int fbH = Math.max(1, h / 2);
        for (int i = 0; i < fboChain.length; i++) {
            fboChain[i] = new GlBridge.GlFbo(fbW, fbH, false, GL11.GL_LINEAR);
        }
    }

    public static void cleanup() {
        if (fboChain != null) {
            for (GlBridge.GlFbo fbo : fboChain) {
                if (fbo != null) fbo.delete();
            }
            fboChain = null;
        }
        resultTexture = 0;
        frameReady = false;
        lastWidth = 0;
        lastHeight = 0;
        lastChainLength = 0;
    }
}
