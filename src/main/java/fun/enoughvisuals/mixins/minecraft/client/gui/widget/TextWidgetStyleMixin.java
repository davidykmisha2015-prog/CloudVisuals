package fun.enoughvisuals.mixins.minecraft.client.gui.widget;

import fun.enoughvisuals.ui.screen.VanillaScreenStyle;
import fun.enoughvisuals.utils.font.CustomFontRenderer;
import fun.enoughvisuals.utils.font.CustomFontRenderer.FontWeight;
import fun.enoughvisuals.utils.render.RenderUtil;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.AbstractTextWidget;
import net.minecraft.client.gui.widget.TextWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractTextWidget.class)
public abstract class TextWidgetStyleMixin {

    @Inject(method = "renderWidget", at = @At("HEAD"), cancellable = true)
    private void enoughvisuals$renderCustomText(DrawContext context, int mouseX, int mouseY,
                                                 float delta, CallbackInfo ci) {
        if (!((Object) this instanceof TextWidget widget)) return;
        if (!VanillaScreenStyle.shouldStyle()) return;
        float size = 7.15f;
        String text = CustomFontRenderer.trimToWidth(widget.getMessage().getString(),
                Math.max(1f, widget.getWidth()), size, FontWeight.SEMIBOLD);
        float x = widget.getX();
        float reveal = VanillaScreenStyle.appearance();
        float y = widget.getY() + (widget.getHeight()
                - CustomFontRenderer.getTextHeight(size, FontWeight.SEMIBOLD)) * 0.5f - 0.2f;
        CustomFontRenderer.drawText(context, text, x, y, size,
                RenderUtil.withAlpha(0xFFF7F4FC, 0.98f * reveal), FontWeight.SEMIBOLD);
        ci.cancel();
    }
}
