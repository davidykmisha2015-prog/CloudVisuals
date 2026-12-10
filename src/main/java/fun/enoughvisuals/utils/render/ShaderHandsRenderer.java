package fun.enoughvisuals.utils.render;

import com.mojang.blaze3d.opengl.GlStateManager;
import fun.enoughvisuals.systems.modules.modules.client.CustomTheme;
import fun.enoughvisuals.systems.modules.modules.visual.ShaderHands;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.Perspective;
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

public final class ShaderHandsRenderer {
    private static final Logger LOGGER = LoggerFactory.getLogger("EnoughVisuals/ShaderHands");
    private static final boolean FRAMEBUFFER_PASS_ENABLED = true;

    private static int handProgram;
    private static int glassBlurProgram;
    private static boolean shadersFailed;

    private static int handProjLoc, handMvLoc, handSampler0, handSampler1, handSampler2;
    private static int handBlurRadius, handThreshold, handTintColor, handGlassColor, handMode;
    private static int handGlassBlur, handGlassZoom, handGlowStrength, handUseItemColor, handTime;
    private static int handWebOpacity, handWebGlow;

    private static int blurProjLoc, blurMvLoc, blurSampler0, blurTexelSize, blurDirection, blurRadiusLoc;

    private static int quadVao;
    private static int quadVbo;
    private static final FloatBuffer QUAD_BUF = BufferUtils.createFloatBuffer(6 * 7);
    private static final Matrix4f IDENTITY = new Matrix4f();

    private static GlBridge.GlFbo beforeHands;
    private static GlBridge.GlFbo afterHands;
    private static GlBridge.GlFbo glassBlurHorizontal;
    private static GlBridge.GlFbo glassBlurVertical;
    private static int width;
    private static int height;
    private static boolean beforeCaptured;
    private static boolean afterCaptured;
    private static long lastGlassBlurMs;
    private static float lastGlassBlurRadius = -1.0f;
    private static int cachedGlassBlurTexture;
    private static final long GLASS_BLUR_INTERVAL_MS = 16L;

    private ShaderHandsRenderer() {
    }

    private static boolean ensureShaders() {
        if (handProgram != 0 && glassBlurProgram != 0) return true;
        if (shadersFailed) return false;
        try {
            handProgram = GlBridge.compileProgram(
                    "/assets/enough/shaders/core/hand_blur.vsh",
                    "/assets/enough/shaders/core/hand_blur.fsh",
                    "Position", "Color");
            glassBlurProgram = GlBridge.compileProgram(
                    "/assets/enough/shaders/core/hand_blur.vsh",
                    "/assets/enough/shaders/core/hand_glass_blur.fsh",
                    "Position", "Color");

            handProjLoc = GL20.glGetUniformLocation(handProgram, "ProjMat");
            handMvLoc = GL20.glGetUniformLocation(handProgram, "ModelViewMat");
            handSampler0 = GL20.glGetUniformLocation(handProgram, "Sampler0");
            handSampler1 = GL20.glGetUniformLocation(handProgram, "Sampler1");
            handSampler2 = GL20.glGetUniformLocation(handProgram, "Sampler2");
            handBlurRadius = GL20.glGetUniformLocation(handProgram, "BlurRadius");
            handThreshold = GL20.glGetUniformLocation(handProgram, "Threshold");
            handTintColor = GL20.glGetUniformLocation(handProgram, "TintColor");
            handGlassColor = GL20.glGetUniformLocation(handProgram, "GlassColor");
            handMode = GL20.glGetUniformLocation(handProgram, "Mode");
            handGlassBlur = GL20.glGetUniformLocation(handProgram, "GlassBlur");
            handGlassZoom = GL20.glGetUniformLocation(handProgram, "GlassZoom");
            handGlowStrength = GL20.glGetUniformLocation(handProgram, "GlowStrength");
            handUseItemColor = GL20.glGetUniformLocation(handProgram, "UseItemColor");
            handTime = GL20.glGetUniformLocation(handProgram, "Time");
            handWebOpacity = GL20.glGetUniformLocation(handProgram, "WebOpacity");
            handWebGlow = GL20.glGetUniformLocation(handProgram, "WebGlow");

            blurProjLoc = GL20.glGetUniformLocation(glassBlurProgram, "ProjMat");
            blurMvLoc = GL20.glGetUniformLocation(glassBlurProgram, "ModelViewMat");
            blurSampler0 = GL20.glGetUniformLocation(glassBlurProgram, "Sampler0");
            blurTexelSize = GL20.glGetUniformLocation(glassBlurProgram, "TexelSize");
            blurDirection = GL20.glGetUniformLocation(glassBlurProgram, "Direction");
            blurRadiusLoc = GL20.glGetUniformLocation(glassBlurProgram, "Radius");

            quadVao = GL30.glGenVertexArrays();
            quadVbo = GL15.glGenBuffers();
            GlStateManager._glBindVertexArray(quadVao);
            GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, quadVbo);
            GL15.glBufferData(GL15.GL_ARRAY_BUFFER, 6L * 7L * Float.BYTES, GL15.GL_STREAM_DRAW);
            int stride = 7 * Float.BYTES;
            GL20.glEnableVertexAttribArray(0);
            GL20.glVertexAttribPointer(0, 3, GL11.GL_FLOAT, false, stride, 0L);
            GL20.glEnableVertexAttribArray(1);
            GL20.glVertexAttribPointer(1, 4, GL11.GL_FLOAT, false, stride, 3L * Float.BYTES);
            GlBridge.resetVanillaGlState();
            return true;
        } catch (Exception e) {
            LOGGER.error("ShaderHands init failed", e);
            shadersFailed = true;
            return false;
        }
    }

    public static void beginHudFrame() {
        beforeCaptured = false;
        afterCaptured = false;
        if (!handEffectsActive() && (beforeHands != null || glassBlurHorizontal != null)) {
            reset();
        }
    }

    public static void captureBeforeHands() {
        if (!FRAMEBUFFER_PASS_ENABLED) return;
        if (!handEffectsActive() || beforeCaptured || !isFirstPersonReady()) return;

        Framebuffer main = MinecraftClient.getInstance().getFramebuffer();
        if (prepare(main)) {
            int mainId = GlBridge.framebufferId(main);
            if (mainId > 0) {
                beforeHands.blitFrom(mainId, main.textureWidth, main.textureHeight);
                beforeCaptured = true;
            }
        }
    }

    public static void captureAfterHands() {
        if (!FRAMEBUFFER_PASS_ENABLED) return;
        if (!handEffectsActive() || !beforeCaptured || !isFirstPersonReady()) return;

        Framebuffer main = MinecraftClient.getInstance().getFramebuffer();
        if (prepare(main)) {
            int mainId = GlBridge.framebufferId(main);
            if (mainId > 0) {
                afterHands.blitFrom(mainId, main.textureWidth, main.textureHeight);
                afterCaptured = true;
            }
        }
    }

    public static void render(DrawContext context) {
        renderDirect();
    }

    public static void renderDirect() {
        if (!FRAMEBUFFER_PASS_ENABLED) {
            reset();
            return;
        }
        ShaderHands module = ShaderHands.active();
        if (module == null || !beforeCaptured || !afterCaptured || beforeHands == null || afterHands == null) {
            return;
        }
        if (!isFirstPersonReady() || !ensureShaders()) {
            return;
        }

        MinecraftClient mc = MinecraftClient.getInstance();
        int screenWidth = mc.getWindow().getScaledWidth();
        int screenHeight = mc.getWindow().getScaledHeight();
        Matrix4f ortho = GlBridge.guiProjectionMatrix();

        renderShaderHands(ortho, screenWidth, screenHeight, module);

        GlStateManager._depthMask(true);
        GlStateManager._enableDepthTest();
        GlStateManager._enableCull();
        GlStateManager._blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA,
                GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GlStateManager._disableBlend();
        GlBridge.bindMainFramebuffer();
        GlBridge.resetVanillaGlState();
        beginHudFrame();
    }

    private static void renderShaderHands(Matrix4f proj, int screenWidth, int screenHeight, ShaderHands module) {
        int blurredBackground = module.isGlassMode()
                ? renderGlassBackgroundBlur(proj, screenWidth, screenHeight, module.glassBlur.get().floatValue())
                : beforeHands.colorTexId();

        int color = module.color.get();
        float r = ((color >> 16) & 0xFF) / 255.0f;
        float g = ((color >> 8) & 0xFF) / 255.0f;
        float b = (color & 0xFF) / 255.0f;
        int glassColor = module.glassColor.get();
        float glassR = ((glassColor >> 16) & 0xFF) / 255.0f;
        float glassG = ((glassColor >> 8) & 0xFF) / 255.0f;
        float glassB = (glassColor & 0xFF) / 255.0f;
        float glassA = Math.min(0.65f, ((glassColor >> 24) & 0xFF) / 255.0f);
        float glowStrength = Math.min(1.0f, Math.max(0.0f, module.glowStrength.get().floatValue()));

        GlBridge.bindMainFramebuffer();
        GlStateManager._enableBlend();
        GlStateManager._blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA,
                GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GlStateManager._disableCull();
        GlStateManager._disableDepthTest();
        GlStateManager._depthMask(false);

        GlStateManager._glUseProgram(handProgram);
        GlBridge.uploadMatrix4f(handProjLoc, proj);
        GlBridge.uploadMatrix4f(handMvLoc, IDENTITY);

        GlBridge.bindTexture2D(0, afterHands.colorTexId());
        GL20.glUniform1i(handSampler0, 0);

        GlBridge.bindTexture2D(1, blurredBackground);
        GL20.glUniform1i(handSampler1, 1);

        GlBridge.bindTexture2D(2, beforeHands.colorTexId());
        GL20.glUniform1i(handSampler2, 2);

        GL20.glUniform1f(handBlurRadius, ShaderHands.RADIUS);
        GL20.glUniform1f(handThreshold, ShaderHands.THRESHOLD);
        GL20.glUniform4f(handTintColor, r, g, b, 1.0f);
        GL20.glUniform4f(handGlassColor, glassR, glassG, glassB, glassA);
        GL20.glUniform1i(handMode, module.modeIndex());
        GL20.glUniform1f(handGlassBlur, module.glassBlur.get().floatValue());
        GL20.glUniform1f(handGlassZoom, module.glassZoom.get().floatValue());
        GL20.glUniform1f(handGlowStrength, glowStrength);
        GL20.glUniform1i(handUseItemColor, module.itemColor.get() ? 1 : 0);
        GL20.glUniform1f(handTime, (System.currentTimeMillis() % 100_000L) / 1000.0f);
        GL20.glUniform1f(handWebOpacity, module.webOpacity.get().floatValue());
        GL20.glUniform1f(handWebGlow, module.webGlow.get().floatValue());

        drawFullscreenQuad(screenWidth, screenHeight);
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
    }

    private static int renderGlassBackgroundBlur(Matrix4f proj, int screenWidth, int screenHeight, float radius) {
        if (CustomTheme.blurDisabled() || radius < 0.01f || !ensureGlassBlurFbos()) {
            return beforeHands.colorTexId();
        }

        long now = System.currentTimeMillis();
        if (cachedGlassBlurTexture != 0
                && Math.abs(lastGlassBlurRadius - radius) < 0.01f
                && now - lastGlassBlurMs < GLASS_BLUR_INTERVAL_MS) {
            return cachedGlassBlurTexture;
        }

        GlStateManager._disableBlend();
        GlStateManager._disableDepthTest();
        GlStateManager._depthMask(false);
        GlStateManager._disableCull();

        GlStateManager._glUseProgram(glassBlurProgram);
        GlBridge.uploadMatrix4f(blurProjLoc, proj);
        GlBridge.uploadMatrix4f(blurMvLoc, IDENTITY);
        GL20.glUniform1i(blurSampler0, 0);

        float halfTexelX = 1.0f / glassBlurHorizontal.width();
        float halfTexelY = 1.0f / glassBlurHorizontal.height();
        float halfRadius = radius * 0.5f;

        glassBlurHorizontal.bind();
        GL20.glUniform2f(blurTexelSize, halfTexelX, halfTexelY);
        GL20.glUniform2f(blurDirection, 1.0f, 0.0f);
        GL20.glUniform1f(blurRadiusLoc, halfRadius);
        GlBridge.bindTexture2D(0, beforeHands.colorTexId());
        drawFullscreenQuad(screenWidth, screenHeight);

        glassBlurVertical.bind();
        GL20.glUniform2f(blurTexelSize, halfTexelX, halfTexelY);
        GL20.glUniform2f(blurDirection, 0.0f, 1.0f);
        GL20.glUniform1f(blurRadiusLoc, halfRadius);
        GlBridge.bindTexture2D(0, glassBlurHorizontal.colorTexId());
        drawFullscreenQuad(screenWidth, screenHeight);

        GlBridge.bindMainFramebuffer();
        cachedGlassBlurTexture = glassBlurVertical.colorTexId();
        lastGlassBlurRadius = radius;
        lastGlassBlurMs = now;
        return cachedGlassBlurTexture;
    }

    private static void drawFullscreenQuad(int screenWidth, int screenHeight) {
        QUAD_BUF.clear();
        // Triangle 1
        QUAD_BUF.put(0f).put(screenHeight).put(0f).put(1f).put(1f).put(1f).put(1f);
        QUAD_BUF.put(0f).put(0f).put(0f).put(1f).put(1f).put(1f).put(1f);
        QUAD_BUF.put(screenWidth).put(0f).put(0f).put(1f).put(1f).put(1f).put(1f);
        // Triangle 2
        QUAD_BUF.put(0f).put(screenHeight).put(0f).put(1f).put(1f).put(1f).put(1f);
        QUAD_BUF.put(screenWidth).put(0f).put(0f).put(1f).put(1f).put(1f).put(1f);
        QUAD_BUF.put(screenWidth).put(screenHeight).put(0f).put(1f).put(1f).put(1f).put(1f);
        QUAD_BUF.flip();

        GlStateManager._glBindVertexArray(quadVao);
        GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, quadVbo);
        GL15.glBufferSubData(GL15.GL_ARRAY_BUFFER, 0L, QUAD_BUF);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 6);
    }

    public static void reset() {
        if (beforeHands != null) { beforeHands.delete(); beforeHands = null; }
        if (afterHands != null) { afterHands.delete(); afterHands = null; }
        if (glassBlurHorizontal != null) { glassBlurHorizontal.delete(); glassBlurHorizontal = null; }
        if (glassBlurVertical != null) { glassBlurVertical.delete(); glassBlurVertical = null; }
        width = 0;
        height = 0;
        beforeCaptured = false;
        afterCaptured = false;
        lastGlassBlurMs = 0L;
        lastGlassBlurRadius = -1.0f;
        cachedGlassBlurTexture = 0;
    }

    private static boolean handEffectsActive() {
        return ShaderHands.active() != null;
    }

    private static boolean isFirstPersonReady() {
        MinecraftClient mc = MinecraftClient.getInstance();
        return mc.player != null
                && mc.world != null
                && mc.getFramebuffer() != null
                && mc.options.getPerspective() == Perspective.FIRST_PERSON;
    }

    private static boolean prepare(Framebuffer main) {
        if (main == null || main.textureWidth <= 0 || main.textureHeight <= 0) {
            return false;
        }
        if (beforeHands != null && afterHands != null
                && width == main.textureWidth && height == main.textureHeight) {
            return true;
        }
        reset();
        width = main.textureWidth;
        height = main.textureHeight;
        beforeHands = new GlBridge.GlFbo(width, height, false, GL11.GL_LINEAR);
        afterHands = new GlBridge.GlFbo(width, height, false, GL11.GL_LINEAR);
        return true;
    }

    private static boolean ensureGlassBlurFbos() {
        if (width <= 0 || height <= 0) return false;
        int halfW = Math.max(1, width / 2);
        int halfH = Math.max(1, height / 2);
        if (glassBlurHorizontal != null && glassBlurVertical != null
                && glassBlurHorizontal.width() == halfW && glassBlurHorizontal.height() == halfH) {
            return true;
        }
        if (glassBlurHorizontal != null) { glassBlurHorizontal.delete(); glassBlurHorizontal = null; }
        if (glassBlurVertical != null) { glassBlurVertical.delete(); glassBlurVertical = null; }
        glassBlurHorizontal = new GlBridge.GlFbo(halfW, halfH, false, GL11.GL_LINEAR);
        glassBlurVertical = new GlBridge.GlFbo(halfW, halfH, false, GL11.GL_LINEAR);
        cachedGlassBlurTexture = 0;
        return true;
    }
}
