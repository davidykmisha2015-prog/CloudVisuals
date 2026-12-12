package fun.enoughvisuals.systems.cosmetic;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fun.enoughvisuals.systems.cosmetic.CosmeticCatalog.Entry;
import fun.enoughvisuals.systems.cosmetic.CosmeticCatalog.Slot;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * Unified opt-in cosmetic sync client supporting:
 * <ul>
 *   <li>{@link Mode#GITHUB}: reads a SHA-256 hashed {@code players.json} file from GitHub Raw.</li>
 *   <li>{@link Mode#HTTP_SERVER}: polls a self-hosted HTTP sync room server.</li>
 * </ul>
 * Disabled by default; performs zero network traffic unless CosmeticSync module is enabled.
 */
public final class CosmeticSyncClient {

    public enum Mode {
        GITHUB,
        HTTP_SERVER;

        public static Mode fromSetting(String raw) {
            if (raw != null && raw.equalsIgnoreCase("HTTP Server")) {
                return HTTP_SERVER;
            }
            return GITHUB;
        }
    }

    public record RemoteLoadout(String hatId, String wingsId, String petId) {
        public boolean hasWorn() {
            return (hatId != null && !hatId.isEmpty()) || (wingsId != null && !wingsId.isEmpty());
        }

        public boolean hasAny() {
            return hasWorn() || (petId != null && !petId.isEmpty());
        }
    }

    public record LocalHashSnippet(String hash, String jsonEntry) {}

    public static final String DEFAULT_GITHUB_URL =
            "https://raw.githubusercontent.com/davidykmisha2015-prog/CloudVisuals/master/cosmetics/players.json";

    private static final String HASH_SALT = "azureclient:cosmetics:v1:";
    private static final int HASH_HEX_LEN = 16;
    private static final long GITHUB_POLL_MS = 45_000L;
    private static final long HTTP_POLL_MS = 3_000L;
    private static final int MAX_GITHUB_BYTES = 1_048_576;
    private static final char[] HEX = "0123456789abcdef".toCharArray();

    private static final Gson GSON = new Gson();
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private static final ScheduledExecutorService EXECUTOR = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "AzureClient-CosmeticSync");
        t.setDaemon(true);
        return t;
    });

    private record SyncSnapshot(
            Map<String, RemoteLoadout> byHash,
            Map<String, RemoteLoadout> byUuid,
            Map<String, RemoteLoadout> byName
    ) {
        static final SyncSnapshot EMPTY = new SyncSnapshot(Map.of(), Map.of(), Map.of());
    }

    private static final ConcurrentHashMap<String, String> HASH_CACHE = new ConcurrentHashMap<>();
    private static volatile SyncSnapshot snapshot = SyncSnapshot.EMPTY;

    private static volatile boolean active;
    private static volatile Mode mode = Mode.GITHUB;
    private static volatile String githubUrl = DEFAULT_GITHUB_URL;
    private static volatile String serverUrl = "http://127.0.0.1:8765";
    private static volatile String room = "global";
    private static volatile String statusText = "Offline";
    private static volatile String lastEtag;
    private static volatile int onlineCount;
    private static ScheduledFuture<?> pollTask;

    private CosmeticSyncClient() {}

    public static synchronized void start(Mode syncMode, String ghUrl, String srvUrl, String roomName) {
        mode = syncMode != null ? syncMode : Mode.GITHUB;
        githubUrl = normalizeGitHubUrl(ghUrl);
        serverUrl = normalizeServerUrl(srvUrl);
        room = normalizeRoom(roomName);
        lastEtag = null;
        active = true;
        statusText = "Connecting...";
        rescheduleLocked();
    }

    public static synchronized void updateConfig(Mode syncMode, String ghUrl, String srvUrl, String roomName) {
        Mode nextMode = syncMode != null ? syncMode : Mode.GITHUB;
        String nextGhUrl = normalizeGitHubUrl(ghUrl);
        String nextSrvUrl = normalizeServerUrl(srvUrl);
        String nextRoom = normalizeRoom(roomName);
        boolean modeChanged = nextMode != mode;
        boolean changed = modeChanged
                || !nextGhUrl.equals(githubUrl)
                || !nextSrvUrl.equals(serverUrl)
                || !nextRoom.equals(room);
        Mode prevMode = mode;
        String prevSrvUrl = serverUrl;
        String prevRoom = room;

        mode = nextMode;
        githubUrl = nextGhUrl;
        serverUrl = nextSrvUrl;
        room = nextRoom;

        if (active && changed) {
            if (prevMode == Mode.HTTP_SERVER && nextMode != Mode.HTTP_SERVER) {
                EXECUTOR.execute(() -> sendLeave(prevSrvUrl, prevRoom));
            }
            snapshot = SyncSnapshot.EMPTY;
            onlineCount = 0;
            lastEtag = null;
            statusText = "Connecting...";
            if (modeChanged) {
                rescheduleLocked();
            } else {
                refreshNow();
            }
        }
    }

    public static synchronized void stop() {
        boolean wasActive = active;
        Mode prevMode = mode;
        active = false;
        statusText = "Offline";
        onlineCount = 0;
        lastEtag = null;
        if (pollTask != null) {
            pollTask.cancel(false);
            pollTask = null;
        }
        snapshot = SyncSnapshot.EMPTY;
        if (wasActive && prevMode == Mode.HTTP_SERVER) {
            String urlSnapshot = serverUrl;
            String roomSnapshot = room;
            EXECUTOR.execute(() -> sendLeave(urlSnapshot, roomSnapshot));
        }
    }

    private static void rescheduleLocked() {
        if (pollTask != null) {
            pollTask.cancel(false);
        }
        long periodMs = mode == Mode.GITHUB ? GITHUB_POLL_MS : HTTP_POLL_MS;
        pollTask = EXECUTOR.scheduleWithFixedDelay(CosmeticSyncClient::syncOnce, 0L, periodMs, TimeUnit.MILLISECONDS);
    }

    public static void pushNow() {
        if (!active || mode != Mode.HTTP_SERVER) return;
        EXECUTOR.execute(CosmeticSyncClient::syncOnce);
    }

    public static void refreshNow() {
        if (!active) return;
        lastEtag = null;
        EXECUTOR.execute(CosmeticSyncClient::syncOnce);
    }

    public static boolean isActive() {
        return active;
    }

    public static Mode currentMode() {
        return mode;
    }

    public static String status() {
        return statusText;
    }

    public static int onlineCount() {
        return onlineCount;
    }

    /**
     * Computes the salted one-way SHA-256 identity key (16 lowercase hex chars).
     * Results are cached in a small bounded map so per-frame lookups do zero hashing work.
     */
    public static String hashIdentity(String raw) {
        if (raw == null || raw.isBlank()) return "";
        String normalized = raw.trim().toLowerCase(Locale.ROOT);
        String cached = HASH_CACHE.get(normalized);
        if (cached != null) return cached;
        if (HASH_CACHE.size() > 512) {
            HASH_CACHE.clear();
        }
        try {
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            byte[] digest = sha.digest((HASH_SALT + normalized).getBytes(StandardCharsets.UTF_8));
            int bytes = HASH_HEX_LEN / 2;
            char[] out = new char[HASH_HEX_LEN];
            for (int i = 0; i < bytes; i++) {
                int v = digest[i] & 0xFF;
                out[i * 2] = HEX[v >>> 4];
                out[i * 2 + 1] = HEX[v & 0x0F];
            }
            String hex = new String(out);
            HASH_CACHE.put(normalized, hex);
            return hex;
        } catch (Exception e) {
            return "";
        }
    }

    /**
     * Builds a ready-to-paste hashed JSON line for the local player's currently equipped cosmetics.
     * Uses the player's username so it works identically on licensed and offline servers.
     */
    public static LocalHashSnippet buildLocalHashedSnippet() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null) return null;
        String name = localName(mc);
        if (name.isEmpty()) return null;
        String hash = hashIdentity(name);
        if (hash.isEmpty()) return null;

        Entry hat = CosmeticCatalog.equipped(Slot.HAT);
        Entry wings = CosmeticCatalog.equipped(Slot.WINGS);
        Entry pet = CosmeticCatalog.equipped(Slot.PET);

        JsonObject obj = new JsonObject();
        obj.addProperty("hat", hat != null ? hat.id : "");
        obj.addProperty("wings", wings != null ? wings.id : "");
        obj.addProperty("pet", pet != null ? pet.id : "");
        return new LocalHashSnippet(hash, "\"" + hash + "\": " + GSON.toJson(obj));
    }

    public static RemoteLoadout loadoutFor(AbstractClientPlayerEntity player) {
        if (!active || player == null) return null;
        SyncSnapshot current = snapshot;
        UUID uuid = player.getUuid();
        if (uuid != null) {
            String uuidLow = uuid.toString().toLowerCase(Locale.ROOT);
            RemoteLoadout hashed = current.byHash().get(hashIdentity(uuidLow));
            if (hashed != null) return hashed;
            RemoteLoadout byUuid = current.byUuid().get(uuidLow);
            if (byUuid != null) return byUuid;
        }
        String name = player.getName() != null ? player.getName().getString() : null;
        if (name != null && !name.isEmpty()) {
            String nameLow = name.toLowerCase(Locale.ROOT);
            RemoteLoadout hashed = current.byHash().get(hashIdentity(nameLow));
            if (hashed != null) return hashed;
            return current.byName().get(nameLow);
        }
        return null;
    }

    public static boolean hasRemoteWorn(AbstractClientPlayerEntity player) {
        RemoteLoadout loadout = loadoutFor(player);
        return loadout != null && loadout.hasWorn();
    }

    private static void syncOnce() {
        if (!active) return;
        if (mode == Mode.GITHUB) {
            syncFromGitHub();
        } else {
            syncFromHttpServer();
        }
    }

    private static void syncFromGitHub() {
        String url = githubUrl;
        if (url.isEmpty()) {
            statusText = "No URL";
            return;
        }

        MinecraftClient mc = MinecraftClient.getInstance();
        String selfUuid = mc != null ? localUuid(mc) : "";
        String selfName = mc != null ? localName(mc) : "";

        try {
            HttpRequest.Builder builder = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(8))
                    .header("User-Agent", "AzureClient-CosmeticSync")
                    .header("Accept", "application/json")
                    .GET();
            String etag = lastEtag;
            if (etag != null && !etag.isEmpty()) {
                builder.header("If-None-Match", etag);
            }

            HttpResponse<InputStream> resp = HTTP.send(builder.build(), HttpResponse.BodyHandlers.ofInputStream());
            int code = resp.statusCode();
            if (code == 304) {
                try (InputStream ignored = resp.body()) {
                    // Unchanged since last fetch
                }
                if (active) {
                    statusText = "GitHub (" + onlineCount + ")";
                }
                return;
            }
            if (code != 200) {
                try (InputStream ignored = resp.body()) {
                    // Drain/close body
                }
                statusText = "HTTP " + code;
                return;
            }

            byte[] bytes = readLimited(resp.body(), MAX_GITHUB_BYTES);
            if (bytes == null) {
                statusText = "Too large";
                return;
            }
            resp.headers().firstValue("etag").ifPresent(v -> lastEtag = v);
            applyGitHubResponse(new String(bytes, StandardCharsets.UTF_8), selfUuid, selfName);
        } catch (Exception e) {
            statusText = "Unreachable";
        }
    }

    private static void syncFromHttpServer() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.getSession() == null) return;

        String url = serverUrl;
        if (url.isEmpty()) {
            statusText = "No URL";
            return;
        }

        String uuid = localUuid(mc);
        String name = localName(mc);
        Entry hat = CosmeticCatalog.equipped(Slot.HAT);
        Entry wings = CosmeticCatalog.equipped(Slot.WINGS);
        Entry pet = CosmeticCatalog.equipped(Slot.PET);

        JsonObject body = new JsonObject();
        body.addProperty("room", room);
        body.addProperty("uuid", uuid);
        body.addProperty("name", name);
        body.addProperty("hat", hat != null ? hat.id : "");
        body.addProperty("wings", wings != null ? wings.id : "");
        body.addProperty("pet", pet != null ? pet.id : "");

        try {
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(url + "/sync"))
                    .timeout(Duration.ofSeconds(3))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(GSON.toJson(body), StandardCharsets.UTF_8))
                    .build();

            HttpResponse<String> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (resp.statusCode() != 200) {
                statusText = "HTTP " + resp.statusCode();
                return;
            }
            applyServerResponse(resp.body(), uuid, name);
        } catch (Exception e) {
            statusText = "Unreachable";
        }
    }

    private static void sendLeave(String url, String roomName) {
        if (url == null || url.isEmpty()) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.getSession() == null) return;

        JsonObject body = new JsonObject();
        body.addProperty("room", roomName);
        body.addProperty("uuid", localUuid(mc));
        body.addProperty("name", localName(mc));

        try {
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(url + "/leave"))
                    .timeout(Duration.ofSeconds(2))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(GSON.toJson(body), StandardCharsets.UTF_8))
                    .build();
            HTTP.send(req, HttpResponse.BodyHandlers.discarding());
        } catch (Exception ignored) {
        }
    }

    private static void applyGitHubResponse(String json, String selfUuid, String selfName) {
        try {
            JsonElement parsed = JsonParser.parseString(json);
            if (!parsed.isJsonObject()) {
                statusText = "Bad JSON";
                return;
            }
            JsonObject root = parsed.getAsJsonObject();
            JsonObject entries = root.has("players") && root.get("players").isJsonObject()
                    ? root.getAsJsonObject("players")
                    : root;

            Map<String, RemoteLoadout> nextHash = new HashMap<>();
            Map<String, RemoteLoadout> nextUuid = new HashMap<>();
            Map<String, RemoteLoadout> nextName = new HashMap<>();

            String selfUuidLow = selfUuid.toLowerCase(Locale.ROOT);
            String selfNameLow = selfName.toLowerCase(Locale.ROOT);
            String selfUuidHash = hashIdentity(selfUuidLow);
            String selfNameHash = hashIdentity(selfNameLow);
            int total = 0;

            for (Map.Entry<String, JsonElement> entry : entries.entrySet()) {
                String rawKey = entry.getKey();
                if (rawKey == null || rawKey.isBlank() || rawKey.startsWith("_")) continue;
                if (!entry.getValue().isJsonObject()) continue;

                JsonObject po = entry.getValue().getAsJsonObject();
                RemoteLoadout loadout = new RemoteLoadout(str(po, "hat"), str(po, "wings"), str(po, "pet"));
                if (!loadout.hasAny()) continue;

                total++;
                String keyLow = rawKey.trim().toLowerCase(Locale.ROOT);
                if (isHexHash(keyLow)) {
                    String canonical = keyLow.substring(0, HASH_HEX_LEN);
                    if (canonical.equals(selfUuidHash) || canonical.equals(selfNameHash)) continue;
                    nextHash.put(canonical, loadout);
                } else if (isUuidLike(keyLow)) {
                    if (keyLow.equals(selfUuidLow)) continue;
                    nextUuid.put(keyLow, loadout);
                } else {
                    if (keyLow.equals(selfNameLow)) continue;
                    nextName.put(keyLow, loadout);
                }
            }

            if (active && mode == Mode.GITHUB) {
                snapshot = new SyncSnapshot(Map.copyOf(nextHash), Map.copyOf(nextUuid), Map.copyOf(nextName));
                onlineCount = total;
                statusText = "GitHub (" + total + ")";
            }
        } catch (Exception e) {
            statusText = "Bad JSON";
        }
    }

    private static void applyServerResponse(String json, String selfUuid, String selfName) {
        try {
            JsonElement parsed = JsonParser.parseString(json);
            if (!parsed.isJsonObject()) return;
            JsonObject root = parsed.getAsJsonObject();
            JsonObject players = root.has("players") && root.get("players").isJsonObject()
                    ? root.getAsJsonObject("players")
                    : null;
            if (players == null) return;

            Map<String, RemoteLoadout> nextUuid = new HashMap<>();
            Map<String, RemoteLoadout> nextName = new HashMap<>();
            String selfUuidLow = selfUuid.toLowerCase(Locale.ROOT);
            String selfNameLow = selfName.toLowerCase(Locale.ROOT);
            int total = 0;

            for (Map.Entry<String, JsonElement> entry : players.entrySet()) {
                if (!entry.getValue().isJsonObject()) continue;
                total++;
                String pUuid = entry.getKey().toLowerCase(Locale.ROOT);
                JsonObject po = entry.getValue().getAsJsonObject();
                String pName = str(po, "name");
                if (pUuid.equals(selfUuidLow) || (!pName.isEmpty() && pName.equalsIgnoreCase(selfNameLow))) {
                    continue;
                }
                RemoteLoadout loadout = new RemoteLoadout(str(po, "hat"), str(po, "wings"), str(po, "pet"));
                if (!loadout.hasAny()) continue;
                nextUuid.put(pUuid, loadout);
                if (!pName.isEmpty()) {
                    nextName.put(pName.toLowerCase(Locale.ROOT), loadout);
                }
            }

            if (active && mode == Mode.HTTP_SERVER) {
                snapshot = new SyncSnapshot(Map.of(), Map.copyOf(nextUuid), Map.copyOf(nextName));
                onlineCount = total;
                statusText = "Online (" + total + ")";
            }
        } catch (Exception ignored) {
        }
    }

    private static byte[] readLimited(InputStream in, int maxBytes) throws Exception {
        try (InputStream stream = in) {
            ByteArrayOutputStream out = new ByteArrayOutputStream(4096);
            byte[] buf = new byte[8192];
            int total = 0;
            int read;
            while ((read = stream.read(buf)) != -1) {
                total += read;
                if (total > maxBytes) return null;
                out.write(buf, 0, read);
            }
            return out.toByteArray();
        }
    }

    private static boolean isHexHash(String key) {
        int len = key.length();
        if (len != HASH_HEX_LEN && len != 64) return false;
        for (int i = 0; i < len; i++) {
            char c = key.charAt(i);
            boolean hex = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f');
            if (!hex) return false;
        }
        return true;
    }

    private static boolean isUuidLike(String key) {
        return key.length() == 36 && key.charAt(8) == '-' && key.charAt(13) == '-'
                && key.charAt(18) == '-' && key.charAt(23) == '-';
    }

    private static String localUuid(MinecraftClient mc) {
        if (mc.player != null && mc.player.getUuid() != null) {
            return mc.player.getUuid().toString();
        }
        if (mc.getSession() != null && mc.getSession().getUuidOrNull() != null) {
            return mc.getSession().getUuidOrNull().toString();
        }
        return "";
    }

    private static String localName(MinecraftClient mc) {
        if (mc.player != null && mc.player.getName() != null) {
            return mc.player.getName().getString();
        }
        if (mc.getSession() != null && mc.getSession().getUsername() != null) {
            return mc.getSession().getUsername();
        }
        return "";
    }

    private static String normalizeGitHubUrl(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        if (s.isEmpty()) return "";
        if (!s.startsWith("http://") && !s.startsWith("https://")) {
            s = "https://" + s;
        }
        // Convert regular github.com/<owner>/<repo>/blob/<branch>/<path> links to raw.githubusercontent.com
        if (s.startsWith("https://github.com/")) {
            String rest = s.substring("https://github.com/".length());
            int blobIdx = rest.indexOf("/blob/");
            if (blobIdx > 0) {
                s = "https://raw.githubusercontent.com/"
                        + rest.substring(0, blobIdx) + "/"
                        + rest.substring(blobIdx + "/blob/".length());
            }
        }
        return s;
    }

    private static String normalizeServerUrl(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        if (s.isEmpty()) return "";
        if (!s.startsWith("http://") && !s.startsWith("https://")) {
            s = "http://" + s;
        }
        while (s.endsWith("/")) s = s.substring(0, s.length() - 1);
        return s;
    }

    private static String normalizeRoom(String raw) {
        if (raw == null || raw.isBlank()) return "global";
        return raw.trim();
    }

    private static String str(JsonObject o, String k) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsString().trim() : "";
    }
}
