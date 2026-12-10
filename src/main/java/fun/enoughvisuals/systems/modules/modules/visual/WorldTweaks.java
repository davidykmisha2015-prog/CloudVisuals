package fun.enoughvisuals.systems.modules.modules.visual;

import fun.enoughvisuals.systems.modules.Module;
import fun.enoughvisuals.systems.modules.api.Category;
import fun.enoughvisuals.systems.modules.api.Register;
import fun.enoughvisuals.systems.modules.settings.BooleanSetting;
import fun.enoughvisuals.systems.modules.settings.ColorSetting;
import fun.enoughvisuals.systems.modules.settings.ModeSetting;
import fun.enoughvisuals.systems.modules.settings.SliderSetting;
import net.minecraft.block.enums.CameraSubmersionType;
import net.minecraft.client.render.Camera;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffects;
import org.joml.Vector4f;

@Register(
        name = "World Tweaks",
        id = "world_tweaks",
        description = "Кастомное время, погода, туман и цвет неба",
        category = Category.VISUAL
)
public class WorldTweaks extends Module {

    public static WorldTweaks INSTANCE;

    public final BooleanSetting customTime = add(new BooleanSetting("Время", "custom_time", "Фиксирует клиентское время", false));
    public final SliderSetting time = (SliderSetting) add(new SliderSetting("Час", "time", "Время суток", 12, 0, 24, 0.5, "ч"))
            .visibleWhen(customTime::get);

    public final BooleanSetting customWeather = add(new BooleanSetting("Погода", "custom_weather", "Меняет клиентскую погоду", false));
    public final ModeSetting weather = add(new ModeSetting(
            "Погода", "weather", "Клиентская погода",
            "Дождь", "Ясно", "Дождь", "Гроза"
    ));
    public final SliderSetting weatherPower = add(new SliderSetting("Сила погоды", "weather_power", "Плотность дождя или грозы", 0.85, 0, 1, 0.05));

    public final BooleanSetting customFog = add(new BooleanSetting("Туман", "custom_fog", "Меняет цвет и дальность тумана", true));
    public final ColorSetting fogColor = (ColorSetting) add(new ColorSetting("Цвет тумана", "fog_color", "Цвет тумана мира", 0xFF521057))
            .visibleWhen(customFog::get);
    public final SliderSetting fogDistance = (SliderSetting) add(new SliderSetting("Дальность тумана", "fog_distance", "Дистанция тумана", 75, 10, 250, 5))
            .visibleWhen(customFog::get);
    public final SliderSetting fogDensity = (SliderSetting) add(new SliderSetting("Плотность тумана", "fog_density", "Плотность тумана", 0.5, 0.0, 1.0, 0.01))
            .visibleWhen(customFog::get);
    public final BooleanSetting affectSky = (BooleanSetting) add(new BooleanSetting("Туман на небе", "affect_sky", "Применять кастомный туман к небесной сфере", true))
            .visibleWhen(customFog::get);

    public final BooleanSetting customSkyColor = add(new BooleanSetting("Цвет неба", "custom_sky_color", "Меняет цвет неба отдельно от тумана", true));
    public final ColorSetting skyColor = (ColorSetting) add(new ColorSetting("Цвет неба", "sky_color", "Отдельный цвет неба", 0xFF521057))
            .visibleWhen(customSkyColor::get);

    // Zero-allocation cached render uniforms (updated only on setting change)
    private final Vector4f cachedFogColor = new Vector4f();
    private final Vector4f cachedSkyColor = new Vector4f();
    private int cachedSkyColorArgb = 0xFF521057;
    private long cachedTimeOfDay = 6000L;
    private float cachedFogEnd = 75f;
    private float cachedFogStart = 37.5f;
    private float cachedRainGradient = -1f;
    private float cachedThunderGradient = -1f;
    private boolean cachedCancelWeather;

    public WorldTweaks() {
        INSTANCE = this;
        weather.visibleWhen(customWeather::get);
        weatherPower.visibleWhen(() -> customWeather.get() && !weather.is("Ясно"));

        time.onChange((o, n) -> refreshCachedValues());
        weather.onChange((o, n) -> refreshCachedValues());
        weatherPower.onChange((o, n) -> refreshCachedValues());
        fogColor.onChange((o, n) -> refreshCachedValues());
        fogDistance.onChange((o, n) -> refreshCachedValues());
        fogDensity.onChange((o, n) -> refreshCachedValues());
        skyColor.onChange((o, n) -> refreshCachedValues());
        refreshCachedValues();
    }

    private void refreshCachedValues() {
        cachedTimeOfDay = Math.floorMod(Math.round((time.get() - 6.0) * 1000.0), 24000L);
        cachedFogEnd = Math.max(1.0f, fogDistance.get().floatValue());
        cachedFogStart = cachedFogEnd * (1.0f - fogDensity.get().floatValue());

        int fc = fogColor.get();
        cachedFogColor.set(((fc >> 16) & 0xFF) / 255f, ((fc >> 8) & 0xFF) / 255f, (fc & 0xFF) / 255f, 1f);

        int sc = skyColor.get();
        cachedSkyColorArgb = 0xFF000000 | (sc & 0x00FFFFFF);
        cachedSkyColor.set(((sc >> 16) & 0xFF) / 255f, ((sc >> 8) & 0xFF) / 255f, (sc & 0xFF) / 255f, 1f);

        boolean clear = weather.is("Ясно");
        boolean rain = weather.is("Дождь");
        boolean thunder = weather.is("Гроза");
        float power = weatherPower.get().floatValue();
        cachedCancelWeather = clear;
        cachedRainGradient = clear ? 0f : (rain || thunder ? power : -1f);
        cachedThunderGradient = thunder ? power : (clear || rain ? 0f : -1f);
    }

    public static WorldTweaks active() {
        return INSTANCE != null && INSTANCE.isEnabled() ? INSTANCE : null;
    }

    public boolean overridesWeather() {
        return customWeather.get();
    }

    public boolean shouldCancelWeatherRender() {
        return cachedCancelWeather;
    }

    public boolean shouldRain() {
        return weather.is("Дождь") || weather.is("Гроза");
    }

    public float rainGradient() {
        return cachedRainGradient;
    }

    public float thunderGradient() {
        return cachedThunderGradient;
    }

    public long timeOfDay() {
        return cachedTimeOfDay;
    }

    public boolean overridesTime() {
        return customTime.get();
    }

    public boolean shouldApplyFog(Camera camera) {
        if (!customFog.get() || camera == null) return false;

        if (camera.getSubmersionType() != CameraSubmersionType.NONE) {
            return false;
        }

        if (camera.getFocusedEntity() instanceof LivingEntity living) {
            if (living.hasStatusEffect(StatusEffects.BLINDNESS)
                    || living.hasStatusEffect(StatusEffects.DARKNESS)) {
                return false;
            }
        }

        return true;
    }

    public float fogEnd() {
        return cachedFogEnd;
    }

    public float fogStart() {
        return cachedFogStart;
    }

    public boolean affectsSkyFog() {
        return affectSky.get();
    }

    public Vector4f fogColorVector() {
        return new Vector4f(cachedFogColor);
    }

    public int skyColorArgb() {
        return cachedSkyColorArgb;
    }

    public Vector4f skyColorVector() {
        return new Vector4f(cachedSkyColor);
    }

    public boolean overridesSkyColor() {
        return customSkyColor.get();
    }
}
