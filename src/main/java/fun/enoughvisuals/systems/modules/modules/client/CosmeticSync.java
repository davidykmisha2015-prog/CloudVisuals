package fun.enoughvisuals.systems.modules.modules.client;

import fun.enoughvisuals.systems.cosmetic.CosmeticSyncClient;
import fun.enoughvisuals.systems.modules.Module;
import fun.enoughvisuals.systems.modules.api.Category;
import fun.enoughvisuals.systems.modules.api.Register;
import fun.enoughvisuals.systems.modules.settings.ModeSetting;
import fun.enoughvisuals.systems.modules.settings.StringSetting;

@Register(
        name = "CosmeticSync",
        id = "cosmetic_sync",
        description = "Синхронизирует 3D-косметику с другими игроками AzureClient",
        category = Category.CLIENT,
        enabledByDefault = true
)
public final class CosmeticSync extends Module {

    public final ModeSetting mode = add(new ModeSetting(
            "Режим",
            "mode",
            "Способ синхронизации: GitHub JSON (с SHA-256 хешами) или HTTP сервер",
            "GitHub",
            "GitHub", "HTTP Server"
    ));

    public final StringSetting githubUrl = add(new StringSetting(
            "GitHub JSON",
            "github_url",
            "Raw-ссылка на cosmetics/players.json в репозитории GitHub",
            CosmeticSyncClient.DEFAULT_GITHUB_URL,
            256,
            CosmeticSyncClient.DEFAULT_GITHUB_URL
    ));

    public final StringSetting serverUrl = add(new StringSetting(
            "Сервер",
            "server_url",
            "Адрес сервера синхронизации косметики",
            "http://127.0.0.1:8765",
            128,
            "http://127.0.0.1:8765"
    ));

    public final StringSetting room = add(new StringSetting(
            "Комната",
            "room",
            "Общая комната синхронизации (одинаковая у всех друзей)",
            "global",
            32,
            "global"
    ));

    public CosmeticSync() {
        githubUrl.visibleWhen(() -> mode.is("GitHub"));
        serverUrl.visibleWhen(() -> mode.is("HTTP Server"));
        room.visibleWhen(() -> mode.is("HTTP Server"));

        mode.onChange((oldVal, newVal) -> pushConfig());
        githubUrl.onChange((oldVal, newVal) -> pushConfig());
        serverUrl.onChange((oldVal, newVal) -> pushConfig());
        room.onChange((oldVal, newVal) -> pushConfig());
    }

    private void pushConfig() {
        if (isEnabled()) {
            CosmeticSyncClient.updateConfig(
                    CosmeticSyncClient.Mode.fromSetting(mode.get()),
                    githubUrl.get(),
                    serverUrl.get(),
                    room.get()
            );
        }
    }

    @Override
    protected void onEnable() {
        CosmeticSyncClient.start(
                CosmeticSyncClient.Mode.fromSetting(mode.get()),
                githubUrl.get(),
                serverUrl.get(),
                room.get()
        );
    }

    @Override
    protected void onDisable() {
        CosmeticSyncClient.stop();
    }
}
