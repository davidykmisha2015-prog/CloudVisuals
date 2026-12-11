package fun.enoughvisuals.systems.modules.modules.visual;

import fun.enoughvisuals.mixins.accessors.HandledScreenAccessor;
import fun.enoughvisuals.systems.binds.BindReadyManager;
import fun.enoughvisuals.systems.hud.CustomHotbarRenderer;
import fun.enoughvisuals.systems.hud.HudBottomInset;
import fun.enoughvisuals.systems.hud.HudDesign;
import fun.enoughvisuals.systems.modules.Module;
import fun.enoughvisuals.systems.modules.api.Category;
import fun.enoughvisuals.systems.modules.api.Register;
import fun.enoughvisuals.systems.modules.settings.BooleanSetting;
import fun.enoughvisuals.systems.modules.settings.ColorSetting;
import fun.enoughvisuals.systems.modules.settings.ModeSetting;
import fun.enoughvisuals.systems.modules.settings.SliderSetting;
import fun.enoughvisuals.utils.font.CustomFontRenderer;
import fun.enoughvisuals.utils.font.CustomFontRenderer.FontWeight;
import fun.enoughvisuals.utils.render.GlBridge;
import fun.enoughvisuals.utils.render.RenderUtil;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.slot.Slot;
import net.minecraft.util.Arm;
import net.minecraft.util.math.MathHelper;

import java.util.Locale;

/**
 * Draws the actual bound key (digits, letters, mouse buttons, special keys)
 * onto each hotbar slot in vanilla hotbar, custom hotbar, and inventory screens.
 */
@Register(
        name = "SlotMarker",
        id = "slot_marker",
        description = "Отображает клавишу каждого слота хотбара (цифры, буквы, кнопки мыши)",
        category = Category.VISUAL
)
public final class SlotMarker extends Module {

    private static SlotMarker INSTANCE;

    public final BooleanSetting onlyFilled = add(new BooleanSetting(
            "Только с предметом", "only_filled", "Показывать метку только если в слоте есть предмет", false));
    public final BooleanSetting onlyCustomKeys = add(new BooleanSetting(
            "Только кастомные", "only_custom_keys", "Скрывать стандартные 1–9 и показывать только переназначенные клавиши", false));
    public final BooleanSetting showOffhand = add(new BooleanSetting(
            "Левая рука", "show_offhand", "Показывать клавишу смены руки на слоте оффхенда", false));
    public final BooleanSetting showInInventory = add(new BooleanSetting(
            "В инвентаре", "show_in_inventory", "Показывать клавиши слотов хотбара внутри инвентаря", true));
    public final ModeSetting corner = add(new ModeSetting(
            "Позиция", "corner", "Угол отображения метки в слоте",
            "Сверху слева", "Сверху слева", "Сверху справа", "Снизу слева"));
    public final BooleanSetting background = add(new BooleanSetting(
            "Подложка", "background", "Тёмная подложка под клавишей для читаемости", true));
    public final BooleanSetting highlightSelected = add(new BooleanSetting(
            "Подсветка активного", "highlight_selected", "Подсвечивать клавишу выбранного слота цветом темы", true));
    public final SliderSetting scale = add(new SliderSetting(
            "Размер", "scale", "Масштаб текста клавиши", 1.0, 0.7, 1.4, 0.05));
    public final ColorSetting color = add(new ColorSetting(
            "Цвет", "color", "Цвет текста клавиши", 0xFFE8EBF5));

    // Zero-allocation label cache per slot (0..8 hotbar + index 9 offhand)
    private static final String[] CACHED_RAW = new String[10];
    private static final String[] CACHED_LABEL = new String[10];

    public SlotMarker() {
        INSTANCE = this;
    }

    public static SlotMarker getInstance() {
        return INSTANCE;
    }

    public static void renderVanillaHotbar(DrawContext ctx) {
        SlotMarker mod = INSTANCE;
        if (mod == null || !mod.isEnabled() || mc == null || mc.player == null || mc.options == null) return;
        if (mc.player.isSpectator() || CustomHotbarRenderer.shouldRender()) return;

        int sw = ctx.getScaledWindowWidth();
        int sh = ctx.getScaledWindowHeight();
        int selected = MathHelper.clamp(mc.player.getInventory().getSelectedSlot(), 0, 8);
        float baseY = sh - 19f - HudBottomInset.current();

        // Ensure queued vanilla hotbar items are flushed first so markers render above items.
        GlBridge.flushGui();

        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = mc.player.getInventory().getStack(slot);
            if (mod.onlyFilled.get() && (stack == null || stack.isEmpty())) continue;

            String label = mod.resolveHotbarLabel(slot);
            if (label.isEmpty()) continue;

            float slotX = sw * 0.5f - 88f + slot * 20f;
            mod.drawSlotLabel(ctx, label, slotX, baseY, 16f, slot == selected);
        }

        if (mod.showOffhand.get()) {
            ItemStack offhand = mc.player.getOffHandStack();
            if (offhand != null && !offhand.isEmpty()) {
                String label = mod.resolveOffhandLabel();
                if (!label.isEmpty()) {
                    Arm offhandArm = mc.player.getMainArm().getOpposite();
                    float offhandX = offhandArm == Arm.LEFT ? sw * 0.5f - 117f : sw * 0.5f + 101f;
                    mod.drawSlotLabel(ctx, label, offhandX, baseY, 16f, false);
                }
            }
        }
    }

    public static void renderCustomHotbar(DrawContext ctx, PlayerEntity player,
                                          float baseX, float baseY, float slotSize,
                                          float step, float width, float gap, int selectedSlot) {
        SlotMarker mod = INSTANCE;
        if (mod == null || !mod.isEnabled() || player == null || mc == null || mc.options == null) return;

        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = player.getInventory().getStack(slot);
            if (mod.onlyFilled.get() && (stack == null || stack.isEmpty())) continue;

            String label = mod.resolveHotbarLabel(slot);
            if (label.isEmpty()) continue;

            float slotX = baseX + slot * step;
            mod.drawSlotLabel(ctx, label, slotX + 1.5f, baseY + 1.5f, slotSize - 3f, slot == selectedSlot);
        }

        if (mod.showOffhand.get()) {
            ItemStack offhand = player.getOffHandStack();
            if (offhand != null && !offhand.isEmpty()) {
                String label = mod.resolveOffhandLabel();
                if (!label.isEmpty()) {
                    Arm offhandArm = player.getMainArm().getOpposite();
                    float offhandX = offhandArm == Arm.LEFT ? baseX - step : baseX + width + gap;
                    mod.drawSlotLabel(ctx, label, offhandX + 1.5f, baseY + 1.5f, slotSize - 3f, false);
                }
            }
        }
    }

    public static void renderInventoryOverlay(DrawContext ctx, HandledScreen<?> screen) {
        SlotMarker mod = INSTANCE;
        if (mod == null || !mod.isEnabled() || !mod.showInInventory.get()) return;
        if (mc == null || mc.player == null || mc.options == null || screen == null) return;

        HandledScreenAccessor accessor = (HandledScreenAccessor) screen;
        int left = accessor.enough$getX();
        int top = accessor.enough$getY();
        int selected = MathHelper.clamp(mc.player.getInventory().getSelectedSlot(), 0, 8);

        GlBridge.flushGui();

        for (Slot slot : screen.getScreenHandler().slots) {
            if (slot == null || slot.inventory != mc.player.getInventory()) continue;
            int idx = slot.getIndex();
            boolean isHotbar = idx >= 0 && idx < 9;
            boolean isOffhand = idx == 40 && mod.showOffhand.get();
            if (!isHotbar && !isOffhand) continue;

            ItemStack stack = slot.getStack();
            if (mod.onlyFilled.get() && (stack == null || stack.isEmpty())) continue;

            String label = isHotbar ? mod.resolveHotbarLabel(idx) : mod.resolveOffhandLabel();
            if (label.isEmpty()) continue;

            mod.drawSlotLabel(ctx, label, left + slot.x, top + slot.y, 16f, isHotbar && idx == selected);
        }
    }

    private void drawSlotLabel(DrawContext ctx, String label, float slotX, float slotY,
                               float slotSize, boolean selected) {
        float userScale = scale.get().floatValue();
        float baseFont = label.length() <= 1 ? 5.6f : (label.length() == 2 ? 5.1f : 4.5f);
        float fontSize = baseFont * userScale;

        float textW = CustomFontRenderer.getTextWidth(label, fontSize, FontWeight.BOLD);
        float textH = CustomFontRenderer.getTextHeight(fontSize, FontWeight.BOLD);
        float padX = background.get() ? 1.6f * userScale : 0f;
        float padY = background.get() ? 0.9f * userScale : 0f;
        float boxW = textW + padX * 2f;
        float boxH = textH + padY * 2f;

        float x;
        float y;
        String pos = corner.get();
        if ("Сверху справа".equals(pos)) {
            x = slotX + slotSize - boxW - 0.5f;
            y = slotY + 0.5f;
        } else if ("Снизу слева".equals(pos)) {
            x = slotX + 0.5f;
            y = slotY + slotSize - boxH - 0.5f;
        } else {
            x = slotX + 0.5f;
            y = slotY + 0.5f;
        }

        BindReadyManager.BindGroup activeTemplate = BindReadyManager.getInstance().activeGroup();
        int accent = activeTemplate != null ? activeTemplate.color : HudDesign.accent();

        if (background.get()) {
            int bg = selected && highlightSelected.get()
                    ? RenderUtil.withAlpha(accent, 0.28f)
                    : 0x990A0C12;
            RenderUtil.drawRoundedRect(ctx, x, y, boxW, boxH, Math.min(2.2f, boxH * 0.35f), bg);
        }

        int textColor = selected && highlightSelected.get()
                ? (0xFF000000 | (accent & 0x00FFFFFF))
                : color.get();
        float tx = x + padX;
        float ty = y + padY;

        CustomFontRenderer.drawText(ctx, label, tx + 0.45f, ty + 0.45f, fontSize, 0xCC000000, FontWeight.BOLD);
        CustomFontRenderer.drawText(ctx, label, tx, ty, fontSize, textColor, FontWeight.BOLD);
    }

    private String resolveHotbarLabel(int slot) {
        if (slot < 0 || slot >= 9 || mc.options.hotbarKeys == null || slot >= mc.options.hotbarKeys.length) {
            return "";
        }
        KeyBinding binding = mc.options.hotbarKeys[slot];
        if (binding == null || binding.isUnbound()) return "";
        String raw = binding.getBoundKeyTranslationKey();
        if (onlyCustomKeys.get() && ("key.keyboard." + (slot + 1)).equals(raw)) {
            return "";
        }
        return cachedLabel(slot, binding, raw);
    }

    private String resolveOffhandLabel() {
        KeyBinding binding = mc.options.swapHandsKey;
        if (binding == null || binding.isUnbound()) return "";
        return cachedLabel(9, binding, binding.getBoundKeyTranslationKey());
    }

    private static String cachedLabel(int cacheIndex, KeyBinding binding, String raw) {
        if (raw == null || raw.isEmpty() || "key.keyboard.unknown".equals(raw)) {
            CACHED_RAW[cacheIndex] = raw;
            CACHED_LABEL[cacheIndex] = "";
            return "";
        }
        if (raw.equals(CACHED_RAW[cacheIndex]) && CACHED_LABEL[cacheIndex] != null) {
            return CACHED_LABEL[cacheIndex];
        }
        String formatted = formatKeyLabel(binding, raw);
        CACHED_RAW[cacheIndex] = raw;
        CACHED_LABEL[cacheIndex] = formatted;
        return formatted;
    }

    private static String formatKeyLabel(KeyBinding binding, String raw) {
        String formatted = formatRawKey(raw);
        if (!formatted.isEmpty()) return formatted;

        // Fallback to Minecraft's localized key label (supports non-Latin/OEM keys too).
        String localized = binding.getBoundKeyLocalizedText() != null
                ? binding.getBoundKeyLocalizedText().getString().trim()
                : "";
        if (localized.isEmpty()) return "";
        String upper = localized.toUpperCase(Locale.ROOT);
        return upper.length() <= 4 ? upper : upper.substring(0, 4);
    }

    public static String formatRawKey(String raw) {
        if (raw == null || raw.isEmpty() || "key.keyboard.unknown".equals(raw)) {
            return "";
        }
        if (raw.startsWith("key.mouse.")) {
            String suffix = raw.substring("key.mouse.".length());
            return switch (suffix) {
                case "left" -> "LMB";
                case "right" -> "RMB";
                case "middle" -> "MMB";
                default -> "M" + suffix.toUpperCase(Locale.ROOT);
            };
        }
        if (raw.startsWith("key.keyboard.")) {
            String key = raw.substring("key.keyboard.".length());
            if (key.length() == 1) {
                return key.toUpperCase(Locale.ROOT);
            }
            if (key.startsWith("keypad.")) {
                String kp = key.substring("keypad.".length());
                return switch (kp) {
                    case "add" -> "N+";
                    case "subtract" -> "N-";
                    case "multiply" -> "N*";
                    case "divide" -> "N/";
                    case "decimal" -> "N.";
                    case "enter" -> "NE";
                    default -> "N" + kp.toUpperCase(Locale.ROOT);
                };
            }
            String mapped = switch (key) {
                case "grave.accent" -> "~";
                case "minus" -> "-";
                case "equal" -> "=";
                case "left.bracket" -> "[";
                case "right.bracket" -> "]";
                case "backslash" -> "\\";
                case "semicolon" -> ";";
                case "apostrophe" -> "'";
                case "comma" -> ",";
                case "period" -> ".";
                case "slash" -> "/";
                case "space" -> "SPC";
                case "tab" -> "TAB";
                case "caps.lock" -> "CAP";
                case "left.shift", "right.shift" -> "SHF";
                case "left.control", "right.control" -> "CTL";
                case "left.alt", "right.alt" -> "ALT";
                case "backspace" -> "BS";
                case "enter" -> "ENT";
                case "delete" -> "DEL";
                case "insert" -> "INS";
                case "home" -> "HOM";
                case "end" -> "END";
                case "page.up" -> "PGU";
                case "page.down" -> "PGD";
                case "up" -> "UP";
                case "down" -> "DN";
                case "left" -> "LT";
                case "right" -> "RT";
                default -> null;
            };
            if (mapped != null) return mapped;
            if (key.startsWith("f") && key.length() <= 3 && Character.isDigit(key.charAt(1))) {
                return key.toUpperCase(Locale.ROOT);
            }
        }
        return "";
    }
}
