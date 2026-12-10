package fun.enoughvisuals.utils.render;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import fun.enoughvisuals.mixins.accessors.GameRendererAccessor;
import fun.enoughvisuals.mixins.accessors.GlBackendAccessor;
import fun.enoughvisuals.mixins.accessors.GlCommandEncoderAccessor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.GlBackend;
import net.minecraft.client.gl.GlCommandEncoder;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.render.fog.FogRenderer;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.texture.GlTexture;
import net.minecraft.util.Identifier;
import org.joml.Matrix3f;
import org.joml.Matrix3x2fc;
import org.joml.Matrix4f;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL33C;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;

/**
 * 1.21.11 OpenGL bridge: keeps EnoughVisuals' raw GLSL shaders (SDF panels,
 * Kawase glass blur, MSDF text, Shader Hands, 3D TargetESP) synchronized with
 * Minecraft's GlBackend, GlCommandEncoder, and deferred GuiRenderer.
 */
public final class GlBridge {
    private static final Logger LOGGER = LoggerFactory.getLogger("EnoughVisuals/GlBridge");

    private static final Matrix4f WORLD_VIEW = new Matrix4f();
    private static final Matrix4f WORLD_PROJECTION = new Matrix4f();
    private static final Matrix4f WORLD_MVP = new Matrix4f();
    private static final Matrix4f GUI_PROJ = new Matrix4f();
    private static float lastGuiW = -1f;
    private static float lastGuiH = -1f;
    private static final FloatBuffer MAT_BUF = BufferUtils.createFloatBuffer(16);

    private static boolean flushingGui;
    private static boolean inWorldPass;
    private static boolean worldPassDirty;
    private static float worldPassGameTime;

    private static int posColorProgram;
    private static int posColorMvpLoc = -1;
    private static int posTexColorProgram;
    private static int posTexColorMvpLoc = -1;
    private static int posTexColorSamplerLoc = -1;

    private static int batchVao;
    private static int batchVbo;
    private static int batchVboCapacityBytes;
    private static int linearClampSampler;
    private static int nearestClampSampler;
    private static FloatBuffer batchFloatBuf = BufferUtils.createFloatBuffer(16384);

    private GlBridge() {
    }

    /** Flushes pending Minecraft 1.21.11 GuiRenderState items onto the main framebuffer. */
    public static void flushGui() {
        if (flushingGui) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.gameRenderer == null) return;
        GameRendererAccessor accessor = (GameRendererAccessor) mc.gameRenderer;
        GuiRenderer guiRenderer = accessor.enough$getGuiRenderer();
        FogRenderer fogRenderer = accessor.enough$getFogRenderer();
        if (guiRenderer == null || fogRenderer == null) return;

        flushingGui = true;
        try {
            guiRenderer.render(fogRenderer.getFogBuffer(FogRenderer.FogType.NONE));
        } catch (Throwable t) {
            LOGGER.debug("GuiRenderer flush skipped", t);
        } finally {
            flushingGui = false;
        }
    }

    public static void captureWorldMatrices(Matrix4f positionMatrix, Matrix4f projectionMatrix) {
        if (positionMatrix != null) WORLD_VIEW.set(positionMatrix);
        if (projectionMatrix != null) WORLD_PROJECTION.set(projectionMatrix);
        WORLD_MVP.set(WORLD_PROJECTION).mul(WORLD_VIEW);
    }

    public static void beginWorldPass() {
        inWorldPass = true;
        worldPassDirty = false;
        worldPassGameTime = (System.currentTimeMillis() % 1_200_000L) / 1_200_000.0f;
    }

    public static void endWorldPass() {
        boolean dirty = worldPassDirty;
        inWorldPass = false;
        worldPassDirty = false;
        if (dirty) {
            GL20.glDisableVertexAttribArray(3);
            GL20.glDisableVertexAttribArray(2);
            resetVanillaGlState();
        }
    }

    private static void ensureWorldFramebufferBound() {
        if (inWorldPass) {
            if (!worldPassDirty) {
                bindMainFramebuffer();
                worldPassDirty = true;
            }
        } else {
            bindMainFramebuffer();
        }
    }

    private static void uploadBatchVbo(int floatCount) {
        int bytesNeeded = floatCount * Float.BYTES;
        if (bytesNeeded > batchVboCapacityBytes) {
            int nextBytes = Math.max(bytesNeeded, Math.max(65536, batchVboCapacityBytes * 2));
            GL15.glBufferData(GL15.GL_ARRAY_BUFFER, nextBytes, GL15.GL_STREAM_DRAW);
            batchVboCapacityBytes = nextBytes;
        }
        GL15.glBufferSubData(GL15.GL_ARRAY_BUFFER, 0L, batchFloatBuf);
    }

    public static Matrix4f worldViewMatrix() {
        return WORLD_VIEW;
    }

    public static Matrix4f worldProjectionMatrix() {
        return WORLD_PROJECTION;
    }

    public static Matrix4f worldMvpMatrix() {
        return WORLD_MVP;
    }

    public static Matrix4f guiProjectionMatrix() {
        MinecraftClient mc = MinecraftClient.getInstance();
        float w = Math.max(1f, mc.getWindow().getScaledWidth());
        float h = Math.max(1f, mc.getWindow().getScaledHeight());
        if (w != lastGuiW || h != lastGuiH) {
            lastGuiW = w;
            lastGuiH = h;
            GUI_PROJ.setOrtho(0f, w, h, 0f, -1000f, 3000f);
        }
        return GUI_PROJ;
    }

    public static Matrix4f matrix3x2To4f(Matrix3x2fc m) {
        if (m == null) return new Matrix4f().identity();
        return new Matrix4f(
                m.m00(), m.m01(), 0f, 0f,
                m.m10(), m.m11(), 0f, 0f,
                0f,      0f,      1f, 0f,
                m.m20(), m.m21(), 0f, 1f
        );
    }

    public static int framebufferId(Framebuffer fbo) {
        if (fbo == null) return 0;
        GpuTexture color = fbo.getColorAttachment();
        if (!(color instanceof GlTexture glColor)) return 0;
        if (!(RenderSystem.tryGetDevice() instanceof GlBackend backend)) return 0;
        return glColor.getOrCreateFramebuffer(
                ((GlBackendAccessor) (Object) backend).enough$getBufferManager(),
                fbo.getDepthAttachment());
    }

    public static int mainFramebufferId() {
        MinecraftClient mc = MinecraftClient.getInstance();
        return mc == null ? 0 : framebufferId(mc.getFramebuffer());
    }

    public static void bindMainFramebuffer() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.getFramebuffer() == null) return;
        Framebuffer main = mc.getFramebuffer();
        int fboId = framebufferId(main);
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, fboId);
        GlStateManager._viewport(0, 0, main.textureWidth, main.textureHeight);
    }

    public static int colorTexId(Framebuffer fbo) {
        if (fbo == null) return 0;
        GpuTexture tex = fbo.getColorAttachment();
        return tex instanceof GlTexture glTex ? glTex.getGlId() : 0;
    }

    public static int depthTexId(Framebuffer fbo) {
        if (fbo == null) return 0;
        GpuTexture tex = fbo.getDepthAttachment();
        return tex instanceof GlTexture glTex ? glTex.getGlId() : 0;
    }

    public static int textureGlId(AbstractTexture texture) {
        if (texture == null) return 0;
        GpuTexture gpuTex = texture.getGlTexture();
        return gpuTex instanceof GlTexture glTex ? glTex.getGlId() : 0;
    }

    public static int textureGlId(Identifier id) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || id == null) return 0;
        AbstractTexture texture = mc.getTextureManager().getTexture(id);
        return textureGlId(texture);
    }

    public static int linearClampSampler() {
        if (linearClampSampler == 0) {
            linearClampSampler = GL33C.glGenSamplers();
            GL33C.glSamplerParameteri(linearClampSampler, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL33C.glSamplerParameteri(linearClampSampler, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GL33C.glSamplerParameteri(linearClampSampler, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
            GL33C.glSamplerParameteri(linearClampSampler, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        }
        return linearClampSampler;
    }

    public static int nearestClampSampler() {
        if (nearestClampSampler == 0) {
            nearestClampSampler = GL33C.glGenSamplers();
            GL33C.glSamplerParameteri(nearestClampSampler, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
            GL33C.glSamplerParameteri(nearestClampSampler, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
            GL33C.glSamplerParameteri(nearestClampSampler, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
            GL33C.glSamplerParameteri(nearestClampSampler, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        }
        return nearestClampSampler;
    }

    public static void bindTexture2DNearest(int unitIndex, int glTexId) {
        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + unitIndex);
        GlStateManager._bindTexture(glTexId);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, glTexId);
        GL33C.glBindSampler(unitIndex, nearestClampSampler());
    }

    /**
     * Binds a 2D texture on the given unit with an explicit non-mipmapped linear clamp sampler.
     * In Minecraft 1.21.11, GlCommandEncoder leaves mipmapped GL33 sampler objects bound on
     * texture units, which makes non-mipmapped FBO and UI textures sample as opaque black unless
     * overridden here.
     */
    public static void bindTexture2D(int unitIndex, int glTexId) {
        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + unitIndex);
        GlStateManager._bindTexture(glTexId);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, glTexId);
        GL33C.glBindSampler(unitIndex, linearClampSampler());
    }

    public static void resetVanillaGlState() {
        GlStateManager._glUseProgram(0);
        GlStateManager._glBindVertexArray(0);
        GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
        GL33C.glBindSampler(0, 0);
        GL33C.glBindSampler(1, 0);
        GL33C.glBindSampler(2, 0);
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        GlStateManager._colorMask(true, true, true, true);
        if (RenderSystem.tryGetDevice() instanceof GlBackend backend) {
            if (backend.createCommandEncoder() instanceof GlCommandEncoder encoder) {
                GlCommandEncoderAccessor acc = (GlCommandEncoderAccessor) (Object) encoder;
                acc.enough$setCurrentPipeline(null);
                acc.enough$setCurrentProgram(null);
            }
        }
    }

    public static void uploadMatrix4f(int location, Matrix4f mat) {
        if (location < 0 || mat == null) return;
        MAT_BUF.clear();
        mat.get(MAT_BUF);
        MAT_BUF.rewind();
        GL20.glUniformMatrix4fv(location, false, MAT_BUF);
    }

    public static int compileProgram(String vertResourcePath, String fragResourcePath, String... attribs) {
        String vertSrc = readResource(vertResourcePath);
        String fragSrc = readResource(fragResourcePath);
        return compileInlineProgram(vertSrc, fragSrc, vertResourcePath + " + " + fragResourcePath, attribs);
    }

    public static int compileInlineProgram(String vertSrc, String fragSrc, String label, String... attribs) {
        int vs = compileShader(GL20.GL_VERTEX_SHADER, vertSrc, label + " [vert]");
        int fs = 0;
        int prog = GL20.glCreateProgram();
        try {
            fs = compileShader(GL20.GL_FRAGMENT_SHADER, fragSrc, label + " [frag]");
            GL20.glAttachShader(prog, vs);
            GL20.glAttachShader(prog, fs);
            for (int i = 0; i < attribs.length; i++) {
                GL20.glBindAttribLocation(prog, i, attribs[i]);
            }
            GL20.glLinkProgram(prog);
            if (GL20.glGetProgrami(prog, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) {
                String log = GL20.glGetProgramInfoLog(prog, 4096);
                throw new IllegalStateException("Program link failed (" + label + "): " + log);
            }
            return prog;
        } catch (RuntimeException e) {
            GL20.glDeleteProgram(prog);
            throw e;
        } finally {
            GL20.glDeleteShader(vs);
            if (fs != 0) GL20.glDeleteShader(fs);
        }
    }

    private static int compileShader(int type, String src, String label) {
        int shader = GL20.glCreateShader(type);
        GL20.glShaderSource(shader, src);
        GL20.glCompileShader(shader);
        if (GL20.glGetShaderi(shader, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) {
            String log = GL20.glGetShaderInfoLog(shader, 4096);
            GL20.glDeleteShader(shader);
            throw new IllegalStateException("Shader compile failed (" + label + "): " + log);
        }
        return shader;
    }

    public static String readResource(String path) {
        try (InputStream in = GlBridge.class.getResourceAsStream(path)) {
            if (in == null) throw new IllegalStateException("Shader resource not found: " + path);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new IllegalStateException("Failed reading shader resource: " + path, e);
        }
    }

    private static void ensureBatchShaders() {
        if (posColorProgram == 0) {
            String vs = """
                    #version 150
                    in vec3 Position;
                    in vec4 Color;
                    uniform mat4 uMvp;
                    out vec4 vColor;
                    void main() {
                        gl_Position = uMvp * vec4(Position, 1.0);
                        vColor = Color;
                    }
                    """;
            String fs = """
                    #version 150
                    in vec4 vColor;
                    out vec4 fragColor;
                    void main() {
                        fragColor = vColor;
                    }
                    """;
            posColorProgram = compileInlineProgram(vs, fs, "glbridge_pos_color", "Position", "Color");
            posColorMvpLoc = GL20.glGetUniformLocation(posColorProgram, "uMvp");
        }
        if (posTexColorProgram == 0) {
            String vs = """
                    #version 150
                    in vec3 Position;
                    in vec2 UV0;
                    in vec4 Color;
                    uniform mat4 uMvp;
                    out vec2 vUv;
                    out vec4 vColor;
                    void main() {
                        gl_Position = uMvp * vec4(Position, 1.0);
                        vUv = UV0;
                        vColor = Color;
                    }
                    """;
            String fs = """
                    #version 150
                    uniform sampler2D Sampler0;
                    in vec2 vUv;
                    in vec4 vColor;
                    out vec4 fragColor;
                    void main() {
                        vec4 tex = texture(Sampler0, vUv) * vColor;
                        if (tex.a < 0.002) discard;
                        fragColor = tex;
                    }
                    """;
            posTexColorProgram = compileInlineProgram(vs, fs, "glbridge_pos_tex_color", "Position", "UV0", "Color");
            posTexColorMvpLoc = GL20.glGetUniformLocation(posTexColorProgram, "uMvp");
            posTexColorSamplerLoc = GL20.glGetUniformLocation(posTexColorProgram, "Sampler0");
        }
        if (batchVao == 0) {
            batchVao = GL30.glGenVertexArrays();
            batchVbo = GL15.glGenBuffers();
        }
    }

    private static void ensureCapacity(int floatsNeeded) {
        if (batchFloatBuf.capacity() < floatsNeeded) {
            int next = Math.max(floatsNeeded, batchFloatBuf.capacity() * 2);
            batchFloatBuf = BufferUtils.createFloatBuffer(next);
        }
    }

    public static final int MODE_QUADS = Batch.MODE_QUADS;

    /**
     * Immediate-mode dynamic vertex batcher compatible with OpenGL 3.2 Core Profile.
     * Supports POSITION_COLOR (stride 7 floats) and POSITION_TEX_COLOR (stride 9 floats),
     * automatically triangulating QUADS into TRIANGLES.
     */
    public static final class Batch {
        public static final int MODE_TRIANGLES = GL11.GL_TRIANGLES;
        public static final int MODE_TRIANGLE_FAN = GL11.GL_TRIANGLE_FAN;
        public static final int MODE_TRIANGLE_STRIP = GL11.GL_TRIANGLE_STRIP;
        public static final int MODE_LINES = GL11.GL_LINES;
        public static final int MODE_LINE_STRIP = GL11.GL_LINE_STRIP;
        public static final int MODE_QUADS = -1;

        private final int mode;
        private final boolean textured;
        private float[] data;
        private int count; // number of floats written
        private int quadVerts;
        private final float[] qv = new float[4 * 9];
        private float pendingX, pendingY, pendingZ, pendingU, pendingV;
        private boolean hasPendingVertex;

        private Batch(int mode, boolean textured) {
            this.mode = mode;
            this.textured = textured;
            this.data = new float[256];
        }

        public static Batch posColor(int mode) {
            return new Batch(mode, false);
        }

        public static Batch posTexColor(int mode) {
            return new Batch(mode, true);
        }

        public boolean isEmpty() {
            return count == 0;
        }

        public Batch vertex(Matrix4f mat, float x, float y, float z) {
            pendingX = mat.m00() * x + mat.m10() * y + mat.m20() * z + mat.m30();
            pendingY = mat.m01() * x + mat.m11() * y + mat.m21() * z + mat.m31();
            pendingZ = mat.m02() * x + mat.m12() * y + mat.m22() * z + mat.m32();
            pendingU = 0f;
            pendingV = 0f;
            hasPendingVertex = true;
            return this;
        }

        public Batch vertex(float x, float y, float z) {
            pendingX = x;
            pendingY = y;
            pendingZ = z;
            pendingU = 0f;
            pendingV = 0f;
            hasPendingVertex = true;
            return this;
        }

        public Batch texture(float u, float v) {
            pendingU = u;
            pendingV = v;
            return this;
        }

        public Batch color(float r, float g, float b, float a) {
            if (!hasPendingVertex) return this;
            hasPendingVertex = false;
            return textured
                    ? vertex(pendingX, pendingY, pendingZ, pendingU, pendingV, r, g, b, a)
                    : vertex(pendingX, pendingY, pendingZ, r, g, b, a);
        }

        public Batch color(int r, int g, int b, int a) {
            return color(r / 255f, g / 255f, b / 255f, a / 255f);
        }

        public Batch vertex(Matrix4f mat, float x, float y, float z, float r, float g, float b, float a) {
            float tx = mat.m00() * x + mat.m10() * y + mat.m20() * z + mat.m30();
            float ty = mat.m01() * x + mat.m11() * y + mat.m21() * z + mat.m31();
            float tz = mat.m02() * x + mat.m12() * y + mat.m22() * z + mat.m32();
            return vertex(tx, ty, tz, r, g, b, a);
        }

        public Batch vertex(Matrix4f mat, float x, float y, float z, int argb) {
            float a = ((argb >>> 24) & 0xFF) / 255f;
            float r = ((argb >>> 16) & 0xFF) / 255f;
            float g = ((argb >>> 8) & 0xFF) / 255f;
            float b = (argb & 0xFF) / 255f;
            return vertex(mat, x, y, z, r, g, b, a);
        }

        public Batch vertex(float x, float y, float z, float r, float g, float b, float a) {
            if (mode == MODE_QUADS) {
                int base = quadVerts * 7;
                qv[base] = x; qv[base + 1] = y; qv[base + 2] = z;
                qv[base + 3] = r; qv[base + 4] = g; qv[base + 5] = b; qv[base + 6] = a;
                if (++quadVerts == 4) {
                    emitQuad(7);
                    quadVerts = 0;
                }
            } else {
                grow(7);
                data[count++] = x; data[count++] = y; data[count++] = z;
                data[count++] = r; data[count++] = g; data[count++] = b; data[count++] = a;
            }
            return this;
        }

        public Batch vertex(Matrix4f mat, float x, float y, float z, float u, float v, int argb) {
            float a = ((argb >>> 24) & 0xFF) / 255f;
            float r = ((argb >>> 16) & 0xFF) / 255f;
            float g = ((argb >>> 8) & 0xFF) / 255f;
            float b = (argb & 0xFF) / 255f;
            return vertex(mat, x, y, z, u, v, r, g, b, a);
        }

        public Batch vertex(Matrix4f mat, float x, float y, float z, float u, float v, float r, float g, float b, float a) {
            float tx = mat.m00() * x + mat.m10() * y + mat.m20() * z + mat.m30();
            float ty = mat.m01() * x + mat.m11() * y + mat.m21() * z + mat.m31();
            float tz = mat.m02() * x + mat.m12() * y + mat.m22() * z + mat.m32();
            return vertex(tx, ty, tz, u, v, r, g, b, a);
        }

        public Batch vertex(float x, float y, float z, float u, float v, float r, float g, float b, float a) {
            if (mode == MODE_QUADS) {
                int base = quadVerts * 9;
                qv[base] = x; qv[base + 1] = y; qv[base + 2] = z;
                qv[base + 3] = u; qv[base + 4] = v;
                qv[base + 5] = r; qv[base + 6] = g; qv[base + 7] = b; qv[base + 8] = a;
                if (++quadVerts == 4) {
                    emitQuad(9);
                    quadVerts = 0;
                }
            } else {
                grow(9);
                data[count++] = x; data[count++] = y; data[count++] = z;
                data[count++] = u; data[count++] = v;
                data[count++] = r; data[count++] = g; data[count++] = b; data[count++] = a;
            }
            return this;
        }

        private void emitQuad(int stride) {
            grow(stride * 6);
            System.arraycopy(qv, 0, data, count, stride); count += stride;
            System.arraycopy(qv, stride, data, count, stride); count += stride;
            System.arraycopy(qv, stride * 2, data, count, stride); count += stride;
            System.arraycopy(qv, 0, data, count, stride); count += stride;
            System.arraycopy(qv, stride * 2, data, count, stride); count += stride;
            System.arraycopy(qv, stride * 3, data, count, stride); count += stride;
        }

        private void grow(int extra) {
            if (count + extra > data.length) {
                int next = Math.max(count + extra, data.length * 2);
                data = java.util.Arrays.copyOf(data, next);
            }
        }

        public void drawGui() {
            drawGui(0);
        }

        public void drawGui(Identifier texture) {
            drawGui(texture == null ? 0 : textureGlId(texture));
        }

        public void drawGui(int glTextureId) {
            if (count == 0) return;
            flushGui();
            bindMainFramebuffer();
            drawWithMvp(guiProjectionMatrix(), glTextureId);
        }

        public void drawWorld() {
            drawWorld(0);
        }

        public void drawWorld(Identifier texture) {
            drawWorld(texture == null ? 0 : textureGlId(texture));
        }

        public void drawWorld(int glTextureId) {
            if (count == 0) return;
            ensureWorldFramebufferBound();
            drawWithMvp(WORLD_MVP, glTextureId, inWorldPass);
        }

        public void drawWithMvp(Matrix4f mvp, int glTextureId) {
            drawWithMvp(mvp, glTextureId, false);
        }

        private void drawWithMvp(Matrix4f mvp, int glTextureId, boolean deferReset) {
            if (count == 0) return;
            ensureBatchShaders();
            int strideFloats = textured ? 9 : 7;
            int strideBytes = strideFloats * Float.BYTES;
            int vertexCount = count / strideFloats;
            int glMode = mode == MODE_QUADS ? GL11.GL_TRIANGLES : mode;

            ensureCapacity(count);
            batchFloatBuf.clear();
            batchFloatBuf.put(data, 0, count);
            batchFloatBuf.flip();

            GlStateManager._glBindVertexArray(batchVao);
            GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, batchVbo);
            uploadBatchVbo(count);

            if (textured) {
                GL20.glEnableVertexAttribArray(0);
                GL20.glVertexAttribPointer(0, 3, GL11.GL_FLOAT, false, strideBytes, 0L);
                GL20.glEnableVertexAttribArray(1);
                GL20.glVertexAttribPointer(1, 2, GL11.GL_FLOAT, false, strideBytes, 3L * Float.BYTES);
                GL20.glEnableVertexAttribArray(2);
                GL20.glVertexAttribPointer(2, 4, GL11.GL_FLOAT, false, strideBytes, 5L * Float.BYTES);
                GL20.glDisableVertexAttribArray(3);

                GlStateManager._glUseProgram(posTexColorProgram);
                uploadMatrix4f(posTexColorMvpLoc, mvp);
                bindTexture2D(0, glTextureId);
                GL20.glUniform1i(posTexColorSamplerLoc, 0);
            } else {
                GL20.glEnableVertexAttribArray(0);
                GL20.glVertexAttribPointer(0, 3, GL11.GL_FLOAT, false, strideBytes, 0L);
                GL20.glEnableVertexAttribArray(1);
                GL20.glVertexAttribPointer(1, 4, GL11.GL_FLOAT, false, strideBytes, 3L * Float.BYTES);
                GL20.glDisableVertexAttribArray(2);
                GL20.glDisableVertexAttribArray(3);

                GlStateManager._glUseProgram(posColorProgram);
                uploadMatrix4f(posColorMvpLoc, mvp);
            }

            GL11.glDrawArrays(glMode, 0, vertexCount);
            if (!deferReset) resetVanillaGlState();
        }
    }

    /**
     * Lazy-compiled custom world GLSL shader program using the standard
     * POSITION_TEX_COLOR_NORMAL layout (Position, UV0, Color, Normal) and
     * uniforms (ModelViewMat, ProjMat, GameTime, ColorModulator).
     */
    public static final class WorldShaderProgram {
        private final String vertPath;
        private final String fragPath;
        private final String inlineVert;
        private final String inlineFrag;
        private final String label;
        private int programId;
        private int modelViewMatLoc = -1;
        private int projMatLoc = -1;
        private int gameTimeLoc = -1;
        private int colorModulatorLoc = -1;
        private int sampler0Loc = -1;
        private boolean failed;

        public WorldShaderProgram(String vertPath, String fragPath) {
            this.vertPath = vertPath;
            this.fragPath = fragPath;
            this.inlineVert = null;
            this.inlineFrag = null;
            this.label = vertPath + " + " + fragPath;
        }

        private WorldShaderProgram(String inlineVert, String inlineFrag, String label) {
            this.vertPath = null;
            this.fragPath = null;
            this.inlineVert = inlineVert;
            this.inlineFrag = inlineFrag;
            this.label = label;
        }

        public static WorldShaderProgram inline(String vertSrc, String fragSrc, String label) {
            return new WorldShaderProgram(vertSrc, fragSrc, label);
        }

        public boolean ensureReady() {
            if (programId != 0) return true;
            if (failed) return false;
            try {
                programId = inlineVert != null
                        ? compileInlineProgram(inlineVert, inlineFrag, label, "Position", "UV0", "Color", "Normal")
                        : compileProgram(vertPath, fragPath, "Position", "UV0", "Color", "Normal");
                modelViewMatLoc = GL20.glGetUniformLocation(programId, "ModelViewMat");
                projMatLoc = GL20.glGetUniformLocation(programId, "ProjMat");
                gameTimeLoc = GL20.glGetUniformLocation(programId, "GameTime");
                colorModulatorLoc = GL20.glGetUniformLocation(programId, "ColorModulator");
                sampler0Loc = GL20.glGetUniformLocation(programId, "Sampler0");
                return true;
            } catch (Throwable t) {
                failed = true;
                LOGGER.error("Failed to compile world shader {}", label, t);
                return false;
            }
        }
    }

    /**
     * Immediate-mode dynamic vertex batcher for custom 3D GLSL shaders with
     * POSITION_TEX_COLOR_NORMAL (stride 12 floats = 48 bytes).
     */
    public static final class ShaderBatch {
        public static final int MODE_TRIANGLES = GL11.GL_TRIANGLES;
        public static final int MODE_QUADS = -1;
        private static final int STRIDE = 12;

        private final int mode;
        private float[] data;
        private int count;
        private int quadVerts;
        private final float[] qv = new float[4 * STRIDE];

        public ShaderBatch(int mode, int initialVertexCapacity) {
            this.mode = mode;
            this.data = new float[Math.max(64, initialVertexCapacity) * STRIDE];
        }

        public void reset() {
            this.count = 0;
            this.quadVerts = 0;
        }

        public boolean isEmpty() {
            return count == 0;
        }

        public ShaderBatch vertex(float x, float y, float z,
                                  float u, float v,
                                  float r, float g, float b, float a,
                                  float nx, float ny, float nz) {
            if (mode == MODE_QUADS) {
                int base = quadVerts * STRIDE;
                qv[base] = x; qv[base + 1] = y; qv[base + 2] = z;
                qv[base + 3] = u; qv[base + 4] = v;
                qv[base + 5] = r; qv[base + 6] = g; qv[base + 7] = b; qv[base + 8] = a;
                qv[base + 9] = nx; qv[base + 10] = ny; qv[base + 11] = nz;
                if (++quadVerts == 4) {
                    emitQuad();
                    quadVerts = 0;
                }
            } else {
                grow(STRIDE);
                data[count++] = x; data[count++] = y; data[count++] = z;
                data[count++] = u; data[count++] = v;
                data[count++] = r; data[count++] = g; data[count++] = b; data[count++] = a;
                data[count++] = nx; data[count++] = ny; data[count++] = nz;
            }
            return this;
        }

        public ShaderBatch vertex(Matrix4f mat, Matrix3f normMat,
                                  float x, float y, float z,
                                  float u, float v,
                                  int r, int g, int b, int a,
                                  float nx, float ny, float nz) {
            float tx = mat.m00() * x + mat.m10() * y + mat.m20() * z + mat.m30();
            float ty = mat.m01() * x + mat.m11() * y + mat.m21() * z + mat.m31();
            float tz = mat.m02() * x + mat.m12() * y + mat.m22() * z + mat.m32();
            float tnx = normMat.m00() * nx + normMat.m10() * ny + normMat.m20() * nz;
            float tny = normMat.m01() * nx + normMat.m11() * ny + normMat.m21() * nz;
            float tnz = normMat.m02() * nx + normMat.m12() * ny + normMat.m22() * nz;
            float lenSq = tnx * tnx + tny * tny + tnz * tnz;
            float invLen = lenSq <= 1.0E-6f ? 1.0f : (float) (1.0 / Math.sqrt(lenSq));
            return vertex(tx, ty, tz, u, v,
                    r / 255f, g / 255f, b / 255f, a / 255f,
                    tnx * invLen, tny * invLen, tnz * invLen);
        }

        private void emitQuad() {
            grow(STRIDE * 6);
            System.arraycopy(qv, 0, data, count, STRIDE); count += STRIDE;
            System.arraycopy(qv, STRIDE, data, count, STRIDE); count += STRIDE;
            System.arraycopy(qv, STRIDE * 2, data, count, STRIDE); count += STRIDE;
            System.arraycopy(qv, 0, data, count, STRIDE); count += STRIDE;
            System.arraycopy(qv, STRIDE * 2, data, count, STRIDE); count += STRIDE;
            System.arraycopy(qv, STRIDE * 3, data, count, STRIDE); count += STRIDE;
        }

        private void grow(int extra) {
            if (count + extra > data.length) {
                int next = Math.max(count + extra, data.length * 2);
                data = java.util.Arrays.copyOf(data, next);
            }
        }

        public void drawWorld(WorldShaderProgram shader) {
            drawWorld(shader, 0, false);
        }

        public void drawWorld(WorldShaderProgram shader, int glTextureId, boolean nearest) {
            drawWithMatrices(shader, WORLD_VIEW, WORLD_PROJECTION, glTextureId, nearest, true);
        }

        public void drawGui(WorldShaderProgram shader, Matrix4f modelView, int glTextureId, boolean nearest) {
            flushGui();
            drawWithMatrices(shader, modelView, guiProjectionMatrix(), glTextureId, nearest, false);
        }

        private void drawWithMatrices(WorldShaderProgram shader, Matrix4f modelView, Matrix4f projection,
                                      int glTextureId, boolean nearest, boolean worldPass) {
            if (count == 0 || shader == null || !shader.ensureReady()) return;
            ensureBatchShaders();
            if (worldPass) ensureWorldFramebufferBound();
            else bindMainFramebuffer();

            int strideBytes = STRIDE * Float.BYTES;
            int vertexCount = count / STRIDE;
            int glMode = mode == MODE_QUADS ? GL11.GL_TRIANGLES : mode;

            ensureCapacity(count);
            batchFloatBuf.clear();
            batchFloatBuf.put(data, 0, count);
            batchFloatBuf.flip();

            GlStateManager._glBindVertexArray(batchVao);
            GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, batchVbo);
            uploadBatchVbo(count);

            GL20.glEnableVertexAttribArray(0);
            GL20.glVertexAttribPointer(0, 3, GL11.GL_FLOAT, false, strideBytes, 0L);
            GL20.glEnableVertexAttribArray(1);
            GL20.glVertexAttribPointer(1, 2, GL11.GL_FLOAT, false, strideBytes, 3L * Float.BYTES);
            GL20.glEnableVertexAttribArray(2);
            GL20.glVertexAttribPointer(2, 4, GL11.GL_FLOAT, false, strideBytes, 5L * Float.BYTES);
            GL20.glEnableVertexAttribArray(3);
            GL20.glVertexAttribPointer(3, 3, GL11.GL_FLOAT, false, strideBytes, 9L * Float.BYTES);

            GlStateManager._glUseProgram(shader.programId);
            uploadMatrix4f(shader.modelViewMatLoc, modelView);
            uploadMatrix4f(shader.projMatLoc, projection);
            if (shader.gameTimeLoc >= 0) {
                float gameTime = (worldPass && inWorldPass)
                        ? worldPassGameTime
                        : (System.currentTimeMillis() % 1_200_000L) / 1_200_000.0f;
                GL20.glUniform1f(shader.gameTimeLoc, gameTime);
            }
            if (shader.colorModulatorLoc >= 0) {
                GL20.glUniform4f(shader.colorModulatorLoc, 1.0f, 1.0f, 1.0f, 1.0f);
            }
            if (glTextureId != 0 && shader.sampler0Loc >= 0) {
                if (nearest) bindTexture2DNearest(0, glTextureId);
                else bindTexture2D(0, glTextureId);
                GL20.glUniform1i(shader.sampler0Loc, 0);
            }

            GL11.glDrawArrays(glMode, 0, vertexCount);

            if (!worldPass || !inWorldPass) {
                GL20.glDisableVertexAttribArray(3);
                GL20.glDisableVertexAttribArray(2);
                resetVanillaGlState();
            }
        }
    }

    /** Self-contained raw OpenGL FBO (color RGBA8 texture + optional depth renderbuffer). */
    public static final class GlFbo {
        private int fboId;
        private int colorTexId;
        private int depthRboId;
        private int width;
        private int height;
        private final boolean withDepth;
        private final int filter;

        public GlFbo(int width, int height, boolean withDepth, int filter) {
            this.withDepth = withDepth;
            this.filter = filter;
            resize(width, height);
        }

        public int fboId() { return fboId; }
        public int colorTexId() { return colorTexId; }
        public int width() { return width; }
        public int height() { return height; }

        public void resize(int w, int h) {
            w = Math.max(1, w);
            h = Math.max(1, h);
            if (fboId != 0 && this.width == w && this.height == h) return;
            delete();
            this.width = w;
            this.height = h;

            fboId = GL30.glGenFramebuffers();
            colorTexId = GL11.glGenTextures();

            GlStateManager._activeTexture(GL13.GL_TEXTURE0);
            GlStateManager._bindTexture(colorTexId);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, w, h, 0,
                    GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, filter);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, filter);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);

            int prevFbo = GL11.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING);
            GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, fboId);
            GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0,
                    GL11.GL_TEXTURE_2D, colorTexId, 0);

            if (withDepth) {
                depthRboId = GL30.glGenRenderbuffers();
                GL30.glBindRenderbuffer(GL30.GL_RENDERBUFFER, depthRboId);
                GL30.glRenderbufferStorage(GL30.GL_RENDERBUFFER, GL30.GL_DEPTH24_STENCIL8, w, h);
                GL30.glFramebufferRenderbuffer(GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_STENCIL_ATTACHMENT,
                        GL30.GL_RENDERBUFFER, depthRboId);
                GL30.glBindRenderbuffer(GL30.GL_RENDERBUFFER, 0);
            }

            GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, prevFbo);
        }

        public void bind() {
            GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, fboId);
            GlStateManager._viewport(0, 0, width, height);
        }

        public void clear(float r, float g, float b, float a) {
            bind();
            GL11.glClearColor(r, g, b, a);
            GL11.glClear(withDepth ? (GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT) : GL11.GL_COLOR_BUFFER_BIT);
        }

        public void blitFrom(int srcFbo, int srcW, int srcH) {
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, srcFbo);
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, fboId);
            GL30.glBlitFramebuffer(0, 0, srcW, srcH, 0, 0, width, height,
                    GL11.GL_COLOR_BUFFER_BIT, GL11.GL_LINEAR);
            GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, mainFramebufferId());
        }

        public void delete() {
            if (depthRboId != 0) {
                GL30.glDeleteRenderbuffers(depthRboId);
                depthRboId = 0;
            }
            if (colorTexId != 0) {
                GL11.glDeleteTextures(colorTexId);
                colorTexId = 0;
            }
            if (fboId != 0) {
                GL30.glDeleteFramebuffers(fboId);
                fboId = 0;
            }
            width = 0;
            height = 0;
        }
    }
}
