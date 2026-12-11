package fun.enoughvisuals.ui.clickgui.components;

import fun.enoughvisuals.systems.binds.BindReadyManager;
import fun.enoughvisuals.systems.binds.BindReadyManager.BindGroup;
import fun.enoughvisuals.ui.clickgui.MenuScreen;
import fun.enoughvisuals.utils.font.CustomFontRenderer;
import fun.enoughvisuals.utils.font.CustomFontRenderer.FontWeight;
import fun.enoughvisuals.utils.font.SolarIcons;
import fun.enoughvisuals.utils.render.GlBridge;
import fun.enoughvisuals.utils.render.RenderUtil;
import fun.enoughvisuals.utils.render.StencilUtil;
import fun.enoughvisuals.utils.sound.EnoughSoundPlayer;
import fun.enoughvisuals.utils.system.BindKeyUtil;
import fun.enoughvisuals.utils.system.ClientLanguage;
import net.minecraft.client.gui.DrawContext;
import org.lwjgl.glfw.GLFW;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Full interactive ClickGUI & Lists menu for BindTemplate:
 * create/rename/delete hotbar keybind templates, pick badge color,
 * set a quick-switch hotkey, edit slots 1..9 + offhand (keyboard & mouse),
 * and apply live to Minecraft hotbar options in one click.
 */
final class BindReadyToolPage {

    private record Bounds(float x, float y, float w, float h) {
        boolean contains(float mx, float my) {
            return mx >= x && mx <= x + w && my >= y && my <= y + h;
        }
    }

    private String selectedGroupId;
    private boolean editingName;
    private String nameDraft = "";
    private boolean bindingGroupKey;
    private int bindingSlotIndex = -1;
    private String confirmDeleteGroupId;
    private long confirmDeleteAt;

    private float scale = 1f;
    private float groupScroll, groupScrollTarget, groupMaxScroll;
    private float slotScroll, slotScrollTarget, slotMaxScroll;

    private Bounds leftListBounds;
    private Bounds rightGridBounds;
    private Bounds createBtnBounds;
    private Bounds emptyCreateBtnBounds;
    private Bounds nameInputBounds;
    private Bounds groupKeyBounds;
    private Bounds deleteBtnBounds;
    private Bounds applyBtnBounds;
    private Bounds importBtnBounds;
    private Bounds resetBtnBounds;

    private final Map<String, Bounds> groupCardBounds = new HashMap<>();
    private final Map<String, Bounds> groupApplyBounds = new HashMap<>();
    private final Map<Integer, Bounds> swatchBounds = new HashMap<>();
    private final Map<Integer, Bounds> slotTileBounds = new HashMap<>();
    private final Map<String, Float> hoverAnim = new HashMap<>();
    private final Map<String, Float> switchAnim = new HashMap<>();

    void activate() {
        BindReadyManager.getInstance().initialize();
        ensureSelection();
        clearTransientModes();
    }

    void close() {
        commitNameDraft();
        clearTransientModes();
    }

    void clearFocus() {
        commitNameDraft();
        editingName = false;
        bindingGroupKey = false;
        bindingSlotIndex = -1;
    }

    boolean isListeningForBind() {
        return bindingGroupKey || bindingSlotIndex >= 0;
    }

    private void clearTransientModes() {
        editingName = false;
        bindingGroupKey = false;
        bindingSlotIndex = -1;
        confirmDeleteGroupId = null;
    }

    private void ensureSelection() {
        BindReadyManager mgr = BindReadyManager.getInstance();
        List<BindGroup> groups = mgr.getGroups();
        if (groups.isEmpty()) {
            selectedGroupId = null;
            if (!editingName) nameDraft = "";
            return;
        }
        BindGroup current = mgr.getGroup(selectedGroupId);
        if (current == null) {
            BindGroup active = mgr.activeGroup();
            current = active != null ? active : groups.get(0);
            selectedGroupId = current.id;
            nameDraft = current.name;
            slotScroll = slotScrollTarget = 0f;
        } else if (!editingName) {
            nameDraft = current.name;
        }
    }

    void render(DrawContext ctx, float x, float y, float width, float height, float scale,
                int mouseX, int mouseY, float alpha, String searchQuery) {
        this.scale = scale;
        float frame = RenderUtil.getFrameDelta();
        groupScroll = RenderUtil.animate(groupScroll, groupScrollTarget, 0.28f, frame);
        slotScroll = RenderUtil.animate(slotScroll, slotScrollTarget, 0.28f, frame);

        if (confirmDeleteGroupId != null && System.currentTimeMillis() - confirmDeleteAt > 3_000L) {
            confirmDeleteGroupId = null;
        }

        ensureSelection();

        groupCardBounds.clear();
        groupApplyBounds.clear();
        swatchBounds.clear();
        slotTileBounds.clear();
        emptyCreateBtnBounds = null;
        nameInputBounds = null;
        groupKeyBounds = null;
        deleteBtnBounds = null;
        applyBtnBounds = null;
        importBtnBounds = null;
        resetBtnBounds = null;
        rightGridBounds = null;

        float gap = 7f * scale;
        float leftW = Math.max(118f * scale, (width - gap) * 0.37f);
        float rightW = width - gap - leftW;
        float rightX = x + leftW + gap;

        renderGroupsColumn(ctx, x, y, leftW, height, mouseX, mouseY, alpha, frame);
        renderEditorColumn(ctx, rightX, y, rightW, height, mouseX, mouseY, alpha, frame);
    }

    private void renderGroupsColumn(DrawContext ctx, float x, float y, float w, float h,
                                    int mouseX, int mouseY, float alpha, float frame) {
        float radius = 8.5f * scale;
        RenderUtil.drawRoundedRect(ctx, x, y, w, h, radius, RenderUtil.withAlpha(MenuScreen.CARD_BG, 0.78f * alpha));
        RenderUtil.drawRoundedOutline(ctx, x + 0.4f * scale, y + 0.4f * scale, w - 0.8f * scale, h - 0.8f * scale,
                radius - 0.4f * scale, 0.6f * scale, RenderUtil.withAlpha(0xFFFFFF, 0.055f * alpha));

        float pad = 7f * scale;
        float headerH = 24f * scale;
        BindReadyManager mgr = BindReadyManager.getInstance();
        List<BindGroup> groups = mgr.getGroups();

        String title = ClientLanguage.text("ui.bindready.groups", "Шаблоны") + " (" + groups.size() + ")";
        float titleSize = 6.5f * scale;
        float titleY = y + (headerH - CustomFontRenderer.getTextHeight(titleSize, FontWeight.SEMIBOLD)) * 0.5f;
        CustomFontRenderer.drawText(ctx, title, x + pad, titleY, titleSize,
                RenderUtil.withAlpha(MenuScreen.TEXT_WHITE, alpha), FontWeight.SEMIBOLD);

        String addLabel = "+ " + ClientLanguage.text("ui.bindready.new", "Новый");
        float addSize = 5.5f * scale;
        float addW = CustomFontRenderer.getTextWidth(addLabel, addSize, FontWeight.SEMIBOLD) + 9f * scale;
        float addH = 14.5f * scale;
        float addX = x + w - pad - addW;
        float addY = y + (headerH - addH) * 0.5f;
        createBtnBounds = new Bounds(addX, addY, addW, addH);
        float addHover = animate("btn:create", createBtnBounds.contains(mouseX, mouseY) ? 1f : 0f, frame);
        RenderUtil.drawRoundedRect(ctx, addX, addY, addW, addH, 4.5f * scale,
                RenderUtil.withAlpha(MenuScreen.ACCENT, (0.24f + 0.16f * addHover) * alpha));
        float addTy = addY + (addH - CustomFontRenderer.getTextHeight(addSize, FontWeight.SEMIBOLD)) * 0.5f;
        CustomFontRenderer.drawCenteredText(ctx, addLabel, addX + addW * 0.5f, addTy, addSize,
                RenderUtil.withAlpha(MenuScreen.ACCENT_LIGHT, alpha), FontWeight.SEMIBOLD);

        RenderUtil.drawRect(ctx, x + pad, y + headerH, w - pad * 2f, 0.5f,
                RenderUtil.withAlpha(0xFFFFFF, 0.055f * alpha));

        float listY = y + headerH + 4f * scale;
        float listH = Math.max(10f, h - headerH - 8f * scale);
        leftListBounds = new Bounds(x, listY, w, listH);

        if (groups.isEmpty()) {
            String empty = ClientLanguage.text("ui.bindready.empty", "Нет шаблонов");
            CustomFontRenderer.drawCenteredText(ctx, empty, x + w * 0.5f, listY + listH * 0.44f, 6.0f * scale,
                    RenderUtil.withAlpha(MenuScreen.TEXT_DIM, 0.85f * alpha), FontWeight.REGULAR);
            groupMaxScroll = 0f;
            groupScrollTarget = 0f;
            return;
        }

        float cardH = 30f * scale;
        float rowGap = 4f * scale;
        float totalH = groups.size() * cardH + Math.max(0, groups.size() - 1) * rowGap;
        groupMaxScroll = Math.max(0f, totalH - listH);
        groupScrollTarget = Math.max(-groupMaxScroll, Math.min(0f, groupScrollTarget));

        GlBridge.flushGui();
        StencilUtil.enableScissor(x + 2f * scale, listY, w - 4f * scale, listH);

        float cy = listY + groupScroll;
        float cardX = x + pad;
        float cardW = w - pad * 2f;

        for (BindGroup group : groups) {
            if (cy + cardH >= listY - 8f * scale && cy <= listY + listH + 8f * scale) {
                boolean selected = group.id.equals(selectedGroupId);
                boolean active = mgr.isActive(group.id);
                Bounds cardB = new Bounds(cardX, cy, cardW, cardH);
                groupCardBounds.put(group.id, cardB);

                float hov = animate("grp:" + group.id, cardB.contains(mouseX, mouseY) ? 1f : 0f, frame);
                float swAnim = animateSwitch("sw:" + group.id, active ? 1f : 0f, frame);

                int bg = selected
                        ? RenderUtil.lerpColor(MenuScreen.CARD_HOVER, group.color, 0.14f)
                        : RenderUtil.lerpColor(MenuScreen.INSET_BG, MenuScreen.CARD_HOVER, hov * 0.8f);
                RenderUtil.drawRoundedRect(ctx, cardX, cy, cardW, cardH, 6.5f * scale,
                        RenderUtil.withAlpha(bg, 0.92f * alpha));

                if (selected) {
                    RenderUtil.drawRoundedOutline(ctx, cardX + 0.4f * scale, cy + 0.4f * scale,
                            cardW - 0.8f * scale, cardH - 0.8f * scale, 6.1f * scale, 0.7f * scale,
                            RenderUtil.withAlpha(group.color, 0.55f * alpha));
                }

                // Colored vertical badge bar
                float barH = 14f * scale;
                RenderUtil.drawRoundedRect(ctx, cardX + 3.5f * scale, cy + (cardH - barH) * 0.5f,
                        2.3f * scale, barH, 1.15f * scale,
                        RenderUtil.withAlpha(group.color, (active ? 1.0f : 0.45f) * alpha));

                // Active toggle switch on right
                float swW = 20f * scale;
                float swH = 10.5f * scale;
                float swX = cardX + cardW - swW - 6f * scale;
                float swY = cy + (cardH - swH) * 0.5f;
                groupApplyBounds.put(group.id, new Bounds(swX - 2f * scale, swY - 3f * scale, swW + 4f * scale, swH + 6f * scale));
                drawSwitch(ctx, swX, swY, swW, swH, swAnim, group.color, alpha);

                // Name + key summary
                float textX = cardX + 9.5f * scale;
                float maxTextW = Math.max(20f * scale, swX - textX - 5f * scale);
                float nameSize = 6.5f * scale;
                String trimmedName = CustomFontRenderer.trimToWidth(group.name, maxTextW, nameSize, FontWeight.SEMIBOLD);
                CustomFontRenderer.drawText(ctx, trimmedName, textX, cy + 5.5f * scale, nameSize,
                        RenderUtil.withAlpha(active || selected ? MenuScreen.TEXT_WHITE : MenuScreen.TEXT_GRAY, alpha),
                        FontWeight.SEMIBOLD);

                String keyPart = group.toggleKey != BindKeyUtil.NONE
                        ? "[" + BindKeyUtil.getBindName(group.toggleKey) + "] · "
                        : "";
                int customCount = group.customKeyCount();
                String sub = keyPart + (customCount > 0
                        ? customCount + " " + ClientLanguage.text("ui.bindready.custom_short", "каст.")
                        : "1–9");
                float subSize = 5.2f * scale;
                String trimmedSub = CustomFontRenderer.trimToWidth(sub, maxTextW, subSize, FontWeight.REGULAR);
                CustomFontRenderer.drawText(ctx, trimmedSub, textX, cy + 17.0f * scale, subSize,
                        RenderUtil.withAlpha(active ? group.color : MenuScreen.TEXT_DIM, 0.92f * alpha), FontWeight.REGULAR);
            }
            cy += cardH + rowGap;
        }

        GlBridge.flushGui();
        StencilUtil.disableScissor();
    }

    private void renderEditorColumn(DrawContext ctx, float x, float y, float w, float h,
                                    int mouseX, int mouseY, float alpha, float frame) {
        BindReadyManager mgr = BindReadyManager.getInstance();
        BindGroup group = mgr.getGroup(selectedGroupId);
        float radius = 8.5f * scale;

        if (group == null) {
            RenderUtil.drawRoundedRect(ctx, x, y, w, h, radius, RenderUtil.withAlpha(MenuScreen.CARD_BG, 0.78f * alpha));
            float titleSize = 7.4f * scale;
            String head = ClientLanguage.text("ui.bindready.welcome", "Создайте шаблон хотбара");
            CustomFontRenderer.drawCenteredText(ctx, head, x + w * 0.5f, y + h * 0.36f, titleSize,
                    RenderUtil.withAlpha(MenuScreen.TEXT_WHITE, alpha), FontWeight.SEMIBOLD);

            float subSize = 5.8f * scale;
            String sub = ClientLanguage.text("ui.bindready.welcome_sub",
                    "Сохраняйте раскладки клавиш слотов 1–9 (PvP, Фарм) и меняйте их за клик");
            String trimmedSub = CustomFontRenderer.trimToWidth(sub, w - 24f * scale, subSize, FontWeight.REGULAR);
            CustomFontRenderer.drawCenteredText(ctx, trimmedSub, x + w * 0.5f, y + h * 0.45f, subSize,
                    RenderUtil.withAlpha(MenuScreen.TEXT_DIM, alpha), FontWeight.REGULAR);

            String btnLabel = "+ " + ClientLanguage.text("ui.bindready.create_group", "Создать шаблон");
            float btnSize = 6.2f * scale;
            float btnW = CustomFontRenderer.getTextWidth(btnLabel, btnSize, FontWeight.SEMIBOLD) + 18f * scale;
            float btnH = 20f * scale;
            float btnX = x + (w - btnW) * 0.5f;
            float btnY = y + h * 0.56f;
            emptyCreateBtnBounds = new Bounds(btnX, btnY, btnW, btnH);
            float hov = animate("btn:empty_create", emptyCreateBtnBounds.contains(mouseX, mouseY) ? 1f : 0f, frame);
            RenderUtil.drawRoundedRect(ctx, btnX, btnY, btnW, btnH, 6f * scale,
                    RenderUtil.withAlpha(MenuScreen.ACCENT, (0.26f + 0.16f * hov) * alpha));
            float ty = btnY + (btnH - CustomFontRenderer.getTextHeight(btnSize, FontWeight.SEMIBOLD)) * 0.5f;
            CustomFontRenderer.drawCenteredText(ctx, btnLabel, btnX + btnW * 0.5f, ty, btnSize,
                    RenderUtil.withAlpha(MenuScreen.TEXT_WHITE, alpha), FontWeight.SEMIBOLD);
            return;
        }

        boolean isActive = mgr.isActive(group.id);
        float pad = 7f * scale;
        float topH = 74f * scale;
        RenderUtil.drawRoundedRect(ctx, x, y, w, topH, radius, RenderUtil.withAlpha(MenuScreen.CARD_BG, 0.84f * alpha));
        RenderUtil.drawRoundedOutline(ctx, x + 0.4f * scale, y + 0.4f * scale, w - 0.8f * scale, topH - 0.8f * scale,
                radius - 0.4f * scale, 0.6f * scale, RenderUtil.withAlpha(group.color, 0.25f * alpha));

        // Row 1: Name Input + Template Switch Hotkey + Delete button
        float row1Y = y + 6.5f * scale;
        float row1H = 19f * scale;
        float delW = 19f * scale;
        float keyW = 54f * scale;
        float innerGap = 4.5f * scale;
        float nameW = Math.max(60f * scale, w - pad * 2f - delW - keyW - innerGap * 2f);

        nameInputBounds = new Bounds(x + pad, row1Y, nameW, row1H);
        RenderUtil.drawRoundedRect(ctx, nameInputBounds.x, nameInputBounds.y, nameInputBounds.w, nameInputBounds.h,
                5.5f * scale, RenderUtil.withAlpha(MenuScreen.SETTING_INPUT_BG, 0.95f * alpha));
        RenderUtil.drawRoundedOutline(ctx, nameInputBounds.x + 0.4f * scale, nameInputBounds.y + 0.4f * scale,
                nameInputBounds.w - 0.8f * scale, nameInputBounds.h - 0.8f * scale, 5.1f * scale, 0.65f * scale,
                RenderUtil.withAlpha(editingName ? group.color : 0xFFFFFF, (editingName ? 0.65f : 0.08f) * alpha));

        float dotR = 3.0f * scale;
        RenderUtil.drawCircle(ctx, nameInputBounds.x + 7.5f * scale, row1Y + row1H * 0.5f, dotR,
                RenderUtil.withAlpha(group.color, alpha));

        float nameSize = 6.5f * scale;
        boolean blinkOn = editingName && ((System.currentTimeMillis() / 500L) & 1L) == 0L;
        String shownName = editingName ? (blinkOn ? nameDraft + "|" : nameDraft) : nameDraft;
        boolean showPlaceholder = nameDraft.isEmpty() && !editingName;
        String displayStr = showPlaceholder
                ? ClientLanguage.text("ui.bindready.name_placeholder", "Название шаблона...")
                : CustomFontRenderer.trimToWidth(shownName, nameW - 18f * scale, nameSize, FontWeight.SEMIBOLD);
        float nameTy = row1Y + (row1H - CustomFontRenderer.getTextHeight(nameSize, FontWeight.SEMIBOLD)) * 0.5f;
        CustomFontRenderer.drawText(ctx, displayStr, nameInputBounds.x + 14.5f * scale, nameTy, nameSize,
                RenderUtil.withAlpha(showPlaceholder ? MenuScreen.TEXT_DIM : MenuScreen.TEXT_WHITE, alpha),
                FontWeight.SEMIBOLD);

        // Template Quick-Switch Hotkey button
        float keyX = nameInputBounds.x + nameW + innerGap;
        groupKeyBounds = new Bounds(keyX, row1Y, keyW, row1H);
        float keyHov = animate("btn:grp_key", groupKeyBounds.contains(mouseX, mouseY) ? 1f : 0f, frame);
        String keyLabel = bindingGroupKey
                ? "..."
                : group.toggleKey != BindKeyUtil.NONE
                        ? BindKeyUtil.getBindName(group.toggleKey)
                        : ClientLanguage.text("ui.bindready.group_key", "Клавиша");
        int keyBg = bindingGroupKey
                ? RenderUtil.withAlpha(group.color, 0.30f * alpha)
                : RenderUtil.withAlpha(RenderUtil.lerpColor(MenuScreen.CHIP_BG, MenuScreen.CARD_HOVER, keyHov), 0.92f * alpha);
        RenderUtil.drawRoundedRect(ctx, keyX, row1Y, keyW, row1H, 5.5f * scale, keyBg);
        if (bindingGroupKey || group.toggleKey != BindKeyUtil.NONE) {
            RenderUtil.drawRoundedOutline(ctx, keyX + 0.4f * scale, row1Y + 0.4f * scale,
                    keyW - 0.8f * scale, row1H - 0.8f * scale, 5.1f * scale, 0.6f * scale,
                    RenderUtil.withAlpha(group.color, (bindingGroupKey ? 0.72f : 0.32f) * alpha));
        }
        float keyFont = 5.7f * scale;
        float keyTy = row1Y + (row1H - CustomFontRenderer.getTextHeight(keyFont, FontWeight.SEMIBOLD)) * 0.5f;
        CustomFontRenderer.drawCenteredText(ctx, CustomFontRenderer.trimToWidth(keyLabel, keyW - 6f * scale, keyFont, FontWeight.SEMIBOLD),
                keyX + keyW * 0.5f, keyTy, keyFont,
                RenderUtil.withAlpha(bindingGroupKey || group.toggleKey != BindKeyUtil.NONE ? MenuScreen.TEXT_WHITE : MenuScreen.TEXT_GRAY, alpha),
                FontWeight.SEMIBOLD);

        // Delete button
        float delX = keyX + keyW + innerGap;
        deleteBtnBounds = new Bounds(delX, row1Y, delW, row1H);
        boolean armedDelete = group.id.equals(confirmDeleteGroupId);
        float delHov = animate("btn:delete", (deleteBtnBounds.contains(mouseX, mouseY) || armedDelete) ? 1f : 0f, frame);
        int delBg = armedDelete
                ? RenderUtil.withAlpha(0xFF7F1D1D, 0.95f * alpha)
                : RenderUtil.withAlpha(RenderUtil.lerpColor(MenuScreen.CHIP_BG, 0xFF4A202B, delHov), 0.92f * alpha);
        RenderUtil.drawRoundedRect(ctx, delX, row1Y, delW, row1H, 5.5f * scale, delBg);
        if (armedDelete) {
            float qSize = 6.6f * scale;
            float qty = row1Y + (row1H - CustomFontRenderer.getTextHeight(qSize, FontWeight.BOLD)) * 0.5f;
            CustomFontRenderer.drawCenteredText(ctx, "?", delX + delW * 0.5f, qty, qSize,
                    RenderUtil.withAlpha(0xFFFFB4C0, alpha), FontWeight.BOLD);
        } else {
            float iconSize = 9.0f * scale;
            float ity = row1Y + (row1H - CustomFontRenderer.getTextHeight(iconSize, FontWeight.SOLAR_ICONS)) * 0.5f;
            CustomFontRenderer.drawCenteredText(ctx, SolarIcons.DELETE, delX + delW * 0.5f, ity, iconSize,
                    RenderUtil.withAlpha(RenderUtil.lerpColor(MenuScreen.TEXT_GRAY, 0xFFFF9AA8, delHov), alpha),
                    FontWeight.SOLAR_ICONS);
        }

        // Row 2: Badge Color Swatches
        float row2Y = y + 31f * scale;
        float colorLabelSize = 5.6f * scale;
        String colorLabel = ClientLanguage.text("ui.bindready.badge_color", "Цвет");
        CustomFontRenderer.drawText(ctx, colorLabel, x + pad, row2Y + 2.5f * scale, colorLabelSize,
                RenderUtil.withAlpha(MenuScreen.TEXT_DIM, alpha), FontWeight.MEDIUM);
        float swatchStartX = x + pad + CustomFontRenderer.getTextWidth(colorLabel, colorLabelSize, FontWeight.MEDIUM) + 8f * scale;
        float swatchR = 4.7f * scale;
        float swatchStep = Math.min(14.5f * scale, Math.max(11f * scale, (x + w - pad - swatchStartX - swatchR) / BindReadyManager.PALETTE.length));
        float swatchCy = row2Y + 5.5f * scale;
        for (int i = 0; i < BindReadyManager.PALETTE.length; i++) {
            int col = BindReadyManager.PALETTE[i];
            float cx = swatchStartX + i * swatchStep + swatchR;
            Bounds sb = new Bounds(cx - swatchR - 1.5f * scale, swatchCy - swatchR - 1.5f * scale,
                    (swatchR + 1.5f * scale) * 2f, (swatchR + 1.5f * scale) * 2f);
            swatchBounds.put(col, sb);
            boolean chosen = (group.color & 0x00FFFFFF) == (col & 0x00FFFFFF);
            if (chosen) {
                RenderUtil.drawCircle(ctx, cx, swatchCy, swatchR + 1.7f * scale, RenderUtil.withAlpha(0xFFFFFF, 0.90f * alpha));
                RenderUtil.drawCircle(ctx, cx, swatchCy, swatchR + 0.7f * scale, RenderUtil.withAlpha(MenuScreen.CARD_BG, alpha));
            }
            RenderUtil.drawCircle(ctx, cx, swatchCy, swatchR, RenderUtil.withAlpha(col, alpha));
        }

        // Row 3: Apply + Import Current + Reset 1-9
        float row3Y = y + 51f * scale;
        float pillH = 16f * scale;
        float pillFont = 5.6f * scale;

        String applyLbl = isActive
                ? ClientLanguage.text("ui.bindready.active", "Активен")
                : ClientLanguage.text("ui.bindready.apply", "Применить");
        float applyW = CustomFontRenderer.getTextWidth(applyLbl, pillFont, FontWeight.SEMIBOLD) + 14f * scale;
        applyBtnBounds = new Bounds(x + pad, row3Y, applyW, pillH);
        float appHov = animate("btn:apply", applyBtnBounds.contains(mouseX, mouseY) ? 1f : 0f, frame);
        int appBg = isActive
                ? RenderUtil.withAlpha(group.color, (0.30f + 0.08f * appHov) * alpha)
                : RenderUtil.withAlpha(group.color, (0.18f + 0.14f * appHov) * alpha);
        RenderUtil.drawRoundedRect(ctx, applyBtnBounds.x, applyBtnBounds.y, applyBtnBounds.w, applyBtnBounds.h, 5f * scale, appBg);
        if (isActive) {
            RenderUtil.drawRoundedOutline(ctx, applyBtnBounds.x + 0.4f * scale, applyBtnBounds.y + 0.4f * scale,
                    applyBtnBounds.w - 0.8f * scale, applyBtnBounds.h - 0.8f * scale, 4.6f * scale, 0.6f * scale,
                    RenderUtil.withAlpha(group.color, 0.65f * alpha));
        }
        float appTy = row3Y + (pillH - CustomFontRenderer.getTextHeight(pillFont, FontWeight.SEMIBOLD)) * 0.5f;
        CustomFontRenderer.drawCenteredText(ctx, applyLbl, applyBtnBounds.x + applyBtnBounds.w * 0.5f, appTy, pillFont,
                RenderUtil.withAlpha(MenuScreen.TEXT_WHITE, alpha), FontWeight.SEMIBOLD);

        String resetLbl = "1–9";
        float resetW = CustomFontRenderer.getTextWidth(resetLbl, pillFont, FontWeight.SEMIBOLD) + 12f * scale;
        resetBtnBounds = new Bounds(x + w - pad - resetW, row3Y, resetW, pillH);
        drawActionPill(ctx, resetBtnBounds, resetLbl, mouseX, mouseY, alpha, frame, "btn:reset");

        String importLbl = ClientLanguage.text("ui.bindready.import_current", "Из игры");
        float importW = CustomFontRenderer.getTextWidth(importLbl, pillFont, FontWeight.SEMIBOLD) + 12f * scale;
        importBtnBounds = new Bounds(resetBtnBounds.x - importW - 4f * scale, row3Y, importW, pillH);
        drawActionPill(ctx, importBtnBounds, importLbl, mouseX, mouseY, alpha, frame, "btn:import");

        // Bottom Card: 2x5 Visual Hotbar Slot Keybind Grid (Slots 1..9 + Offhand)
        float gridCardY = y + topH + 6f * scale;
        float gridCardH = Math.max(40f * scale, h - topH - 6f * scale);
        RenderUtil.drawRoundedRect(ctx, x, gridCardY, w, gridCardH, radius, RenderUtil.withAlpha(MenuScreen.CARD_BG, 0.78f * alpha));
        RenderUtil.drawRoundedOutline(ctx, x + 0.4f * scale, gridCardY + 0.4f * scale, w - 0.8f * scale, gridCardH - 0.8f * scale,
                radius - 0.4f * scale, 0.6f * scale, RenderUtil.withAlpha(0xFFFFFF, 0.055f * alpha));

        float gridPad = 7f * scale;
        float gridInnerY = gridCardY + 6f * scale;
        float gridInnerH = Math.max(10f, gridCardH - 12f * scale);
        rightGridBounds = new Bounds(x, gridInnerY, w, gridInnerH);

        int cols = 2;
        int rows = 5;
        float colGap = 5f * scale;
        float rowGap = 4.5f * scale;
        float tileW = (w - gridPad * 2f - colGap) / cols;
        float tileH = Math.max(21f * scale, (gridInnerH - rowGap * (rows - 1)) / rows);
        float totalGridH = rows * tileH + (rows - 1) * rowGap;
        slotMaxScroll = Math.max(0f, totalGridH - gridInnerH);
        slotScrollTarget = Math.max(-slotMaxScroll, Math.min(0f, slotScrollTarget));

        GlBridge.flushGui();
        StencilUtil.enableScissor(x + 2f * scale, gridInnerY, w - 4f * scale, gridInnerH);

        for (int slot = 0; slot < BindReadyManager.SLOT_COUNT; slot++) {
            int col = slot % cols;
            int row = slot / cols;
            float tx = x + gridPad + col * (tileW + colGap);
            float ty = gridInnerY + slotScroll + row * (tileH + rowGap);

            if (ty + tileH < gridInnerY - 6f * scale || ty > gridInnerY + gridInnerH + 6f * scale) continue;

            Bounds tb = new Bounds(tx, ty, tileW, tileH);
            slotTileBounds.put(slot, tb);

            boolean listening = bindingSlotIndex == slot;
            String rawKey = group.slotKeys[slot];
            String keyText = listening ? "..." : BindReadyManager.formatTranslationKey(rawKey);
            boolean custom = slot < 9
                    ? (rawKey != null && !rawKey.isEmpty() && !("key.keyboard." + (slot + 1)).equals(rawKey))
                    : (rawKey != null && !rawKey.isEmpty() && !"key.keyboard.f".equals(rawKey));

            float hov = animate("slot:" + slot, (tb.contains(mouseX, mouseY) || listening) ? 1f : 0f, frame);
            int tileBg = listening
                    ? RenderUtil.lerpColor(MenuScreen.INSET_BG, group.color, 0.22f)
                    : RenderUtil.lerpColor(MenuScreen.INSET_BG, MenuScreen.CARD_HOVER, hov * 0.85f);
            RenderUtil.drawRoundedRect(ctx, tx, ty, tileW, tileH, 6f * scale,
                    RenderUtil.withAlpha(tileBg, 0.94f * alpha));

            if (listening) {
                RenderUtil.drawRoundedOutline(ctx, tx + 0.4f * scale, ty + 0.4f * scale,
                        tileW - 0.8f * scale, tileH - 0.8f * scale, 5.6f * scale, 0.7f * scale,
                        RenderUtil.withAlpha(group.color, 0.80f * alpha));
            }

            // Left slot number badge
            float badgeSize = 13.5f * scale;
            float badgeX = tx + 5f * scale;
            float badgeY = ty + (tileH - badgeSize) * 0.5f;
            int badgeBg = custom || listening
                    ? RenderUtil.withAlpha(group.color, 0.25f * alpha)
                    : RenderUtil.withAlpha(MenuScreen.CHIP_BG, 0.88f * alpha);
            RenderUtil.drawRoundedRect(ctx, badgeX, badgeY, badgeSize, badgeSize, 4f * scale, badgeBg);
            String badgeTxt = slot < 9 ? String.valueOf(slot + 1) : "OH";
            float badgeFont = slot < 9 ? 5.8f * scale : 4.8f * scale;
            float bTy = badgeY + (badgeSize - CustomFontRenderer.getTextHeight(badgeFont, FontWeight.BOLD)) * 0.5f;
            CustomFontRenderer.drawCenteredText(ctx, badgeTxt, badgeX + badgeSize * 0.5f, bTy, badgeFont,
                    RenderUtil.withAlpha(custom || listening ? group.color : MenuScreen.TEXT_GRAY, alpha), FontWeight.BOLD);

            // Keybind Pill on right
            float kpFont = 5.6f * scale;
            float kpW = Math.max(24f * scale, CustomFontRenderer.getTextWidth(keyText, kpFont, FontWeight.SEMIBOLD) + 9f * scale);
            float kpH = 14f * scale;
            float kpX = tx + tileW - kpW - 5f * scale;
            float kpY = ty + (tileH - kpH) * 0.5f;
            int kpBg = listening
                    ? RenderUtil.withAlpha(group.color, 0.38f * alpha)
                    : custom
                            ? RenderUtil.withAlpha(group.color, (0.20f + 0.12f * hov) * alpha)
                            : RenderUtil.withAlpha(RenderUtil.lerpColor(MenuScreen.CHIP_BG, MenuScreen.CARD_HOVER, hov), 0.92f * alpha);
            RenderUtil.drawRoundedRect(ctx, kpX, kpY, kpW, kpH, 4.2f * scale, kpBg);
            float kpTy = kpY + (kpH - CustomFontRenderer.getTextHeight(kpFont, FontWeight.SEMIBOLD)) * 0.5f;
            CustomFontRenderer.drawCenteredText(ctx, keyText, kpX + kpW * 0.5f, kpTy, kpFont,
                    RenderUtil.withAlpha(listening || custom ? MenuScreen.TEXT_WHITE : MenuScreen.TEXT_GRAY, alpha),
                    FontWeight.SEMIBOLD);

            // Slot label in middle
            float lblX = badgeX + badgeSize + 5.5f * scale;
            float maxLblW = Math.max(16f * scale, kpX - lblX - 4f * scale);
            String slotLabel = slot < 9
                    ? ClientLanguage.text("ui.bindready.slot", "Слот") + " " + (slot + 1)
                    : ClientLanguage.text("ui.bindready.offhand", "Левая рука");
            float lblFont = 6.0f * scale;
            String trimmedLbl = CustomFontRenderer.trimToWidth(slotLabel, maxLblW, lblFont, FontWeight.MEDIUM);
            float lTy = ty + (tileH - CustomFontRenderer.getTextHeight(lblFont, FontWeight.MEDIUM)) * 0.5f;
            CustomFontRenderer.drawText(ctx, trimmedLbl, lblX, lTy, lblFont,
                    RenderUtil.withAlpha(listening || custom ? MenuScreen.TEXT_WHITE : MenuScreen.TEXT_GRAY, alpha),
                    FontWeight.MEDIUM);
        }

        GlBridge.flushGui();
        StencilUtil.disableScissor();
    }

    boolean mouseClicked(float mx, float my, int button) {
        BindReadyManager mgr = BindReadyManager.getInstance();

        if (bindingGroupKey) {
            if (selectedGroupId != null) {
                mgr.setGroupToggleKey(selectedGroupId, BindKeyUtil.mouseButtonToCode(button));
            }
            bindingGroupKey = false;
            EnoughSoundPlayer.playScroll();
            return true;
        }
        if (bindingSlotIndex >= 0) {
            if (selectedGroupId != null) {
                mgr.setSlotKey(selectedGroupId, bindingSlotIndex, BindReadyManager.keyTranslationFromMouse(button));
            }
            bindingSlotIndex = -1;
            EnoughSoundPlayer.playScroll();
            return true;
        }

        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) return false;

        // Create new template
        if ((createBtnBounds != null && createBtnBounds.contains(mx, my))
                || (emptyCreateBtnBounds != null && emptyCreateBtnBounds.contains(mx, my))) {
            commitNameDraft();
            BindGroup created = mgr.createGroup(ClientLanguage.text("ui.bindready.default_name", "Шаблон")
                    + " " + (mgr.getGroups().size() + 1));
            selectedGroupId = created.id;
            nameDraft = created.name;
            editingName = true;
            confirmDeleteGroupId = null;
            slotScroll = slotScrollTarget = 0f;
            EnoughSoundPlayer.playScroll();
            return true;
        }

        // Left list: toggle active or select template
        if (leftListBounds != null && leftListBounds.contains(mx, my)) {
            for (Map.Entry<String, Bounds> e : groupApplyBounds.entrySet()) {
                if (e.getValue().contains(mx, my)) {
                    if (mgr.isActive(e.getKey())) {
                        mgr.deactivate();
                    } else {
                        mgr.applyGroup(e.getKey());
                    }
                    EnoughSoundPlayer.playScroll();
                    return true;
                }
            }
            for (Map.Entry<String, Bounds> e : groupCardBounds.entrySet()) {
                if (e.getValue().contains(mx, my)) {
                    commitNameDraft();
                    selectedGroupId = e.getKey();
                    BindGroup g = mgr.getGroup(selectedGroupId);
                    nameDraft = g != null ? g.name : "";
                    editingName = false;
                    confirmDeleteGroupId = null;
                    slotScroll = slotScrollTarget = 0f;
                    EnoughSoundPlayer.playScroll();
                    return true;
                }
            }
        }

        // Name input click
        if (nameInputBounds != null && nameInputBounds.contains(mx, my)) {
            editingName = true;
            confirmDeleteGroupId = null;
            return true;
        }

        commitNameDraft();
        editingName = false;

        // Template switch hotkey click
        if (groupKeyBounds != null && groupKeyBounds.contains(mx, my) && selectedGroupId != null) {
            bindingGroupKey = true;
            bindingSlotIndex = -1;
            confirmDeleteGroupId = null;
            EnoughSoundPlayer.playScroll();
            return true;
        }

        // Delete button (2-click confirm)
        if (deleteBtnBounds != null && deleteBtnBounds.contains(mx, my) && selectedGroupId != null) {
            if (selectedGroupId.equals(confirmDeleteGroupId)) {
                mgr.deleteGroup(selectedGroupId);
                confirmDeleteGroupId = null;
                selectedGroupId = null;
                ensureSelection();
            } else {
                confirmDeleteGroupId = selectedGroupId;
                confirmDeleteAt = System.currentTimeMillis();
            }
            EnoughSoundPlayer.playScroll();
            return true;
        }

        confirmDeleteGroupId = null;

        // Color swatches
        if (selectedGroupId != null) {
            for (Map.Entry<Integer, Bounds> e : swatchBounds.entrySet()) {
                if (e.getValue().contains(mx, my)) {
                    mgr.setGroupColor(selectedGroupId, e.getKey());
                    EnoughSoundPlayer.playScroll();
                    return true;
                }
            }
        }

        // Apply / Import Current / Reset 1-9
        if (applyBtnBounds != null && applyBtnBounds.contains(mx, my) && selectedGroupId != null) {
            mgr.applyGroup(selectedGroupId);
            EnoughSoundPlayer.playScroll();
            return true;
        }
        if (importBtnBounds != null && importBtnBounds.contains(mx, my) && selectedGroupId != null) {
            mgr.captureCurrentHotbar(selectedGroupId);
            EnoughSoundPlayer.playScroll();
            return true;
        }
        if (resetBtnBounds != null && resetBtnBounds.contains(mx, my) && selectedGroupId != null) {
            mgr.resetToDefaultHotbar(selectedGroupId);
            EnoughSoundPlayer.playScroll();
            return true;
        }

        // Hotbar Slot Tiles
        if (rightGridBounds != null && rightGridBounds.contains(mx, my) && selectedGroupId != null) {
            for (Map.Entry<Integer, Bounds> e : slotTileBounds.entrySet()) {
                if (e.getValue().contains(mx, my)) {
                    bindingSlotIndex = e.getKey();
                    bindingGroupKey = false;
                    EnoughSoundPlayer.playScroll();
                    return true;
                }
            }
        }

        return false;
    }

    boolean mouseScrolled(float mx, float my, double amount) {
        if (leftListBounds != null && leftListBounds.contains(mx, my) && groupMaxScroll > 0f) {
            groupScrollTarget += (float) amount * 18f * scale;
            groupScrollTarget = Math.max(-groupMaxScroll, Math.min(0f, groupScrollTarget));
            return true;
        }
        if (rightGridBounds != null && rightGridBounds.contains(mx, my) && slotMaxScroll > 0f) {
            slotScrollTarget += (float) amount * 18f * scale;
            slotScrollTarget = Math.max(-slotMaxScroll, Math.min(0f, slotScrollTarget));
            return true;
        }
        return false;
    }

    boolean keyPressed(int key) {
        BindReadyManager mgr = BindReadyManager.getInstance();
        if (bindingGroupKey) {
            int code = isUnbindKey(key) ? BindKeyUtil.NONE : key;
            if (selectedGroupId != null) mgr.setGroupToggleKey(selectedGroupId, code);
            bindingGroupKey = false;
            EnoughSoundPlayer.playScroll();
            return true;
        }
        if (bindingSlotIndex >= 0) {
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                bindingSlotIndex = -1;
                EnoughSoundPlayer.playScroll();
                return true;
            }
            if (key == GLFW.GLFW_KEY_DELETE || key == GLFW.GLFW_KEY_BACKSPACE) {
                if (selectedGroupId != null) mgr.setSlotKey(selectedGroupId, bindingSlotIndex, "");
            } else {
                if (selectedGroupId != null) {
                    mgr.setSlotKey(selectedGroupId, bindingSlotIndex, BindReadyManager.keyTranslationFromKeyboard(key));
                }
            }
            bindingSlotIndex = -1;
            EnoughSoundPlayer.playScroll();
            return true;
        }
        if (editingName) {
            if (key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                commitNameDraft();
                editingName = false;
                return true;
            }
            if (key == GLFW.GLFW_KEY_BACKSPACE && !nameDraft.isEmpty()) {
                nameDraft = nameDraft.substring(0, nameDraft.length() - 1);
                saveNonEmptyDraft();
                return true;
            }
            if (key == GLFW.GLFW_KEY_DELETE) {
                nameDraft = "";
                return true;
            }
            return true;
        }
        return false;
    }

    boolean charTyped(char chr) {
        if (!editingName) return false;
        if (!Character.isISOControl(chr) && nameDraft.length() < 28) {
            nameDraft += chr;
            saveNonEmptyDraft();
        }
        return true;
    }

    /** Saves the draft live without snapping back to old name if currently empty mid-edit. */
    private void saveNonEmptyDraft() {
        if (selectedGroupId == null) return;
        String clean = nameDraft.trim();
        if (!clean.isEmpty()) {
            BindReadyManager.getInstance().setGroupName(selectedGroupId, clean);
        }
    }

    /** Finalizes draft when leaving the input field; restores previous name only if left empty. */
    private void commitNameDraft() {
        if (selectedGroupId == null) return;
        String clean = nameDraft.trim();
        if (!clean.isEmpty()) {
            BindReadyManager.getInstance().setGroupName(selectedGroupId, clean);
        } else {
            BindGroup g = BindReadyManager.getInstance().getGroup(selectedGroupId);
            if (g != null) nameDraft = g.name;
        }
    }

    private static boolean isUnbindKey(int key) {
        return key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_DELETE || key == GLFW.GLFW_KEY_BACKSPACE;
    }

    private void drawActionPill(DrawContext ctx, Bounds b, String label, int mouseX, int mouseY,
                                float alpha, float frame, String key) {
        float hov = animate(key, b.contains(mouseX, mouseY) ? 1f : 0f, frame);
        int bg = RenderUtil.withAlpha(RenderUtil.lerpColor(MenuScreen.CHIP_BG, MenuScreen.CARD_HOVER, hov), 0.90f * alpha);
        RenderUtil.drawRoundedRect(ctx, b.x, b.y, b.w, b.h, 5f * scale, bg);
        float font = 5.5f * scale;
        float ty = b.y + (b.h - CustomFontRenderer.getTextHeight(font, FontWeight.SEMIBOLD)) * 0.5f;
        CustomFontRenderer.drawCenteredText(ctx, label, b.x + b.w * 0.5f, ty, font,
                RenderUtil.withAlpha(RenderUtil.lerpColor(MenuScreen.TEXT_GRAY, MenuScreen.TEXT_WHITE, hov), alpha),
                FontWeight.SEMIBOLD);
    }

    private void drawSwitch(DrawContext ctx, float x, float y, float w, float h, float progress, int accent, float alpha) {
        int track = RenderUtil.lerpColor(MenuScreen.CHIP_BG, accent, progress * 0.85f);
        RenderUtil.drawRoundedRect(ctx, x, y, w, h, h * 0.5f, RenderUtil.withAlpha(track, alpha));
        float knobR = (h - 3f * scale) * 0.5f;
        float knobX = x + 1.5f * scale + knobR + (w - 3f * scale - knobR * 2f) * progress;
        RenderUtil.drawCircle(ctx, knobX, y + h * 0.5f, knobR, RenderUtil.withAlpha(0xFFFFFF, alpha));
    }

    private float animate(String key, float target, float frame) {
        float next = RenderUtil.animate(hoverAnim.getOrDefault(key, 0f), target, 0.28f, frame);
        hoverAnim.put(key, next);
        return next;
    }

    private float animateSwitch(String key, float target, float frame) {
        float next = RenderUtil.animate(switchAnim.getOrDefault(key, target), target, 0.28f, frame);
        switchAnim.put(key, next);
        return next;
    }
}
