package fun.enoughvisuals.ui.screen;

import com.mojang.blaze3d.opengl.GlStateManager;
import fun.enoughvisuals.systems.animations.AnimatedFloat;
import fun.enoughvisuals.systems.animations.Easing;
import fun.enoughvisuals.ui.mainmenu.MainMenuAnimation;
import fun.enoughvisuals.ui.mainmenu.MainMenuButton;
import fun.enoughvisuals.ui.mainmenu.MenuBackgroundManager;
import fun.enoughvisuals.utils.font.CustomFontRenderer;
import fun.enoughvisuals.utils.font.CustomFontRenderer.FontWeight;
import fun.enoughvisuals.utils.font.SolarIcons;
import fun.enoughvisuals.utils.render.GlBridge;
import fun.enoughvisuals.utils.render.RenderUtil;
import fun.enoughvisuals.utils.render.ScreenScaleUtil;
import fun.enoughvisuals.utils.sound.EnoughSoundPlayer;
import fun.enoughvisuals.utils.system.ClientLanguage;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.Click;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.List;

public final class CustomMainMenuScreen extends Screen {
    private static final int WHITE = 0xFFFFFFFF;
    private static final int SUBTITLE = 0xFFB195E1;
    private static final String BRAND_NAME = "CloudVisuals";
    private static final String LOGO_GLYPH = "\uF002";

    private final MainMenuAnimation animation = new MainMenuAnimation();
    private final AnimatedFloat pickerHover = new AnimatedFloat(0f, 240L, Easing.OUT_QUART);
    private final AnimatedFloat languageHover = new AnimatedFloat(0f, 180L, Easing.OUT_QUART);
    private final List<MainMenuButton> buttons = new ArrayList<>();
    private Identifier filteredBackground;
    private boolean pendingAnimationRestart;
    private boolean firstVisibleAnimation = true;
    private long pendingAnimationDelayMs;
    private boolean suppressNextIntro;
    private boolean backdropMode;
    private float screenScale = 1.0f;
    private float virtualWidth;
    private float virtualHeight;

    public CustomMainMenuScreen() {
        super(Text.literal(BRAND_NAME));
    }

    @Override
    protected void init() {
        MenuBackgroundManager.initialize(client);
        if (suppressNextIntro) {
            suppressNextIntro = false;
            pendingAnimationRestart = false;
            pendingAnimationDelayMs = 0L;
        } else {
            pendingAnimationRestart = true;
            boolean startupAnimation = firstVisibleAnimation;
            firstVisibleAnimation = false;
            pendingAnimationDelayMs = startupAnimation ? 110L : 0L;
        }
        updateVirtualScreen();
        buttons.clear();
        buttons.add(new MainMenuButton(
                ClientLanguage.text("ui.main_menu.multiplayer", "Многопользовательская игра"),
                "\uF003",
                true,
                this::openMultiplayer));
        buttons.add(new MainMenuButton(
                ClientLanguage.text("ui.main_menu.singleplayer", "Одиночная игра"),
                "\uF004",
                false,
                this::openSingleplayer));
        buttons.add(new MainMenuButton(
                ClientLanguage.text("ui.main_menu.account", "Сменить аккаунт"),
                "\uF002",
                false,
                this::openAccountManager));
        buttons.add(new MainMenuButton(
                ClientLanguage.text("ui.main_menu.settings", "Настройки"),
                "\uF001",
                false,
                this::openOptions));
        buttons.add(new MainMenuButton(
                ClientLanguage.text("ui.main_menu.quit", "Выход"),
                "\uF000",
                false,
                this::quitGame));
        layoutButtons();
    }

    @Override
    public void resize(int width, int height) {
        super.resize(width, height);
        updateVirtualScreen();
        layoutButtons();
    }

    @Override
    public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        RenderUtil.beginFrame();
        updateVirtualScreen();
        drawBackground(ctx);
        drawDim(ctx);
        if (pendingAnimationRestart) {
            animation.restartDelayed(pendingAnimationDelayMs);
            pendingAnimationRestart = false;
        }
        layoutButtons();

        float scale = layoutScale();
        float alpha = animation.alpha();
        float yOffset = animation.slideOffset(scale);
        float virtualMouseX = ScreenScaleUtil.screenToVirtual(mouseX);
        float virtualMouseY = ScreenScaleUtil.screenToVirtual(mouseY);

        for (MainMenuButton button : buttons) {
            button.tick(virtualMouseX, virtualMouseY - yOffset, 1f);
        }

        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().scale(screenScale, screenScale);
        ctx.getMatrices().translate(0.0f, yOffset);
        renderHeader(ctx, scale, alpha, animation.openProgress());
        for (int i = 0; i < buttons.size(); i++) {
            float buttonAlpha = animation.buttonAlpha(i);
            float appear = animation.buttonProgress(i);
            buttons.get(i).render(ctx, scale, buttonAlpha, appear);
        }
        renderBackgroundPickerButton(ctx, virtualMouseX, virtualMouseY - yOffset, scale, 1f);
        renderSocialButtons(ctx, virtualMouseX, virtualMouseY - yOffset, scale, 1f);
        ctx.getMatrices().popMatrix();
    }

    private void renderSocialButtons(DrawContext ctx, float mouseX, float mouseY, float scale, float alpha) {
        float size = 18f * scale;
        float x = languageButtonX(scale, size);
        float y = utilityRowY(scale);
        float language = itemProgress(5);
        renderLanguageButton(ctx, x, y + rise(language, scale), size,
                mouseX, mouseY, alpha * language);
    }

    /** Element progress, or fully shown while a picker draws the menu as its backdrop. */
    private float itemProgress(int index) {
        return backdropMode ? 1f : animation.buttonProgress(index);
    }

    private static float rise(float progress, float scale) {
        return MainMenuAnimation.rise(progress, MainMenuAnimation.ITEM_RISE, scale);
    }

    private void renderLanguageButton(DrawContext ctx, float x, float y, float size,
                                      float mouseX, float mouseY, float alpha) {
        boolean hover = mouseX >= x && mouseX <= x + size && mouseY >= y && mouseY <= y + size;
        languageHover.setTarget(hover ? 1f : 0f);
        float hoverValue = languageHover.value();
        float grow = 1f + hoverValue * 0.055f;
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(x + size * 0.5f, y + size * 0.5f);
        ctx.getMatrices().scale(grow, grow);
        ctx.getMatrices().translate(-(x + size * 0.5f), -(y + size * 0.5f));
        float previousExponent = RenderUtil.pushSquircleExponent(2f);
        try {
            RenderUtil.drawRoundedRect(ctx, x, y, size, size, size * 0.5f,
                    RenderUtil.withAlpha(RenderUtil.lerpColor(0xFF151519, 0xFF252632, hoverValue), alpha * 0.94f));
        } finally {
            RenderUtil.restoreSquircleExponent(previousExponent);
        }
        float iconSize = size * 0.56f;
        float iconY = y + (size - CustomFontRenderer.getTextHeight(iconSize, FontWeight.SOLAR_ICONS)) * 0.5f + size * 0.04f;
        CustomFontRenderer.drawCenteredText(ctx, SolarIcons.LANGUAGE, x + size * 0.5f, iconY, iconSize,
                RenderUtil.withAlpha(WHITE, alpha * (0.78f + hoverValue * 0.22f)), FontWeight.SOLAR_ICONS);
        ctx.getMatrices().popMatrix();
    }

    private void renderBackgroundPickerButton(DrawContext ctx, float mouseX, float mouseY, float scale, float alpha) {
        String label = ClientLanguage.text("ui.main_menu.choose_background", "Выбрать фон");
        float textSize = 5.8f * scale;
        float iconSize = 9.5f * scale;
        float w = pickerButtonWidth(label, scale);
        float h = 18f * scale;
        float x = pickerButtonX(w, scale);
        float y = utilityRowY(scale);
        boolean hover = mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h;
        float appear = itemProgress(6);
        alpha *= appear;
        y += rise(appear, scale);
        pickerHover.setTarget(hover ? 1f : 0f);
        float hoverValue = pickerHover.value();
        float grow = 1f + hoverValue * 0.026f;
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(x + w * 0.5f, y + h * 0.5f);
        ctx.getMatrices().scale(grow, grow);
        ctx.getMatrices().translate(-(x + w * 0.5f), -(y + h * 0.5f));
        RenderUtil.drawRoundedRect(ctx, x, y, w, h, h * 0.5f,
                RenderUtil.withAlpha(RenderUtil.lerpColor(0xFF151515, 0xFF1F1F1F, hoverValue), alpha * 0.92f));
        float iconY = y + (h - CustomFontRenderer.getTextHeight(iconSize, FontWeight.CLICK_GUI)) * 0.5f - 0.3f * scale;
        CustomFontRenderer.drawText(ctx, "\uF009", x + 7f * scale, iconY, iconSize,
                RenderUtil.withAlpha(WHITE, alpha), FontWeight.CLICK_GUI);
        float textY = y + (h - CustomFontRenderer.getTextHeight(textSize, FontWeight.SEMIBOLD)) * 0.5f;
        CustomFontRenderer.drawText(ctx, label, x + 21f * scale, textY, textSize,
                RenderUtil.withAlpha(WHITE, alpha), FontWeight.SEMIBOLD);
        ctx.getMatrices().popMatrix();
    }

    void resumeFromBackgroundPicker() {
        suppressNextIntro = true;
        if (client != null) client.setScreen(this);
    }

    void resumeFromLanguagePicker() {
        suppressNextIntro = true;
        if (client != null) client.setScreen(this);
    }

    void resumeFromAccountManager() {
        suppressNextIntro = false;
        if (client != null) client.setScreen(this);
    }

    void renderBackgroundPickerBackdrop(DrawContext ctx) {
        backdropMode = true;
        try {
            renderBackdrop(ctx);
        } finally {
            backdropMode = false;
        }
    }

    private void renderBackdrop(DrawContext ctx) {
        RenderUtil.beginFrame();
        updateVirtualScreen();
        drawBackground(ctx);
        drawDim(ctx);
        layoutButtons();

        float scale = layoutScale();
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().scale(screenScale, screenScale);
        renderHeader(ctx, scale, 1f, 1f);
        for (MainMenuButton button : buttons) {
            button.render(ctx, scale, 1f, 1f);
        }
        renderBackgroundPickerButton(ctx, -10000f, -10000f, scale, 1f);
        renderSocialButtons(ctx, -10000f, -10000f, scale, 1f);
        ctx.getMatrices().popMatrix();
    }

    void renderLanguagePickerBackdrop(DrawContext ctx) {
        renderBackgroundPickerBackdrop(ctx);
    }

    private void renderHeader(DrawContext ctx, float scale, float alpha, float appear) {
        String username = "player";
        if (client != null && client.getSession() != null && client.getSession().getUsername() != null) {
            username = client.getSession().getUsername();
        }

        float headerX = 32.0f * scale;
        float headerY = 26.0f * scale;
        float logoSize = 11.5f * scale;
        float subtitleSize = 6.2f * scale;
        float welcomeSize = 11.6f * scale;
        float brandSize = 13.4f * scale;
        float lineGap = 1.0f * scale;

        float logoWidth = CustomFontRenderer.getTextWidth(LOGO_GLYPH, logoSize, FontWeight.LOGO);
        float subtitleY = headerY + (logoSize - CustomFontRenderer.getTextHeight(subtitleSize, FontWeight.REGULAR)) * 0.5f;
        float welcomeY = headerY + logoSize + 5.5f * scale;
        float brandY = welcomeY + CustomFontRenderer.getTextHeight(welcomeSize, FontWeight.BOLD) + lineGap;

        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(0.0f, MainMenuAnimation.rise(appear, MainMenuAnimation.HEADER_RISE, scale));
        CustomFontRenderer.drawText(ctx,
                LOGO_GLYPH,
                headerX,
                headerY,
                logoSize,
                RenderUtil.withAlpha(WHITE, alpha),
                FontWeight.LOGO);
        CustomFontRenderer.drawText(ctx,
                ClientLanguage.text("ui.main_menu.greeting", "Давно не виделись, %s").formatted(username),
                headerX + logoWidth + 6.0f * scale,
                subtitleY,
                subtitleSize,
                RenderUtil.withAlpha(SUBTITLE, alpha),
                FontWeight.REGULAR);
        CustomFontRenderer.drawText(ctx,
                ClientLanguage.text("ui.main_menu.welcome", "Добро пожаловать в"),
                headerX,
                welcomeY,
                welcomeSize,
                RenderUtil.withAlpha(WHITE, alpha),
                FontWeight.BOLD);
        CustomFontRenderer.drawText(ctx,
                BRAND_NAME + "!",
                headerX,
                brandY,
                brandSize,
                RenderUtil.withAlpha(WHITE, alpha),
                FontWeight.BOLD);
        ctx.getMatrices().popMatrix();
    }

    private float panelWidth(float scale) {
        return 160.0f * scale;
    }

    private float panelX(float scale) {
        return virtualWidth - panelWidth(scale) - 28.0f * scale;
    }

    private float panelTopY(float scale) {
        return 26.0f * scale;
    }

    private float splitRowY(float scale) {
        float fullH = 19.5f * scale;
        float gap = 4.0f * scale;
        return panelTopY(scale) + (fullH + gap) * 3.0f + 1.0f * scale;
    }

    private float utilityRowY(float scale) {
        return splitRowY(scale) + 19.5f * scale + 7.0f * scale;
    }

    private float languageButtonX(float scale, float size) {
        return panelX(scale) + panelWidth(scale) - size;
    }

    private float pickerButtonWidth(String label, float scale) {
        return CustomFontRenderer.getTextWidth(label, 5.8f * scale, FontWeight.SEMIBOLD) + 30f * scale;
    }

    private float pickerButtonX(float pickerW, float scale) {
        float languageSize = 18.0f * scale;
        return languageButtonX(scale, languageSize) - 5.0f * scale - pickerW;
    }

    private void layoutButtons() {
        if (buttons.size() < 5) return;

        float scale = layoutScale();
        float fullW = panelWidth(scale);
        float fullH = 19.5f * scale;
        float gap = 4.0f * scale;
        float splitGap = 4.5f * scale;
        float halfW = (fullW - splitGap) * 0.5f;
        float x = panelX(scale);
        float y = panelTopY(scale);

        buttons.get(0).setBounds(x, y, fullW, fullH);
        buttons.get(1).setBounds(x, y + (fullH + gap), fullW, fullH);
        buttons.get(2).setBounds(x, y + (fullH + gap) * 2.0f, fullW, fullH);

        float rowY = splitRowY(scale);
        buttons.get(3).setBounds(x, rowY, halfW, fullH);
        buttons.get(4).setBounds(x + halfW + splitGap, rowY, halfW, fullH);
    }

    private float layoutScale() {
        float byWidth = virtualWidth / 960.0f;
        float byHeight = virtualHeight / 540.0f;
        return Math.max(0.58f, Math.min(1.42f, Math.min(byWidth, byHeight)));
    }

    private void updateVirtualScreen() {
        screenScale = ScreenScaleUtil.scale();
        virtualWidth = ScreenScaleUtil.virtualWidth();
        virtualHeight = ScreenScaleUtil.virtualHeight();

        if (virtualWidth <= 0.0f) {
            virtualWidth = width / Math.max(0.001f, screenScale);
        }
        if (virtualHeight <= 0.0f) {
            virtualHeight = height / Math.max(0.001f, screenScale);
        }
    }

    private void drawBackground(DrawContext ctx) {
        drawBackground(ctx, true);
    }

    private void drawBackground(DrawContext ctx, boolean soften) {
        configureBackgroundFiltering();

        Identifier background = MenuBackgroundManager.texture();
        int backgroundWidth = MenuBackgroundManager.textureWidth();
        int backgroundHeight = MenuBackgroundManager.textureHeight();

        float screenAspect = width / (float) Math.max(1, height);
        float textureAspect = backgroundWidth / (float) backgroundHeight;
        float sourceX = 0.0f;
        float sourceY = 0.0f;
        int sourceW = backgroundWidth;
        int sourceH = backgroundHeight;

        if (screenAspect > textureAspect) {
            sourceH = Math.round(backgroundWidth / screenAspect);
            sourceY = (backgroundHeight - sourceH) * 0.5f;
        } else if (screenAspect < textureAspect) {
            sourceW = Math.round(backgroundHeight * screenAspect);
            sourceX = (backgroundWidth - sourceW) * 0.5f;
        }

        drawBackgroundPass(ctx, background, backgroundWidth, backgroundHeight, sourceX, sourceY, sourceW, sourceH, 0.0f, 0.0f, 1.0f);
        if (soften) {
            drawBackgroundPass(ctx, background, backgroundWidth, backgroundHeight, sourceX, sourceY, sourceW, sourceH, 0.45f, 0.0f, 0.055f);
            drawBackgroundPass(ctx, background, backgroundWidth, backgroundHeight, sourceX, sourceY, sourceW, sourceH, -0.45f, 0.0f, 0.055f);
            drawBackgroundPass(ctx, background, backgroundWidth, backgroundHeight, sourceX, sourceY, sourceW, sourceH, 0.0f, 0.45f, 0.055f);
            drawBackgroundPass(ctx, background, backgroundWidth, backgroundHeight, sourceX, sourceY, sourceW, sourceH, 0.0f, -0.45f, 0.055f);
            drawBackgroundPass(ctx, background, backgroundWidth, backgroundHeight, sourceX, sourceY, sourceW, sourceH, 0.35f, 0.35f, 0.035f);
            drawBackgroundPass(ctx, background, backgroundWidth, backgroundHeight, sourceX, sourceY, sourceW, sourceH, -0.35f, 0.35f, 0.035f);
            drawBackgroundPass(ctx, background, backgroundWidth, backgroundHeight, sourceX, sourceY, sourceW, sourceH, 0.35f, -0.35f, 0.035f);
            drawBackgroundPass(ctx, background, backgroundWidth, backgroundHeight, sourceX, sourceY, sourceW, sourceH, -0.35f, -0.35f, 0.035f);
        }
        GlBridge.flushGui();
    }

    private void drawBackgroundPass(DrawContext ctx, Identifier background, int backgroundWidth, int backgroundHeight,
                                    float sourceX, float sourceY, int sourceW, int sourceH,
                                    float offsetX, float offsetY, float alpha) {
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(offsetX, offsetY);
        ctx.drawTexture(RenderPipelines.GUI_TEXTURED, background, 0, 0, sourceX, sourceY,
                width, height, sourceW, sourceH, backgroundWidth, backgroundHeight,
                RenderUtil.withAlpha(0xFFFFFFFF, alpha));
        ctx.getMatrices().popMatrix();
    }

    private void configureBackgroundFiltering() {
        Identifier background = MenuBackgroundManager.texture();
        if (background.equals(filteredBackground) || client == null) return;

        try {
            AbstractTexture texture = client.getTextureManager().getTexture(background);
            int glId = GlBridge.textureGlId(texture);
            if (glId != 0) {
                GlStateManager._bindTexture(glId);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
                GlStateManager._bindTexture(0);
                filteredBackground = background;
            }
        } catch (Throwable ignored) {
        }
    }

    private void drawDim(DrawContext ctx) {
        MenuBackgroundManager.drawBackgroundDim(ctx, width, height);
    }

    private void openMultiplayer() {
        if (client == null) return;
        EnoughSoundPlayer.playScroll();
        client.setScreen(new MultiplayerScreen(this));
    }

    private void openSingleplayer() {
        if (client == null) return;
        EnoughSoundPlayer.playScroll();
        client.setScreen(new SelectWorldScreen(this));
    }

    private void openOptions() {
        if (client == null) return;
        EnoughSoundPlayer.playScroll();
        client.setScreen(new OptionsScreen(this, client.options));
    }

    private void quitGame() {
        if (client == null) return;
        EnoughSoundPlayer.playEvent();
        client.stop();
    }

    private void openAccountManager() {
        if (client == null) return;
        EnoughSoundPlayer.playScroll();
        client.setScreen(new AccountSwitcherScreen(this));
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        double mouseX = click.x();
        double mouseY = click.y();
        int button = click.button();
        if (button == 0) {
            updateVirtualScreen();
            float yOffset = animation.slideOffset(layoutScale());
            float virtualMouseX = ScreenScaleUtil.screenToVirtual(mouseX);
            float virtualMouseY = ScreenScaleUtil.screenToVirtual(mouseY);
            float scale = layoutScale();
            float adjustedMouseY = virtualMouseY - yOffset;
            String backgroundLabel = ClientLanguage.text("ui.main_menu.choose_background", "Выбрать фон");
            float pickerW = pickerButtonWidth(backgroundLabel, scale);
            float pickerH = 18f * scale;
            float pickerX = pickerButtonX(pickerW, scale);
            float pickerY = utilityRowY(scale);
            if (virtualMouseX >= pickerX && virtualMouseX <= pickerX + pickerW
                    && adjustedMouseY >= pickerY && adjustedMouseY <= pickerY + pickerH) {
                EnoughSoundPlayer.playScroll();
                client.setScreen(new BackgroundPickerScreen(this));
                return true;
            }
            float socialSize = 18f * scale;
            float languageX = languageButtonX(scale, socialSize);
            float socialY = utilityRowY(scale);
            if (adjustedMouseY >= socialY && adjustedMouseY <= socialY + socialSize
                    && virtualMouseX >= languageX && virtualMouseX <= languageX + socialSize) {
                EnoughSoundPlayer.playScroll();
                client.setScreen(new LanguagePickerScreen(this));
                return true;
            }
            for (MainMenuButton menuButton : buttons) {
                if (menuButton.click(virtualMouseX, adjustedMouseY)) {
                    return true;
                }
            }
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
