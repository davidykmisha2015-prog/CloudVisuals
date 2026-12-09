package fun.enoughvisuals.ui.hud;

import fun.enoughvisuals.systems.hud.HudDesign;
import fun.enoughvisuals.systems.hud.HudElement;
import fun.enoughvisuals.systems.hud.HudRollingText;
import fun.enoughvisuals.systems.hud.HudSpeedMeter;
import fun.enoughvisuals.systems.hud.HudTopInset;
import fun.enoughvisuals.systems.modules.api.ModuleManager;
import fun.enoughvisuals.systems.modules.modules.client.HUD;
import fun.enoughvisuals.systems.modules.modules.utils.NameProtect;
import fun.enoughvisuals.systems.modules.modules.utils.StreamerMode;
import fun.enoughvisuals.systems.modules.settings.BooleanSetting;
import fun.enoughvisuals.systems.modules.settings.SliderSetting;
import fun.enoughvisuals.utils.font.CustomFontRenderer;
import fun.enoughvisuals.utils.font.CustomFontRenderer.FontWeight;
import fun.enoughvisuals.utils.font.HudIcons;
import fun.enoughvisuals.utils.render.RenderUtil;
import fun.enoughvisuals.utils.render.images.Draw;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;

import java.util.Set;

/** Exact implementation of Main / HUD / Watermark (Figma node 159:330) with customizable elements. */
public final class WatermarkHud extends HudElement {
    public static final String ELEMENT_LOGO = "logo";
    public static final String ELEMENT_USERNAME = "username";
    public static final String ELEMENT_SERVER = "server";
    public static final String ELEMENT_FPS = "fps";
    public static final String ELEMENT_PING = "ping";
    public static final String ELEMENT_COORDINATES = "coordinates";
    public static final String ELEMENT_SPEED = "speed";

    private static final float BASE_WIDTH = 228f;
    private static final float BASE_HEIGHT = 48.5f;
    static final float TOP_HEIGHT = 22f;
    static final float ROW_GAP = 4.5f;
    static final float LOGO_TILE_WIDTH = 22f;
    static final float EDGE_PADDING = 7f;
    static final float LOGO_CONTENT_GAP = 6.5f;
    static final float ITEM_GAP = 6.5f;
    static final float DIVIDER_LEADING_GAP = 6f;
    static final float DIVIDER_WIDTH = 1f;
    static final float DIVIDER_TRAILING_GAP = 6.5f;
    static final float USER_ICON_ADVANCE = 9.5f;
    static final float ICON_ADVANCE = 10f;
    static final float COORDS_ICON_ADVANCE = 9.5f;
    static final float SPEED_ICON_ADVANCE = 9.5f;
    static final float MAX_USER_WIDTH = 35f;
    private static final float FONT_SIZE = 7f;
    private static final String HIDDEN_COORDINATES = "x: •••  y: •••  z: •••";
    private static final Identifier COORDINATE_BLUR = Identifier.of(
            "enough", "textures/hud/coordinate_blur.png");

    public final SliderSetting scale = addSetting(HudDesign.scaleSetting());
    public final BooleanSetting showLogo = addElementToggle(
            "Логотип", "show_logo", "Показывает логотип в ватермарке", ELEMENT_LOGO);
    public final BooleanSetting showUsername = addElementToggle(
            "Никнейм", "show_username", "Показывает никнейм игрока в ватермарке", ELEMENT_USERNAME);
    public final BooleanSetting showServer = addElementToggle(
            "Сервер", "show_server", "Показывает сервер в ватермарке", ELEMENT_SERVER);
    public final BooleanSetting showFps = addElementToggle(
            "FPS", "show_fps", "Показывает FPS в ватермарке", ELEMENT_FPS);
    public final BooleanSetting showPing = addElementToggle(
            "Пинг", "show_ping", "Показывает пинг в ватермарке", ELEMENT_PING);
    public final BooleanSetting showCoordinates = addElementToggle(
            "Координаты", "show_coordinates", "Показывает координаты в ватермарке", ELEMENT_COORDINATES);
    public final BooleanSetting showSpeed = addElementToggle(
            "Скорость", "show_speed", "Показывает скорость движения в ватермарке", ELEMENT_SPEED);
    public final BooleanSetting hideCoordinates = addSetting(new BooleanSetting(
            "Скрывать координаты", "hide_coordinates",
            "Размывает координаты в ватермарке", false));
    public final BooleanSetting freePosition = addSetting(new BooleanSetting(
            "Свободная позиция", "free_position",
            "Позволяет свободно перетаскивать ватермарку по экрану", false));

    private final HudRollingText fpsValue = new HudRollingText("0");
    private final HudRollingText pingValue = new HudRollingText("0");
    private final HudRollingText xValue = new HudRollingText("0");
    private final HudRollingText yValue = new HudRollingText("0");
    private final HudRollingText zValue = new HudRollingText("0");
    private final HudRollingText speedValue = new HudRollingText("0.0");

    private int fps;
    private int ping;
    private float speed;
    private final HudSpeedMeter speedMeter = new HudSpeedMeter();
    private Object speedPlayer;
    private long lastStatsMs;
    private float coordinatesBlur;
    private float topInset;
    private Boolean lastStreamerMode;
    private boolean syncingWithHud;
    private Layout layout = Layout.compute(
            true, true, true, true, true, true, true,
            35f, 49f, 12f, 12f, 10f, 10f, 70f, 12f, 12f);

    public WatermarkHud(float x, float y) {
        super(x, y, BASE_WIDTH, BASE_HEIGHT);
        hideCoordinates.visibleWhen(showCoordinates::get);
        syncInitialElementsFromHud();
    }

    private BooleanSetting addElementToggle(String name, String id, String description, String elementKey) {
        BooleanSetting setting = addSetting(new BooleanSetting(name, id, description, true));
        setting.onChange((oldValue, newValue) -> {
            if (!syncingWithHud) {
                HUD.syncSingleWatermarkElement(elementKey, newValue);
            }
        });
        return setting;
    }

    private void syncInitialElementsFromHud() {
        HUD hudModule = ModuleManager.getInstance().get(HUD.class);
        if (hudModule != null && hudModule.watermarkElements != null) {
            applyVisibleElements(hudModule.watermarkElements.get());
        }
    }

    public void applyVisibleElements(Set<String> selected) {
        if (selected == null) return;
        syncingWithHud = true;
        try {
            showLogo.set(selected.contains(ELEMENT_LOGO));
            showUsername.set(selected.contains(ELEMENT_USERNAME));
            showServer.set(selected.contains(ELEMENT_SERVER));
            showFps.set(selected.contains(ELEMENT_FPS));
            showPing.set(selected.contains(ELEMENT_PING));
            showCoordinates.set(selected.contains(ELEMENT_COORDINATES));
            showSpeed.set(selected.contains(ELEMENT_SPEED));
        } finally {
            syncingWithHud = false;
        }
    }

    @Override
    protected void update(float delta) {
        MinecraftClient client = MinecraftClient.getInstance();
        updateStats(client);
        syncStreamerMode();
        float s = HudDesign.scale(scale, 0.95f);

        // Frame-rate-independent fade; reaches the new state in roughly 0.2 s.
        float hideTarget = hideCoordinates.get() ? 1f : 0f;
        float fadeStep = 1f - (float) Math.exp(-Math.max(0f, RenderUtil.getFrameDelta()) / 4.2f);
        coordinatesBlur += (hideTarget - coordinatesBlur) * fadeStep;
        if (Math.abs(coordinatesBlur - hideTarget) < 0.002f) coordinatesBlur = hideTarget;

        fpsValue.set(Integer.toString(fps));
        pingValue.set(Integer.toString(ping));
        speedValue.set(String.format(java.util.Locale.ROOT, "%.1f", Math.max(0f, speed)));
        if (client.player != null) {
            xValue.set(Integer.toString((int) Math.floor(client.player.getX())));
            yValue.set(Integer.toString((int) Math.floor(client.player.getY())));
            zValue.set(Integer.toString((int) Math.floor(client.player.getZ())));
        } else {
            xValue.set("0");
            yValue.set("0");
            zValue.set("0");
        }

        float userMeasuredW = showUsername.get()
                ? CustomFontRenderer.getTextWidth(userName(client), FONT_SIZE, FontWeight.MEDIUM)
                : 0f;
        float serverMeasuredW = showServer.get()
                ? CustomFontRenderer.getTextWidth(serverName(client), FONT_SIZE, FontWeight.MEDIUM)
                : 0f;
        float fpsValW = showFps.get() ? fpsValue.layoutWidth(FONT_SIZE, FontWeight.MEDIUM) : 0f;
        float fpsSuffixW = showFps.get() ? CustomFontRenderer.getTextWidth("FPS", FONT_SIZE, FontWeight.MEDIUM) : 0f;
        float pingValW = showPing.get() ? pingValue.layoutWidth(FONT_SIZE, FontWeight.MEDIUM) : 0f;
        float pingSuffixW = showPing.get() ? CustomFontRenderer.getTextWidth("MS", FONT_SIZE, FontWeight.MEDIUM) : 0f;
        float coordsW = showCoordinates.get() ? coordinateTextWidth() : 0f;
        float speedValW = showSpeed.get() ? speedValue.layoutWidth(FONT_SIZE, FontWeight.MEDIUM) : 0f;
        float speedSuffixW = showSpeed.get() ? CustomFontRenderer.getTextWidth("BPS", FONT_SIZE, FontWeight.MEDIUM) : 0f;

        layout = Layout.compute(
                showLogo.get(),
                showUsername.get(),
                showServer.get(),
                showFps.get(),
                showPing.get(),
                showCoordinates.get(),
                showSpeed.get(),
                userMeasuredW,
                serverMeasuredW,
                fpsValW,
                fpsSuffixW,
                pingValW,
                pingSuffixW,
                coordsW,
                speedValW,
                speedSuffixW
        );

        setWidth(layout.totalWidth() * s);
        setHeight(layout.totalHeight() * s);

        if (freePosition.get()) {
            float screenW = HudElement.hudScreenWidth();
            float screenH = HudElement.hudScreenHeight();
            setX(clamp(getX(), 0f, Math.max(0f, screenW - getWidth())));
            setY(clamp(getY(), 0f, Math.max(0f, screenH - getHeight())));
        } else {
            setX((HudElement.hudScreenWidth() - getWidth()) * 0.5f);
            setY(5f * s + stepAsideOffset(s));
        }
    }

    /**
     * Slides the watermark under the boss bars or the player list instead of
     * sitting on top of them. The offset is capped so a long player list cannot
     * push the watermark off the playable area; past that point the two simply
     * share the strip again.
     */
    private float stepAsideOffset(float s) {
        float occupied = HudElement.screenToHud(HudTopInset.occupiedBottom());
        float target = occupied <= 0f ? 0f : Math.max(0f, occupied + 4f - 5f * s);
        float ceiling = Math.max(0f, HudElement.hudScreenHeight() * 0.45f - getHeight());
        topInset = RenderUtil.animate(topInset, Math.min(target, ceiling),
                0.20f, RenderUtil.getFrameDelta());
        return topInset;
    }

    private void updateStats(MinecraftClient client) {
        long now = System.currentTimeMillis();
        if (now - lastStatsMs >= 200L) {
            fps = Math.max(0, client.getCurrentFps());
            if (client.player != null && client.getNetworkHandler() != null) {
                var entry = client.getNetworkHandler().getPlayerListEntry(client.player.getUuid());
                if (entry != null) ping = Math.max(0, entry.getLatency());
            }
            lastStatsMs = now;
        }
        if (speedPlayer != client.player) {
            speedPlayer = client.player;
            speedMeter.reset();
        }
        speed = client.player == null ? 0f : speedMeter.sample(
                client.player.getX(), client.player.getZ(), System.nanoTime());
    }

    /** Streamer Mode owns the automatic toggle; manual changes to this setting
     * never write back to the module. */
    private void syncStreamerMode() {
        boolean streamer = StreamerMode.isActive();
        if (lastStreamerMode == null || lastStreamerMode != streamer) {
            hideCoordinates.set(streamer);
            lastStreamerMode = streamer;
        }
    }

    @Override
    protected void renderContent(DrawContext ctx, float x, float y, float w, float h,
                                 float delta, float alpha) {
        Layout current = this.layout;
        if (!current.hasTop() && !current.hasBottom()) {
            return;
        }

        MinecraftClient client = MinecraftClient.getInstance();
        float s = HudDesign.scale(scale, 0.95f);

        if (current.hasTop()) {
            float topX = x + (w - current.topWidth() * s) * 0.5f;
            HudDesign.drawRounderPanel(ctx, topX, y, current.topWidth() * s,
                    TOP_HEIGHT * s, 16f * s, alpha);

            if (current.showLogo()) {
                float logoSize = 9.0f * s;
                float logoWidth = CustomFontRenderer.getTextWidth("\uF002", logoSize, FontWeight.LOGO);
                float logoX = topX + (LOGO_TILE_WIDTH * s - logoWidth) * 0.5f;
                float logoY = y + (TOP_HEIGHT * s - logoSize) * 0.5f;
                if (current.logoOnly()) {
                    HudDesign.drawRounderRect(ctx, topX, y, LOGO_TILE_WIDTH * s, TOP_HEIGHT * s,
                            16f * s, 16f * s, 16f * s, 16f * s,
                            RenderUtil.withAlpha(HudDesign.PANEL, alpha * 0.72f));
                    CustomFontRenderer.drawText(ctx, "\uF002", logoX, logoY, logoSize,
                            RenderUtil.withAlpha(HudDesign.accent(), alpha), FontWeight.LOGO);
                } else {
                    HudDesign.drawRounderRect(ctx, topX, y, LOGO_TILE_WIDTH * s, TOP_HEIGHT * s,
                            16f * s, 0f, 0f, 16f * s,
                            RenderUtil.withAlpha(HudDesign.PANEL, alpha * 0.72f));
                    CustomFontRenderer.drawText(ctx, "\uF002", logoX + 0.5f * s, logoY, logoSize,
                            RenderUtil.withAlpha(HudDesign.accent(), alpha), FontWeight.LOGO);
                }
            }

            if (current.showUsername()) {
                drawIcon(ctx, HudIcons.USER, topX + current.userIconX() * s, y + 7f * s, 8f * s, alpha);
                drawClippedText(ctx, userName(client), topX + current.userTextX() * s, y + 6.75f * s,
                        MAX_USER_WIDTH * s, FONT_SIZE * s, alpha);
            }

            if (current.showServer()) {
                drawIcon(ctx, HudIcons.SERVER, topX + current.serverIconX() * s, y + 7.25f * s, 8f * s, alpha);
                drawText(ctx, serverName(client), topX + current.serverTextX() * s, y + 6.75f * s,
                        FONT_SIZE * s, HudDesign.TEXT, alpha);
            }

            if (current.showTopDivider()) {
                drawVerticalDivider(ctx, topX + current.topDividerX() * s, y + 6f * s, 10f * s, s, alpha);
            }

            if (current.showFps()) {
                drawIcon(ctx, HudIcons.FPS, topX + current.fpsIconX() * s, y + 7f * s, 8f * s, alpha);
                float fpsX = topX + current.fpsTextX() * s;
                float fpsClip = Math.max(
                        fpsValue.width(FONT_SIZE * s, FontWeight.MEDIUM),
                        fpsValue.layoutWidth(FONT_SIZE * s, FontWeight.MEDIUM));
                float fpsWidth = fpsValue.draw(ctx, fpsX, y + 6.75f * s,
                        fpsClip, FONT_SIZE * s, alpha, HudDesign.TEXT, FontWeight.MEDIUM);
                drawText(ctx, "FPS", fpsX + fpsWidth, y + 6.75f * s, FONT_SIZE * s,
                        HudDesign.accent(), alpha);
            }

            if (current.showPing()) {
                drawIcon(ctx, HudIcons.PING, topX + current.pingIconX() * s, y + 7f * s, 8f * s, alpha);
                float pingX = topX + current.pingTextX() * s;
                float pingClip = Math.max(
                        pingValue.width(FONT_SIZE * s, FontWeight.MEDIUM),
                        pingValue.layoutWidth(FONT_SIZE * s, FontWeight.MEDIUM));
                float pingWidth = pingValue.draw(ctx, pingX, y + 6.75f * s,
                        pingClip, FONT_SIZE * s, alpha, HudDesign.TEXT, FontWeight.MEDIUM);
                drawText(ctx, "MS", pingX + pingWidth, y + 6.75f * s, FONT_SIZE * s,
                        HudDesign.accent(), alpha);
            }
        }

        if (current.hasBottom()) {
            float lowerX = x + (w - current.bottomWidth() * s) * 0.5f;
            float lowerY = y + current.lowerY() * s;
            HudDesign.drawRounderPanel(ctx, lowerX, lowerY, current.bottomWidth() * s, TOP_HEIGHT * s,
                    16f * s, alpha);

            if (current.showCoordinates()) {
                drawIcon(ctx, HudIcons.LOCATION, lowerX + current.locationIconX() * s, lowerY + 7.25f * s, 8f * s, alpha);
                if (coordinatesBlur < 0.999f) {
                    RenderUtil.enableScissor(
                            lowerX + (current.coordsTextX() - 0.5f) * s,
                            lowerY + 3f * s,
                            Math.max(0f, current.coordsClipWidth()) * s,
                            16f * s);
                    try {
                        drawCoordinates(ctx, lowerX + current.coordsTextX() * s, lowerY + 6.75f * s,
                                s, alpha * (1f - coordinatesBlur));
                    } finally {
                        RenderUtil.disableScissor();
                    }
                }
                if (coordinatesBlur > 0.001f) {
                    drawHiddenCoordinates(ctx,
                            lowerX + (current.coordsTextX() - 1f) * s,
                            lowerY + 3f * s,
                            Math.max(8f, current.coordsClipWidth() - 1f) * s,
                            s,
                            alpha * coordinatesBlur);
                }
            }

            if (current.showBottomDivider()) {
                drawVerticalDivider(ctx, lowerX + current.bottomDividerX() * s, lowerY + 6f * s, 10f * s, s, alpha);
            }

            if (current.showSpeed()) {
                drawIcon(ctx, HudIcons.SPEED, lowerX + current.speedIconX() * s,
                        lowerY + 7.25f * s, 8f * s, alpha);
                float bpsX = lowerX + current.speedTextX() * s;
                float bpsClip = Math.max(
                        speedValue.width(FONT_SIZE * s, FontWeight.MEDIUM),
                        speedValue.layoutWidth(FONT_SIZE * s, FontWeight.MEDIUM));
                float bpsWidth = speedValue.draw(ctx, bpsX, lowerY + 6.75f * s,
                        bpsClip, FONT_SIZE * s, alpha, HudDesign.TEXT, FontWeight.MEDIUM);
                drawText(ctx, "BPS", bpsX + bpsWidth, lowerY + 6.75f * s, FONT_SIZE * s,
                        HudDesign.accent(), alpha);
            }
        }
    }

    private void drawCoordinates(DrawContext ctx, float x, float y, float s, float alpha) {
        float cursor = x;
        cursor = drawText(ctx, "x:", cursor, y, FONT_SIZE * s, HudDesign.accent(), alpha) + 1.5f * s;
        cursor += xValue.draw(ctx, cursor, y, Math.max(xValue.width(FONT_SIZE * s, FontWeight.MEDIUM), xValue.layoutWidth(FONT_SIZE * s, FontWeight.MEDIUM)), FONT_SIZE * s, alpha, HudDesign.TEXT, FontWeight.MEDIUM);
        cursor += 2.5f * s;
        cursor = drawText(ctx, "y:", cursor, y, FONT_SIZE * s, HudDesign.accent(), alpha) + 1.5f * s;
        cursor += yValue.draw(ctx, cursor, y, Math.max(yValue.width(FONT_SIZE * s, FontWeight.MEDIUM), yValue.layoutWidth(FONT_SIZE * s, FontWeight.MEDIUM)), FONT_SIZE * s, alpha, HudDesign.TEXT, FontWeight.MEDIUM);
        cursor += 2.5f * s;
        cursor = drawText(ctx, "z:", cursor, y, FONT_SIZE * s, HudDesign.accent(), alpha) + 1.5f * s;
        zValue.draw(ctx, cursor, y, Math.max(zValue.width(FONT_SIZE * s, FontWeight.MEDIUM), zValue.layoutWidth(FONT_SIZE * s, FontWeight.MEDIUM)), FONT_SIZE * s, alpha, HudDesign.TEXT, FontWeight.MEDIUM);
    }

    private float coordinateTextWidth() {
        float labels = CustomFontRenderer.getTextWidth("x:", FONT_SIZE, FontWeight.MEDIUM)
                + CustomFontRenderer.getTextWidth("y:", FONT_SIZE, FontWeight.MEDIUM)
                + CustomFontRenderer.getTextWidth("z:", FONT_SIZE, FontWeight.MEDIUM);
        float visibleWidth = labels + xValue.layoutWidth(FONT_SIZE, FontWeight.MEDIUM)
                + yValue.layoutWidth(FONT_SIZE, FontWeight.MEDIUM)
                + zValue.layoutWidth(FONT_SIZE, FontWeight.MEDIUM)
                + 9.5f;
        float hiddenWidth = CustomFontRenderer.getTextWidth(
                HIDDEN_COORDINATES, FONT_SIZE, FontWeight.MEDIUM);
        return visibleWidth + (hiddenWidth - visibleWidth) * coordinatesBlur;
    }

    private static void drawClippedText(DrawContext ctx, String text, float x, float y,
                                        float maxWidth, float size, float alpha) {
        if (CustomFontRenderer.getTextWidth(text, size, FontWeight.MEDIUM) <= maxWidth) {
            drawText(ctx, text, x, y, size, HudDesign.TEXT, alpha);
        } else {
            RenderUtil.drawMarqueeText(ctx, text, x, y, maxWidth, size + 2f, size,
                    RenderUtil.withAlpha(HudDesign.TEXT, alpha), FontWeight.MEDIUM, 16f);
        }
    }

    private static void drawHiddenCoordinates(DrawContext ctx, float x, float y,
                                               float width, float s, float alpha) {
        float height = 16f * s;

        // A Gaussian-blurred synthetic text layer, baked at 8x resolution.
        // One filtered image avoids the lattice from overlapping glyph copies.
        // It never samples the world or submits actual player coordinates.
        Draw.image(ctx, COORDINATE_BLUR, x + 2f * s, y + 2f * s,
                Math.max(0f, width - 4f * s), height - 4f * s, alpha * 0.85f);
    }

    private static float drawText(DrawContext ctx, String text, float x, float y,
                                  float size, int color, float alpha) {
        CustomFontRenderer.drawText(ctx, text, x, y, size,
                RenderUtil.withAlpha(color, alpha), FontWeight.MEDIUM);
        return x + CustomFontRenderer.getTextWidth(text, size, FontWeight.MEDIUM);
    }

    private static void drawIcon(DrawContext ctx, String icon, float x, float y,
                                 float size, float alpha) {
        CustomFontRenderer.drawText(ctx, icon, x, y, size,
                RenderUtil.withAlpha(HudDesign.accent(), alpha), FontWeight.HUD_ICONS);
    }

    private static void drawVerticalDivider(DrawContext ctx, float x, float y,
                                            float height, float s, float alpha) {
        RenderUtil.drawRoundedRect(ctx, x, y, DIVIDER_WIDTH * s, height, 0.5f * s,
                RenderUtil.withAlpha(HudDesign.DIVIDER, alpha));
    }

    private static String userName(MinecraftClient client) {
        String name = client.player != null
                ? client.player.getName().getString()
                : client.getSession().getUsername();
        return NameProtect.protect(name);
    }

    private static String serverName(MinecraftClient client) {
        if (client.isInSingleplayer()) return "Singleplayer";
        return client.getCurrentServerEntry() == null ? "Server" : client.getCurrentServerEntry().address;
    }

    @Override
    public boolean isDraggable() {
        return freePosition.get();
    }

    @Override
    public boolean isRemovable() {
        return false;
    }

    /** Pure unscaled geometry for any subset of enabled watermark segments. */
    public record Layout(
            boolean hasTop,
            boolean hasBottom,
            boolean showLogo,
            boolean logoOnly,
            boolean showUsername,
            boolean showServer,
            boolean showTopDivider,
            boolean showFps,
            boolean showPing,
            boolean showCoordinates,
            boolean showBottomDivider,
            boolean showSpeed,
            float topWidth,
            float bottomWidth,
            float totalWidth,
            float totalHeight,
            float userIconX,
            float userTextX,
            float userTextWidth,
            float serverIconX,
            float serverTextX,
            float topDividerX,
            float fpsIconX,
            float fpsTextX,
            float pingIconX,
            float pingTextX,
            float locationIconX,
            float coordsTextX,
            float coordsClipWidth,
            float bottomDividerX,
            float speedIconX,
            float speedTextX,
            float lowerY
    ) {
        public static Layout compute(
                boolean showLogo,
                boolean showUsername,
                boolean showServer,
                boolean showFps,
                boolean showPing,
                boolean showCoordinates,
                boolean showSpeed,
                float userMeasuredWidth,
                float serverMeasuredWidth,
                float fpsValueWidth,
                float fpsSuffixWidth,
                float pingValueWidth,
                float pingSuffixWidth,
                float coordsTextWidth,
                float speedValueWidth,
                float speedSuffixWidth
        ) {
            boolean hasGroupA = showUsername || showServer;
            boolean hasGroupB = showFps || showPing;
            boolean hasTopContent = hasGroupA || hasGroupB;
            boolean hasTop = showLogo || hasTopContent;
            boolean logoOnly = showLogo && !hasTopContent;
            boolean showTopDivider = hasGroupA && hasGroupB;

            float topWidth = 0f;
            float userIconX = 0f;
            float userTextX = 0f;
            float userTextWidth = 0f;
            float serverIconX = 0f;
            float serverTextX = 0f;
            float topDividerX = 0f;
            float fpsIconX = 0f;
            float fpsTextX = 0f;
            float pingIconX = 0f;
            float pingTextX = 0f;

            if (logoOnly) {
                topWidth = LOGO_TILE_WIDTH;
            } else if (hasTop) {
                float cursor = showLogo ? (LOGO_TILE_WIDTH + LOGO_CONTENT_GAP) : EDGE_PADDING;

                if (showUsername) {
                    userIconX = cursor;
                    userTextX = cursor + USER_ICON_ADVANCE;
                    userTextWidth = Math.min(MAX_USER_WIDTH, Math.max(0f, userMeasuredWidth));
                    cursor = userTextX + userTextWidth;
                    if (showServer) {
                        cursor += ITEM_GAP;
                    }
                }

                if (showServer) {
                    serverIconX = cursor;
                    serverTextX = cursor + ICON_ADVANCE;
                    cursor = serverTextX + Math.max(0f, serverMeasuredWidth);
                }

                if (showTopDivider) {
                    cursor += DIVIDER_LEADING_GAP;
                    topDividerX = cursor;
                    cursor += DIVIDER_WIDTH + DIVIDER_TRAILING_GAP;
                }

                if (showFps) {
                    fpsIconX = cursor;
                    fpsTextX = cursor + ICON_ADVANCE;
                    cursor = fpsTextX + Math.max(0f, fpsValueWidth) + Math.max(0f, fpsSuffixWidth);
                    if (showPing) {
                        cursor += ITEM_GAP;
                    }
                }

                if (showPing) {
                    pingIconX = cursor;
                    pingTextX = cursor + ICON_ADVANCE;
                    cursor = pingTextX + Math.max(0f, pingValueWidth) + Math.max(0f, pingSuffixWidth);
                }

                topWidth = cursor + EDGE_PADDING;
            }

            boolean hasBottom = showCoordinates || showSpeed;
            boolean showBottomDivider = showCoordinates && showSpeed;
            float bottomWidth = 0f;
            float locationIconX = 0f;
            float coordsTextX = 0f;
            float coordsClipWidth = 0f;
            float bottomDividerX = 0f;
            float speedIconX = 0f;
            float speedTextX = 0f;

            if (hasBottom) {
                float cursor = EDGE_PADDING;

                if (showCoordinates) {
                    locationIconX = cursor;
                    coordsTextX = cursor + COORDS_ICON_ADVANCE;
                    float safeCoordsW = Math.max(0f, coordsTextWidth);
                    coordsClipWidth = safeCoordsW + 5f;
                    cursor = coordsTextX + safeCoordsW;
                }

                if (showBottomDivider) {
                    cursor += DIVIDER_LEADING_GAP;
                    bottomDividerX = cursor;
                    cursor += DIVIDER_WIDTH + DIVIDER_TRAILING_GAP;
                }

                if (showSpeed) {
                    speedIconX = cursor;
                    speedTextX = cursor + SPEED_ICON_ADVANCE;
                    cursor = speedTextX + Math.max(0f, speedValueWidth) + Math.max(0f, speedSuffixWidth);
                }

                bottomWidth = cursor + EDGE_PADDING;
            }

            float totalWidth = Math.max(topWidth, bottomWidth);
            float totalHeight = (hasTop && hasBottom)
                    ? (TOP_HEIGHT + ROW_GAP + TOP_HEIGHT)
                    : ((hasTop || hasBottom) ? TOP_HEIGHT : 0f);
            float lowerY = hasTop ? (TOP_HEIGHT + ROW_GAP) : 0f;

            return new Layout(
                    hasTop,
                    hasBottom,
                    showLogo,
                    logoOnly,
                    showUsername,
                    showServer,
                    showTopDivider,
                    showFps,
                    showPing,
                    showCoordinates,
                    showBottomDivider,
                    showSpeed,
                    topWidth,
                    bottomWidth,
                    totalWidth,
                    totalHeight,
                    userIconX,
                    userTextX,
                    userTextWidth,
                    serverIconX,
                    serverTextX,
                    topDividerX,
                    fpsIconX,
                    fpsTextX,
                    pingIconX,
                    pingTextX,
                    locationIconX,
                    coordsTextX,
                    coordsClipWidth,
                    bottomDividerX,
                    speedIconX,
                    speedTextX,
                    lowerY
            );
        }
    }
}
