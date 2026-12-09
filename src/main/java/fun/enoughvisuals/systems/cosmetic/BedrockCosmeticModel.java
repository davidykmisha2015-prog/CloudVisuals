package fun.enoughvisuals.systems.cosmetic;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.opengl.GlStateManager;
import fun.enoughvisuals.utils.render.GlBridge;
import net.minecraft.client.texture.NativeImage;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL21;
import org.lwjgl.system.MemoryUtil;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Lightweight pure-Java Bedrock Geometry (1.12+) + Keyframe Animation model
 * for 3D hats, wings, and pets on Minecraft 1.21.11.
 */
public final class BedrockCosmeticModel {

    public record Bounds(float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
        public float centerX() { return (minX + maxX) * 0.5f; }
        public float centerY() { return (minY + maxY) * 0.5f; }
        public float centerZ() { return (minZ + maxZ) * 0.5f; }
        public float height() { return maxY - minY; }
    }

    private record Quad(
            float x0, float y0, float z0, float u0, float v0,
            float x1, float y1, float z1, float u1, float v1,
            float x2, float y2, float z2, float u2, float v2,
            float x3, float y3, float z3, float u3, float v3,
            float nx, float ny, float nz
    ) {}

    private static final class CubeMesh {
        final float px, py, pz;
        final float rx, ry, rz;
        final boolean hasRot;
        final List<Quad> quads;

        CubeMesh(float px, float py, float pz, float rx, float ry, float rz, List<Quad> quads) {
            this.px = px; this.py = py; this.pz = pz;
            this.rx = rx; this.ry = ry; this.rz = rz;
            this.hasRot = Math.abs(rx) > 1e-5f || Math.abs(ry) > 1e-5f || Math.abs(rz) > 1e-5f;
            this.quads = quads;
        }
    }

    private static final class Bone {
        final String name;
        final float px, py, pz;
        final float rx, ry, rz;
        final List<CubeMesh> cubes = new ArrayList<>();
        final List<Bone> children = new ArrayList<>();
        Channel animPos;
        Channel animRot;
        Channel animScale;

        Bone(String name, float px, float py, float pz, float rx, float ry, float rz) {
            this.name = name;
            this.px = px; this.py = py; this.pz = pz;
            this.rx = rx; this.ry = ry; this.rz = rz;
        }
    }

    private record Keyframe(float time, float x, float y, float z, boolean smooth) {}

    private static final class Channel {
        final Keyframe[] frames;

        Channel(List<Keyframe> list) {
            list.sort(Comparator.comparingDouble(Keyframe::time));
            this.frames = list.toArray(new Keyframe[0]);
        }

        void sample(float t, Vector3f out) {
            if (frames.length == 0) {
                out.set(0f, 0f, 0f);
                return;
            }
            if (frames.length == 1 || t <= frames[0].time) {
                out.set(frames[0].x, frames[0].y, frames[0].z);
                return;
            }
            Keyframe last = frames[frames.length - 1];
            if (t >= last.time) {
                out.set(last.x, last.y, last.z);
                return;
            }
            int idx = 0;
            while (idx + 1 < frames.length && frames[idx + 1].time < t) idx++;
            Keyframe a = frames[idx];
            Keyframe b = frames[idx + 1];
            float span = b.time - a.time;
            float u = span <= 1e-5f ? 0f : (t - a.time) / span;
            if (a.smooth || b.smooth) {
                u = u * u * (3f - 2f * u);
            }
            out.set(
                    a.x + (b.x - a.x) * u,
                    a.y + (b.y - a.y) * u,
                    a.z + (b.z - a.z) * u
            );
        }
    }

    public final String name;
    public final float offsetX, offsetY, offsetZ;
    public final float yaw, pitch, roll;
    public final float scale;
    public final float animLength;
    public final boolean animLoop;
    public final Bounds petBounds;
    public final Bounds previewBounds;

    private final List<Bone> roots;
    private final Vector3f rootPivot;
    private final byte[] embeddedTexturePng;
    private int glTexId;
    private boolean textureAttempted;

    private final Vector3f tmpPos = new Vector3f();
    private final Vector3f tmpRot = new Vector3f();
    private final Vector3f tmpScale = new Vector3f();

    private BedrockCosmeticModel(String name, float offsetX, float offsetY, float offsetZ,
                                 float yaw, float pitch, float roll, float scale,
                                 float animLength, boolean animLoop,
                                 List<Bone> roots, Vector3f rootPivot,
                                 Bounds petBounds, Bounds previewBounds, byte[] embeddedTexturePng) {
        this.name = name;
        this.offsetX = offsetX;
        this.offsetY = offsetY;
        this.offsetZ = offsetZ;
        this.yaw = yaw;
        this.pitch = pitch;
        this.roll = roll;
        this.scale = scale;
        this.animLength = animLength;
        this.animLoop = animLoop;
        this.roots = roots;
        this.rootPivot = rootPivot;
        this.petBounds = petBounds;
        this.previewBounds = previewBounds;
        this.embeddedTexturePng = embeddedTexturePng;
    }

    public static BedrockCosmeticModel parse(InputStream jsonStream) {
        try (InputStreamReader reader = new InputStreamReader(jsonStream, StandardCharsets.UTF_8)) {
            JsonElement parsed = JsonParser.parseReader(reader);
            if (!parsed.isJsonObject()) return null;
            return parseObject(parsed.getAsJsonObject());
        } catch (Exception e) {
            return null;
        }
    }

    private static BedrockCosmeticModel parseObject(JsonObject root) {
        JsonObject modelObj = root.has("model") && root.get("model").isJsonObject()
                ? root.getAsJsonObject("model")
                : root;
        JsonArray geometries = modelObj.has("minecraft:geometry") && modelObj.get("minecraft:geometry").isJsonArray()
                ? modelObj.getAsJsonArray("minecraft:geometry")
                : null;
        if (geometries == null || geometries.isEmpty()) return null;
        JsonObject geo = geometries.get(0).getAsJsonObject();
        JsonObject desc = geo.has("description") && geo.get("description").isJsonObject()
                ? geo.getAsJsonObject("description")
                : new JsonObject();
        float texW = Math.max(1f, num(desc, "texture_width", 64f));
        float texH = Math.max(1f, num(desc, "texture_height", 64f));

        JsonArray boneArr = geo.has("bones") && geo.get("bones").isJsonArray()
                ? geo.getAsJsonArray("bones")
                : null;
        if (boneArr == null || boneArr.isEmpty()) return null;

        Map<String, Bone> byName = new HashMap<>();
        List<Bone> allBones = new ArrayList<>();
        List<String> parents = new ArrayList<>();

        for (JsonElement el : boneArr) {
            if (!el.isJsonObject()) continue;
            JsonObject bo = el.getAsJsonObject();
            String bName = str(bo, "name", "bone_" + allBones.size());
            float[] piv = vec3(bo, "pivot", 0f, 0f, 0f);
            float[] rot = vec3(bo, "rotation", 0f, 0f, 0f);
            boolean boneMirror = bool(bo, "mirror", false);

            Bone bone = new Bone(bName,
                    -piv[0] / 16f, piv[1] / 16f, piv[2] / 16f,
                    rad(-rot[0]), rad(-rot[1]), rad(rot[2]));

            if (bo.has("cubes") && bo.get("cubes").isJsonArray()) {
                for (JsonElement ce : bo.getAsJsonArray("cubes")) {
                    if (!ce.isJsonObject()) continue;
                    CubeMesh mesh = buildCube(ce.getAsJsonObject(), boneMirror, texW, texH);
                    if (mesh != null) bone.cubes.add(mesh);
                }
            }

            byName.put(bName, bone);
            allBones.add(bone);
            parents.add(str(bo, "parent", null));
        }

        List<Bone> roots = new ArrayList<>();
        for (int i = 0; i < allBones.size(); i++) {
            Bone b = allBones.get(i);
            String p = parents.get(i);
            Bone parentBone = p != null ? byName.get(p) : null;
            if (parentBone != null && parentBone != b) {
                parentBone.children.add(b);
            } else {
                roots.add(b);
            }
        }

        // Parse optional embedded Bedrock animation
        float animLength = 0f;
        boolean animLoop = true;
        JsonObject animWrapper = obj(root, "animation");
        if (animWrapper == null) animWrapper = obj(root, "animations");
        JsonObject animMap = animWrapper != null && animWrapper.has("animations") && animWrapper.get("animations").isJsonObject()
                ? animWrapper.getAsJsonObject("animations")
                : animWrapper;
        if (animMap != null && !animMap.isEmpty()) {
            JsonObject firstAnim = null;
            for (Map.Entry<String, JsonElement> e : animMap.entrySet()) {
                if (e.getValue().isJsonObject()) {
                    firstAnim = e.getValue().getAsJsonObject();
                    break;
                }
            }
            if (firstAnim != null) {
                animLength = num(firstAnim, "animation_length", 2.0f);
                if (firstAnim.has("loop") && firstAnim.get("loop").isJsonPrimitive()) {
                    JsonElement le = firstAnim.get("loop");
                    animLoop = le.getAsJsonPrimitive().isBoolean() ? le.getAsBoolean() : true;
                }
                JsonObject animBones = obj(firstAnim, "bones");
                if (animBones != null) {
                    for (Map.Entry<String, JsonElement> e : animBones.entrySet()) {
                        Bone target = byName.get(e.getKey());
                        if (target == null || !e.getValue().isJsonObject()) continue;
                        JsonObject bd = e.getValue().getAsJsonObject();
                        if (bd.has("position")) target.animPos = parseChannel(bd.get("position"));
                        if (bd.has("rotation")) target.animRot = parseChannel(bd.get("rotation"));
                        if (bd.has("scale")) target.animScale = parseChannel(bd.get("scale"));
                    }
                }
            }
        }

        String name = str(root, "name", "Cosmetic");
        float ox = num(root, "x", 0f);
        float oy = num(root, "y", 0f);
        float oz = num(root, "z", 0f);
        float yaw = num(root, "yaw", 0f);
        float pitch = num(root, "pitch", 0f);
        float roll = num(root, "roll", 0f);
        float scale = num(root, "scale", 1f);
        Vector3f rootPivot = roots.isEmpty() ? new Vector3f() : new Vector3f(roots.get(0).px, roots.get(0).py, roots.get(0).pz);

        byte[] embeddedTex = null;
        String b64 = str(root, "texture", null);
        if (b64 != null && b64.length() > 32) {
            try {
                int comma = b64.indexOf(',');
                embeddedTex = Base64.getDecoder().decode(comma >= 0 ? b64.substring(comma + 1) : b64);
            } catch (Exception ignored) {
            }
        }

        Bounds petBounds = measurePetBounds(roots, rootPivot, yaw, pitch, roll, scale);
        Bounds previewBounds = measureRawBounds(roots);
        return new BedrockCosmeticModel(name, ox, oy, oz, yaw, pitch, roll, scale,
                animLength, animLoop, roots, rootPivot, petBounds, previewBounds, embeddedTex);
    }

    private static Bounds measureRawBounds(List<Bone> roots) {
        Matrix4f identity = new Matrix4f();
        float[] mm = {Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY,
                Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY};
        Vector4f tmp = new Vector4f();
        for (Bone root : roots) {
            measureWalk(root, identity, mm, tmp, 0);
        }
        if (!Float.isFinite(mm[0])) return new Bounds(-0.5f, 0f, -0.5f, 0.5f, 1f, 0.5f);
        return new Bounds(mm[0], mm[1], mm[2], mm[3], mm[4], mm[5]);
    }

    private static Bounds measurePetBounds(List<Bone> roots, Vector3f rootPivot,
                                           float yaw, float pitch, float roll, float scale) {
        Matrix4f base = new Matrix4f()
                .rotateZ((float) Math.PI)
                .rotateY(rad(yaw)).rotateX(rad(pitch)).rotateZ(rad(roll))
                .scale(scale)
                .translate(rootPivot.x, rootPivot.y, rootPivot.z)
                .rotateY((float) Math.PI)
                .scale(1f, -1f, 1f)
                .translate(-rootPivot.x, -rootPivot.y, -rootPivot.z);

        float[] mm = {Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY,
                Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY};
        Vector4f tmp = new Vector4f();
        for (Bone root : roots) {
            measureWalk(root, base, mm, tmp, 0);
        }
        if (!Float.isFinite(mm[0])) return new Bounds(-0.25f, 0f, -0.25f, 0.25f, 0.5f, 0.25f);
        return new Bounds(mm[0], mm[1], mm[2], mm[3], mm[4], mm[5]);
    }

    private static void measureWalk(Bone bone, Matrix4f parent, float[] mm, Vector4f tmp, int depth) {
        if (depth > 48) return;
        Matrix4f m = new Matrix4f(parent)
                .translate(bone.px, bone.py, bone.pz)
                .rotateZ(bone.rz).rotateY(bone.ry).rotateX(bone.rx)
                .translate(-bone.px, -bone.py, -bone.pz);
        for (CubeMesh c : bone.cubes) {
            Matrix4f cm = c.hasRot
                    ? new Matrix4f(m).translate(c.px, c.py, c.pz)
                        .rotateZ(c.rz).rotateY(c.ry).rotateX(c.rx)
                        .translate(-c.px, -c.py, -c.pz)
                    : m;
            for (Quad q : c.quads) {
                accPoint(cm, q.x0, q.y0, q.z0, mm, tmp);
                accPoint(cm, q.x1, q.y1, q.z1, mm, tmp);
                accPoint(cm, q.x2, q.y2, q.z2, mm, tmp);
                accPoint(cm, q.x3, q.y3, q.z3, mm, tmp);
            }
        }
        for (Bone child : bone.children) {
            measureWalk(child, m, mm, tmp, depth + 1);
        }
    }

    private static void accPoint(Matrix4f m, float x, float y, float z, float[] mm, Vector4f tmp) {
        tmp.set(x, y, z, 1f).mul(m);
        if (tmp.x < mm[0]) mm[0] = tmp.x;
        if (tmp.y < mm[1]) mm[1] = tmp.y;
        if (tmp.z < mm[2]) mm[2] = tmp.z;
        if (tmp.x > mm[3]) mm[3] = tmp.x;
        if (tmp.y > mm[4]) mm[4] = tmp.y;
        if (tmp.z > mm[5]) mm[5] = tmp.z;
    }

    private static CubeMesh buildCube(JsonObject c, boolean boneMirror, float texW, float texH) {
        float[] origin = vec3(c, "origin", 0f, 0f, 0f);
        float[] size = vec3(c, "size", 0f, 0f, 0f);
        float[] piv = c.has("pivot") ? vec3(c, "pivot", origin[0], origin[1], origin[2]) : origin;
        float[] rot = vec3(c, "rotation", 0f, 0f, 0f);
        float inflate = num(c, "inflate", 0f);
        boolean mirror = bool(c, "mirror", boneMirror);

        float x0 = -(origin[0] + size[0] + inflate) / 16f;
        float x1 = (-origin[0] + inflate) / 16f;
        float y0 = (origin[1] - inflate) / 16f;
        float y1 = (origin[1] + size[1] + inflate) / 16f;
        float z0 = (origin[2] - inflate) / 16f;
        float z1 = (origin[2] + size[2] + inflate) / 16f;

        List<Quad> quads = new ArrayList<>(6);
        JsonElement uvEl = c.get("uv");
        if (uvEl != null && uvEl.isJsonObject()) {
            JsonObject uvObj = uvEl.getAsJsonObject();
            addPerFace(quads, uvObj, "north", texW, texH,
                    x1, y1, z0, x0, y1, z0, x0, y0, z0, x1, y0, z0, 0f, 0f, -1f);
            addPerFace(quads, uvObj, "south", texW, texH,
                    x0, y1, z1, x1, y1, z1, x1, y0, z1, x0, y0, z1, 0f, 0f, 1f);
            addPerFace(quads, uvObj, "east", texW, texH,
                    x0, y1, z0, x0, y1, z1, x0, y0, z1, x0, y0, z0, -1f, 0f, 0f);
            addPerFace(quads, uvObj, "west", texW, texH,
                    x1, y1, z1, x1, y1, z0, x1, y0, z0, x1, y0, z1, 1f, 0f, 0f);
            addPerFace(quads, uvObj, "up", texW, texH,
                    x1, y1, z1, x0, y1, z1, x0, y1, z0, x1, y1, z0, 0f, 1f, 0f);
            addPerFace(quads, uvObj, "down", texW, texH,
                    x1, y0, z0, x0, y0, z0, x0, y0, z1, x1, y0, z1, 0f, -1f, 0f);
        } else {
            float u = 0f, v = 0f;
            if (uvEl != null && uvEl.isJsonArray() && uvEl.getAsJsonArray().size() >= 2) {
                u = uvEl.getAsJsonArray().get(0).getAsFloat();
                v = uvEl.getAsJsonArray().get(1).getAsFloat();
            }
            float dx = (float) Math.floor(size[0]);
            float dy = (float) Math.floor(size[1]);
            float dz = (float) Math.floor(size[2]);

            // Box UV layout (Bedrock standard)
            if (dx > 0f || dy > 0f) {
                addBoxFace(quads, u + dz, v + dz, dx, dy, texW, texH, mirror,
                        x1, y1, z0, x0, y1, z0, x0, y0, z0, x1, y0, z0, 0f, 0f, -1f);
                addBoxFace(quads, u + dz + dx + dz, v + dz, dx, dy, texW, texH, mirror,
                        x0, y1, z1, x1, y1, z1, x1, y0, z1, x0, y0, z1, 0f, 0f, 1f);
            }
            if (dz > 0f || dy > 0f) {
                float uEast = mirror ? u + dz + dx : u;
                float uWest = mirror ? u : u + dz + dx;
                addBoxFace(quads, uEast, v + dz, dz, dy, texW, texH, mirror,
                        x0, y1, z0, x0, y1, z1, x0, y0, z1, x0, y0, z0, -1f, 0f, 0f);
                addBoxFace(quads, uWest, v + dz, dz, dy, texW, texH, mirror,
                        x1, y1, z1, x1, y1, z0, x1, y0, z0, x1, y0, z1, 1f, 0f, 0f);
            }
            if (dx > 0f || dz > 0f) {
                addBoxFace(quads, u + dz, v, dx, dz, texW, texH, mirror,
                        x1, y1, z1, x0, y1, z1, x0, y1, z0, x1, y1, z0, 0f, 1f, 0f);
                addBoxFace(quads, u + dz + dx, v + dz, dx, -dz, texW, texH, mirror,
                        x1, y0, z0, x0, y0, z0, x0, y0, z1, x1, y0, z1, 0f, -1f, 0f);
            }
        }

        if (quads.isEmpty()) return null;
        return new CubeMesh(-piv[0] / 16f, piv[1] / 16f, piv[2] / 16f,
                rad(-rot[0]), rad(-rot[1]), rad(rot[2]), quads);
    }

    private static void addPerFace(List<Quad> out, JsonObject uvObj, String face,
                                   float texW, float texH,
                                   float x0, float y0, float z0,
                                   float x1, float y1, float z1,
                                   float x2, float y2, float z2,
                                   float x3, float y3, float z3,
                                   float nx, float ny, float nz) {
        if (!uvObj.has(face) || !uvObj.get(face).isJsonObject()) return;
        JsonObject f = uvObj.getAsJsonObject(face);
        float[] uv = vec2(f, "uv");
        float[] sz = vec2(f, "uv_size");
        if (Math.abs(sz[0]) < 1e-4f || Math.abs(sz[1]) < 1e-4f) return;
        float u0 = uv[0] / texW;
        float v0 = uv[1] / texH;
        float u1 = (uv[0] + sz[0]) / texW;
        float v1 = (uv[1] + sz[1]) / texH;
        out.add(new Quad(x0, y0, z0, u0, v0, x1, y1, z1, u1, v0, x2, y2, z2, u1, v1, x3, y3, z3, u0, v1, nx, ny, nz));
    }

    private static void addBoxFace(List<Quad> out, float u, float v, float uw, float vh,
                                   float texW, float texH, boolean mirror,
                                   float x0, float y0, float z0,
                                   float x1, float y1, float z1,
                                   float x2, float y2, float z2,
                                   float x3, float y3, float z3,
                                   float nx, float ny, float nz) {
        if (Math.abs(uw) < 1e-4f || Math.abs(vh) < 1e-4f) return;
        float u0 = (mirror ? (u + uw) : u) / texW;
        float u1 = (mirror ? u : (u + uw)) / texW;
        float v0 = v / texH;
        float v1 = (v + vh) / texH;
        out.add(new Quad(x0, y0, z0, u0, v0, x1, y1, z1, u1, v0, x2, y2, z2, u1, v1, x3, y3, z3, u0, v1, nx, ny, nz));
    }

    public int ensureGlTexture(InputStream externalPngStream) {
        if (glTexId != 0) return glTexId;
        if (textureAttempted) return 0;
        textureAttempted = true;
        try {
            InputStream src = externalPngStream != null
                    ? externalPngStream
                    : (embeddedTexturePng != null ? new ByteArrayInputStream(embeddedTexturePng) : null);
            if (src == null) return 0;
            try (InputStream in = src; NativeImage image = NativeImage.read(in)) {
                glTexId = uploadCrispTexture(image);
            }
        } catch (Exception ignored) {
            glTexId = 0;
        }
        return glTexId;
    }

    public static int uploadCrispTexture(NativeImage image) {
        int w = image.getWidth();
        int h = image.getHeight();
        ByteBuffer buf = MemoryUtil.memAlloc(w * h * 4);
        try {
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int argb = image.getColorArgb(x, y);
                    buf.put((byte) ((argb >>> 16) & 0xFF));
                    buf.put((byte) ((argb >>> 8) & 0xFF));
                    buf.put((byte) (argb & 0xFF));
                    buf.put((byte) ((argb >>> 24) & 0xFF));
                }
            }
            buf.flip();
            int texId = GL11.glGenTextures();
            int prevPbo = GL11.glGetInteger(GL21.GL_PIXEL_UNPACK_BUFFER_BINDING);
            int prevRowLen = GL11.glGetInteger(GL11.GL_UNPACK_ROW_LENGTH);
            int prevSkipRows = GL11.glGetInteger(GL11.GL_UNPACK_SKIP_ROWS);
            int prevSkipPixels = GL11.glGetInteger(GL11.GL_UNPACK_SKIP_PIXELS);
            int prevAlign = GL11.glGetInteger(GL11.GL_UNPACK_ALIGNMENT);
            try {
                GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, 0);
                GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, 0);
                GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, 0);
                GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, 0);
                GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 4);

                GlStateManager._activeTexture(GL13.GL_TEXTURE0);
                GlStateManager._bindTexture(texId);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
                GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, w, h, 0,
                        GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buf);
                GlStateManager._bindTexture(0);
            } finally {
                GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, prevPbo);
                GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, prevRowLen);
                GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, prevSkipRows);
                GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, prevSkipPixels);
                GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, prevAlign);
            }
            return texId;
        } finally {
            MemoryUtil.memFree(buf);
        }
    }

    public void emitWorn(GlBridge.ShaderBatch batch, Matrix4f partMat, Matrix3f partNormMat,
                         float timeSeconds, int r, int g, int b, int a) {
        Matrix4f base = new Matrix4f(partMat)
                .rotateZ((float) Math.PI)
                .translate(offsetX, offsetY, offsetZ)
                .rotateY(rad(yaw)).rotateX(rad(pitch)).rotateZ(rad(roll))
                .scale(scale);
        Matrix3f baseNorm = new Matrix3f(partNormMat)
                .rotateZ((float) Math.PI)
                .rotateY(rad(yaw)).rotateX(rad(pitch)).rotateZ(rad(roll));
        float animTime = animTime(timeSeconds);
        for (Bone root : roots) {
            emitBone(batch, root, base, baseNorm, animTime, r, g, b, a, 0);
        }
    }

    public void emitPreview(GlBridge.ShaderBatch batch, Matrix4f mat, Matrix3f normMat,
                            float timeSeconds, int alpha) {
        float animTime = animTime(timeSeconds);
        for (Bone root : roots) {
            emitBone(batch, root, mat, normMat, animTime, 255, 255, 255, alpha, 0);
        }
    }

    public void emitPet(GlBridge.ShaderBatch batch, Matrix4f worldMat, Matrix3f worldNormMat,
                        float timeSeconds, int r, int g, int b, int a) {
        Matrix4f base = new Matrix4f(worldMat)
                .rotateZ((float) Math.PI)
                .rotateY(rad(yaw)).rotateX(rad(pitch)).rotateZ(rad(roll))
                .scale(scale)
                .translate(rootPivot.x, rootPivot.y, rootPivot.z)
                .rotateY((float) Math.PI)
                .scale(1f, -1f, 1f)
                .translate(-rootPivot.x, -rootPivot.y, -rootPivot.z);
        Matrix3f baseNorm = new Matrix3f(worldNormMat)
                .rotateZ((float) Math.PI)
                .rotateY(rad(yaw)).rotateX(rad(pitch)).rotateZ(rad(roll))
                .rotateY((float) Math.PI)
                .scale(1f, -1f, 1f);
        float animTime = animTime(timeSeconds);
        for (Bone root : roots) {
            emitBone(batch, root, base, baseNorm, animTime, r, g, b, a, 0);
        }
    }

    private float animTime(float timeSeconds) {
        if (animLength <= 1e-4f) return 0f;
        return animLoop ? (timeSeconds % animLength) : Math.min(timeSeconds, animLength);
    }

    private void emitBone(GlBridge.ShaderBatch batch, Bone bone, Matrix4f parent, Matrix3f parentNorm,
                          float animTime, int r, int g, int b, int a, int depth) {
        if (depth > 48) return;
        float apx = 0f, apy = 0f, apz = 0f;
        float arx = 0f, ary = 0f, arz = 0f;
        float asx = 1f, asy = 1f, asz = 1f;

        if (bone.animPos != null) {
            bone.animPos.sample(animTime, tmpPos);
            apx = -tmpPos.x / 16f;
            apy = tmpPos.y / 16f;
            apz = tmpPos.z / 16f;
        }
        if (bone.animRot != null) {
            bone.animRot.sample(animTime, tmpRot);
            arx = rad(-tmpRot.x);
            ary = rad(-tmpRot.y);
            arz = rad(tmpRot.z);
        }
        if (bone.animScale != null) {
            bone.animScale.sample(animTime, tmpScale);
            asx = tmpScale.x;
            asy = tmpScale.y;
            asz = tmpScale.z;
        }

        float rx = bone.rx + arx;
        float ry = bone.ry + ary;
        float rz = bone.rz + arz;

        Matrix4f m = new Matrix4f(parent)
                .translate(bone.px + apx, bone.py + apy, bone.pz + apz)
                .rotateZ(rz).rotateY(ry).rotateX(rx);
        if (asx != 1f || asy != 1f || asz != 1f) {
            m.scale(asx, asy, asz);
        }
        m.translate(-bone.px, -bone.py, -bone.pz);

        Matrix3f nm = new Matrix3f(parentNorm).rotateZ(rz).rotateY(ry).rotateX(rx);

        for (CubeMesh c : bone.cubes) {
            Matrix4f cm = c.hasRot
                    ? new Matrix4f(m).translate(c.px, c.py, c.pz)
                        .rotateZ(c.rz).rotateY(c.ry).rotateX(c.rx)
                        .translate(-c.px, -c.py, -c.pz)
                    : m;
            Matrix3f cnm = c.hasRot
                    ? new Matrix3f(nm).rotateZ(c.rz).rotateY(c.ry).rotateX(c.rx)
                    : nm;
            for (Quad q : c.quads) {
                batch.vertex(cm, cnm, q.x0, q.y0, q.z0, q.u0, q.v0, r, g, b, a, q.nx, q.ny, q.nz);
                batch.vertex(cm, cnm, q.x1, q.y1, q.z1, q.u1, q.v1, r, g, b, a, q.nx, q.ny, q.nz);
                batch.vertex(cm, cnm, q.x2, q.y2, q.z2, q.u2, q.v2, r, g, b, a, q.nx, q.ny, q.nz);
                batch.vertex(cm, cnm, q.x3, q.y3, q.z3, q.u3, q.v3, r, g, b, a, q.nx, q.ny, q.nz);
            }
        }

        for (Bone child : bone.children) {
            emitBone(batch, child, m, nm, animTime, r, g, b, a, depth + 1);
        }
    }

    private static Channel parseChannel(JsonElement el) {
        List<Keyframe> list = new ArrayList<>();
        if (el.isJsonArray()) {
            float[] v = parseVec3Array(el.getAsJsonArray());
            list.add(new Keyframe(0f, v[0], v[1], v[2], false));
            return new Channel(list);
        }
        if (!el.isJsonObject()) return null;
        JsonObject obj = el.getAsJsonObject();
        if (obj.has("vector") && obj.get("vector").isJsonArray()) {
            float[] v = parseVec3Array(obj.getAsJsonArray("vector"));
            list.add(new Keyframe(0f, v[0], v[1], v[2], false));
            return new Channel(list);
        }
        Map<Float, Keyframe> sorted = new TreeMap<>();
        for (Map.Entry<String, JsonElement> entry : obj.entrySet()) {
            float time;
            try {
                time = Float.parseFloat(entry.getKey());
            } catch (NumberFormatException ignored) {
                continue;
            }
            JsonElement val = entry.getValue();
            boolean smooth = false;
            float[] vec = null;
            if (val.isJsonArray()) {
                vec = parseVec3Array(val.getAsJsonArray());
            } else if (val.isJsonObject()) {
                JsonObject ko = val.getAsJsonObject();
                String mode = str(ko, "lerp_mode", "linear");
                smooth = "catmullrom".equalsIgnoreCase(mode);
                JsonElement post = ko.has("post") ? ko.get("post") : ko.get("vector");
                if (post != null && post.isJsonArray()) {
                    vec = parseVec3Array(post.getAsJsonArray());
                } else if (post != null && post.isJsonObject() && post.getAsJsonObject().has("vector")) {
                    vec = parseVec3Array(post.getAsJsonObject().getAsJsonArray("vector"));
                }
            }
            if (vec != null) {
                sorted.put(time, new Keyframe(time, vec[0], vec[1], vec[2], smooth));
            }
        }
        list.addAll(sorted.values());
        return list.isEmpty() ? null : new Channel(list);
    }

    private static float[] parseVec3Array(JsonArray arr) {
        float[] out = {0f, 0f, 0f};
        for (int i = 0; i < Math.min(3, arr.size()); i++) {
            JsonElement el = arr.get(i);
            if (el.isJsonPrimitive()) {
                try {
                    out[i] = el.getAsFloat();
                } catch (Exception ignored) {
                }
            }
        }
        return out;
    }

    private static float rad(float deg) { return (float) Math.toRadians(deg); }
    private static JsonObject obj(JsonObject o, String k) { return o != null && o.has(k) && o.get(k).isJsonObject() ? o.getAsJsonObject(k) : null; }
    private static String str(JsonObject o, String k, String def) { return o != null && o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsString() : def; }
    private static boolean bool(JsonObject o, String k, boolean def) { return o != null && o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsBoolean() : def; }
    private static float num(JsonObject o, String k, float def) {
        if (o == null || !o.has(k) || !o.get(k).isJsonPrimitive()) return def;
        try { return o.get(k).getAsFloat(); } catch (Exception ignored) { return def; }
    }
    private static float[] vec2(JsonObject o, String k) {
        float[] out = {0f, 0f};
        if (o != null && o.has(k) && o.get(k).isJsonArray()) {
            JsonArray a = o.getAsJsonArray(k);
            if (a.size() >= 2) { out[0] = a.get(0).getAsFloat(); out[1] = a.get(1).getAsFloat(); }
        }
        return out;
    }
    private static float[] vec3(JsonObject o, String k, float dx, float dy, float dz) {
        float[] out = {dx, dy, dz};
        if (o != null && o.has(k) && o.get(k).isJsonArray()) {
            JsonArray a = o.getAsJsonArray(k);
            for (int i = 0; i < Math.min(3, a.size()); i++) {
                try { out[i] = a.get(i).getAsFloat(); } catch (Exception ignored) {}
            }
        }
        return out;
    }
}
