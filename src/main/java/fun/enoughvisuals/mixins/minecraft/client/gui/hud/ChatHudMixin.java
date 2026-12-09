package fun.enoughvisuals.mixins.minecraft.client.gui.hud;

import fun.enoughvisuals.systems.modules.modules.visual.Animations;
import fun.enoughvisuals.systems.modules.modules.client.Globals;
import fun.enoughvisuals.systems.modules.modules.utils.ChatHelper;
import fun.enoughvisuals.utils.font.CustomFontRenderer;
import fun.enoughvisuals.utils.font.CustomFontRenderer.FontWeight;
import fun.enoughvisuals.utils.render.GlBridge;
import fun.enoughvisuals.utils.render.RenderUtil;
import fun.enoughvisuals.utils.render.StencilUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.ChatHud;
import net.minecraft.client.gui.hud.ChatHudLine;
import net.minecraft.client.gui.hud.MessageIndicator;
import net.minecraft.network.message.MessageSignatureData;
import net.minecraft.text.MutableText;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.MathHelper;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Mixin(ChatHud.class)
public abstract class ChatHudMixin {

    @Shadow @Final private MinecraftClient client;
    @Shadow @Final private List<ChatHudLine> messages;
    @Shadow @Final private List<ChatHudLine.Visible> visibleMessages;
    @Shadow private int scrolledLines;
    @Shadow private boolean hasUnreadNewMessages;

    @Shadow private boolean isChatHidden() { return false; }
    @Shadow public abstract boolean isChatFocused();
    @Shadow private int getWidth() { return 0; }
    @Shadow private double getChatScale() { return 1.0; }
    @Shadow public abstract int getVisibleLineCount();
    @Shadow private int getLineHeight() { return 0; }
    @Shadow private void refresh() {}

    @Unique
    private final Map<Long, Long> enough$messageAnimationStarts = new HashMap<>();
    @Unique
    private static final Pattern enough$stackSuffixPattern = Pattern.compile(" \\(x(\\d+)\\)$");
    @Unique

    @ModifyVariable(
            method = "addMessage(Lnet/minecraft/text/Text;Lnet/minecraft/network/message/MessageSignatureData;Lnet/minecraft/client/gui/hud/MessageIndicator;)V",
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 0
    )
    private Text enough$reserveGlobalsLogoSpace(Text message) {
        if (!Globals.chatEnabled()) return message;
        Globals.refreshVisibleAliasesFromPlayerList();
        return Globals.withLogoSpace(message);
    }

    @Inject(
            method = "addMessage(Lnet/minecraft/text/Text;Lnet/minecraft/network/message/MessageSignatureData;Lnet/minecraft/client/gui/hud/MessageIndicator;)V",
            at = @At("RETURN")
    )
    private void enough$stackDuplicateMessages(Text message, MessageSignatureData signature, MessageIndicator indicator, CallbackInfo ci) {
        if (ChatHelper.INSTANCE == null || !ChatHelper.INSTANCE.isEnabled()) return;
        if (messages.size() < 2) return;

        ChatHudLine current = messages.get(0);
        ChatHudLine previous = messages.get(1);
        if (current == null || previous == null || current.content() == null || previous.content() == null) return;

        String currentText = enough$baseStackText(current.content().getString());
        String previousText = enough$baseStackText(previous.content().getString());
        if (currentText.isBlank() || !currentText.equals(previousText)) return;

        int count = Math.max(1, enough$stackCount(previous.content().getString())) + 1;
        MutableText stacked = current.content().copy()
                .append(Text.literal(" (x" + count + ")").formatted(Formatting.GRAY));

        messages.set(0, new ChatHudLine(current.creationTick(), stacked, null, current.indicator()));
        messages.remove(1);
        refresh();
    }

    @Inject(method = "render(Lnet/minecraft/client/gui/DrawContext;Lnet/minecraft/client/font/TextRenderer;IIIZZ)V", at = @At("HEAD"), cancellable = true)
    private void enough$animatedRender(DrawContext context, TextRenderer textRenderer, int currentTick, int mouseX, int mouseY, boolean focused, boolean expandQueue, CallbackInfo ci) {
        StencilUtil.resetRenderState();

        Animations animations = Animations.active();
        if (animations == null && !Globals.chatEnabled()) {
            return;
        }

        ci.cancel();
        if (isChatHidden()) {
            StencilUtil.resetRenderState();
            return;
        }

        int visibleLineCount = getVisibleLineCount();
        int messageCount = visibleMessages.size();
        if (messageCount <= 0) {
            StencilUtil.resetRenderState();
            return;
        }

        double scale = getChatScale();
        int width = MathHelper.ceil(getWidth() / scale);
        int screenHeight = context.getScaledWindowHeight();
        int lineHeight = getLineHeight();
        int lineSpacingOffset = (int) Math.round(-8.0 * (client.options.getChatLineSpacing().getValue() + 1.0)
                + 4.0 * client.options.getChatLineSpacing().getValue());
        int bottomY = MathHelper.floor((screenHeight - 40) / scale);
        double chatOpacity = client.options.getChatOpacity().getValue() * 0.9 + 0.1;
        double backgroundOpacity = client.options.getTextBackgroundOpacity().getValue();
        int renderedLines = 0;

        context.getMatrices().pushMatrix();
        context.getMatrices().scale((float) scale, (float) scale);
        context.getMatrices().translate(4.0F, 0.0F);

        for (int lineIndex = 0; lineIndex + scrolledLines < visibleMessages.size() && lineIndex < visibleLineCount; lineIndex++) {
            int visibleIndex = lineIndex + scrolledLines;
            ChatHudLine.Visible line = visibleMessages.get(visibleIndex);
            if (line == null) continue;

            int age = currentTick - line.addedTime();
            if (age >= 200 && !focused) continue;

            double timeAlpha = focused ? 1.0 : enough$messageOpacity(age);
            int textAlpha = (int) (255.0 * timeAlpha * chatOpacity);
            int bgAlpha = (int) (255.0 * timeAlpha * backgroundOpacity);
            if (textAlpha <= 3) continue;

            renderedLines++;
            int y = bottomY - lineIndex * lineHeight;
            int textY = y + lineSpacingOffset;
            float[] messageAnimation = enough$messageAnimation(currentTick, line, focused, width);

            textAlpha = (int) (textAlpha * messageAnimation[3]);
            bgAlpha = (int) (bgAlpha * messageAnimation[3]);
            if (textAlpha <= 3) continue;

            context.getMatrices().pushMatrix();
            context.getMatrices().translate(messageAnimation[0], messageAnimation[1]);
            if (messageAnimation[2] != 1f) {
                context.getMatrices().translate(0f, textY + 4f);
                context.getMatrices().scale(messageAnimation[2], messageAnimation[2]);
                context.getMatrices().translate(0f, -(textY + 4f));
            }

            context.fill(-4, y - lineHeight, width + 8, y, bgAlpha << 24);

            MessageIndicator indicator = line.indicator();
            if (indicator != null) {
                int indicatorColor = indicator.indicatorColor() | textAlpha << 24;
                context.fill(-4, y - lineHeight, -2, y, indicatorColor);
            }

            context.drawTextWithShadow(textRenderer, line.content(), 0, textY, (textAlpha << 24) | 0xFFFFFF);
            enough$renderGlobalsChatLogo(context, textRenderer, line.content(), textY, textAlpha);
            context.getMatrices().popMatrix();
        }

        if (focused && messageCount > 0) {
            int totalHeight = messageCount * lineHeight;
            int renderedHeight = renderedLines * lineHeight;
            int scrollbarY = scrolledLines * renderedHeight / messageCount - bottomY;
            int scrollbarH = totalHeight > 0 ? renderedHeight * renderedHeight / totalHeight : 0;
            if (totalHeight != renderedHeight) {
                int alpha = scrollbarY > 0 ? 170 : 96;
                int color = hasUnreadNewMessages ? 0xCC3333 : 0x3333AA;
                int x = width + 4;
                context.fill(x, -scrollbarY, x + 2, -scrollbarY - scrollbarH, color + (alpha << 24));
                context.fill(x + 2, -scrollbarY, x + 1, -scrollbarY - scrollbarH, 0xCCCCCC + (alpha << 24));
            }
        }

        context.getMatrices().popMatrix();
        StencilUtil.resetRenderState();
    }

    @Inject(method = "render(Lnet/minecraft/client/gui/DrawContext;Lnet/minecraft/client/font/TextRenderer;IIIZZ)V", at = @At("RETURN"))
    private void enough$resetStateAfterChat(DrawContext context, TextRenderer textRenderer, int currentTick, int mouseX, int mouseY, boolean focused, boolean expandQueue, CallbackInfo ci) {
        StencilUtil.resetRenderState();
    }

    @Unique
    private static double enough$messageOpacity(int age) {
        double d = MathHelper.clamp((1.0 - (double) age / 200.0) * 10.0, 0.0, 1.0);
        return d * d;
    }

    @Unique
    private float[] enough$messageAnimation(int currentTick, ChatHudLine.Visible line, boolean focused, int width) {
        Animations animations = Animations.active();
        if (animations == null || !animations.chatMessageAnimation.get()) {
            return enough$messageAnimationValues(0f, 0f, 1f, 1f);
        }

        if (focused || scrolledLines > 0) {
            return enough$messageAnimationValues(0f, 0f, 1f, 1f);
        }

        int age = currentTick - line.addedTime();
        if (age < 0 || age > 28) {
            return enough$messageAnimationValues(0f, 0f, 1f, 1f);
        }

        long key = enough$messageKey(line);
        long now = System.currentTimeMillis();
        long startedAt = enough$messageAnimationStarts.computeIfAbsent(key, ignored -> now);
        if (enough$messageAnimationStarts.size() > 256) {
            enough$messageAnimationStarts.clear();
            enough$messageAnimationStarts.put(key, startedAt);
        }

        float raw = Math.max(0f, Math.min(1f, (now - startedAt) / 430f));
        float move = RenderUtil.easeOutCubic(raw);
        float fade = RenderUtil.easeInOutCubic(raw);
        float offsetX = (1f - move) * (-(width + 12f));
        float offsetY = 0f;
        float scale = 1f;
        float alpha = Math.max(0.05f, fade);
        return enough$messageAnimationValues(offsetX, offsetY, scale, alpha);
    }

    @Unique
    private long enough$messageKey(ChatHudLine.Visible line) {
        long added = line == null ? 0L : line.addedTime();
        int contentHash = line == null || line.content() == null ? 0 : line.content().hashCode();
        return (added << 32) ^ (contentHash & 0xFFFFFFFFL);
    }

    private double enough$toChatLineX(double x) {
        return x / getChatScale() - 4.0;
    }

    private double enough$toChatLineY(double y) {
        double scaledY = client.getWindow().getScaledHeight() - y - 40.0;
        return scaledY / (getChatScale() * getLineHeight());
    }

    @Unique
    private float[] enough$messageAnimationValues(float offsetX, float offsetY, float scale, float alpha) {
        return new float[]{offsetX, offsetY, scale, alpha};
    }

    @Unique
    private static String enough$baseStackText(String text) {
        if (text == null) return "";
        return enough$stackSuffixPattern.matcher(text).replaceFirst("");
    }

    @Unique
    private static int enough$stackCount(String text) {
        if (text == null) return 1;
        Matcher matcher = enough$stackSuffixPattern.matcher(text);
        if (!matcher.find()) return 1;
        try {
            return Integer.parseInt(matcher.group(1));
        } catch (NumberFormatException ignored) {
            return 1;
        }
    }

    @Unique
    private void enough$renderGlobalsChatLogo(DrawContext context, TextRenderer textRenderer,
                                              OrderedText content, int textY, int textAlpha) {
        if (!Globals.chatEnabled() || content == null || textAlpha <= 3) return;
        String line = enough$orderedTextToString(content);
        Globals.Match match = Globals.findEnoughUser(line);
        if (!match.found()) return;

        float beforeWidth = textRenderer.getWidth(line.substring(0, match.start()));
        float iconSize = 9.5f;
        float iconX = Math.max(0f, beforeWidth - iconSize - 1.5f);
        int color = RenderUtil.withAlpha(Globals.LOGO_COLOR, textAlpha / 255f);
        // Flush vanilla text first: the logo uses its own MTSDF atlas/shader.
        GlBridge.flushGui();
        CustomFontRenderer.drawText(context, Globals.LOGO_ICON, iconX, textY - 1.1f,
                iconSize, color, FontWeight.LOGO);
    }

    @Unique
    private static String enough$orderedTextToString(OrderedText text) {
        StringBuilder out = new StringBuilder();
        text.accept((index, style, codePoint) -> {
            out.appendCodePoint(codePoint);
            return true;
        });
        return out.toString();
    }
}
