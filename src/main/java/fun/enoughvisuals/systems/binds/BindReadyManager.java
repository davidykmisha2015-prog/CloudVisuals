package fun.enoughvisuals.systems.binds;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fun.enoughvisuals.systems.hud.HudNotificationCenter;
import fun.enoughvisuals.systems.modules.modules.visual.SlotMarker;
import fun.enoughvisuals.utils.sound.EnoughSoundPlayer;
import fun.enoughvisuals.utils.system.BindKeyUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;

import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.AccessDeniedException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Monolithic manager for BindTemplate: hotbar keybind templates (slots 1..9 + offhand)
 * with custom names, badge colors, optional hotkeys, and one-click live switching.
 */
public final class BindReadyManager {

    public static final int SLOT_COUNT = 10; // 0..8 = hotbar slots 1..9, 9 = offhand (swapHandsKey)

    public static final int[] PALETTE = {
            0xFF8B5CFF, // Violet
            0xFF4CC9F0, // Sky
            0xFF34D399, // Emerald
            0xFFFBBF24, // Amber
            0xFFFB7185, // Rose
            0xFFFF7A59, // Coral
            0xFF6366F1, // Indigo
            0xFF2DD4BF, // Mint
            0xFFE879F9, // Fuchsia
            0xFFE8EBF5  // Ice White
    };

    public static final class BindGroup {
        public final String id;
        public String name;
        public int color;
        public int toggleKey;
        /** Minecraft InputUtil translation keys (e.g. "key.keyboard.r", "key.mouse.4", "" = unchanged/unbound). */
        public final String[] slotKeys = new String[SLOT_COUNT];

        public BindGroup(String id, String name, int color, int toggleKey) {
            this.id = id;
            this.name = name;
            this.color = 0xFF000000 | (color & 0x00FFFFFF);
            this.toggleKey = toggleKey;
            Arrays.fill(this.slotKeys, "");
        }

        public int customKeyCount() {
            int count = 0;
            for (int i = 0; i < 9; i++) {
                String k = slotKeys[i];
                if (k != null && !k.isEmpty() && !("key.keyboard." + (i + 1)).equals(k)) {
                    count++;
                }
            }
            if (slotKeys[9] != null && !slotKeys[9].isEmpty() && !"key.keyboard.f".equals(slotKeys[9])) {
                count++;
            }
            return count;
        }
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final BindReadyManager INSTANCE = new BindReadyManager();

    private final List<BindGroup> groups = new ArrayList<>();
    private volatile String activeGroupId;
    private volatile BindGroup activeGroupCache;
    private boolean initialized;

    private BindReadyManager() {
    }

    public static BindReadyManager getInstance() {
        return INSTANCE;
    }

    public synchronized void initialize() {
        if (initialized) return;
        initialized = true;
        load();
        refreshActiveCache();
    }

    public synchronized List<BindGroup> getGroups() {
        initialize();
        return List.copyOf(groups);
    }

    public synchronized BindGroup getGroup(String id) {
        initialize();
        if (id == null) return null;
        for (BindGroup group : groups) {
            if (group.id.equals(id)) return group;
        }
        return null;
    }

    public BindGroup activeGroup() {
        return activeGroupCache;
    }

    public boolean isActive(String id) {
        return id != null && id.equals(activeGroupId);
    }

    public synchronized BindGroup createGroup(String name) {
        initialize();
        String clean = sanitizeName(name);
        if (clean.isEmpty()) {
            clean = "Template " + (groups.size() + 1);
        }
        int color = PALETTE[groups.size() % PALETTE.length];
        BindGroup group = new BindGroup(UUID.randomUUID().toString(), clean, color, BindKeyUtil.NONE);
        fillFromCurrentHotbar(group);
        groups.add(group);
        save();
        return group;
    }

    public synchronized boolean deleteGroup(String id) {
        initialize();
        boolean removed = groups.removeIf(g -> g.id.equals(id));
        if (removed) {
            if (id != null && id.equals(activeGroupId)) {
                activeGroupId = null;
                refreshActiveCache();
            }
            save();
        }
        return removed;
    }

    public synchronized void setGroupName(String id, String name) {
        BindGroup group = getGroup(id);
        if (group == null) return;
        String clean = sanitizeName(name);
        if (clean.isEmpty()) return;
        if (!clean.equals(group.name)) {
            group.name = clean;
            refreshActiveCache();
            save();
        }
    }

    public synchronized void setGroupColor(String id, int color) {
        BindGroup group = getGroup(id);
        if (group == null) return;
        int normalized = 0xFF000000 | (color & 0x00FFFFFF);
        if (group.color != normalized) {
            group.color = normalized;
            refreshActiveCache();
            save();
        }
    }

    public synchronized void setGroupToggleKey(String id, int keyCode) {
        BindGroup group = getGroup(id);
        if (group == null) return;
        int normalized = keyCode < 0 ? BindKeyUtil.NONE : keyCode;
        if (group.toggleKey != normalized) {
            group.toggleKey = normalized;
            save();
        }
    }

    public synchronized void setSlotKey(String id, int slotIndex, String translationKey) {
        BindGroup group = getGroup(id);
        if (group == null || slotIndex < 0 || slotIndex >= SLOT_COUNT) return;
        String normalized = translationKey == null ? "" : translationKey.trim();
        group.slotKeys[slotIndex] = normalized;
        if (isActive(id)) {
            applySingleSlotToMinecraft(slotIndex, normalized);
        }
        save();
    }

    public synchronized void captureCurrentHotbar(String id) {
        BindGroup group = getGroup(id);
        if (group == null) return;
        fillFromCurrentHotbar(group);
        save();
    }

    public synchronized void resetToDefaultHotbar(String id) {
        BindGroup group = getGroup(id);
        if (group == null) return;
        for (int i = 0; i < 9; i++) {
            group.slotKeys[i] = "key.keyboard." + (i + 1);
        }
        group.slotKeys[9] = "key.keyboard.f";
        if (isActive(id)) {
            applyHotbarToMinecraft(group);
        }
        save();
    }

    /** Applies all hotbar + offhand keybinds of this template directly to Minecraft options. */
    public synchronized boolean applyGroup(String id) {
        BindGroup group = getGroup(id);
        if (group == null) return false;
        activeGroupId = group.id;
        refreshActiveCache();
        applyHotbarToMinecraft(group);
        save();
        return true;
    }

    /** Clears the active badge marker without overwriting Minecraft's current binds. */
    public synchronized void deactivate() {
        if (activeGroupId != null) {
            activeGroupId = null;
            refreshActiveCache();
            save();
        }
    }

    /** Switches to a hotbar BindTemplate when its assigned hotkey is pressed in-game. */
    public void onKeyPress(int keyCode) {
        if (keyCode < 0) return;
        initialize();

        BindGroup matched = null;
        synchronized (this) {
            for (BindGroup group : groups) {
                if (group.toggleKey != BindKeyUtil.NONE && group.toggleKey == keyCode) {
                    matched = group;
                    break;
                }
            }
        }
        if (matched != null) {
            applyGroup(matched.id);
            EnoughSoundPlayer.playScroll();
            HudNotificationCenter.info("BindTemplate · " + matched.name);
        }
    }

    public static String keyTranslationFromKeyboard(int glfwKey) {
        if (glfwKey < 0) return "";
        InputUtil.Key key = InputUtil.Type.KEYSYM.createFromCode(glfwKey);
        return key != null ? key.getTranslationKey() : "";
    }

    public static String keyTranslationFromMouse(int glfwButton) {
        if (glfwButton < 0) return "";
        InputUtil.Key key = InputUtil.Type.MOUSE.createFromCode(glfwButton);
        return key != null ? key.getTranslationKey() : "";
    }

    public static String formatTranslationKey(String translationKey) {
        if (translationKey == null || translationKey.isBlank() || "key.keyboard.unknown".equals(translationKey)) {
            return "—";
        }
        String formatted = SlotMarker.formatRawKey(translationKey);
        if (!formatted.isEmpty()) return formatted;
        try {
            InputUtil.Key key = InputUtil.fromTranslationKey(translationKey);
            String localized = key.getLocalizedText().getString().trim();
            if (!localized.isEmpty()) {
                String upper = localized.toUpperCase(Locale.ROOT);
                return upper.length() <= 5 ? upper : upper.substring(0, 5);
            }
        } catch (Exception ignored) {
        }
        return translationKey;
    }

    private void refreshActiveCache() {
        if (activeGroupId == null) {
            activeGroupCache = null;
            return;
        }
        BindGroup found = null;
        for (BindGroup group : groups) {
            if (group.id.equals(activeGroupId)) {
                found = group;
                break;
            }
        }
        activeGroupCache = found;
        if (found == null) activeGroupId = null;
    }

    private static void fillFromCurrentHotbar(BindGroup group) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc != null && mc.options != null && mc.options.hotbarKeys != null) {
            int len = Math.min(9, mc.options.hotbarKeys.length);
            for (int i = 0; i < len; i++) {
                KeyBinding kb = mc.options.hotbarKeys[i];
                group.slotKeys[i] = (kb != null && !kb.isUnbound()) ? kb.getBoundKeyTranslationKey() : "";
            }
            KeyBinding off = mc.options.swapHandsKey;
            group.slotKeys[9] = (off != null && !off.isUnbound()) ? off.getBoundKeyTranslationKey() : "";
        } else {
            for (int i = 0; i < 9; i++) {
                group.slotKeys[i] = "key.keyboard." + (i + 1);
            }
            group.slotKeys[9] = "key.keyboard.f";
        }
    }

    private static void applyHotbarToMinecraft(BindGroup group) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.options == null || mc.options.hotbarKeys == null) return;
        int len = Math.min(9, mc.options.hotbarKeys.length);
        for (int i = 0; i < len; i++) {
            applyKeyBinding(mc.options.hotbarKeys[i], group.slotKeys[i]);
        }
        if (mc.options.swapHandsKey != null && group.slotKeys[9] != null && !group.slotKeys[9].isEmpty()) {
            applyKeyBinding(mc.options.swapHandsKey, group.slotKeys[9]);
        }
        KeyBinding.updateKeysByCode();
        try {
            mc.options.write();
        } catch (Exception ignored) {
        }
    }

    private static void applySingleSlotToMinecraft(int slotIndex, String translationKey) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.options == null) return;
        if (slotIndex >= 0 && slotIndex < 9 && mc.options.hotbarKeys != null && slotIndex < mc.options.hotbarKeys.length) {
            applyKeyBinding(mc.options.hotbarKeys[slotIndex], translationKey);
        } else if (slotIndex == 9 && mc.options.swapHandsKey != null) {
            applyKeyBinding(mc.options.swapHandsKey, translationKey);
        } else {
            return;
        }
        KeyBinding.updateKeysByCode();
        try {
            mc.options.write();
        } catch (Exception ignored) {
        }
    }

    private static void applyKeyBinding(KeyBinding binding, String translationKey) {
        if (binding == null) return;
        if (translationKey == null || translationKey.isBlank() || "key.keyboard.unknown".equals(translationKey)) {
            binding.setBoundKey(InputUtil.UNKNOWN_KEY);
            return;
        }
        try {
            binding.setBoundKey(InputUtil.fromTranslationKey(translationKey));
        } catch (Exception ignored) {
        }
    }

    private static Path storageFile() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.runDirectory == null) return null;
        return mc.runDirectory.toPath().resolve("cloudvisuals").resolve("bindtemplates.json");
    }

    private void load() {
        Path file = storageFile();
        if (file == null || !Files.isRegularFile(file)) return;
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            JsonElement parsed = JsonParser.parseReader(reader);
            if (parsed == null || !parsed.isJsonObject()) return;
            JsonObject root = parsed.getAsJsonObject();
            String savedActive = readString(root, "activeId");
            JsonElement arrEl = root.get("templates");
            if (arrEl == null || !arrEl.isJsonArray()) return;

            groups.clear();
            for (JsonElement el : arrEl.getAsJsonArray()) {
                if (el == null || !el.isJsonObject()) continue;
                try {
                    JsonObject obj = el.getAsJsonObject();
                    String id = readString(obj, "id");
                    String name = sanitizeName(readString(obj, "name"));
                    if (name.isEmpty()) continue;
                    if (id == null || id.isBlank()) id = UUID.randomUUID().toString();
                    int color = readInt(obj, "color", PALETTE[groups.size() % PALETTE.length]);
                    int toggleKey = readInt(obj, "toggleKey", BindKeyUtil.NONE);

                    BindGroup group = new BindGroup(id, name, color, toggleKey);
                    JsonElement slotsEl = obj.get("slots");
                    if (slotsEl != null && slotsEl.isJsonArray()) {
                        JsonArray slots = slotsEl.getAsJsonArray();
                        int count = Math.min(SLOT_COUNT, slots.size());
                        for (int i = 0; i < count; i++) {
                            JsonElement s = slots.get(i);
                            if (s != null && s.isJsonPrimitive() && s.getAsJsonPrimitive().isString()) {
                                group.slotKeys[i] = s.getAsString().trim();
                            }
                        }
                    } else {
                        fillFromCurrentHotbar(group);
                    }
                    groups.add(group);
                } catch (RuntimeException ignored) {
                }
            }
            activeGroupId = savedActive;
        } catch (Exception ignored) {
        }
    }

    private void save() {
        Path file = storageFile();
        if (file == null) return;
        try {
            Files.createDirectories(file.getParent());
            JsonObject root = new JsonObject();
            root.addProperty("version", 2);
            if (activeGroupId != null) root.addProperty("activeId", activeGroupId);
            JsonArray arr = new JsonArray();
            for (BindGroup group : groups) {
                JsonObject obj = new JsonObject();
                obj.addProperty("id", group.id);
                obj.addProperty("name", group.name);
                obj.addProperty("color", group.color);
                obj.addProperty("toggleKey", group.toggleKey);
                JsonArray slots = new JsonArray();
                for (int i = 0; i < SLOT_COUNT; i++) {
                    slots.add(group.slotKeys[i] != null ? group.slotKeys[i] : "");
                }
                obj.add("slots", slots);
                arr.add(obj);
            }
            root.add("templates", arr);

            Path tmp = Files.createTempFile(file.getParent(), "bindtemplates-", ".part");
            try {
                Files.writeString(tmp, GSON.toJson(root), StandardCharsets.UTF_8);
                try {
                    Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException | AccessDeniedException ignored) {
                    Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(tmp);
            }
        } catch (Exception ignored) {
        }
    }

    private static String sanitizeName(String raw) {
        if (raw == null) return "";
        String cleaned = raw.trim().replaceAll("[\\r\\n\\t]", " ");
        return cleaned.length() > 28 ? cleaned.substring(0, 28) : cleaned;
    }

    private static String readString(JsonObject obj, String key) {
        JsonElement el = obj.get(key);
        return el != null && el.isJsonPrimitive() && el.getAsJsonPrimitive().isString() ? el.getAsString() : null;
    }

    private static int readInt(JsonObject obj, String key, int fallback) {
        JsonElement el = obj.get(key);
        return el != null && el.isJsonPrimitive() && el.getAsJsonPrimitive().isNumber() ? el.getAsInt() : fallback;
    }
}
