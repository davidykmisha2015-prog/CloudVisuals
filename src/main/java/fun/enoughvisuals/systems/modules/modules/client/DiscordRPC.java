package fun.enoughvisuals.systems.modules.modules.client;

import fun.enoughvisuals.Info;
import fun.enoughvisuals.systems.modules.Module;
import fun.enoughvisuals.systems.modules.api.Category;
import fun.enoughvisuals.systems.modules.api.Register;
import fun.enoughvisuals.systems.modules.modules.utils.NameProtect;
import fun.enoughvisuals.systems.modules.settings.BooleanSetting;
import fun.enoughvisuals.systems.modules.settings.StringSetting;
import fun.enoughvisuals.systems.network.DiscordPresenceService;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ServerInfo;

@Register(
        name = "Discord RPC",
        id = "discord_rpc",
        description = "Отображает статус игры в Discord",
        category = Category.CLIENT,
        enabledByDefault = true
)
public final class DiscordRPC extends Module {

    public static final long DEFAULT_APP_ID = 1526949056717258823L;

    public static DiscordRPC INSTANCE;

    public final BooleanSetting showServer = add(new BooleanSetting(
            "Показывать сервер", "show_server", "Показывать текущий сервер или мир", true
    ));
    public final BooleanSetting showUsername = add(new BooleanSetting(
            "Показывать ник", "show_username", "Показывать игровой ник в статусе", false
    ));
    public final BooleanSetting showTimer = add(new BooleanSetting(
            "Таймер сессии", "show_timer", "Показывать время игры", true
    ));
    public final StringSetting customDetails = add(new StringSetting(
            "1 строка", "custom_details", "Свой текст верхней строки (пусто = авто)",
            "", 120, "Авто"
    ));
    public final StringSetting customState = add(new StringSetting(
            "2 строка", "custom_state", "Свой текст нижней строки (пусто = авто)",
            "", 120, "Авто"
    ));
    public final StringSetting customAppId = add(new StringSetting(
            "App ID", "custom_app_id", "Свой Discord Application ID (пусто = стандартный)",
            "", 24, "По умолчанию", StringSetting.InputMode.DIGITS
    ));
    public final StringSetting largeImageKey = add(new StringSetting(
            "Иконка (ключ)", "large_image_key", "Ключ большой картинки из Discord Portal",
            "", 64, "icon"
    ));
    public final StringSetting largeImageText = add(new StringSetting(
            "Подпись иконки", "large_image_text", "Текст при наведении на иконку",
            "", 120, "CloudVisuals 1.21.11"
    ));

    private volatile String cachedServerLabel = "В главном меню";
    private volatile String cachedUsername = "";
    private volatile boolean cachedInWorld = false;

    public DiscordRPC() {
        INSTANCE = this;
        enableSilent();
    }

    public static DiscordRPC getInstance() {
        return INSTANCE;
    }

    @Override
    protected void onEnable() {
        refreshGameState();
        DiscordPresenceService.getInstance().requestRefresh();
    }

    @Override
    protected void onDisable() {
        DiscordPresenceService.getInstance().requestRefresh();
    }

    @Override
    public void onTick() {
        refreshGameState();
    }

    public void refreshGameState() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null) return;

        boolean inWorld = client.world != null && client.player != null;
        cachedInWorld = inWorld;

        if (!inWorld) {
            cachedServerLabel = "В главном меню";
        } else if (client.isInSingleplayer()) {
            cachedServerLabel = "Одиночная игра";
        } else {
            ServerInfo entry = client.getCurrentServerEntry();
            String addr = entry != null && entry.address != null && !entry.address.isBlank()
                    ? entry.address.trim()
                    : "Мультиплеер";
            cachedServerLabel = "Играет на " + addr;
        }

        String rawName = "";
        if (client.player != null && client.player.getName() != null) {
            rawName = client.player.getName().getString();
        } else if (client.getSession() != null && client.getSession().getUsername() != null) {
            rawName = client.getSession().getUsername();
        }
        cachedUsername = NameProtect.protect(rawName);
    }

    public DiscordPresenceService.PresenceSnapshot snapshot() {
        if (!isEnabled()) {
            return DiscordPresenceService.PresenceSnapshot.DISABLED;
        }

        long appId = resolveAppId();
        String details = customDetails.get().trim();
        if (details.isEmpty()) {
            details = showServer.get() ? cachedServerLabel : ("Minecraft 1.21.11 · Build " + Info.VERSION);
        }

        String state = customState.get().trim();
        if (state.isEmpty()) {
            if (showUsername.get() && cachedUsername != null && !cachedUsername.isBlank()) {
                state = "Ник: " + cachedUsername + " · 1.21.11";
            } else {
                state = "CloudVisuals " + Info.VERSION + " · MC 1.21.11";
            }
        }

        String imgKey = largeImageKey.get().trim();
        if (imgKey.isEmpty()) imgKey = "icon";

        String imgText = largeImageText.get().trim();
        if (imgText.isEmpty()) imgText = "CloudVisuals " + Info.VERSION + " (1.21.11)";

        return new DiscordPresenceService.PresenceSnapshot(
                true,
                appId,
                clampLength(details, 128),
                clampLength(state, 128),
                imgKey,
                clampLength(imgText, 128),
                showTimer.get(),
                false
        );
    }

    private long resolveAppId() {
        String raw = customAppId.get().trim();
        if (raw.isEmpty()) return DEFAULT_APP_ID;
        try {
            long parsed = Long.parseUnsignedLong(raw);
            return parsed > 0L ? parsed : DEFAULT_APP_ID;
        } catch (NumberFormatException ignored) {
            return DEFAULT_APP_ID;
        }
    }

    private static String clampLength(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max);
    }
}
