package fun.enoughvisuals.ui.clickgui.components;

import fun.enoughvisuals.systems.cosmetic.CosmeticCatalog;
import fun.enoughvisuals.systems.cosmetic.CosmeticCatalog.Entry;
import fun.enoughvisuals.systems.cosmetic.CosmeticCatalog.Slot;
import fun.enoughvisuals.systems.cosmetic.CosmeticSyncClient;
import fun.enoughvisuals.systems.cosmetic.CosmeticWorldRenderer;
import fun.enoughvisuals.systems.hud.HudNotificationCenter;
import fun.enoughvisuals.ui.clickgui.MenuScreen;
import fun.enoughvisuals.utils.font.CustomFontRenderer;
import fun.enoughvisuals.utils.font.CustomFontRenderer.FontWeight;
import fun.enoughvisuals.utils.font.SolarIcons;
import fun.enoughvisuals.utils.render.GlBridge;
import fun.enoughvisuals.utils.render.RenderUtil;
import fun.enoughvisuals.utils.render.StencilUtil;
import fun.enoughvisuals.utils.sound.EnoughSoundPlayer;
import fun.enoughvisuals.utils.system.ClientLanguage;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Util;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Clean card-grid browser for lightweight 3D Bedrock cosmetics (Hats, Wings, Pets)
 * with preview thumbnails, one-click equip/unequip, and custom folder support.
 */
final class CosmeticsToolPage {

    private record Bounds(float x, float y, float w, float h) {
        boolean contains(float mx, float my) {
            return mx >= x && mx <= x + w && my >= y && my <= y + h;
        }
    }

    private Slot activeSlot = Slot.HAT;
    private float scroll;
    private float scrollTarget;
    private float maxScroll;
    private float scale = 1f;
    private float gridX, gridY, gridW, gridH;

    private final EnumMap<Slot, Bounds> tabBounds = new EnumMap<>(Slot.class);
    private final Map<Entry, Bounds> cardBounds = new HashMap<>();
    private final Map<String, Float> hoverAnim = new HashMap<>();
    private final Map<String, Float> spinAngle = new HashMap<>();
    private static final long START_NANOS = System.nanoTime();
    private Bounds unequipBounds;
    private Bounds copyHashBounds;
    private Bounds folderBounds;
    private Bounds reloadBounds;
    private long copyFlashUntilMs;

    void activate() {
        CosmeticCatalog.initialize();
        scroll = scrollTarget = 0f;
    }

    void render(DrawContext ctx, float x, float y, float width, float height, float scale,
                int mouseX, int mouseY, float alpha, String searchQuery) {
        this.scale = scale;
        float frame = RenderUtil.getFrameDelta();
        scroll = RenderUtil.animate(scroll, scrollTarget, 0.28f, frame);

        tabBounds.clear();
        cardBounds.clear();

        float topH = 22f * scale;
        float gap = 5f * scale;
        float cursorX = x;

        // Category tabs: Hats / Wings / Pets
        for (Slot slot : Slot.values()) {
            int count = CosmeticCatalog.entries(slot).size();
            String label = slot.title() + " (" + count + ")";
            float textSize = 6.3f * scale;
            float tabW = CustomFontRenderer.getTextWidth(label, textSize, FontWeight.SEMIBOLD) + 14f * scale;
            float tabH = 18f * scale;
            float tabY = y + (topH - tabH) * 0.5f;
            Bounds b = new Bounds(cursorX, tabY, tabW, tabH);
            tabBounds.put(slot, b);

            boolean active = slot == activeSlot;
            boolean hovered = b.contains(mouseX, mouseY);
            float h = animateHover("tab:" + slot.name(), (hovered || active) ? 1f : 0f, frame);
            int bg = active
                    ? RenderUtil.withAlpha(MenuScreen.ACCENT, 0.24f * alpha)
                    : RenderUtil.withAlpha(RenderUtil.lerpColor(MenuScreen.CARD_BG, MenuScreen.CARD_HOVER, h), 0.88f * alpha);
            RenderUtil.drawRoundedRect(ctx, cursorX, tabY, tabW, tabH, 6.5f * scale, bg);
            if (active) {
                RenderUtil.drawRoundedOutline(ctx, cursorX + 0.4f * scale, tabY + 0.4f * scale,
                        tabW - 0.8f * scale, tabH - 0.8f * scale, 6.1f * scale, 0.6f * scale,
                        RenderUtil.withAlpha(MenuScreen.ACCENT_LIGHT, 0.45f * alpha));
            }
            int textColor = active ? MenuScreen.TEXT_WHITE
                    : RenderUtil.lerpColor(MenuScreen.TEXT_GRAY, MenuScreen.TEXT_WHITE, h * 0.6f);
            float ty = tabY + (tabH - CustomFontRenderer.getTextHeight(textSize, FontWeight.SEMIBOLD)) * 0.5f;
            CustomFontRenderer.drawCenteredText(ctx, label, cursorX + tabW * 0.5f, ty, textSize,
                    RenderUtil.withAlpha(textColor, alpha), FontWeight.SEMIBOLD);

            cursorX += tabW + 4.5f * scale;
        }

        // Right-side utility buttons: Reload, Folder, Copy Hash, Unequip
        float btnH = 18f * scale;
        float btnY = y + (topH - btnH) * 0.5f;
        float rightX = x + width;

        float iconBtnW = 18f * scale;
        reloadBounds = new Bounds(rightX - iconBtnW, btnY, iconBtnW, btnH);
        drawIconButton(ctx, reloadBounds, SolarIcons.REFRESH, "btn:reload", mouseX, mouseY, alpha, frame);
        rightX -= iconBtnW + 4f * scale;

        folderBounds = new Bounds(rightX - iconBtnW, btnY, iconBtnW, btnH);
        drawIconButton(ctx, folderBounds, SolarIcons.FOLDER, "btn:folder", mouseX, mouseY, alpha, frame);
        rightX -= iconBtnW + 4f * scale;

        copyHashBounds = new Bounds(rightX - iconBtnW, btnY, iconBtnW, btnH);
        boolean copiedFlash = System.currentTimeMillis() < copyFlashUntilMs;
        drawIconButton(ctx, copyHashBounds, copiedFlash ? SolarIcons.CHECK : SolarIcons.COPY,
                "btn:copy_hash", mouseX, mouseY, alpha, frame, copiedFlash ? 0xFF7BF1A8 : 0);
        rightX -= iconBtnW + 4f * scale;

        Entry equipped = CosmeticCatalog.equipped(activeSlot);
        if (equipped != null) {
            String clearLabel = ClientLanguage.text("ui.cosmetics.unequip", "Снять");
            float clearSize = 6.0f * scale;
            float clearW = CustomFontRenderer.getTextWidth(clearLabel, clearSize, FontWeight.SEMIBOLD) + 12f * scale;
            unequipBounds = new Bounds(rightX - clearW, btnY, clearW, btnH);
            boolean hov = unequipBounds.contains(mouseX, mouseY);
            float h = animateHover("btn:unequip", hov ? 1f : 0f, frame);
            RenderUtil.drawRoundedRect(ctx, unequipBounds.x, unequipBounds.y, unequipBounds.w, unequipBounds.h, 6.5f * scale,
                    RenderUtil.withAlpha(RenderUtil.lerpColor(MenuScreen.CARD_BG, 0xFF42222B, h), 0.90f * alpha));
            float ty = unequipBounds.y + (unequipBounds.h - CustomFontRenderer.getTextHeight(clearSize, FontWeight.SEMIBOLD)) * 0.5f;
            CustomFontRenderer.drawCenteredText(ctx, clearLabel, unequipBounds.x + unequipBounds.w * 0.5f, ty, clearSize,
                    RenderUtil.withAlpha(RenderUtil.lerpColor(MenuScreen.TEXT_GRAY, 0xFFFF9AA8, h), alpha), FontWeight.SEMIBOLD);
        } else {
            unequipBounds = null;
        }

        if (CosmeticSyncClient.isActive()) {
            String syncLabel = CosmeticSyncClient.status();
            float syncSize = 5.6f * scale;
            float syncW = CustomFontRenderer.getTextWidth(syncLabel, syncSize, FontWeight.SEMIBOLD) + 12f * scale;
            float syncX = (unequipBounds != null ? unequipBounds.x : rightX) - syncW - 4f * scale;
            if (syncX > cursorX + 4f * scale) {
                boolean ok = syncLabel.startsWith("Online") || syncLabel.startsWith("GitHub");
                int pillBg = ok ? 0xFF193529 : MenuScreen.CARD_BG;
                int pillText = ok ? 0xFF7BF1A8 : MenuScreen.TEXT_DIM;
                RenderUtil.drawRoundedRect(ctx, syncX, btnY, syncW, btnH, 6.5f * scale,
                        RenderUtil.withAlpha(pillBg, 0.90f * alpha));
                float ty = btnY + (btnH - CustomFontRenderer.getTextHeight(syncSize, FontWeight.SEMIBOLD)) * 0.5f;
                CustomFontRenderer.drawCenteredText(ctx, syncLabel, syncX + syncW * 0.5f, ty, syncSize,
                        RenderUtil.withAlpha(pillText, alpha), FontWeight.SEMIBOLD);
            }
        }

        // Grid viewport
        gridX = x;
        gridY = y + topH + gap;
        gridW = width;
        gridH = Math.max(24f * scale, height - topH - gap);

        List<Entry> filtered = filterEntries(activeSlot, searchQuery);
        if (filtered.isEmpty()) {
            maxScroll = 0f;
            scrollTarget = 0f;
            CustomFontRenderer.drawCenteredText(ctx,
                    ClientLanguage.text("ui.cosmetics.not_found", "Косметика не найдена"),
                    gridX + gridW * 0.5f, gridY + gridH * 0.44f, 7.0f * scale,
                    RenderUtil.withAlpha(MenuScreen.TEXT_DIM, 0.85f * alpha), FontWeight.REGULAR);
            return;
        }

        int cols = gridW / scale >= 340f ? 4 : 3;
        float cardGap = 6.5f * scale;
        float cardW = (gridW - cardGap * (cols - 1)) / (float) cols;
        float cardH = 74f * scale;
        int rows = (filtered.size() + cols - 1) / cols;
        float totalH = rows * cardH + Math.max(0, rows - 1) * cardGap + 4f * scale;
        maxScroll = Math.max(0f, totalH - gridH);
        scrollTarget = Math.max(-maxScroll, Math.min(0f, scrollTarget));

        GlBridge.flushGui();
        StencilUtil.enableScissor(gridX - 1f * scale, gridY - 1f * scale, gridW + 2f * scale, gridH + 2f * scale);

        for (int i = 0; i < filtered.size(); i++) {
            Entry entry = filtered.get(i);
            int col = i % cols;
            int row = i / cols;
            float cx = gridX + col * (cardW + cardGap);
            float cy = gridY + row * (cardH + cardGap) + scroll;

            if (cy + cardH < gridY - 10f * scale || cy > gridY + gridH + 10f * scale) {
                continue;
            }

            Bounds cb = new Bounds(cx, cy, cardW, cardH);
            cardBounds.put(entry, cb);

            boolean isEq = CosmeticCatalog.isEquipped(entry);
            boolean hov = cb.contains(mouseX, mouseY) && mouseY >= gridY && mouseY <= gridY + gridH;
            float h = animateHover("card:" + entry.id, hov ? 1f : 0f, frame);

            int cardBg = RenderUtil.lerpColor(
                    RenderUtil.withAlpha(MenuScreen.CARD_BG, 0.92f * alpha),
                    RenderUtil.withAlpha(MenuScreen.CARD_HOVER, 0.96f * alpha),
                    h * 0.85f);
            if (isEq) {
                cardBg = RenderUtil.lerpColor(cardBg, RenderUtil.withAlpha(MenuScreen.ACCENT, 0.22f * alpha), 0.35f);
            }
            RenderUtil.drawRoundedRect(ctx, cx, cy, cardW, cardH, 8.0f * scale, cardBg);
            if (isEq) {
                RenderUtil.drawRoundedOutline(ctx, cx + 0.5f * scale, cy + 0.5f * scale,
                        cardW - 1.0f * scale, cardH - 1.0f * scale, 7.5f * scale, 0.8f * scale,
                        RenderUtil.withAlpha(MenuScreen.ACCENT_LIGHT, 0.72f * alpha));
            } else if (h > 0.05f) {
                RenderUtil.drawRoundedOutline(ctx, cx + 0.5f * scale, cy + 0.5f * scale,
                        cardW - 1.0f * scale, cardH - 1.0f * scale, 7.5f * scale, 0.6f * scale,
                        RenderUtil.withAlpha(0xFFFFFF, 0.09f * h * alpha));
            }

            // Live 3D model preview
            float thumbAreaH = 44f * scale;
            float baseYaw = entry.slot == Slot.WINGS ? 152f : 28f;
            float spin = spinAngle.getOrDefault(entry.id, 0f);
            if (hov || isEq) {
                spin = (spin + frame * (hov ? 75f : 22f)) % 360f;
            } else if (spin > 0.1f) {
                spin = RenderUtil.animate(spin, 0f, 0.12f, frame);
            }
            spinAngle.put(entry.id, spin);
            float timeSec = (hov || isEq) ? (float) ((System.nanoTime() - START_NANOS) / 1.0e9) : 0f;
            CosmeticWorldRenderer.renderGuiPreview(ctx, entry,
                    cx + 4f * scale, cy + 4f * scale, cardW - 8f * scale, thumbAreaH,
                    baseYaw + spin, 14f, timeSec, alpha);

            // Equipped badge dot/check in top-right corner
            if (isEq) {
                float badgeSize = 11f * scale;
                float bx = cx + cardW - badgeSize - 4.5f * scale;
                float by = cy + 4.5f * scale;
                RenderUtil.drawRoundedRect(ctx, bx, by, badgeSize, badgeSize, badgeSize * 0.5f,
                        RenderUtil.withAlpha(MenuScreen.ACCENT, 0.92f * alpha));
                float checkSize = 6.2f * scale;
                CustomFontRenderer.drawCenteredText(ctx, SolarIcons.CHECK, bx + badgeSize * 0.5f,
                        by + (badgeSize - CustomFontRenderer.getTextHeight(checkSize, FontWeight.SOLAR_ICONS)) * 0.5f,
                        checkSize, RenderUtil.withAlpha(MenuScreen.TEXT_WHITE, alpha), FontWeight.SOLAR_ICONS);
            }

            // Name & status
            float nameSize = 6.2f * scale;
            String trimmed = CustomFontRenderer.trimToWidth(entry.name, cardW - 10f * scale, nameSize, FontWeight.SEMIBOLD);
            CustomFontRenderer.drawCenteredText(ctx, trimmed, cx + cardW * 0.5f, cy + 50.5f * scale, nameSize,
                    RenderUtil.withAlpha(isEq ? MenuScreen.TEXT_WHITE : RenderUtil.lerpColor(MenuScreen.TEXT_GRAY, MenuScreen.TEXT_WHITE, h), alpha),
                    FontWeight.SEMIBOLD);

            String status = isEq
                    ? ClientLanguage.text("ui.cosmetics.equipped", "Надето")
                    : ClientLanguage.text("ui.cosmetics.equip", "Надеть");
            float statusSize = 5.3f * scale;
            float statusAlpha = isEq ? alpha * 0.95f : alpha * (0.45f + 0.45f * h);
            int statusColor = isEq ? MenuScreen.ACCENT_LIGHT : MenuScreen.TEXT_DIM;
            CustomFontRenderer.drawCenteredText(ctx, status, cx + cardW * 0.5f, cy + 61.0f * scale, statusSize,
                    RenderUtil.withAlpha(statusColor, statusAlpha), FontWeight.REGULAR);
        }

        GlBridge.flushGui();
        StencilUtil.disableScissor();

        if (maxScroll > 0.5f) {
            float thumbH = Math.max(18f * scale, gridH * gridH / (gridH + maxScroll));
            float thumbY = gridY + (-scroll / maxScroll) * (gridH - thumbH);
            RenderUtil.drawRoundedRect(ctx, gridX + gridW - 2.2f * scale, thumbY, 1.8f * scale, thumbH, 0.9f * scale,
                    RenderUtil.withAlpha(MenuScreen.ACCENT, 0.42f * alpha));
        }
    }

    private void drawIconButton(DrawContext ctx, Bounds b, String icon, String key,
                                int mouseX, int mouseY, float alpha, float frame) {
        drawIconButton(ctx, b, icon, key, mouseX, mouseY, alpha, frame, 0);
    }

    private void drawIconButton(DrawContext ctx, Bounds b, String icon, String key,
                                int mouseX, int mouseY, float alpha, float frame, int overrideIconColor) {
        boolean hov = b.contains(mouseX, mouseY);
        float h = animateHover(key, hov ? 1f : 0f, frame);
        RenderUtil.drawRoundedRect(ctx, b.x, b.y, b.w, b.h, 6.5f * scale,
                RenderUtil.withAlpha(RenderUtil.lerpColor(MenuScreen.CARD_BG, MenuScreen.CARD_HOVER, h), 0.90f * alpha));
        float iconSize = 9.0f * scale;
        float iy = b.y + (b.h - CustomFontRenderer.getTextHeight(iconSize, FontWeight.SOLAR_ICONS)) * 0.5f;
        int iconColor = overrideIconColor != 0
                ? overrideIconColor
                : RenderUtil.lerpColor(MenuScreen.TEXT_DIM, MenuScreen.ACCENT_LIGHT, h);
        CustomFontRenderer.drawCenteredText(ctx, icon, b.x + b.w * 0.5f, iy, iconSize,
                RenderUtil.withAlpha(iconColor, alpha),
                FontWeight.SOLAR_ICONS);
    }

    boolean mouseClicked(float mx, float my, int button) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) return false;

        for (Map.Entry<Slot, Bounds> e : tabBounds.entrySet()) {
            if (e.getValue().contains(mx, my)) {
                if (activeSlot != e.getKey()) {
                    activeSlot = e.getKey();
                    scroll = scrollTarget = 0f;
                    EnoughSoundPlayer.playScroll();
                }
                return true;
            }
        }
        if (unequipBounds != null && unequipBounds.contains(mx, my)) {
            CosmeticCatalog.unequip(activeSlot);
            EnoughSoundPlayer.playScroll();
            return true;
        }
        if (copyHashBounds != null && copyHashBounds.contains(mx, my)) {
            CosmeticSyncClient.LocalHashSnippet snippet = CosmeticSyncClient.buildLocalHashedSnippet();
            MinecraftClient mc = MinecraftClient.getInstance();
            if (snippet != null && mc != null && mc.keyboard != null) {
                mc.keyboard.setClipboard(snippet.jsonEntry());
                copyFlashUntilMs = System.currentTimeMillis() + 1500L;
                HudNotificationCenter.info(
                        ClientLanguage.text("ui.cosmetics.copy_entry_ok", "Скопирована хеш-запись: ") + snippet.hash()
                );
            } else {
                HudNotificationCenter.warning(
                        ClientLanguage.text("ui.cosmetics.copy_entry_fail", "Не удалось получить ник игрока")
                );
            }
            EnoughSoundPlayer.playScroll();
            return true;
        }
        if (folderBounds != null && folderBounds.contains(mx, my)) {
            Path dir = CosmeticCatalog.ensureCustomCosmeticsDir();
            if (dir != null) {
                Util.getOperatingSystem().open(dir.toFile());
            }
            EnoughSoundPlayer.playScroll();
            return true;
        }
        if (reloadBounds != null && reloadBounds.contains(mx, my)) {
            CosmeticCatalog.reload();
            CosmeticSyncClient.refreshNow();
            EnoughSoundPlayer.playScroll();
            return true;
        }

        if (mx >= gridX && mx <= gridX + gridW && my >= gridY && my <= gridY + gridH) {
            for (Map.Entry<Entry, Bounds> e : cardBounds.entrySet()) {
                if (e.getValue().contains(mx, my)) {
                    CosmeticCatalog.toggle(e.getKey());
                    EnoughSoundPlayer.playScroll();
                    return true;
                }
            }
        }
        return false;
    }

    boolean mouseScrolled(float mx, float my, double amount) {
        if (mx < gridX || mx > gridX + gridW || my < gridY || my > gridY + gridH) return false;
        scrollTarget += (float) amount * 24f * scale;
        scrollTarget = Math.max(-maxScroll, Math.min(0f, scrollTarget));
        return true;
    }

    private float animateHover(String key, float target, float frame) {
        float current = hoverAnim.getOrDefault(key, 0f);
        float next = RenderUtil.animate(current, target, 0.28f, frame);
        hoverAnim.put(key, next);
        return next;
    }

    private static List<Entry> filterEntries(Slot slot, String searchQuery) {
        List<Entry> all = CosmeticCatalog.entries(slot);
        if (searchQuery == null || searchQuery.isBlank()) return all;
        String q = searchQuery.trim().toLowerCase(Locale.ROOT);
        List<Entry> filtered = new ArrayList<>();
        for (Entry e : all) {
            if (e.name.toLowerCase(Locale.ROOT).contains(q)) filtered.add(e);
        }
        return filtered;
    }
}
