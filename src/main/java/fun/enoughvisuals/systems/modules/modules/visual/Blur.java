package fun.enoughvisuals.systems.modules.modules.visual;

import fun.enoughvisuals.systems.modules.Module;
import fun.enoughvisuals.systems.modules.api.Category;
import fun.enoughvisuals.systems.modules.api.Register;
import fun.enoughvisuals.systems.modules.settings.BooleanSetting;
import fun.enoughvisuals.systems.modules.settings.SliderSetting;

@Register(name = "Blur", id = "blur", description = "Размывает фон при открытии меню", category = Category.VISUAL)
public final class Blur extends Module {

    private static Blur INSTANCE;

    public final SliderSetting strength = add(new SliderSetting(
            "Сила",
            "strength",
            "Сила размытия фона",
            3.5, 1.0, 8.0, 0.5
    ));
    public final SliderSetting dim = add(new SliderSetting(
            "Затемнение",
            "dim",
            "Степень затемнения фона за меню",
            0.25, 0.0, 0.80, 0.05
    ));
    public final BooleanSetting allMenus = add(new BooleanSetting(
            "Во всех меню",
            "all_menus",
            "Размывать фон не только в ClickGUI, но и в меню игры и инвентаре",
            true
    ));

    public Blur() {
        INSTANCE = this;
    }

    public static Blur active() {
        return INSTANCE != null && INSTANCE.isEnabled() ? INSTANCE : null;
    }

    public static boolean isActiveForClickGui() {
        return active() != null;
    }

    public static boolean isActiveForGameMenus() {
        Blur mod = active();
        return mod != null && mod.allMenus.get();
    }

    public static float blurStrength() {
        Blur mod = active();
        return mod != null ? mod.strength.get().floatValue() : 1.25f;
    }

    public static float dimAlpha() {
        Blur mod = active();
        return mod != null ? mod.dim.get().floatValue() : 0.12f;
    }
}
