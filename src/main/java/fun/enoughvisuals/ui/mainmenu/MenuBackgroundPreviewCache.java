package fun.enoughvisuals.ui.mainmenu;

import com.mojang.blaze3d.opengl.GlStateManager;
import fun.enoughvisuals.utils.render.GlBridge;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;
import org.lwjgl.opengl.GL11;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/** Small, lazy thumbnails generated locally without third-party image proxies. */
public final class MenuBackgroundPreviewCache {
    public static final int WIDTH = 360;
    public static final int HEIGHT = 203;
    private static final int MAX_THUMB_BYTES = 1024 * 1024;
    private static final int MAX_SOURCE_BYTES = 12 * 1024 * 1024;
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(8)).followRedirects(HttpClient.Redirect.NORMAL).build();
    private static final Map<MenuBackgroundManager.Entry, Identifier> TEXTURES = new ConcurrentHashMap<>();
    private static final Set<MenuBackgroundManager.Entry> REQUESTED = ConcurrentHashMap.newKeySet();
    private static final Map<MenuBackgroundManager.Entry, Long> RETRY_AFTER = new ConcurrentHashMap<>();

    private MenuBackgroundPreviewCache() {}

    public static Identifier texture(MenuBackgroundManager.Entry entry) {
        if (entry == MenuBackgroundManager.DEFAULT) return MenuBackgroundManager.DEFAULT_TEXTURE;
        return TEXTURES.get(entry);
    }

    public static void request(MinecraftClient client, MenuBackgroundManager.Entry entry) {
        if (client == null || entry == MenuBackgroundManager.DEFAULT) return;
        if (System.currentTimeMillis() < RETRY_AFTER.getOrDefault(entry, 0L) || !REQUESTED.add(entry)) return;
        CompletableFuture.runAsync(() -> load(client, entry));
    }

    private static void load(MinecraftClient client, MenuBackgroundManager.Entry entry) {
        try {
            Path bgRoot = client.runDirectory.toPath().resolve("enoughvisuals").resolve("backgrounds");
            Path cache = bgRoot.resolve("previews").resolve(entry.id() + ".png");
            if (Files.isRegularFile(cache) && Files.size(cache) > 0 && Files.size(cache) <= MAX_THUMB_BYTES) {
                try (InputStream in = Files.newInputStream(cache)) {
                    NativeImage cached = NativeImage.read(in);
                    client.execute(() -> register(client, entry, cached));
                    return;
                } catch (Exception ignored) {
                    Files.deleteIfExists(cache);
                }
            }

            NativeImage sourceImage = loadSourceImage(bgRoot.resolve(entry.id() + ".png"), entry.url());
            if (sourceImage == null) {
                markRetry(entry);
                return;
            }

            NativeImage thumb;
            try (sourceImage) {
                thumb = downscaleCover(sourceImage, WIDTH, HEIGHT);
            }

            try {
                writeThumbnailCache(thumb, cache);
            } catch (Exception ignored) {
                // Caching is best-effort; still show the generated thumbnail in-memory.
            }

            client.execute(() -> register(client, entry, thumb));
        } catch (Exception ignored) {
            markRetry(entry);
        }
    }

    private static NativeImage loadSourceImage(Path localFull, String url) throws Exception {
        if (Files.isRegularFile(localFull) && Files.size(localFull) > 0 && Files.size(localFull) <= MAX_SOURCE_BYTES) {
            try (InputStream in = Files.newInputStream(localFull)) {
                return NativeImage.read(in);
            } catch (Exception ignored) {
                // Fall back to remote fetch if local full-res file is unreadable.
            }
        }
        if (url == null || url.isBlank()) return null;

        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(20)).header("User-Agent", "CloudVisuals").GET().build();
        HttpResponse<InputStream> response = HTTP.send(request, HttpResponse.BodyHandlers.ofInputStream());
        if (response.statusCode() / 100 != 2) {
            try (InputStream ignored = response.body()) {}
            return null;
        }
        long expected = response.headers().firstValueAsLong("Content-Length").orElse(-1L);
        if (expected > MAX_SOURCE_BYTES) {
            try (InputStream ignored = response.body()) {}
            return null;
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream(expected > 0 && expected < MAX_SOURCE_BYTES ? (int) expected : 64 * 1024);
        try (InputStream in = response.body()) {
            byte[] buf = new byte[32 * 1024];
            int total = 0;
            for (int read; (read = in.read(buf)) >= 0;) {
                total += read;
                if (total > MAX_SOURCE_BYTES) return null;
                out.write(buf, 0, read);
            }
        }
        if (out.size() == 0) return null;
        return NativeImage.read(new ByteArrayInputStream(out.toByteArray()));
    }

    private static NativeImage downscaleCover(NativeImage src, int dstW, int dstH) {
        int srcW = Math.max(1, src.getWidth());
        int srcH = Math.max(1, src.getHeight());
        float srcAspect = (float) srcW / (float) srcH;
        float dstAspect = (float) dstW / (float) dstH;
        float cropW = srcW;
        float cropH = srcH;
        float cropX = 0f;
        float cropY = 0f;
        if (srcAspect > dstAspect) {
            cropW = srcH * dstAspect;
            cropX = (srcW - cropW) * 0.5f;
        } else {
            cropH = srcW / dstAspect;
            cropY = (srcH - cropH) * 0.5f;
        }

        NativeImage out = new NativeImage(dstW, dstH, false);
        for (int y = 0; y < dstH; y++) {
            int sy = Math.min(srcH - 1, Math.max(0, (int) (cropY + ((y + 0.5f) / dstH) * cropH)));
            for (int x = 0; x < dstW; x++) {
                int sx = Math.min(srcW - 1, Math.max(0, (int) (cropX + ((x + 0.5f) / dstW) * cropW)));
                out.setColorArgb(x, y, src.getColorArgb(sx, sy));
            }
        }
        return out;
    }

    private static void writeThumbnailCache(NativeImage image, Path target) throws Exception {
        Files.createDirectories(target.getParent());
        Path tmp = target.resolveSibling(target.getFileName() + ".part");
        Files.deleteIfExists(tmp);
        try {
            image.writeTo(tmp);
            MenuBackgroundManager.moveWithFallback(tmp, target);
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    private static void markRetry(MenuBackgroundManager.Entry entry) {
        REQUESTED.remove(entry);
        RETRY_AFTER.put(entry, System.currentTimeMillis() + 15_000L);
    }

    private static void register(MinecraftClient client, MenuBackgroundManager.Entry entry, NativeImage image) {
        try {
            Identifier id = Identifier.of("enough", "mainmenu/preview_" + entry.id().replace('-', '_'));
            NativeImageBackedTexture texture = new NativeImageBackedTexture(() -> "enough_bg_preview_" + entry.id(), image);
            client.getTextureManager().registerTexture(id, texture);
            int glId = GlBridge.textureGlId(texture);
            if (glId != 0) {
                GlStateManager._bindTexture(glId);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
                GlStateManager._bindTexture(0);
            }
            TEXTURES.put(entry, id);
            RETRY_AFTER.remove(entry);
        } catch (Exception ex) {
            image.close();
            markRetry(entry);
        }
    }
}
