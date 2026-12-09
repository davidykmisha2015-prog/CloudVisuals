package fun.enoughvisuals.systems.modules.modules.client;

import fun.enoughvisuals.systems.cosmetic.CosmeticSyncClient;
import fun.enoughvisuals.systems.modules.Module;
import fun.enoughvisuals.systems.modules.api.Category;
import fun.enoughvisuals.systems.modules.api.Register;
import fun.enoughvisuals.systems.modules.settings.StringSetting;

@Register(
        name = "CosmeticSync",
        id = "cosmetic_sync",
        description = "Синхронизирует 3D-косметику с другими игроками CloudVisuals",
        category = Category.CLIENT
)
public final class CosmeticSync extends Module {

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
        serverUrl.onChange((oldVal, newVal) -> {
            if (isEnabled()) CosmeticSyncClient.updateConfig(newVal, room.get());
        });
        room.onChange((oldVal, newVal) -> {
            if (isEnabled()) CosmeticSyncClient.updateConfig(serverUrl.get(), newVal);
        });
    }

    @Override
    protected void onEnable() {
        CosmeticSyncClient.start(serverUrl.get(), room.get());
    }

    @Override
    protected void onDisable() {
        CosmeticSyncClient.stop();
    }
}
