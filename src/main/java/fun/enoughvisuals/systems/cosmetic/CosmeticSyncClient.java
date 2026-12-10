package fun.enoughvisuals.systems.cosmetic;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fun.enoughvisuals.systems.cosmetic.CosmeticCatalog.Entry;
import fun.enoughvisuals.systems.cosmetic.CosmeticCatalog.Slot;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * Lightweight opt-in HTTP cosmetic sync client.
 * Disabled by default; performs zero network traffic unless CosmeticSync module is enabled.
 */
public final class CosmeticSyncClient {

    public record RemoteLoadout(String hatId, String wingsId, String petId) {
        public boolean hasWorn() {
            return (hatId != null && !hatId.isEmpty()) || (wingsId != null && !wingsId.isEmpty());
        }

        public boolean hasAny() {
            return hasWorn() || (petId != null && !petId.isEmpty());
        }
    }

    private static final Gson GSON = new Gson();
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3))
            .build();

    private static final ScheduledExecutorService EXECUTOR = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "CloudVisuals-CosmeticSync");
        t.setDaemon(true);
        return t;
    });

    private record SyncSnapshot(Map<String, RemoteLoadout> byUuid, Map<String, RemoteLoadout> byName) {
        static final SyncSnapshot EMPTY = new SyncSnapshot(Map.of(), Map.of());
    }

    private static volatile SyncSnapshot snapshot = SyncSnapshot.EMPTY;

    private static volatile boolean active;
    private static volatile String serverUrl = "http://127.0.0.1:8765";
    private static volatile String room = "global";
    private static volatile String statusText = "Offline";
    private static volatile int onlineCount;
    private static ScheduledFuture<?> pollTask;

    private CosmeticSyncClient() {}

    public static synchronized void start(String url, String roomName) {
        serverUrl = normalizeUrl(url);
        room = normalizeRoom(roomName);
        active = true;
        statusText = "Connecting...";
        if (pollTask != null) {
            pollTask.cancel(false);
        }
        pollTask = EXECUTOR.scheduleWithFixedDelay(CosmeticSyncClient::syncOnce, 0L, 3000L, TimeUnit.MILLISECONDS);
    }

    public static synchronized void updateConfig(String url, String roomName) {
        String nextUrl = normalizeUrl(url);
        String nextRoom = normalizeRoom(roomName);
        boolean changed = !nextUrl.equals(serverUrl) || !nextRoom.equals(room);
        serverUrl = nextUrl;
        room = nextRoom;
        if (active && changed) {
            snapshot = SyncSnapshot.EMPTY;
            onlineCount = 0;
            pushNow();
        }
    }

    public static synchronized void stop() {
        boolean wasActive = active;
        active = false;
        statusText = "Offline";
        onlineCount = 0;
        if (pollTask != null) {
            pollTask.cancel(false);
            pollTask = null;
        }
        snapshot = SyncSnapshot.EMPTY;
        if (wasActive) {
            String urlSnapshot = serverUrl;
            String roomSnapshot = room;
            EXECUTOR.execute(() -> sendLeave(urlSnapshot, roomSnapshot));
        }
    }

    public static void pushNow() {
        if (!active) return;
        EXECUTOR.execute(CosmeticSyncClient::syncOnce);
    }

    public static boolean isActive() {
        return active;
    }

    public static String status() {
        return statusText;
    }

    public static int onlineCount() {
        return onlineCount;
    }

    public static RemoteLoadout loadoutFor(AbstractClientPlayerEntity player) {
        if (!active || player == null) return null;
        SyncSnapshot current = snapshot;
        UUID uuid = player.getUuid();
        if (uuid != null) {
            RemoteLoadout byUuid = current.byUuid().get(uuid.toString().toLowerCase(Locale.ROOT));
            if (byUuid != null) return byUuid;
        }
        String name = player.getName() != null ? player.getName().getString() : null;
        if (name != null && !name.isEmpty()) {
            return current.byName().get(name.toLowerCase(Locale.ROOT));
        }
        return null;
    }

    public static boolean hasRemoteWorn(AbstractClientPlayerEntity player) {
        RemoteLoadout loadout = loadoutFor(player);
        return loadout != null && loadout.hasWorn();
    }

    private static void syncOnce() {
        if (!active) return;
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
            applyResponse(resp.body(), uuid, name);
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

    private static void applyResponse(String json, String selfUuid, String selfName) {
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

            if (active) {
                snapshot = new SyncSnapshot(Map.copyOf(nextUuid), Map.copyOf(nextName));
                onlineCount = total;
                statusText = "Online (" + total + ")";
            }
        } catch (Exception ignored) {
        }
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

    private static String normalizeUrl(String raw) {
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
