package fun.enoughvisuals.ui.clickgui;

import com.mojang.blaze3d.opengl.GlStateManager;
import fun.enoughvisuals.Info;
import fun.enoughvisuals.systems.hud.HudElement;
import fun.enoughvisuals.systems.modules.Module;
import fun.enoughvisuals.systems.modules.api.Category;
import fun.enoughvisuals.systems.modules.api.ModuleManager;
import fun.enoughvisuals.systems.modules.modules.client.CustomTheme;
import fun.enoughvisuals.systems.modules.modules.client.GuiSize;
import fun.enoughvisuals.systems.modules.modules.client.HUD;
import fun.enoughvisuals.systems.modules.modules.visual.Blur;
import fun.enoughvisuals.systems.modules.modules.visual.MouseParticles;
import fun.enoughvisuals.systems.modules.settings.BindSetting;
import fun.enoughvisuals.systems.modules.settings.ColorSetting;
import fun.enoughvisuals.ui.clickgui.components.ColorPickerPopup;
import fun.enoughvisuals.ui.clickgui.components.IntegratedToolPage;
import fun.enoughvisuals.utils.player.ServerRestrictions;
import fun.enoughvisuals.ui.clickgui.components.ModuleCard;
import fun.enoughvisuals.utils.font.CustomFontRenderer;
import fun.enoughvisuals.utils.font.CustomFontRenderer.FontWeight;
import fun.enoughvisuals.utils.font.SolarIcons;
import fun.enoughvisuals.utils.render.GlBridge;
import fun.enoughvisuals.utils.render.RenderUtil;
import fun.enoughvisuals.utils.render.ScreenScaleUtil;
import fun.enoughvisuals.utils.render.StencilUtil;
import fun.enoughvisuals.utils.render.blur.GlassUtil;
import fun.enoughvisuals.utils.render.images.Draw;
import fun.enoughvisuals.utils.sound.EnoughSoundPlayer;
import fun.enoughvisuals.utils.system.BindKeyUtil;
import fun.enoughvisuals.utils.system.ClientLanguage;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class MenuScreen extends Screen {
    public static final int DEFAULT_ACCENT = 0xFF7F94DD;
    public static int ACCENT = DEFAULT_ACCENT;
    public static int ACCENT_LIGHT = 0xFF9699F0;
    public static final int TEXT_WHITE = 0xFFF4F1FA;
    public static final int TEXT_GRAY = 0xFFB9B3C7;
    public static final int TEXT_DIM = 0xFF7D778A;
    public static final int TEXT_DARK = 0xFF555162;
    public static final int SEPARATOR = 0x20FFFFFF;
    public static int TOGGLE_ON = ACCENT;
    public static int TOGGLE_OFF = 0xFF302D3A;
    public static final int TOGGLE_KNOB = 0xFFFFFFFF;
    public static int SETTING_BG = 0xFF1C1924;
    public static int SLIDER_BG = 0xFF2B2735;
    public static int SLIDER_FILL = ACCENT;
    public static final int CHECKBOX_BG = 0xFF2B2735;
    public static final int MODULE_HOVER = 0xFFFFFF;
    public static int SETTING_PANEL_OUTER = 0xFF0D0C12;
    public static int SETTING_PANEL_INNER = 0xFF15131C;
    public static int SETTING_INPUT_BG = 0xFF100E16;
    public static int PANEL_TINT = 0x121018;
    public static float PANEL_TINT_ALPHA = 0.93f;
    public static int WINDOW_BG = 0xFF111018;
    public static int SIDEBAR_BG = 0xFF181521;
    public static int CARD_BG = 0xFF181620;
    public static int CARD_HOVER = 0xFF1D1A27;
    public static int INSET_BG = 0xFF0F0E15;
    public static int CHIP_BG = 0xFF211E2A;
    public static int CHIP_TEXT = 0xFFAAA2BC;
    public static int CHIP_TEXT_ON = 0xFFF7F3FF;
    public static int VALUE_DIM = 0xFF958DA6;
    public static int STROKE = 0x12FFFFFF;
    private static final float DESIGN_W = 520f;
    private static final float DESIGN_H = 300f;
    private static final float SIDEBAR_W = 122f;
    private static final float HEADER_H = 34f;
    private static final float PAD = 8.5f;
    private static final float GAP = 6.5f;
    private static float WINDOW_RADIUS = 10f;
    private static final float NAV_CATEGORY_Y = 50f;
    private static final float NAV_TOOLS_Y = 137f;
    private static final float NAV_ROW_H = 25f;
    private static final float NAV_TOOL_ROW_H = 19f;
    private static final float LIST_COL_W = 152f;
    private static final float LIST_COL_GAP = 10f;
    private static final float LIST_HEADER_H = 27f;
    private static final float LIST_PAD = 5f;
    private static final float LIST_ROW_GAP = 2.5f;
    private static final float LIST_DOCK_H = 26f;
    private static final float LIST_DOCK_SEARCH_W = 86f;
    private static final float LIST_TOOL_PANEL_W = 412f;
    private static final float LIST_TOOL_PANEL_MAX_H = 268f;
    private static final Map<Category, ListColumnState> LIST_COLUMN_STATES = new LinkedHashMap<>();
    private static float listToolOffsetX;
    private static float listToolOffsetY;
    private static final long OPEN_MS = 320L;
    private static final long CLOSE_MS = 240L;
    private static final long CARD_STAGGER_MS = 34L;
    private static final long TRANSIENT_STATE_TTL_MS = 20_000L;
    private static TransientMenuState transientState;
    private static final String ICON_VISUAL = SolarIcons.VISUAL;
    private static final String ICON_WAYPOINT = SolarIcons.WAYPOINT;
    private static final String ICON_CONFIG = SolarIcons.FOLDER;
    private static final String ICON_UTILS = SolarIcons.UTILS;
    private static final String ICON_FRIENDS = SolarIcons.FRIENDS;
    private static final String LOGO_GLYPH = "\uF002";
    private static final String ICON_BIND = SolarIcons.BIND;
    private static final String ICON_CLIENT = SolarIcons.SETTINGS;
    private static final String ICON_PUZZLE = SolarIcons.PUZZLE;
    private static final String ICON_SEARCH = SolarIcons.SEARCH;
    private static final Set<String> TOOL_MODULES = Set.of("configs", "friends", "gps", "macros");
    private final Category[] categories = Arrays.stream(Category.values())
            .toArray(Category[]::new);
    private final Map<Module, ModuleCard> cardCache = new LinkedHashMap<>();
    private final List<ModuleCard> cards = new ArrayList<>();
    private final float[] navHover = new float[16];
    private final IntegratedToolPage toolPage = new IntegratedToolPage();
    private final IntegratedToolPage.Type initialTool;
    private int activeCategory;
    private float navIndicator;
    private IntegratedToolPage.Type activeTool;
    private float scrollOffset;
    private float scrollTarget;
    private float maxScroll;
    private float scrollbarAlpha;
    private boolean searchActive;
    private String searchQuery = "";
    private float searchFocus;
    private int typedCharIndex = -1;
    private long typedCharStartMs;
    private Module bindingModule;
    private BindSetting bindingSetting;
    private ModuleCard focusedCard;
    private ModuleCard expandedCard;
    private ModuleCard dragCard;
    private ColorPickerPopup picker;
    private String hoverDescription;
    private String shownDescription;
    private String descriptionCandidate;
    private long descriptionSince;
    private float descriptionAnimation;
    private long openTime;
    private boolean closing;
    private long closeStart;
    private float fixedScreenScale = 1f;
    private float virtualW;
    private float virtualH;
    private float scale = 1f;
    private float windowX;
    private float windowY;
    private float windowW;
    private float windowH;
    private boolean initialToolApplied;
    private int contentTransitionPhase;
    private long contentTransitionAt;
    private int contentTransitionDirection = 1;
    private int pendingCategory = -1;
    private IntegratedToolPage.Type pendingTool;
    private boolean transientStateCaptured;
    private final Map<Category, List<ModuleCard>> listCardCache = new LinkedHashMap<>();
    private String cachedListQuery;
    private boolean listsModeActive;
    private Category draggingListColumn;
    private boolean draggingListTool;
    private float listDragOffsetX;
    private float listDragOffsetY;
    private float listToolPanelX;
    private float listToolPanelY;
    private float listToolPanelW;
    private float listToolPanelH;
    private float listToolCloseHover;
    private final float[] dockToolHover = new float[8];

    public MenuScreen() {
        this(null);
    }

    public MenuScreen(IntegratedToolPage.Type initialTool) {
        super(Text.literal(Info.DISPLAY_NAME));
        IntegratedToolPage.Type allowedInitial =
                initialTool != null && isToolVisible(initialTool) ? initialTool : null;
        if (categories.length == 0 && allowedInitial == null) {
            allowedInitial = visibleTools().stream().findFirst().orElse(null);
        }
        this.initialTool = allowedInitial;
    }

    public static void syncTheme() {
        int accent = CustomTheme.guiAccent();
        WINDOW_RADIUS = CustomTheme.clickGuiRadius();
        ACCENT = accent;
        ACCENT_LIGHT = lighten(accent, 0.34f);
        TOGGLE_ON = accent;
        SLIDER_FILL = accent;

        WINDOW_BG = 0xFF08080B;
        SIDEBAR_BG = 0xFF0B0B0F;
        CARD_BG = 0xFF101015;
        CARD_HOVER = 0xFF15151C;
        INSET_BG = 0xFF09090D;
        CHIP_BG = 0xFF17171F;
        CHIP_TEXT = mix(0xFFAAA2BC, accent, 0.14f);
        CHIP_TEXT_ON = lighten(accent, 0.78f);
        VALUE_DIM = mix(0xFF958DA6, accent, 0.12f);
        TOGGLE_OFF = 0xFF27272F;
        SLIDER_BG = 0xFF24242C;
        SETTING_BG = 0xFF111117;
        SETTING_PANEL_OUTER = darken(WINDOW_BG, 0.28f);
        SETTING_PANEL_INNER = INSET_BG;
        SETTING_INPUT_BG = darken(INSET_BG, 0.10f);
        PANEL_TINT = 0x000000;
        PANEL_TINT_ALPHA = CustomTheme.blurDisabled() ? 1f : 0.93f * CustomTheme.clickGuiOpacity();
    }

    private static int mix(int base, int tint, float amount) {
        return 0xFF000000 | (RenderUtil.lerpColor(base, tint, amount) & 0x00FFFFFF);
    }

    private static int lighten(int color, float amount) {
        int r = (color >> 16) & 255;
        int g = (color >> 8) & 255;
        int b = color & 255;
        r += Math.round((255 - r) * amount);
        g += Math.round((255 - g) * amount);
        b += Math.round((255 - b) * amount);
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    private static int darken(int color, float amount) {
        int r = Math.round(((color >> 16) & 255) * (1f - amount));
        int g = Math.round(((color >> 8) & 255) * (1f - amount));
        int b = Math.round((color & 255) * (1f - amount));
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    @Override
    protected void init() {
        super.init();
        openTime = System.currentTimeMillis();
        closing = false;
        closeStart = 0L;
        transientStateCaptured = false;
        searchActive = false;
        searchQuery = "";
        searchFocus = 0f;
        typedCharIndex = -1;
        bindingModule = null;
        bindingSetting = null;
        focusedCard = null;
        expandedCard = null;
        dragCard = null;
        picker = null;
        descriptionCandidate = null;
        shownDescription = null;
        descriptionAnimation = 0f;
        scrollOffset = scrollTarget = 0f;
        TransientMenuState restored = initialTool == null ? recentTransientState() : null;
        if (restored != null) {
            activeCategory = indexOf(restored.category());
            activeTool = restored.tool() != null && isToolVisible(restored.tool()) ? restored.tool() : null;
            if (activeTool != null) {
                toolPage.activate(activeTool);
                initialToolApplied = true;
            }
            searchQuery = restored.searchQuery() == null ? "" : restored.searchQuery();
        } else if (!initialToolApplied && initialTool != null && isToolVisible(initialTool)) {
            activeTool = initialTool;
            toolPage.activate(initialTool);
            initialToolApplied = true;
        }
        navIndicator = navTargetBaseY();
        Arrays.fill(navHover, 0f);

        cardCache.clear();
        for (Category category : categories) {
            List<Module> modules = ModuleManager.getInstance().getModulesByCategory(category);
            modules.sort(MenuScreen::compareModules);
            for (Module module : modules) {
                if (!TOOL_MODULES.contains(module.getId())) {
                    cardCache.put(module, new ModuleCard(module, this));
                }
            }
        }
        rebuildCards(0, openTime + 55L);
        if (restored != null) restoreTransientState(restored);
        listsModeActive = HUD.isListsMenu();
        draggingListColumn = null;
        Arrays.fill(dockToolHover, 0f);
        ensureListColumns();
        applyCardLayoutMode(listsModeActive);
        invalidateListCardCache();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
    }

    private void updateLayout() {
        fixedScreenScale = ScreenScaleUtil.scale();
        virtualW = ScreenScaleUtil.virtualWidth();
        virtualH = ScreenScaleUtil.virtualHeight();
        if (virtualW <= 0f) virtualW = width;
        if (virtualH <= 0f) virtualH = height;

        float requested = 1f;
        GuiSize size = ModuleManager.getInstance().get(GuiSize.class);
        if (size != null && size.isEnabled()) requested = size.percent() / 50f;
        float fit = Math.min((virtualW - 30f) / DESIGN_W, (virtualH - 22f) / DESIGN_H);
        scale = Math.max(0.50f, Math.min(requested, fit));
        windowW = DESIGN_W * scale;
        windowH = DESIGN_H * scale;
        windowX = (virtualW - windowW) * 0.5f;
        windowY = (virtualH - windowH) * 0.5f;
    }

    private float mainX() { return windowX + SIDEBAR_W * scale; }
    private float mainW() { return windowW - SIDEBAR_W * scale; }
    private float contentX() { return mainX() + PAD * scale; }
    private float contentY() { return windowY + (HEADER_H + 7f) * scale; }
    private float contentW() { return mainW() - PAD * 2f * scale; }
    private float contentH() { return windowH - (HEADER_H + 7f) * scale - 8f * scale; }
    public float colWidth() { return (contentW() - GAP * scale) * 0.5f; }
    public float uiScale() { return scale; }

    private void rebuildCards(int direction, long introBase) {
        cards.clear();
        List<Module> selected = new ArrayList<>();
        String query = searchQuery.trim().toLowerCase(Locale.ROOT);
        for (Module module : cardCache.keySet()) {
            if (!query.isEmpty()) {
                String name = module.getName().toLowerCase(Locale.ROOT);
                String description = module.getDescription().toLowerCase(Locale.ROOT);
                if (name.contains(query) || description.contains(query)) selected.add(module);
            } else if (module.getCategory() == categories[activeCategory]) {
                selected.add(module);
            }
        }
        if (!query.isEmpty()) {
            selected.sort((a, b) -> {
                int pinned = comparePinnedModules(a, b);
                if (pinned != 0) return pinned;
                boolean ap = a.getName().toLowerCase(Locale.ROOT).startsWith(query);
                boolean bp = b.getName().toLowerCase(Locale.ROOT).startsWith(query);
                if (ap != bp) return ap ? -1 : 1;
                return a.getName().compareToIgnoreCase(b.getName());
            });
        }
        float approxCardH = 45f * Math.max(1f, scale);
        int topVisibleRow = Math.max(0, (int) ((-scrollOffset) / approxCardH));
        for (int i = 0; i < selected.size(); i++) {
            ModuleCard card = cardCache.get(selected.get(i));
            card.column = i & 1;
            int row = i / 2;
            int distFromVisible = Math.abs(row - topVisibleRow);
            long delay = distFromVisible * 24L;
            card.beginIntro(introBase + delay, direction);
            cards.add(card);
        }
        scrollOffset = Math.max(scrollOffset, -16f * scale);
        scrollTarget = 0f;
    }

    private static int compareModules(Module a, Module b) {
        int pinned = comparePinnedModules(a, b);
        return pinned != 0 ? pinned : a.getName().compareToIgnoreCase(b.getName());
    }

    private static int comparePinnedModules(Module a, Module b) {
        boolean aOptimization = "optimization".equals(a.getId());
        boolean bOptimization = "optimization".equals(b.getId());
        return aOptimization == bOptimization ? 0 : aOptimization ? -1 : 1;
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        if (client == null || client.world == null) RenderUtil.beginFrame();
        StencilUtil.resetRenderState();
        syncTheme();
        syncMenuStyle();
        updateLayout();
        int mx = Math.round(ScreenScaleUtil.screenToVirtual(mouseX));
        int my = Math.round(ScreenScaleUtil.screenToVirtual(mouseY));

        GlStateManager._disableDepthTest();
        GlStateManager._depthMask(false);
        GlStateManager._blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA,
                GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);

        long now = System.currentTimeMillis();
        if (closing && now - closeStart >= CLOSE_MS + 35L) {
            StencilUtil.resetRenderState();
            if (client != null && client.currentScreen == this) client.setScreen(null);
            GlStateManager._depthMask(true);
            StencilUtil.resetRenderState();
            return;
        }

        float progress = !closing
                ? clamp((now - openTime) / (float) OPEN_MS)
                : 1f - clamp((now - closeStart) / (float) CLOSE_MS);
        float geometry = closing ? RenderUtil.easeInCubic(progress) : RenderUtil.easeOutCubic(progress);
        float alpha = geometry;
        float windowScale = 0.76f + 0.24f * geometry;

        if (Blur.isActiveForClickGui() && client != null && client.getWindow() != null && alpha > 0.005f) {
            float blurOffset = Math.max(0.25f, Blur.blurStrength() * alpha);
            GlassUtil.drawScreenBackgroundBlur(context,
                    client.getWindow().getScaledWidth(),
                    client.getWindow().getScaledHeight(),
                    blurOffset,
                    Blur.dimAlpha() * alpha,
                    alpha);
            GlStateManager._disableDepthTest();
            GlStateManager._depthMask(false);
            GlStateManager._blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA,
                    GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
        } else {
            GlassUtil.BLUR_OFFSET = CustomTheme.clickGuiBlurLevel();
            if (CustomTheme.clickGuiBlurEnabled()) GlassUtil.beginFrame(); else GlassUtil.skipFrame();
        }

        float frame = RenderUtil.getFrameDelta();
        scrollOffset = RenderUtil.animate(scrollOffset, scrollTarget, 0.30f, frame);
        navIndicator = RenderUtil.animate(navIndicator, navTargetBaseY(), 0.25f, frame);
        searchFocus = RenderUtil.animate(searchFocus, searchActive ? 1f : 0f, 0.27f, frame);
        boolean scrolling = Math.abs(scrollTarget - scrollOffset) > 0.4f;
        scrollbarAlpha = RenderUtil.animate(scrollbarAlpha, scrolling || maxScroll > 0.5f ? 1f : 0f, 0.18f, frame);
        hoverDescription = null;

        context.getMatrices().pushMatrix();
        context.getMatrices().scale(fixedScreenScale, fixedScreenScale);
        float previousScissorScale = HudElement.setActiveScissorScale(fixedScreenScale);
        float centerX = isListsView() ? virtualW * 0.5f : windowX + windowW * 0.5f;
        float centerY = isListsView() ? virtualH * 0.5f : windowY + windowH * 0.5f;
        try {
            float[] previousScissorTransform = StencilUtil.setLocalScissorTransform(windowScale, centerX, centerY);
            try {
                context.getMatrices().pushMatrix();
                try {
                    context.getMatrices().translate(centerX, centerY);
                    context.getMatrices().scale(windowScale, windowScale);
                    context.getMatrices().translate(-centerX, -centerY);
                    if (isListsView()) {
                        renderListsView(context, mx, my, alpha, now);
                    } else {
                        renderWindow(context, mx, my, alpha, now);
                    }
                } finally {
                    context.getMatrices().popMatrix();
                }
            } finally {
                StencilUtil.restoreLocalScissorTransform(previousScissorTransform);
            }

            renderHint(context, alpha, now);
            if (picker != null) {
                if (picker.isFinished()) picker = null;
                else picker.render(context, scale, mx, my, alpha);
            }
        } finally {
            HudElement.setActiveScissorScale(previousScissorScale);
            context.getMatrices().popMatrix();
        }

        GlStateManager._depthMask(true);
        StencilUtil.resetRenderState();
        MouseParticles.renderScreen(context, mouseX, mouseY, delta);
    }

    private void renderWindow(DrawContext context, int mx, int my, float alpha, long now) {
        RenderUtil.drawShadow(context, windowX, windowY, windowW, windowH, WINDOW_RADIUS * scale, 15f * scale,
                RenderUtil.withAlpha(0x050309, 0.50f * alpha));
        GlassUtil.drawGlassPanel(context, windowX, windowY, windowW, windowH, WINDOW_RADIUS * scale,
                WINDOW_BG & 0x00FFFFFF, PANEL_TINT_ALPHA * alpha, alpha * alpha);
        renderSidebar(context, mx, my, alpha, now);
        renderHeader(context, mx, my, alpha, now);
        updateContentTransition(now);
        float transitionAlpha = 1f;
        float transitionOffset = 0f;
        if (contentTransitionPhase == 1) {
            float p = clamp((now - contentTransitionAt) / 145f);
            transitionAlpha = 1f - RenderUtil.easeInCubic(p);
            transitionOffset = -RenderUtil.easeInCubic(p) * 9f * scale * contentTransitionDirection;
        } else if (contentTransitionPhase == 2) {
            float p = clamp((now - contentTransitionAt) / 360f);
            transitionAlpha = RenderUtil.easeOutCubic(p);
            transitionOffset = (1f - RenderUtil.easeOutQuart(p)) * 11f * scale * contentTransitionDirection;
        }
        context.getMatrices().pushMatrix();
        context.getMatrices().translate(transitionOffset, 0f);
        renderContent(context, mx, my, alpha * transitionAlpha, now);
        context.getMatrices().popMatrix();
    }

    private void renderSidebar(DrawContext context, int mx, int my, float alpha, long now) {
        float sw = SIDEBAR_W * scale;
        StencilUtil.enableScissor(windowX, windowY, sw, windowH);
        GlassUtil.drawGlassPanel(context, windowX, windowY + 0.5f * scale, sw + WINDOW_RADIUS * scale, windowH - scale,
                WINDOW_RADIUS * scale, 0x030305, 0.82f * alpha, 0.94f * alpha);
        StencilUtil.disableScissor();
        RenderUtil.drawRoundedRect(context, windowX, windowY, sw, windowH,
                WINDOW_RADIUS * scale, 0f, 0f, WINDOW_RADIUS * scale,
                RenderUtil.withAlpha(SIDEBAR_BG, 0.82f * alpha));
        RenderUtil.drawRect(context, windowX + sw - 0.5f, windowY + 1f, 0.5f, windowH - 2f,
                RenderUtil.withAlpha(0xFFFFFF, 0.045f * alpha));

        float brandIntro = intro(now, openTime + 35L, 260L);
        float logoX = windowX + 10.1f * scale;
        float logoY = windowY + 11.8f * scale;
        float logoSize = 17f * scale * (0.82f + 0.18f * RenderUtil.easeOutBack(brandIntro));
        CustomFontRenderer.drawText(context, LOGO_GLYPH, logoX, logoY, logoSize,
                RenderUtil.withAlpha(ACCENT_LIGHT, alpha * brandIntro), FontWeight.LOGO);
        CustomFontRenderer.drawText(context, Info.DISPLAY_NAME, windowX + 38f * scale, windowY + 12.7f * scale,
                8.5f * scale, RenderUtil.withAlpha(TEXT_WHITE, alpha * brandIntro), FontWeight.SEMIBOLD);
        CustomFontRenderer.drawText(context, Info.VERSION, windowX + 38f * scale, windowY + 24.9f * scale,
                6f * scale, RenderUtil.withAlpha(TEXT_DIM, 0.94f * alpha * brandIntro), FontWeight.REGULAR);

        float categoryY = windowY + NAV_CATEGORY_Y * scale;
        float rowH = NAV_ROW_H * scale;
        float indicatorRowH = activeTool == null ? rowH : NAV_TOOL_ROW_H * scale;
        float indicatorY = windowY + navIndicator * scale;
        RenderUtil.drawRoundedRect(context, windowX + 10f * scale, indicatorY + 2f * scale,
                sw - 20f * scale, indicatorRowH - 4f * scale, 7f * scale,
                RenderUtil.withAlpha(ACCENT, 0.13f * alpha));

        float frame = RenderUtil.getFrameDelta();
        for (int i = 0; i < categories.length; i++) {
            float y = categoryY + i * rowH;
            boolean hovered = hit(mx, my, windowX + 8f * scale, y, sw - 16f * scale, rowH);
            navHover[i] = RenderUtil.animate(navHover[i], hovered ? 1f : 0f, 0.32f, frame);
            float active = activeTool == null && activeCategory == i ? 1f : 0f;
            float emphasis = Math.max(navHover[i], active);
            int iconColor = RenderUtil.lerpColor(RenderUtil.withAlpha(TEXT_DIM, 0.86f * alpha),
                    RenderUtil.withAlpha(ACCENT_LIGHT, alpha), emphasis);
            int textColor = RenderUtil.lerpColor(RenderUtil.withAlpha(TEXT_GRAY, 0.85f * alpha),
                    RenderUtil.withAlpha(TEXT_WHITE, alpha), emphasis);
            String categoryIcon = switch (categories[i]) {
                case VISUAL -> ICON_VISUAL;
                case UTILS -> ICON_UTILS;
                case CLIENT -> ICON_CLIENT;
            };
            CustomFontRenderer.drawCenteredText(context, categoryIcon, windowX + 22f * scale,
                    y + (rowH - 11f * scale) * 0.5f, 11f * scale, iconColor, FontWeight.SOLAR_ICONS);
            CustomFontRenderer.drawText(context, categories[i].getDisplayName(), windowX + 35f * scale,
                    y + 8.6f * scale, 7.2f * scale, textColor, FontWeight.SEMIBOLD);
        }

        float separatorY = windowY + 132f * scale;
        RenderUtil.drawRect(context, windowX + 14f * scale, separatorY, sw - 28f * scale, 0.6f,
                RenderUtil.withAlpha(0xFFFFFF, 0.065f * alpha));

        float toolsY = windowY + NAV_TOOLS_Y * scale;
        float toolRowH = NAV_TOOL_ROW_H * scale;
        List<IntegratedToolPage.Type> visibleTools = visibleTools();
        for (int i = 0; i < visibleTools.size(); i++) {
            IntegratedToolPage.Type visibleTool = visibleTools.get(i);
            renderSidebarAction(context, mx, my, i + 3, toolsY + i * toolRowH, visibleTool.icon(),
                    visibleTool.title(), visibleTool.iconWeight(), activeTool == visibleTool, alpha);
        }
    }

    private void renderSidebarAction(DrawContext context, int mx, int my, int hoverIndex, float y,
                                     String icon, String name, FontWeight iconWeight, boolean active, float alpha) {
        float rowH = NAV_TOOL_ROW_H * scale;
        float sw = SIDEBAR_W * scale;
        boolean hovered = hit(mx, my, windowX + 8f * scale, y, sw - 16f * scale, rowH);
        navHover[hoverIndex] = RenderUtil.animate(navHover[hoverIndex], hovered ? 1f : 0f, 0.32f, RenderUtil.getFrameDelta());
        CustomFontRenderer.drawCenteredText(context, icon, windowX + 22f * scale,
                y + (rowH - 11f * scale) * 0.5f, 11f * scale,
                RenderUtil.lerpColor(RenderUtil.withAlpha(TEXT_DIM, 0.86f * alpha),
                        RenderUtil.withAlpha(ACCENT_LIGHT, alpha), Math.max(navHover[hoverIndex], active ? 1f : 0f)), iconWeight);
        CustomFontRenderer.drawText(context, name, windowX + 35f * scale,
                centeredTextY(y, rowH, 7.2f * scale, FontWeight.SEMIBOLD),
                7.2f * scale,
                RenderUtil.lerpColor(RenderUtil.withAlpha(TEXT_GRAY, 0.85f * alpha),
                        RenderUtil.withAlpha(TEXT_WHITE, alpha), Math.max(navHover[hoverIndex], active ? 1f : 0f)), FontWeight.SEMIBOLD);
    }

    private void renderHeader(DrawContext context, int mx, int my, float alpha, long now) {
        float x = mainX();
        float w = mainW();
        float h = HEADER_H * scale;
        RenderUtil.drawRect(context, x, windowY + h - 0.5f, w, 0.5f,
                RenderUtil.withAlpha(0xFFFFFF, 0.055f * alpha));
        float intro = intro(now, openTime + 100L, 280L);
        float rootSize = 7.4f * scale;
        float currentSize = 7.7f * scale;
        float breadcrumbIconSize = 12f * scale;
        CustomFontRenderer.drawCenteredText(context, ICON_PUZZLE, x + 15.5f * scale,
                centeredTextY(windowY, h, breadcrumbIconSize, FontWeight.SOLAR_ICONS), breadcrumbIconSize,
                RenderUtil.withAlpha(ACCENT_LIGHT, 0.94f * alpha * intro), FontWeight.SOLAR_ICONS);
        boolean clientRoot = activeTool == null && categories[activeCategory] == Category.CLIENT && searchQuery.isEmpty();
        float rootX = x + 27f * scale;
        String rootName = ClientLanguage.text("categories.client.name", "Клиент");
        FontWeight rootWeight = clientRoot ? FontWeight.SEMIBOLD : FontWeight.REGULAR;
        CustomFontRenderer.drawText(context, rootName, rootX, centeredTextY(windowY, h, rootSize, rootWeight),
                rootSize, RenderUtil.withAlpha(clientRoot ? TEXT_WHITE : TEXT_DIM,
                        (clientRoot ? 1f : 0.90f) * alpha * intro), rootWeight);
        String current = !searchQuery.isEmpty() ? ClientLanguage.text("ui.search", "Поиск")
                : activeTool != null ? activeTool.title() : categories[activeCategory].getDisplayName();
        if (!clientRoot) {
            float separatorX = rootX + CustomFontRenderer.getTextWidth(rootName, 7.4f * scale,
                    clientRoot ? FontWeight.SEMIBOLD : FontWeight.REGULAR) + 9f * scale;
            float separatorSize = 7.2f * scale;
            float separatorCenterX = separatorX + 3.4f * scale;
            CustomFontRenderer.drawCenteredText(context, SolarIcons.CHEVRON_RIGHT, separatorCenterX,
                    centeredTextY(windowY, h, separatorSize, FontWeight.SOLAR_ICONS) + 0.15f * scale,
                    separatorSize, RenderUtil.withAlpha(TEXT_DIM, 0.62f * alpha * intro), FontWeight.SOLAR_ICONS);
            CustomFontRenderer.drawText(context, current, separatorX + 9.5f * scale,
                    centeredTextY(windowY, h, currentSize, FontWeight.SEMIBOLD),
                    currentSize, RenderUtil.withAlpha(TEXT_WHITE, alpha * intro), FontWeight.SEMIBOLD);
        }

        float fieldW = 118f * scale;
        float fieldH = 19f * scale;
        float fieldX = windowX + windowW - fieldW - 12f * scale;
        float fieldY = windowY + (h - fieldH) * 0.5f;
        boolean hovered = hit(mx, my, fieldX, fieldY, fieldW, fieldH);
        float focus = Math.max(searchFocus, hovered ? 0.35f : 0f);
        RenderUtil.drawRoundedRect(context, fieldX, fieldY, fieldW, fieldH, fieldH * 0.5f,
                RenderUtil.withAlpha(INSET_BG, (0.82f + 0.10f * focus) * alpha));
        float searchIconSize = 9f * scale;
        CustomFontRenderer.drawCenteredText(context, ICON_SEARCH, fieldX + 13f * scale,
                centeredTextY(fieldY, fieldH, searchIconSize, FontWeight.SOLAR_ICONS), searchIconSize,
                RenderUtil.withAlpha(searchActive ? ACCENT_LIGHT : TEXT_DIM, 0.88f * alpha), FontWeight.SOLAR_ICONS);
        float textX = fieldX + 25f * scale;
        float searchTextSize = 6.7f * scale;
        float textY = centeredTextY(fieldY, fieldH, searchTextSize, FontWeight.SEMIBOLD);
        if (searchQuery.isEmpty()) {
            String placeholder = activeTool == null
                    ? ClientLanguage.text("ui.search_modules", "Поиск модулей")
                    : ClientLanguage.text("ui.search", "Поиск...");
            CustomFontRenderer.drawText(context, placeholder, textX, textY,
                    6.7f * scale, RenderUtil.withAlpha(TEXT_DIM, 0.86f * alpha), FontWeight.SEMIBOLD);
        } else {
            String visible = CustomFontRenderer.trimToWidth(searchQuery, fieldW - 37f * scale, 6.7f * scale, FontWeight.SEMIBOLD);
            RenderUtil.drawAnimatedInputText(context, visible, textX, textY, 6.7f * scale,
                    RenderUtil.withAlpha(TEXT_WHITE, alpha), FontWeight.SEMIBOLD, typedCharIndex, typedCharStartMs);
        }
        if (searchActive && (now / 500L) % 2L == 0L) {
            float caret = textX + CustomFontRenderer.getTextWidth(searchQuery, 6.7f * scale, FontWeight.SEMIBOLD) + 1f;
            caret = Math.min(caret, fieldX + fieldW - 9f * scale);
            RenderUtil.drawRect(context, caret, fieldY + 5.5f * scale, 0.7f, fieldH - 11f * scale,
                    RenderUtil.withAlpha(TEXT_WHITE, 0.9f * alpha));
        }
    }

    private void renderContent(DrawContext context, int mx, int my, float alpha, long now) {
        float x = contentX();
        float y = contentY();
        float w = contentW();
        float h = contentH();
        if (activeTool != null) {
            maxScroll = 0f;
            scrollbarAlpha = 0f;
            toolPage.render(context, x, y, w, h, scale, mx, my, alpha, searchQuery);
            return;
        }
        float colW = colWidth();
        float[] colY = {0f, 0f};

        GlBridge.flushGui();
        StencilUtil.enableScissor(x - 2f * scale, y - 3f * scale, w + 4f * scale, h + 6f * scale);
        for (ModuleCard card : cards) {
            int column = card.column;
            float cardX = x + column * (colW + GAP * scale);
            float cardY = y + colY[column] + scrollOffset;
            float cardH = card.currentHeight(scale);
            card.setPosition(cardX, cardY, colW);
            colY[column] += cardH + GAP * scale;
            if (cardY + cardH < y - 28f * scale || cardY > y + h + 28f * scale) {
                card.tickOffscreen();
                continue;
            }
            card.render(context, scale, mx, my, alpha, now);
        }
        GlBridge.flushGui();
        StencilUtil.disableScissor();

        float tallest = Math.max(colY[0], colY[1]);
        maxScroll = Math.max(0f, tallest - h - GAP * scale + 3f * scale);
        scrollTarget = Math.max(-maxScroll, Math.min(0f, scrollTarget));

        if (cards.isEmpty()) {
            CustomFontRenderer.drawCenteredText(context, ClientLanguage.text("ui.nothing_found", "Ничего не найдено"),
                    x + w * 0.5f, y + h * 0.42f, 7f * scale,
                    RenderUtil.withAlpha(TEXT_DIM, 0.85f * alpha), FontWeight.REGULAR);
        }
        if (maxScroll > 0.5f && scrollbarAlpha > 0.02f) {
            float thumbH = Math.max(20f * scale, h * h / (h + maxScroll));
            float thumbY = y + (-scrollOffset / maxScroll) * (h - thumbH);
            RenderUtil.drawRoundedRect(context, windowX + windowW - 4f * scale, thumbY,
                    2f * scale, thumbH, scale, RenderUtil.withAlpha(ACCENT, 0.42f * alpha * scrollbarAlpha));
        }
    }

    private void renderHint(DrawContext context, float alpha, long now) {
        String desired = null;
        boolean binding = bindingModule != null || bindingSetting != null;
        if (binding) {
            String target = bindingModule != null ? bindingModule.getName() : bindingSetting.getName();
            desired = ClientLanguage.text("ui.bind", "Бинд") + ": " + target;
        } else {
            descriptionCandidate = null;
        }
        if (desired != null && !desired.equals(shownDescription)) {
            shownDescription = desired;
            descriptionAnimation = Math.min(descriptionAnimation, 0.10f);
        }
        descriptionAnimation = RenderUtil.animate(descriptionAnimation, desired == null ? 0f : 1f,
                desired == null ? 0.16f : 0.25f, RenderUtil.getFrameDelta());
        if (shownDescription == null || descriptionAnimation < 0.02f) {
            if (desired == null) shownDescription = null;
            return;
        }
        String draw = shownDescription;
        float size = 6.7f * scale;
        float tw = CustomFontRenderer.getTextWidth(draw, size, FontWeight.REGULAR);
        float pw = Math.min((isListsView() ? virtualW : windowW) - 40f * scale, tw + 20f * scale);
        float ph = 16f * scale;
        float px = isListsView() ? (virtualW - pw) * 0.5f : windowX + (windowW - pw) * 0.5f;
        float eased = RenderUtil.easeOutCubic(descriptionAnimation);
        float py = isListsView()
                ? listDockY() - ph - 6f * scale + (1f - eased) * 8f * scale
                : windowY + windowH + 7f * scale + (1f - eased) * 8f * scale;
        float a = alpha * eased;
        GlassUtil.drawGlassPanel(context, px, py, pw, ph, ph * 0.5f, WINDOW_BG & 0xFFFFFF, 0.88f * a, a * a);
        draw = CustomFontRenderer.trimToWidth(draw, pw - 12f * scale, size, FontWeight.REGULAR);
        CustomFontRenderer.drawCenteredText(context, draw, px + pw * 0.5f, py + (ph - size) * 0.5f,
                size, RenderUtil.withAlpha(TEXT_WHITE, a), FontWeight.REGULAR);
    }

    public void hoverDescription(String description) {
        hoverDescription = description;
    }

    public boolean isBindingModule(Module module) { return bindingModule == module; }
    public boolean isBindingSetting(BindSetting setting) { return bindingSetting == setting; }

    public void requestModuleBind(Module module) {
        bindingModule = module;
        bindingSetting = null;
    }

    public void requestSettingBind(BindSetting setting) {
        bindingSetting = setting;
        bindingModule = null;
    }

    public void openColorPicker(ColorSetting setting, float anchorX, float anchorY) {
        if (picker != null && picker.getSetting() == setting && !picker.isClosing()) {
            picker.close();
            return;
        }
        picker = new ColorPickerPopup(setting, anchorX, anchorY, virtualW, virtualH);
    }

    public boolean isPickerOpenFor(ColorSetting setting) {
        return picker != null && picker.getSetting() == setting && !picker.isClosing();
    }

    public void setFocusedCard(ModuleCard card) {
        if (focusedCard != null && focusedCard != card) focusedCard.clearFocus();
        focusedCard = card;
    }

    public void toggleExpanded(ModuleCard card) {
        if (expandedCard == card) {
            card.setExpanded(false);
            expandedCard = null;
        } else {
            if (expandedCard != null) expandedCard.setExpanded(false);
            expandedCard = card;
            card.setExpanded(true);
            setFocusedCard(card);
        }
        if (picker != null) picker.close();
        EnoughSoundPlayer.playScroll();
    }

    private void selectCategory(int index) {
        if (index < 0 || index >= categories.length
                || contentTransitionPhase != 0
                || activeTool == null && index == activeCategory && searchQuery.isEmpty()) return;
        contentTransitionDirection = activeTool != null ? -1 : (Integer.compare(index, activeCategory) == 0 ? 1 : Integer.compare(index, activeCategory));
        pendingCategory = index;
        pendingTool = null;
        searchQuery = "";
        searchActive = false;
        contentTransitionPhase = 1;
        contentTransitionAt = System.currentTimeMillis();
        EnoughSoundPlayer.playScroll();
    }

    private void selectTool(IntegratedToolPage.Type type) {
        if (type == null || !isToolVisible(type) || contentTransitionPhase != 0 || activeTool == type) return;
        contentTransitionDirection = 1;
        pendingTool = type;
        pendingCategory = -1;
        searchQuery = "";
        searchActive = false;
        contentTransitionPhase = 1;
        contentTransitionAt = System.currentTimeMillis();
        EnoughSoundPlayer.playScroll();
    }

    private void updateContentTransition(long now) {
        if (contentTransitionPhase == 1 && now - contentTransitionAt >= 145L) {
            closeCards();
            if (pendingTool != null) {
                activeTool = pendingTool;
                toolPage.activate(pendingTool);
            } else if (pendingCategory >= 0) {
                activeTool = null;
                activeCategory = pendingCategory;
                // The content transition already supplies the horizontal entrance. Keeping
                // card intros completed avoids a second, unrelated vertical reveal.
                rebuildCards(contentTransitionDirection, now - 5000L);
            }
            scrollOffset = scrollTarget = 0f;
            pendingTool = null;
            pendingCategory = -1;
            contentTransitionPhase = 2;
            contentTransitionAt = now;
        } else if (contentTransitionPhase == 2 && now - contentTransitionAt >= 365L) {
            contentTransitionPhase = 0;
        }
    }

    private void closeCards() {
        if (expandedCard != null) expandedCard.setExpanded(false);
        expandedCard = null;
        setFocusedCard(null);
        if (picker != null) picker.close();
    }

    private float navTargetBaseY() {
        return activeTool == null
                ? NAV_CATEGORY_Y + activeCategory * NAV_ROW_H
                : NAV_TOOLS_Y + Math.max(0, visibleTools().indexOf(activeTool)) * NAV_TOOL_ROW_H;
    }

    private static boolean isToolVisible(IntegratedToolPage.Type type) {
        return !ServerRestrictions.isToolBlocked(type.featureId());
    }

    private static List<IntegratedToolPage.Type> visibleTools() {
        return Arrays.stream(IntegratedToolPage.Type.values())
                .filter(MenuScreen::isToolVisible)
                .toList();
    }

    private int indexOf(Category category) {
        for (int i = 0; i < categories.length; i++) if (categories[i] == category) return i;
        return 0;
    }

    private void scrollToCard(ModuleCard target) {
        float[] columns = {0f, 0f};
        for (ModuleCard card : cards) {
            if (card == target) {
                float desired = -(columns[card.column] - contentH() * 0.18f);
                scrollTarget = Math.max(-Math.max(maxScroll, columns[card.column]), Math.min(0f, desired));
                return;
            }
            columns[card.column] += card.currentHeight(scale) + GAP * scale;
        }
    }

    private void focusSearchResult() {
        if (activeTool != null || cards.isEmpty()) return;
        ModuleCard target = cards.get(0);
        Module module = target.getModule();
        activeCategory = indexOf(module.getCategory());
        searchQuery = "";
        searchActive = false;
        closeCards();
        rebuildCards(0, System.currentTimeMillis() + 20L);
        target = cardCache.get(module);
        expandedCard = target;
        target.setExpanded(true);
        setFocusedCard(target);
        scrollToCard(target);
        target.highlight();
    }

    private void startClosing() {
        if (closing) return;
        captureTransientState();
        StencilUtil.resetRenderState();
        closing = true;
        EnoughSoundPlayer.playMenuClose();
        closeStart = System.currentTimeMillis();
        bindingModule = null;
        bindingSetting = null;
        if (picker != null) picker.close();
    }

    @Override
    public void removed() {
        captureTransientState();
        toolPage.close();
        StencilUtil.resetRenderState();
        super.removed();
    }

    private void captureTransientState() {
        if (transientStateCaptured) return;
        transientStateCaptured = true;
        Category category = categories.length == 0
                ? null
                : categories[Math.max(0, Math.min(categories.length - 1, activeCategory))];
        String expandedModuleId = expandedCard == null ? null : expandedCard.getModule().getId();
        ModuleCard.TransientState cardState = expandedCard == null
                ? null
                : expandedCard.captureTransientState();
        transientState = new TransientMenuState(
                System.currentTimeMillis(), category, activeTool, searchQuery,
                scrollTarget, expandedModuleId, cardState);
    }

    private void restoreTransientState(TransientMenuState state) {
        scrollOffset = scrollTarget = state.scrollTarget();
        if (activeTool != null || state.expandedModuleId() == null) return;
        for (Map.Entry<Module, ModuleCard> entry : cardCache.entrySet()) {
            if (!entry.getKey().getId().equals(state.expandedModuleId())) continue;
            ModuleCard card = entry.getValue();
            if (!cards.contains(card)) return;
            expandedCard = card;
            card.restoreTransientState(state.cardState());
            setFocusedCard(card);
            return;
        }
    }

    private static TransientMenuState recentTransientState() {
        TransientMenuState state = transientState;
        if (state == null) return null;
        if (System.currentTimeMillis() - state.savedAt() <= TRANSIENT_STATE_TTL_MS) return state;
        transientState = null;
        return null;
    }

    private record TransientMenuState(long savedAt, Category category,
                                      IntegratedToolPage.Type tool, String searchQuery,
                                      float scrollTarget, String expandedModuleId,
                                      ModuleCard.TransientState cardState) {
    }

    private boolean canInteract() {
        return !closing && System.currentTimeMillis() - openTime > 230L;
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        int key = input.key();
        if (bindingModule != null) {
            bindingModule.setKeyBind(isUnbindKey(key) ? BindKeyUtil.NONE : key);
            bindingModule = null;
            EnoughSoundPlayer.playScroll();
            return true;
        }
        if (bindingSetting != null) {
            if (isUnbindKey(key)) bindingSetting.unbind(); else bindingSetting.set(key);
            bindingSetting = null;
            EnoughSoundPlayer.playScroll();
            return true;
        }
        if (input.hasCtrlOrCmd() && key == GLFW.GLFW_KEY_F) {
            searchActive = true;
            return true;
        }
        if (searchActive) {
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                searchActive = false;
                if (!searchQuery.isEmpty()) {
                    searchQuery = "";
                    if (activeTool == null) rebuildCards(0, System.currentTimeMillis() - 100L);
                }
                return true;
            }
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                focusSearchResult();
                return true;
            }
            if (key == GLFW.GLFW_KEY_BACKSPACE) {
                if (!searchQuery.isEmpty()) {
                    searchQuery = searchQuery.substring(0, searchQuery.length() - 1);
                    typedCharIndex = -1;
                    if (activeTool == null) rebuildCards(0, System.currentTimeMillis() - 90L);
                    EnoughSoundPlayer.playScroll();
                }
                return true;
            }
        }
        if (picker != null && !picker.isClosing() && key == GLFW.GLFW_KEY_ESCAPE) {
            picker.close();
            return true;
        }
        if (activeTool != null && toolPage.keyPressed(key)) return true;
        if (focusedCard != null && focusedCard.keyPressed(key)) return true;
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            if (listsModeActive && activeTool != null) {
                activeTool = null;
                searchQuery = "";
                searchActive = false;
                EnoughSoundPlayer.playScroll();
                return true;
            }
            startClosing();
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public boolean charTyped(CharInput input) {
        char chr = (char) input.codepoint();
        if (searchActive) {
            if (!Character.isISOControl(chr) && searchQuery.length() < 40) {
                typedCharIndex = searchQuery.length();
                typedCharStartMs = System.currentTimeMillis();
                searchQuery += chr;
                if (activeTool == null) rebuildCards(0, System.currentTimeMillis() - 90L);
                EnoughSoundPlayer.playScroll();
            }
            return true;
        }
        if (!canInteract()) return true;
        if (activeTool != null && toolPage.charTyped(chr)) return true;
        if (focusedCard != null && focusedCard.charTyped(chr)) return true;
        return super.charTyped(input);
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        double mouseX = click.x();
        double mouseY = click.y();
        int button = click.button();
        float mx = ScreenScaleUtil.screenToVirtual(mouseX);
        float my = ScreenScaleUtil.screenToVirtual(mouseY);
        if (bindingModule != null) {
            bindingModule.setKeyBind(BindKeyUtil.mouseButtonToCode(button));
            bindingModule = null;
            EnoughSoundPlayer.playScroll();
            return true;
        }
        if (bindingSetting != null) {
            bindingSetting.set(BindKeyUtil.mouseButtonToCode(button));
            bindingSetting = null;
            EnoughSoundPlayer.playScroll();
            return true;
        }
        if (activeTool != null && toolPage.isListeningForBind()) {
            return toolPage.mouseClicked(mx, my, button);
        }
        if (!canInteract()) return true;
        if (picker != null && !picker.isClosing()) {
            if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
                picker.close();
                return true;
            }
            if (picker.mouseClicked(mx, my, button)) return true;
            picker.close();
            if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) return true;
        }

        if (isListsView()) {
            return mouseClickedLists(mx, my, button);
        }

        float sw = SIDEBAR_W * scale;
        if (hit(mx, my, windowX, windowY, sw, windowH)) {
            float rowH = NAV_ROW_H * scale;
            float categoryY = windowY + NAV_CATEGORY_Y * scale;
            for (int i = 0; i < categories.length; i++) {
                if (hit(mx, my, windowX + 8f * scale, categoryY + i * rowH, sw - 16f * scale, rowH)) {
                    selectCategory(i);
                    return true;
                }
            }
            float toolsY = windowY + NAV_TOOLS_Y * scale;
            float toolRowH = NAV_TOOL_ROW_H * scale;
            List<IntegratedToolPage.Type> types = visibleTools();
            int visibleToolCount = types.size();
            for (int i = 0; i < visibleToolCount; i++) {
                if (hit(mx, my, windowX + 8f * scale, toolsY + i * toolRowH, sw - 16f * scale, toolRowH)) {
                    if (i < types.size()) selectTool(types.get(i));
                    return true;
                }
            }
            return true;
        }

        float fieldW = 118f * scale;
        float fieldH = 19f * scale;
        float fieldX = windowX + windowW - fieldW - 12f * scale;
        float fieldY = windowY + (HEADER_H * scale - fieldH) * 0.5f;
        if (hit(mx, my, fieldX, fieldY, fieldW, fieldH)) {
            searchActive = true;
            setFocusedCard(null);
            return true;
        }

        if (hit(mx, my, contentX() - 2f * scale, contentY() - 3f * scale,
                contentW() + 4f * scale, contentH() + 6f * scale)) {
            if (activeTool != null) {
                searchActive = false;
                return toolPage.mouseClicked(mx, my, button);
            }
            searchActive = false;
            for (ModuleCard card : cards) {
                if (card.contains(mx, my, scale)) {
                    setFocusedCard(card);
                    if (card.mouseClicked(mx, my, button, scale)) dragCard = card;
                    return true;
                }
            }
            setFocusedCard(null);
            return true;
        }
        if (!hit(mx, my, windowX, windowY, windowW, windowH)) {
            setFocusedCard(null);
            toolPage.clearFocus();
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseReleased(Click click) {
        float mx = ScreenScaleUtil.screenToVirtual(click.x());
        float my = ScreenScaleUtil.screenToVirtual(click.y());
        int button = click.button();
        if (picker != null) picker.mouseReleased();
        draggingListColumn = null;
        draggingListTool = false;
        if (dragCard != null) {
            dragCard.mouseReleased(mx, my, button, scale);
            dragCard = null;
        }
        if (activeTool != null && toolPage.mouseReleased(button)) return true;
        return super.mouseReleased(click);
    }

    @Override
    public boolean mouseDragged(Click click, double deltaX, double deltaY) {
        if (!canInteract()) return true;
        float mx = ScreenScaleUtil.screenToVirtual(click.x());
        float my = ScreenScaleUtil.screenToVirtual(click.y());
        int button = click.button();
        if (picker != null && !picker.isClosing() && picker.mouseDragged(mx, my)) return true;
        if (draggingListTool && isListsView() && activeTool != null) {
            float defaultX = (virtualW - listToolPanelW) * 0.5f;
            float defaultY = Math.max(16f * scale, (listDockY() - listToolPanelH) * 0.5f);
            float targetX = Math.max(8f * scale, Math.min(virtualW - listToolPanelW - 8f * scale, mx - listDragOffsetX));
            float targetY = Math.max(8f * scale, Math.min(listDockY() - LIST_HEADER_H * scale - 8f * scale, my - listDragOffsetY));
            listToolOffsetX = (targetX - defaultX) / Math.max(0.01f, scale);
            listToolOffsetY = (targetY - defaultY) / Math.max(0.01f, scale);
            return true;
        }
        if (draggingListColumn != null && isListsView()) {
            ListColumnState state = LIST_COLUMN_STATES.get(draggingListColumn);
            if (state != null) {
                int colIdx = indexOf(draggingListColumn);
                float baseX = defaultListColX(colIdx);
                float baseY = defaultListColY();
                float targetX = Math.max(8f * scale, Math.min(virtualW - LIST_COL_W * scale - 8f * scale, mx - listDragOffsetX));
                float targetY = Math.max(8f * scale, Math.min(listDockY() - LIST_HEADER_H * scale - 8f * scale, my - listDragOffsetY));
                state.offsetX = (targetX - baseX) / Math.max(0.01f, scale);
                state.offsetY = (targetY - baseY) / Math.max(0.01f, scale);
            }
            return true;
        }
        if (dragCard != null && dragCard.mouseDragged(mx, my, scale)) return true;
        if (activeTool != null && toolPage.mouseDragged(mx, my, button,
                (float) deltaX / fixedScreenScale, (float) deltaY / fixedScreenScale)) return true;
        return super.mouseDragged(click, deltaX, deltaY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (!canInteract()) return true;
        float mx = ScreenScaleUtil.screenToVirtual(mouseX);
        float my = ScreenScaleUtil.screenToVirtual(mouseY);
        if (isListsView()) {
            return mouseScrolledLists(mx, my, verticalAmount);
        }
        if (hit(mx, my, contentX() - 2f * scale, contentY() - 3f * scale,
                contentW() + 4f * scale, contentH() + 6f * scale)) {
            if (activeTool != null) return toolPage.mouseScrolled(mx, my, verticalAmount);
            for (ModuleCard card : cards) {
                if (card.contains(mx, my, scale) && card.mouseScrolled(mx, my, verticalAmount, scale)) return true;
            }
            scrollTarget += (float) verticalAmount * 22f * scale;
            scrollTarget = Math.max(-maxScroll, Math.min(0f, scrollTarget));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    private int categoryCount(Category category) {
        int count = 0;
        for (Module module : cardCache.keySet()) if (module.getCategory() == category) count++;
        return count;
    }

    private boolean isListsView() {
        return listsModeActive;
    }

    private void syncMenuStyle() {
        boolean wantLists = HUD.isListsMenu();
        if (wantLists == listsModeActive) return;
        listsModeActive = wantLists;
        draggingListColumn = null;
        draggingListTool = false;
        if (picker != null) picker.close();
        ensureListColumns();
        applyCardLayoutMode(wantLists);
        if (wantLists) {
            long past = System.currentTimeMillis() - 5000L;
            for (ModuleCard card : cardCache.values()) {
                card.beginIntro(past, 0);
            }
        } else {
            rebuildCards(0, System.currentTimeMillis() - 5000L);
        }
    }

    private void ensureListColumns() {
        for (Category category : categories) {
            LIST_COLUMN_STATES.computeIfAbsent(category, c -> new ListColumnState());
        }
    }

    private void applyCardLayoutMode(boolean compact) {
        for (ModuleCard card : cardCache.values()) {
            card.setCompactListMode(compact);
        }
    }

    private void invalidateListCardCache() {
        cachedListQuery = null;
        listCardCache.clear();
    }

    private List<ModuleCard> listCardsFor(Category category) {
        String query = searchQuery.trim().toLowerCase(Locale.ROOT);
        if (!query.equals(cachedListQuery)) {
            cachedListQuery = query;
            listCardCache.clear();
            for (Category c : categories) {
                listCardCache.put(c, new ArrayList<>());
            }
            for (Map.Entry<Module, ModuleCard> entry : cardCache.entrySet()) {
                Module module = entry.getKey();
                if (!query.isEmpty()
                        && !module.getName().toLowerCase(Locale.ROOT).contains(query)
                        && !module.getDescription().toLowerCase(Locale.ROOT).contains(query)) {
                    continue;
                }
                List<ModuleCard> bucket = listCardCache.get(module.getCategory());
                if (bucket != null) bucket.add(entry.getValue());
            }
        }
        List<ModuleCard> cached = listCardCache.get(category);
        return cached != null ? cached : List.of();
    }

    private float defaultListColX(int index) {
        float colW = LIST_COL_W * scale;
        float gap = LIST_COL_GAP * scale;
        float totalW = categories.length * colW + Math.max(0, categories.length - 1) * gap;
        return (virtualW - totalW) * 0.5f + index * (colW + gap);
    }

    private float defaultListColY() {
        return 22f * scale;
    }

    private float listColX(int index, ListColumnState state) {
        float raw = defaultListColX(index) + state.offsetX * scale;
        return Math.max(8f * scale, Math.min(virtualW - LIST_COL_W * scale - 8f * scale, raw));
    }

    private float listColY(ListColumnState state) {
        float raw = defaultListColY() + state.offsetY * scale;
        return Math.max(8f * scale, Math.min(listDockY() - LIST_HEADER_H * scale - 8f * scale, raw));
    }

    private float listDockY() {
        return virtualH - LIST_DOCK_H * scale - 12f * scale;
    }

    private boolean listDockShowLabels() {
        return computeListDockWidth(true) <= virtualW - 20f * scale;
    }

    private float listDockTabWidth(IntegratedToolPage.Type tool, boolean withLabels) {
        if (!withLabels) return 18f * scale;
        float textW = CustomFontRenderer.getTextWidth(tool.title(), 6.0f * scale, FontWeight.SEMIBOLD);
        return textW + 22f * scale;
    }

    private float computeListDockWidth(boolean withLabels) {
        List<IntegratedToolPage.Type> tools = visibleTools();
        float tabsW = 0f;
        float gap = 3.5f * scale;
        for (int i = 0; i < tools.size(); i++) {
            tabsW += listDockTabWidth(tools.get(i), withLabels);
            if (i + 1 < tools.size()) tabsW += gap;
        }
        return (30f + LIST_DOCK_SEARCH_W + 15f) * scale + tabsW + 8f * scale;
    }

    private float listDockW() {
        return computeListDockWidth(listDockShowLabels());
    }

    private void renderListsView(DrawContext context, int mx, int my, float alpha, long now) {
        if (activeTool != null) {
            renderListsToolPanel(context, mx, my, alpha);
            renderListsDock(context, mx, my, alpha, now);
            return;
        }

        float frame = RenderUtil.getFrameDelta();
        float colW = LIST_COL_W * scale;
        float headerH = LIST_HEADER_H * scale;
        float pad = LIST_PAD * scale;
        float rowGap = LIST_ROW_GAP * scale;
        float radius = 9.5f * scale;

        for (int i = 0; i < categories.length; i++) {
            Category category = categories[i];
            ListColumnState state = LIST_COLUMN_STATES.computeIfAbsent(category, c -> new ListColumnState());
            List<ModuleCard> colCards = listCardsFor(category);

            state.collapseAnim = RenderUtil.animate(state.collapseAnim, state.collapsed ? 0f : 1f, 0.24f, frame);
            state.scrollOffset = RenderUtil.animate(state.scrollOffset, state.scrollTarget, 0.30f, frame);

            float colX = listColX(i, state);
            float colY = listColY(state);
            float maxBodyH = Math.max(60f * scale, listDockY() - colY - headerH - 12f * scale);

            float contentH = pad;
            int enabledCount = 0;
            for (ModuleCard card : colCards) {
                if (card.getModule().isEnabled()) enabledCount++;
                contentH += card.currentHeight(scale) + rowGap;
            }
            contentH = Math.max(28f * scale, contentH - rowGap + pad);
            float fullBodyH = Math.min(maxBodyH, contentH);
            float bodyH = fullBodyH * state.collapseAnim;
            float totalH = headerH + bodyH;

            state.lastX = colX;
            state.lastY = colY;
            state.lastBodyH = bodyH;
            state.maxScroll = Math.max(0f, contentH - fullBodyH);
            state.scrollTarget = Math.max(-state.maxScroll, Math.min(0f, state.scrollTarget));

            RenderUtil.drawShadow(context, colX, colY, colW, totalH, radius, 12f * scale,
                    RenderUtil.withAlpha(0x050309, 0.44f * alpha));
            GlassUtil.drawGlassPanel(context, colX, colY, colW, totalH, radius,
                    WINDOW_BG & 0x00FFFFFF, PANEL_TINT_ALPHA * alpha, alpha * alpha);
            RenderUtil.drawRoundedOutline(context, colX + 0.4f * scale, colY + 0.4f * scale,
                    colW - 0.8f * scale, totalH - 0.8f * scale, Math.max(2f, radius - 0.4f * scale),
                    0.65f * scale, RenderUtil.withAlpha(0xFFFFFF, 0.065f * alpha));

            // Column Header
            String icon = switch (category) {
                case VISUAL -> ICON_VISUAL;
                case UTILS -> ICON_UTILS;
                case CLIENT -> ICON_CLIENT;
            };
            float iconSize = 10.5f * scale;
            CustomFontRenderer.drawCenteredText(context, icon, colX + 14.5f * scale,
                    centeredTextY(colY, headerH, iconSize, FontWeight.SOLAR_ICONS), iconSize,
                    RenderUtil.withAlpha(ACCENT_LIGHT, alpha), FontWeight.SOLAR_ICONS);
            float titleSize = 7.4f * scale;
            CustomFontRenderer.drawText(context, category.getDisplayName(), colX + 25.5f * scale,
                    centeredTextY(colY, headerH, titleSize, FontWeight.SEMIBOLD), titleSize,
                    RenderUtil.withAlpha(TEXT_WHITE, alpha), FontWeight.SEMIBOLD);

            String countText = enabledCount + "/" + colCards.size();
            float countSize = 5.4f * scale;
            float countW = CustomFontRenderer.getTextWidth(countText, countSize, FontWeight.SEMIBOLD);
            float chipW = countW + 8f * scale;
            float chipH = 11.5f * scale;
            float chipX = colX + colW - chipW - 8f * scale;
            float chipY = colY + (headerH - chipH) * 0.5f;
            RenderUtil.drawRoundedRect(context, chipX, chipY, chipW, chipH, chipH * 0.5f,
                    RenderUtil.withAlpha(enabledCount > 0 ? ACCENT : CHIP_BG, alpha * (enabledCount > 0 ? 0.22f : 0.72f)));
            CustomFontRenderer.drawCenteredText(context, countText, chipX + chipW * 0.5f,
                    centeredTextY(chipY, chipH, countSize, FontWeight.SEMIBOLD), countSize,
                    RenderUtil.withAlpha(enabledCount > 0 ? ACCENT_LIGHT : TEXT_DIM, alpha), FontWeight.SEMIBOLD);

            if (bodyH > 2f * scale) {
                float bodyY = colY + headerH;
                RenderUtil.drawRect(context, colX + 8f * scale, bodyY - 0.5f, colW - 16f * scale, 0.5f,
                        RenderUtil.withAlpha(0xFFFFFF, 0.06f * alpha * state.collapseAnim));

                GlBridge.flushGui();
                StencilUtil.enableScissor(colX + 1.5f * scale, bodyY, colW - 3f * scale, bodyH);
                float cursorY = bodyY + pad + state.scrollOffset;
                float itemW = colW - pad * 2f;
                for (ModuleCard card : colCards) {
                    float cardH = card.currentHeight(scale);
                    card.setPosition(colX + pad, cursorY, itemW);
                    if (cursorY + cardH < bodyY - 18f * scale || cursorY > bodyY + bodyH + 18f * scale) {
                        card.tickOffscreen();
                    } else {
                        card.render(context, scale, mx, my, alpha * state.collapseAnim, now);
                    }
                    cursorY += cardH + rowGap;
                }
                if (colCards.isEmpty()) {
                    CustomFontRenderer.drawCenteredText(context,
                            ClientLanguage.text("ui.nothing_found", "Ничего не найдено"),
                            colX + colW * 0.5f, bodyY + bodyH * 0.5f - 3.5f * scale, 6.2f * scale,
                            RenderUtil.withAlpha(TEXT_DIM, 0.80f * alpha), FontWeight.REGULAR);
                }
                GlBridge.flushGui();
                StencilUtil.disableScissor();

                if (state.maxScroll > 0.5f) {
                    float thumbH = Math.max(16f * scale, bodyH * bodyH / (bodyH + state.maxScroll));
                    float thumbY = bodyY + (-state.scrollOffset / state.maxScroll) * (bodyH - thumbH);
                    RenderUtil.drawRoundedRect(context, colX + colW - 3.4f * scale, thumbY,
                            1.8f * scale, thumbH, 0.9f * scale,
                            RenderUtil.withAlpha(ACCENT, 0.42f * alpha * state.collapseAnim));
                }
            }
        }

        renderListsDock(context, mx, my, alpha, now);
    }

    private void renderListsToolPanel(DrawContext context, int mx, int my, float alpha) {
        float headerH = LIST_HEADER_H * scale;
        float pad = 8f * scale;
        float radius = 9.5f * scale;
        float panelW = Math.min(virtualW - 24f * scale, LIST_TOOL_PANEL_W * scale);
        float maxH = Math.max(120f * scale, listDockY() - 28f * scale);
        float panelH = Math.min(maxH, LIST_TOOL_PANEL_MAX_H * scale);
        float defaultX = (virtualW - panelW) * 0.5f;
        float defaultY = Math.max(16f * scale, (listDockY() - panelH) * 0.5f);
        float panelX = Math.max(8f * scale, Math.min(virtualW - panelW - 8f * scale, defaultX + listToolOffsetX * scale));
        float panelY = Math.max(8f * scale, Math.min(listDockY() - headerH - 8f * scale, defaultY + listToolOffsetY * scale));

        listToolPanelX = panelX;
        listToolPanelY = panelY;
        listToolPanelW = panelW;
        listToolPanelH = panelH;

        RenderUtil.drawShadow(context, panelX, panelY, panelW, panelH, radius, 13f * scale,
                RenderUtil.withAlpha(0x050309, 0.48f * alpha));
        GlassUtil.drawGlassPanel(context, panelX, panelY, panelW, panelH, radius,
                WINDOW_BG & 0x00FFFFFF, PANEL_TINT_ALPHA * alpha, alpha * alpha);
        RenderUtil.drawRoundedOutline(context, panelX + 0.4f * scale, panelY + 0.4f * scale,
                panelW - 0.8f * scale, panelH - 0.8f * scale, Math.max(2f, radius - 0.4f * scale),
                0.65f * scale, RenderUtil.withAlpha(0xFFFFFF, 0.065f * alpha));

        // Lists-style header bar
        float iconSize = 10.5f * scale;
        CustomFontRenderer.drawCenteredText(context, activeTool.icon(), panelX + 14.5f * scale,
                centeredTextY(panelY, headerH, iconSize, activeTool.iconWeight()), iconSize,
                RenderUtil.withAlpha(ACCENT_LIGHT, alpha), activeTool.iconWeight());
        float titleSize = 7.5f * scale;
        CustomFontRenderer.drawText(context, activeTool.title(), panelX + 25.5f * scale,
                centeredTextY(panelY, headerH, titleSize, FontWeight.SEMIBOLD), titleSize,
                RenderUtil.withAlpha(TEXT_WHITE, alpha), FontWeight.SEMIBOLD);

        // Close / back to Lists pill button on right of header
        String backLabel = ClientLanguage.text("ui.back", "Назад");
        float backTextSize = 5.6f * scale;
        float closeW = CustomFontRenderer.getTextWidth(backLabel, backTextSize, FontWeight.SEMIBOLD) + 12f * scale;
        float closeH = 14f * scale;
        float closeX = panelX + panelW - closeW - 7f * scale;
        float closeY = panelY + (headerH - closeH) * 0.5f;
        boolean closeHover = hit(mx, my, closeX, closeY, closeW, closeH);
        listToolCloseHover = RenderUtil.animate(listToolCloseHover, closeHover ? 1f : 0f, 0.28f, RenderUtil.getFrameDelta());
        RenderUtil.drawRoundedRect(context, closeX, closeY, closeW, closeH, closeH * 0.5f,
                RenderUtil.withAlpha(RenderUtil.lerpColor(CHIP_BG, ACCENT, 0.30f * listToolCloseHover), alpha * 0.86f));
        CustomFontRenderer.drawCenteredText(context, backLabel, closeX + closeW * 0.5f,
                centeredTextY(closeY, closeH, backTextSize, FontWeight.SEMIBOLD), backTextSize,
                RenderUtil.withAlpha(RenderUtil.lerpColor(TEXT_GRAY, TEXT_WHITE, listToolCloseHover), alpha), FontWeight.SEMIBOLD);

        float bodyY = panelY + headerH;
        RenderUtil.drawRect(context, panelX + 8f * scale, bodyY - 0.5f, panelW - 16f * scale, 0.5f,
                RenderUtil.withAlpha(0xFFFFFF, 0.06f * alpha));

        float innerX = panelX + pad;
        float innerY = bodyY + pad * 0.7f;
        float innerW = panelW - pad * 2f;
        float innerH = Math.max(20f * scale, panelH - headerH - pad * 1.4f);
        toolPage.render(context, innerX, innerY, innerW, innerH, scale, mx, my, alpha, searchQuery);
    }

    private void renderListsDock(DrawContext context, int mx, int my, float alpha, long now) {
        boolean showLabels = listDockShowLabels();
        float dockW = computeListDockWidth(showLabels);
        float dockH = LIST_DOCK_H * scale;
        float dockX = (virtualW - dockW) * 0.5f;
        float dockY = listDockY();
        float radius = dockH * 0.5f;

        RenderUtil.drawShadow(context, dockX, dockY, dockW, dockH, radius, 10f * scale,
                RenderUtil.withAlpha(0x050309, 0.45f * alpha));
        GlassUtil.drawGlassPanel(context, dockX, dockY, dockW, dockH, radius,
                WINDOW_BG & 0x00FFFFFF, PANEL_TINT_ALPHA * alpha, alpha * alpha);
        RenderUtil.drawRoundedOutline(context, dockX + 0.4f * scale, dockY + 0.4f * scale,
                dockW - 0.8f * scale, dockH - 0.8f * scale, Math.max(2f, radius - 0.4f * scale),
                0.65f * scale, RenderUtil.withAlpha(0xFFFFFF, 0.065f * alpha));

        // Cloud logo (click to return to module lists / reset positions)
        float logoSize = 9.5f * scale;
        float logoX = dockX + 10.5f * scale;
        float logoY = dockY + (dockH - logoSize) * 0.5f;
        CustomFontRenderer.drawText(context, LOGO_GLYPH, logoX, logoY, logoSize,
                RenderUtil.withAlpha(ACCENT_LIGHT, alpha), FontWeight.LOGO);

        // Search input
        float fieldX = dockX + 28f * scale;
        float fieldW = LIST_DOCK_SEARCH_W * scale;
        float fieldH = 17f * scale;
        float fieldY = dockY + (dockH - fieldH) * 0.5f;
        boolean searchHovered = hit(mx, my, fieldX, fieldY, fieldW, fieldH);
        float focus = Math.max(searchFocus, searchHovered ? 0.35f : 0f);
        RenderUtil.drawRoundedRect(context, fieldX, fieldY, fieldW, fieldH, fieldH * 0.5f,
                RenderUtil.withAlpha(INSET_BG, (0.82f + 0.12f * focus) * alpha));
        float searchIconSize = 8.4f * scale;
        CustomFontRenderer.drawCenteredText(context, ICON_SEARCH, fieldX + 11.5f * scale,
                centeredTextY(fieldY, fieldH, searchIconSize, FontWeight.SOLAR_ICONS), searchIconSize,
                RenderUtil.withAlpha(searchActive ? ACCENT_LIGHT : TEXT_DIM, 0.88f * alpha), FontWeight.SOLAR_ICONS);
        float textX = fieldX + 21f * scale;
        float searchTextSize = 6.3f * scale;
        float textY = centeredTextY(fieldY, fieldH, searchTextSize, FontWeight.SEMIBOLD);
        if (searchQuery.isEmpty()) {
            CustomFontRenderer.drawText(context, ClientLanguage.text("ui.search", "Поиск..."),
                    textX, textY, searchTextSize, RenderUtil.withAlpha(TEXT_DIM, 0.84f * alpha), FontWeight.SEMIBOLD);
        } else {
            String visible = CustomFontRenderer.trimToWidth(searchQuery, fieldW - 28f * scale, searchTextSize, FontWeight.SEMIBOLD);
            RenderUtil.drawAnimatedInputText(context, visible, textX, textY, searchTextSize,
                    RenderUtil.withAlpha(TEXT_WHITE, alpha), FontWeight.SEMIBOLD, typedCharIndex, typedCharStartMs);
        }
        if (searchActive && (now / 500L) % 2L == 0L) {
            float caret = Math.min(fieldX + fieldW - 7f * scale,
                    textX + CustomFontRenderer.getTextWidth(searchQuery, searchTextSize, FontWeight.SEMIBOLD) + 1f);
            RenderUtil.drawRect(context, caret, fieldY + 4.5f * scale, 0.7f, fieldH - 9f * scale,
                    RenderUtil.withAlpha(TEXT_WHITE, 0.9f * alpha));
        }

        // Divider
        float divX = fieldX + fieldW + 7f * scale;
        RenderUtil.drawRect(context, divX, dockY + 6f * scale, 0.6f, dockH - 12f * scale,
                RenderUtil.withAlpha(0xFFFFFF, 0.08f * alpha));

        // Secondary menu tabs in Lists pill style
        List<IntegratedToolPage.Type> tools = visibleTools();
        float btnH = 18f * scale;
        float btnGap = 3.5f * scale;
        float cursorX = divX + 6.5f * scale;
        float btnY = dockY + (dockH - btnH) * 0.5f;
        float frame = RenderUtil.getFrameDelta();
        for (int i = 0; i < tools.size(); i++) {
            IntegratedToolPage.Type tool = tools.get(i);
            float btnW = listDockTabWidth(tool, showLabels);
            boolean active = activeTool == tool;
            boolean hovered = hit(mx, my, cursorX, btnY, btnW, btnH);
            dockToolHover[i] = RenderUtil.animate(dockToolHover[i], (hovered || active) ? 1f : 0f, 0.28f, frame);
            float emphasis = Math.max(dockToolHover[i], active ? 1f : 0f);
            if (emphasis > 0.02f) {
                RenderUtil.drawRoundedRect(context, cursorX, btnY, btnW, btnH, btnH * 0.5f,
                        RenderUtil.withAlpha(ACCENT, (active ? 0.22f : 0.12f) * emphasis * alpha));
            }
            float iconSize = 9.2f * scale;
            int iconColor = RenderUtil.lerpColor(RenderUtil.withAlpha(TEXT_DIM, 0.88f * alpha),
                    RenderUtil.withAlpha(ACCENT_LIGHT, alpha), emphasis);
            if (showLabels) {
                CustomFontRenderer.drawCenteredText(context, tool.icon(), cursorX + 10.0f * scale,
                        centeredTextY(btnY, btnH, iconSize, tool.iconWeight()), iconSize,
                        iconColor, tool.iconWeight());
                float labelSize = 6.0f * scale;
                int labelColor = RenderUtil.lerpColor(RenderUtil.withAlpha(TEXT_GRAY, 0.88f * alpha),
                        RenderUtil.withAlpha(TEXT_WHITE, alpha), emphasis);
                CustomFontRenderer.drawText(context, tool.title(), cursorX + 16.5f * scale,
                        centeredTextY(btnY, btnH, labelSize, FontWeight.SEMIBOLD), labelSize,
                        labelColor, FontWeight.SEMIBOLD);
            } else {
                CustomFontRenderer.drawCenteredText(context, tool.icon(), cursorX + btnW * 0.5f,
                        centeredTextY(btnY, btnH, iconSize, tool.iconWeight()), iconSize,
                        iconColor, tool.iconWeight());
                if (hovered) hoverDescription(tool.title());
            }
            cursorX += btnW + btnGap;
        }
    }

    private boolean mouseClickedLists(float mx, float my, int button) {
        // 1. Bottom dock clicks (always active in Lists mode)
        boolean showLabels = listDockShowLabels();
        float dockW = computeListDockWidth(showLabels);
        float dockH = LIST_DOCK_H * scale;
        float dockX = (virtualW - dockW) * 0.5f;
        float dockY = listDockY();
        if (hit(mx, my, dockX, dockY, dockW, dockH)) {
            if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && hit(mx, my, dockX + 4f * scale, dockY, 22f * scale, dockH)) {
                if (activeTool != null) {
                    activeTool = null;
                    searchActive = false;
                } else {
                    for (ListColumnState state : LIST_COLUMN_STATES.values()) {
                        state.offsetX = 0f;
                        state.offsetY = 0f;
                        state.collapsed = false;
                    }
                    listToolOffsetX = 0f;
                    listToolOffsetY = 0f;
                }
                EnoughSoundPlayer.playScroll();
                return true;
            }
            float fieldX = dockX + 28f * scale;
            float fieldW = LIST_DOCK_SEARCH_W * scale;
            float fieldH = 17f * scale;
            float fieldY = dockY + (dockH - fieldH) * 0.5f;
            if (hit(mx, my, fieldX, fieldY, fieldW, fieldH)) {
                searchActive = true;
                setFocusedCard(null);
                toolPage.clearFocus();
                return true;
            }
            List<IntegratedToolPage.Type> tools = visibleTools();
            float divX = fieldX + fieldW + 7f * scale;
            float btnH = 18f * scale;
            float btnGap = 3.5f * scale;
            float cursorX = divX + 6.5f * scale;
            float btnY = dockY + (dockH - btnH) * 0.5f;
            for (int i = 0; i < tools.size(); i++) {
                IntegratedToolPage.Type tool = tools.get(i);
                float btnW = listDockTabWidth(tool, showLabels);
                if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && hit(mx, my, cursorX, btnY, btnW, btnH)) {
                    searchActive = false;
                    if (activeTool == tool) {
                        activeTool = null;
                    } else {
                        closeCards();
                        activeTool = tool;
                        toolPage.activate(activeTool);
                    }
                    EnoughSoundPlayer.playScroll();
                    return true;
                }
                cursorX += btnW + btnGap;
            }
            return true;
        }

        // 2. Active secondary menu panel in Lists style
        if (activeTool != null) {
            float headerH = LIST_HEADER_H * scale;
            if (hit(mx, my, listToolPanelX, listToolPanelY, listToolPanelW, headerH)) {
                searchActive = false;
                String backLabel = ClientLanguage.text("ui.back", "Назад");
                float closeW = CustomFontRenderer.getTextWidth(backLabel, 5.6f * scale, FontWeight.SEMIBOLD) + 12f * scale;
                float closeH = 14f * scale;
                float closeX = listToolPanelX + listToolPanelW - closeW - 7f * scale;
                float closeY = listToolPanelY + (headerH - closeH) * 0.5f;
                if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT
                        || (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && hit(mx, my, closeX, closeY, closeW, closeH))) {
                    activeTool = null;
                    EnoughSoundPlayer.playScroll();
                } else if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                    draggingListTool = true;
                    listDragOffsetX = mx - listToolPanelX;
                    listDragOffsetY = my - listToolPanelY;
                }
                return true;
            }
            if (hit(mx, my, listToolPanelX, listToolPanelY + headerH, listToolPanelW, listToolPanelH - headerH)) {
                searchActive = false;
                return toolPage.mouseClicked(mx, my, button);
            }
            searchActive = false;
            toolPage.clearFocus();
            return true;
        }

        // 3. Category list columns (top-most drawn last -> iterate backwards)
        float colW = LIST_COL_W * scale;
        float headerH = LIST_HEADER_H * scale;
        for (int i = categories.length - 1; i >= 0; i--) {
            Category category = categories[i];
            ListColumnState state = LIST_COLUMN_STATES.get(category);
            if (state == null) continue;
            float colX = state.lastX;
            float colY = state.lastY;
            if (hit(mx, my, colX, colY, colW, headerH)) {
                searchActive = false;
                if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
                    state.collapsed = !state.collapsed;
                    EnoughSoundPlayer.playScroll();
                } else if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                    draggingListColumn = category;
                    listDragOffsetX = mx - colX;
                    listDragOffsetY = my - colY;
                }
                return true;
            }
            float bodyY = colY + headerH;
            if (!state.collapsed && state.lastBodyH > 2f * scale
                    && hit(mx, my, colX, bodyY, colW, state.lastBodyH)) {
                searchActive = false;
                for (ModuleCard card : listCardsFor(category)) {
                    if (card.contains(mx, my, scale)) {
                        setFocusedCard(card);
                        if (card.mouseClicked(mx, my, button, scale)) dragCard = card;
                        return true;
                    }
                }
                setFocusedCard(null);
                return true;
            }
        }

        searchActive = false;
        setFocusedCard(null);
        return false;
    }

    private boolean mouseScrolledLists(float mx, float my, double verticalAmount) {
        if (activeTool != null) {
            if (hit(mx, my, listToolPanelX, listToolPanelY + LIST_HEADER_H * scale,
                    listToolPanelW, listToolPanelH - LIST_HEADER_H * scale)) {
                return toolPage.mouseScrolled(mx, my, verticalAmount);
            }
            return false;
        }
        float colW = LIST_COL_W * scale;
        float headerH = LIST_HEADER_H * scale;
        for (int i = categories.length - 1; i >= 0; i--) {
            Category category = categories[i];
            ListColumnState state = LIST_COLUMN_STATES.get(category);
            if (state == null || state.collapsed || state.lastBodyH <= 2f * scale) continue;
            float bodyY = state.lastY + headerH;
            if (hit(mx, my, state.lastX, bodyY, colW, state.lastBodyH)) {
                for (ModuleCard card : listCardsFor(category)) {
                    if (card.contains(mx, my, scale) && card.mouseScrolled(mx, my, verticalAmount, scale)) {
                        return true;
                    }
                }
                state.scrollTarget += (float) verticalAmount * 22f * scale;
                state.scrollTarget = Math.max(-state.maxScroll, Math.min(0f, state.scrollTarget));
                return true;
            }
        }
        return false;
    }

    private static final class ListColumnState {
        float offsetX;
        float offsetY;
        boolean collapsed;
        float collapseAnim = 1f;
        float scrollOffset;
        float scrollTarget;
        float maxScroll;
        float lastX;
        float lastY;
        float lastBodyH;
    }

    private static boolean isUnbindKey(int key) {
        return key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_DELETE || key == GLFW.GLFW_KEY_BACKSPACE;
    }

    private static boolean hit(float mx, float my, float x, float y, float w, float h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    private static float centeredTextY(float boxY, float boxHeight, float fontSize, FontWeight weight) {
        return boxY + (boxHeight - CustomFontRenderer.getTextHeight(fontSize, weight)) * 0.5f;
    }

    private static float intro(long now, long start, long duration) {
        return clamp((now - start) / (float) duration);
    }

    private static float clamp(float value) {
        return Math.max(0f, Math.min(1f, value));
    }
}
