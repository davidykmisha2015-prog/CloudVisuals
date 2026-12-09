package fun.enoughvisuals.systems.cosmetic;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fun.enoughvisuals.utils.system.ClientLanguage;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Lightweight 3D Bedrock cosmetic catalog: loads all 26 built-in hats/wings/pets
 * plus any custom Bedrock models placed in {@code <runDir>/cloudvisuals/cosmetics/{hat,wings,pet}/}.
 */
public final class CosmeticCatalog {

    public enum Slot {
        HAT("hat", "ui.cosmetics.category.hat", "Шляпы"),
        WINGS("wings", "ui.cosmetics.category.wings", "Крылья"),
        PET("pet", "ui.cosmetics.category.pet", "Питомцы");

        public final String folder;
        public final String langKey;
        public final String fallback;

        Slot(String folder, String langKey, String fallback) {
            this.folder = folder;
            this.langKey = langKey;
            this.fallback = fallback;
        }

        public String title() {
            return ClientLanguage.text(langKey, fallback);
        }
    }

    public static final class Entry {
        public final String id;
        public final String name;
        public final Slot slot;
        public final boolean builtin;
        private final String resourceBase;
        private final Path customDir;

        private BedrockCosmeticModel model;
        private boolean modelLoaded;
        private int previewTexId;
        private boolean previewLoaded;

        Entry(String id, String name, Slot slot, String resourceBase, Path customDir) {
            this.id = id;
            this.name = name;
            this.slot = slot;
            this.builtin = resourceBase != null;
            this.resourceBase = resourceBase;
            this.customDir = customDir;
        }

        public BedrockCosmeticModel model() {
            if (!modelLoaded) {
                modelLoaded = true;
                try (InputStream in = openModelStream()) {
                    if (in != null) model = BedrockCosmeticModel.parse(in);
                } catch (Exception ignored) {
                }
            }
            return model;
        }

        public int textureGlId() {
            BedrockCosmeticModel m = model();
            if (m == null) return 0;
            return m.ensureGlTexture(openTextureStream());
        }

        public int previewGlId() {
            if (!previewLoaded) {
                previewLoaded = true;
                try (InputStream in = openPreviewStream()) {
                    if (in != null) {
                        try (NativeImage img = NativeImage.read(in)) {
                            previewTexId = BedrockCosmeticModel.uploadCrispTexture(img);
                        }
                    }
                } catch (Exception ignored) {
                }
            }
            return previewTexId;
        }

        private InputStream openModelStream() {
            try {
                if (builtin) {
                    return CosmeticCatalog.class.getResourceAsStream(resourceBase + "/model.json");
                }
                Path p = customDir.resolve("model.json");
                return Files.exists(p) ? Files.newInputStream(p) : null;
            } catch (Exception e) {
                return null;
            }
        }

        private InputStream openTextureStream() {
            try {
                if (builtin) {
                    return CosmeticCatalog.class.getResourceAsStream(resourceBase + "/texture.png");
                }
                Path p = customDir.resolve("texture.png");
                return Files.exists(p) ? Files.newInputStream(p) : null;
            } catch (Exception e) {
                return null;
            }
        }

        private InputStream openPreviewStream() {
            try {
                if (builtin) {
                    InputStream s = CosmeticCatalog.class.getResourceAsStream(resourceBase + "/preview.png");
                    return s != null ? s : openTextureStream();
                }
                Path p = customDir.resolve("preview.png");
                if (Files.exists(p)) return Files.newInputStream(p);
                return openTextureStream();
            } catch (Exception e) {
                return null;
            }
        }
    }

    private record BuiltinDef(int id, Slot slot, String name) {}

    private static final BuiltinDef[] BUILTINS = {
            // Hats
            new BuiltinDef(201, Slot.HAT, "Bear Hat"),
            new BuiltinDef(202, Slot.HAT, "Blackhole Halo"),
            new BuiltinDef(203, Slot.HAT, "Frog Hat"),
            new BuiltinDef(204, Slot.HAT, "Pilot Hat"),

            // Wings
            new BuiltinDef(210, Slot.WINGS, "Archangel Wings"),
            new BuiltinDef(211, Slot.WINGS, "Balloon Wings"),
            new BuiltinDef(212, Slot.WINGS, "Blackhole Wings"),
            new BuiltinDef(213, Slot.WINGS, "Butterfly Wings"),
            new BuiltinDef(214, Slot.WINGS, "Draco Wings"),
            new BuiltinDef(215, Slot.WINGS, "Rocket Wings"),
            new BuiltinDef(216, Slot.WINGS, "Steampunk Wings"),
            new BuiltinDef(217, Slot.WINGS, "Techno Wings"),

            // Pets
            new BuiltinDef(220, Slot.PET, "Axolotl Pet"),
            new BuiltinDef(221, Slot.PET, "Big Cat Pet"),
            new BuiltinDef(222, Slot.PET, "Capybara Pet"),
            new BuiltinDef(223, Slot.PET, "Dragon Pet"),
            new BuiltinDef(224, Slot.PET, "Frog Pet"),
            new BuiltinDef(225, Slot.PET, "Guinea Pig Pet"),
            new BuiltinDef(226, Slot.PET, "Panda Pet"),
            new BuiltinDef(227, Slot.PET, "Patrick Pet"),
            new BuiltinDef(228, Slot.PET, "Pig Pet"),
            new BuiltinDef(229, Slot.PET, "Spongebob Pet"),
            new BuiltinDef(230, Slot.PET, "Bigear Goat Pet"),
            new BuiltinDef(231, Slot.PET, "Chekushka Pet"),
            new BuiltinDef(232, Slot.PET, "Owl Pet"),
            new BuiltinDef(233, Slot.PET, "UFO Pet")
    };

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final EnumMap<Slot, List<Entry>> BY_SLOT = new EnumMap<>(Slot.class);
    private static final EnumMap<Slot, Entry> EQUIPPED = new EnumMap<>(Slot.class);
    private static boolean initialized;

    private CosmeticCatalog() {}

    public static synchronized void initialize() {
        if (initialized) return;
        initialized = true;
        reload();
    }

    public static synchronized void reload() {
        Map<Slot, String> prevIds = new EnumMap<>(Slot.class);
        for (Slot s : Slot.values()) {
            Entry e = EQUIPPED.get(s);
            if (e != null) prevIds.put(s, e.id);
        }

        BY_SLOT.clear();
        for (Slot s : Slot.values()) {
            BY_SLOT.put(s, new ArrayList<>());
        }

        for (BuiltinDef def : BUILTINS) {
            String resBase = "/assets/pulsecosmetics/cosmetics/" + def.slot.folder + "/" + def.id;
            BY_SLOT.get(def.slot).add(new Entry(def.slot.folder + ":" + def.id, def.name, def.slot, resBase, null));
        }

        Path customRoot = customCosmeticsDir();
        if (customRoot != null) {
            for (Slot slot : Slot.values()) {
                Path slotDir = customRoot.resolve(slot.folder);
                if (!Files.isDirectory(slotDir)) continue;
                try (Stream<Path> dirs = Files.list(slotDir)) {
                    dirs.filter(Files::isDirectory).sorted().forEach(dir -> {
                        Path modelFile = dir.resolve("model.json");
                        if (!Files.exists(modelFile)) return;
                        String folderName = dir.getFileName().toString();
                        String displayName = readCustomName(modelFile, folderName);
                        BY_SLOT.get(slot).add(new Entry("custom:" + slot.folder + ":" + folderName,
                                displayName, slot, null, dir));
                    });
                } catch (Exception ignored) {
                }
            }
        }

        EQUIPPED.clear();
        Map<Slot, String> toRestore = prevIds.isEmpty() ? loadSelectionFile() : prevIds;
        for (Map.Entry<Slot, String> sel : toRestore.entrySet()) {
            Entry found = findById(sel.getKey(), sel.getValue());
            if (found != null) EQUIPPED.put(sel.getKey(), found);
        }
    }

    public static Path customCosmeticsDir() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.runDirectory == null) return null;
        return mc.runDirectory.toPath().resolve("cloudvisuals").resolve("cosmetics");
    }

    public static Path ensureCustomCosmeticsDir() {
        Path root = customCosmeticsDir();
        if (root == null) return null;
        try {
            for (Slot slot : Slot.values()) {
                Files.createDirectories(root.resolve(slot.folder));
            }
        } catch (Exception ignored) {
        }
        return root;
    }

    public static List<Entry> entries(Slot slot) {
        initialize();
        List<Entry> list = BY_SLOT.get(slot);
        return list != null ? list : List.of();
    }

    public static Entry equipped(Slot slot) {
        initialize();
        return EQUIPPED.get(slot);
    }

    public static boolean isEquipped(Entry entry) {
        return entry != null && equipped(entry.slot) == entry;
    }

    public static synchronized void toggle(Entry entry) {
        if (entry == null) return;
        initialize();
        if (EQUIPPED.get(entry.slot) == entry) {
            EQUIPPED.remove(entry.slot);
        } else {
            EQUIPPED.put(entry.slot, entry);
        }
        saveSelectionFile();
        CosmeticSyncClient.pushNow();
    }

    public static synchronized void unequip(Slot slot) {
        if (slot == null) return;
        initialize();
        if (EQUIPPED.remove(slot) != null) {
            saveSelectionFile();
            CosmeticSyncClient.pushNow();
        }
    }

    public static Entry resolve(Slot slot, String id) {
        initialize();
        return findById(slot, id);
    }

    private static Entry findById(Slot slot, String id) {
        if (id == null || id.isBlank()) return null;
        for (Entry e : BY_SLOT.getOrDefault(slot, List.of())) {
            if (id.equals(e.id)) return e;
        }
        return null;
    }

    private static String readCustomName(Path modelFile, String fallback) {
        try {
            String text = Files.readString(modelFile, StandardCharsets.UTF_8);
            var el = JsonParser.parseString(text);
            if (el.isJsonObject() && el.getAsJsonObject().has("name")) {
                String n = el.getAsJsonObject().get("name").getAsString().trim();
                if (!n.isEmpty()) return n;
            }
        } catch (Exception ignored) {
        }
        return fallback;
    }

    private static Path selectionFile() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.runDirectory == null) return null;
        return mc.runDirectory.toPath().resolve("cloudvisuals").resolve("cosmetics.json");
    }

    private static Map<Slot, String> loadSelectionFile() {
        Map<Slot, String> result = new EnumMap<>(Slot.class);
        Path file = selectionFile();
        if (file == null || !Files.exists(file)) return result;
        try {
            String raw = Files.readString(file, StandardCharsets.UTF_8);
            var parsed = JsonParser.parseString(raw);
            if (!parsed.isJsonObject()) return result;
            JsonObject obj = parsed.getAsJsonObject();
            for (Slot slot : Slot.values()) {
                if (obj.has(slot.folder) && obj.get(slot.folder).isJsonPrimitive()) {
                    result.put(slot, obj.get(slot.folder).getAsString());
                }
            }
        } catch (Exception ignored) {
        }
        return result;
    }

    private static void saveSelectionFile() {
        Path file = selectionFile();
        if (file == null) return;
        try {
            Files.createDirectories(file.getParent());
            JsonObject obj = new JsonObject();
            for (Slot slot : Slot.values()) {
                Entry e = EQUIPPED.get(slot);
                if (e != null) obj.addProperty(slot.folder, e.id);
            }
            Files.writeString(file, GSON.toJson(obj), StandardCharsets.UTF_8);
        } catch (Exception ignored) {
        }
    }
}
