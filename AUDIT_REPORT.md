# CloudVisuals (`enoughvisuals-1.21`) — Звіт аудиту безпеки, мережі, міксинів та стабільності

> **Режим аудиту:** Лише читання (жоден файл коду чи конфігурації не змінювався).  
> **Область перевірки:** `src/main/java/fun/enoughvisuals/**`, `src/main/java/dev/redstones/**`, `src/main/java/fun/wounsee/cosmetic/**` (виключено зі збірки в `build.gradle:68`), `src/main/resources/**`, `tools/cosmetic_sync_server.py`, `build.gradle`, `settings.gradle`, `gradle.properties`, `native/**`, `libs/**`.  
> **Дата аудиту:** 2026-12-09.

---

## 1. Вихідна мережа та призначення пакетів / трафіку

### 1.1. Активний вихідний HTTP / IPC трафік (компілюється у JAR)

| Файл:Рядок | Клас / Метод | Призначення (URL / хост / сокет) | Потік виконання | Таймаути | Обробка помилок |
|---|---|---|---|---|---|
| `src/main/java/fun/enoughvisuals/ui/mainmenu/MenuBackgroundManager.java:52-55,92,114-116` | `MenuBackgroundManager.download()` | `https://raw.githubusercontent.com/Wounsee/storage/main/backgrounds/<id>.png` (статичний GitHub-репозиторій стороннього/попереднього автора `Wounsee`) | Асинхронно (`CompletableFuture.runAsync`, ForkJoin commonPool) | Connect: `10s`; Request: `45s`; ліміт розміру `12 MB` | `try/catch (Exception)`, чистить `.part`, виставляє `error` у UI. Перенаправлення `Redirect.NORMAL` увімкнено. |
| `src/main/java/fun/enoughvisuals/ui/mainmenu/MenuBackgroundPreviewCache.java:30-33,48,59-62` | `MenuBackgroundPreviewCache.load()` | `https://wsrv.nl/?w=360&h=203&fit=cover&output=png&q=78&url=<URLEncoded(entry.url())>` — **сторонній image-proxy** `wsrv.nl` | Асинхронно (`CompletableFuture.runAsync`) | Connect: `8s`; Request: `20s`; ліміт `512 KB` | `catch (Exception ignored)` з retry через `15s`. **Баг:** при не-2xx статусі або порожньому/завеликому тілі (`L63-64`) робить `return` без видалення з `REQUESTED`, блокуючи повторні спроби до перезапуску. |
| `src/main/java/fun/enoughvisuals/utils/system/ClientLanguage.java:48,57-64,373,411-421` | `ClientLanguage.translateBatch()` | `https://translate.googleapis.com/translate_a/single` (неофіційний endpoint Google Translate `client=gtx`, POST `application/x-www-form-urlencoded`, лише при виборі не-вбудованої мови) | Асинхронно (окремий daemon-потік `EnoughVisuals-GoogleTranslate`) | Connect: `6s`; Request: `30s` | `try/catch (Exception)` у `generateMachineLanguage()` (`L401-407`), лог `LOGGER.warn`, збереження `lastError`. |
| `src/main/java/fun/enoughvisuals/systems/events/EventFeedService.java:47-48,65-68,345-366,509-514` | `EventFeedService.refreshHolyWorld()` | `https://api.holyworld.me/v1/servers` та `https://api.holyworld.me/v1/events` (опитування кожні `12s`, лише коли клієнт на сервері HolyWorld) | Асинхронно (`http.sendAsync`, `CompletableFuture.thenCombine`) | Connect: `5s`; Request: `8s` | `.whenComplete(...)`, скидає `holyRequestActive`, логує на `DEBUG`, зберігає попередні дані. |
| `src/main/java/fun/enoughvisuals/systems/network/LauncherNetworkClient.java:17` + `src/main/java/fun/enoughvisuals/systems/events/EventFeedService.java:262-286` | `EventFeedService.ensureFuntimeStarted()` -> `FunTimeEventsAPI` (JiJ SDK `com.github.Rizzener:FunTimeEventsSDK:v1.0.5`) | `https://api.funtimeevents.net` (WebSocket вимкнено через `.disableWebSocket()` на `L274`; працює лише на `*.funtime.su` за наявності локального ключа `sk-fte-...`) | Асинхронний старт (`CompletableFuture.runAsync`); **УВАГА:** `refreshFuntimeSnapshot()` (`L120,289-296`) викликається на **головному клієнтському тік-потоці** кожні 10 тіків — залежить від кешування всередині SDK | Контролюється всередині сторонньої SDK | `try/catch (Throwable)` у обох методах, fallback на парсинг чату FunTime. |
| `src/main/java/fun/enoughvisuals/systems/cosmetic/CosmeticSyncClient.java:44-58,74,171-186,200-208` + `CosmeticSync.java:21-23` | `CosmeticSyncClient.syncOnce()` / `sendLeave()` | Динамічний користувацький URL (`serverUrl`, за замовчуванням `http://127.0.0.1:8765`, POST `/sync` кожні `3s` та POST `/leave` при вимкненні). Вимкнено за замовчуванням (`opt-in`). Передає JSON `{room, uuid, name, hat, wings, pet}` відкритим HTTP, якщо не вказано `https://`. | Асинхронно (daemon `CloudVisuals-CosmeticSync`) | Connect: `3s`; `/sync` request: `3s`; `/leave` request: `2s` | `try/catch (Exception)` (`L184,207`), статус `"Unreachable"` або `"HTTP <code>"`. |
| `src/main/java/fun/enoughvisuals/systems/network/DiscordPresenceService.java:45-49,176-224,245-306` | `DiscordPresenceService` (`DiscordPipe`) | Локальний IPC Discord: Windows named pipes `\\.\pipe\discord-ipc-[0..9]` (`RandomAccessFile`) або Linux/macOS Unix domain sockets `discord-ipc-[0..9]` (`SocketChannel.open(StandardProtocolFamily.UNIX)`) у `XDG_RUNTIME_DIR` (+ Flatpak/Snap/Vesktop/Equibop), `TMPDIR`, `TMP`, `TEMP`, `/tmp`. Передає `client_id` (дефолт `1526949056717258823`), PID процесу, статус/IP сервера/нік (з `NameProtect`). | Асинхронно (daemon `EnoughVisuals-DiscordRPC`, інтервал `4s`) | **Немає read/write таймаутів** на блокуючому `SocketChannel` / `RandomAccessFile`! | `try/catch (Throwable)` (`L122-127`), закриває канал. Але завислий Discord IPC може заблокувати потік назавжди в `readFully()`. |

### 1.2. Серверний інструмент у репозиторії (`tools/`)

- **`tools/cosmetic_sync_server.py:39-144`** (`ThreadingHTTPServer`):
  - Слухає HTTP на `--host 0.0.0.0` (усі мережеві інтерфейси за замовчуванням!), `--port 8765`.
  - Ендпоінти: `GET /`, `GET /health`, `POST /sync`, `POST /leave`.
  - **Безпека та ресурси:** немає TLS, немає автентифікації (будь-хто може підмінити `uuid`/`name`), немає rate-limit, немає обмеження на кількість кімнат/гравців у `ROOMS` (`L22,106-108` -> потенційний DoS / вичерпання пам'яті), немає `socket` timeout на `self.rfile.read(length)` (`L48` -> slowloris може тримати потоки відкритими). Обмеження тіла запиту є (`16384` байт, `L46`).

### 1.3. Ігрові Minecraft-пакети та автоматичні чат-команди (клієнт → сервер)

- **`src/main/java/fun/enoughvisuals/systems/modules/modules/utils/ItemSwap.java:124`**: напряму відправляє пакет `PlayerActionC2SPacket` через `mc.player.networkHandler.sendPacket(...)` (головний потік).
- **Автоматичні / біндові чат-команди та повідомлення** (`sendChatCommand` / `sendChatMessage`):
  - `FuntimeEventSystem.java:60` — автоматично надсилає `/event delay` на FunTime.
  - `EventFeedService.java:250` — надсилає команду переходу на анархію при кліку в UI.
  - `AutoAccept.java:107,139` — автоматично надсилає `/tpaccept` (або кастомну команду) при отриманні повідомлення в чаті.
  - `AutoNear.java:39` — надсилає `/near max`.
  - `AutoRespawn.java:29` — надсилає користувацьку команду після респавну.
  - `FastSearch.java:40` — `/ah search <name>`.
  - `Macros.java:80,82`, `SendCord.java:52,57,68`, `SpecBind.java:22`, `ClientActionUtil.java:52` — бінди команд/повідомлень.
- **`src/main/java/fun/enoughvisuals/utils/player/ServerUtil.java:53-54`**: лише читає адресу поточного сервера через `handler.getConnection().getAddress()` (`InetSocketAddress`), нікуди не шле.

### 1.4. Залежності збірки та нескомпільований код із мережевими можливостями

- **`build.gradle:48-49,56-59`**:
  - `com.github.Rizzener:FunTimeEventsSDK:v1.0.5` — підтягується з JitPack і вшивається в JAR (`include`).
  - `com.github.CrashSystemZ:jDRPC:v1.0.0` — підтягується з JitPack і **вшивається в JAR (`include`), хоча ніде в коді не імпортується** (замінено власним `DiscordPresenceService`).
  - `build.gradle:127`: у `MANIFEST.MF` лишився атрибут `"java-cef-commit": "eaeb3d4370aa3526ee237ad1981ad59af3de4dd1"` від старого MCEF (самого `libs/mcef.jar` у залежностях немає).
- **`src/main/java/fun/wounsee/cosmetic/**` (ВИКЛЮЧЕНО зі збірки в `build.gradle:68`)**:
  - У вихідному дереві `src/` досі лежить повний форк Figura (`fun.wounsee.cosmetic`), який містить `WebSocket` (`FiguraWebSocketAdapter.java:58` — `wss://<backend>/ws`), `HttpAPI.java:32`, `NetworkStuff.java`, `AuthHandler.java`, а також Lua API довільних HTTP-запитів (`lua/api/net/HttpRequestsAPI.java:36,257,287`). **Не компілюється в основний JAR** завдяки `sourceSets.main.java.exclude "fun/wounsee/cosmetic/**"`, але присутній у репозиторії (а поруч лежить окремий підпроєкт `cosmetic-build/`).
- **Телеметрія / kill-switch / автооновлення:**
  - `RemoteConfig.java:12-61` є повністю локальною заглушкою (нуль мережевих викликів). Жодних викликів на `enoughvisuals.fun`, перевірок оновлень або телеметрії в скомпільованому коді не знайдено.

---

## 2. Файлова система, виконання процесів та нативний / системний доступ

### 2.1. Доступ до файлової системи

#### У межах папок мода (`<gameDir>/enoughvisuals`, `<gameDir>/cloudvisuals`, `<configDir>/enoughvisuals`)
- `ConfigSystem.java:85-86,187-196,464-556,706-720`: читання/атомарний запис/видалення конфігів та `.bak`/`.part` у `<runDir>/enoughvisuals/configs/`. Ім'я конфігу санітизується в `normalizeName()` (`L681-699`: вирізає `/\:*?"<>|`, провідні/кінцеві крапки, обрізає до 64 символів) — path traversal захищений.
- `ClientLanguage.java:293-308,455-507`: кеш перекладів і `language.json` у `<runDir>/enoughvisuals/translations/` та `<runDir>/enoughvisuals/language.json`.
- `MenuBackgroundManager.java:94-134,158-181`: фони та `selection.properties` у `<runDir>/enoughvisuals/backgrounds/`.
- `MenuBackgroundPreviewCache.java:53-67`: мініатюри фонів у `<runDir>/enoughvisuals/backgrounds/previews/`.
- `EnoughCore.java:250-265`: маркер `<runDir>/enoughvisuals/display-defaults-v1.done`.
- `FriendRepo.java:227-292`: список друзів `<runDir>/enoughvisuals/friends.txt`.
- `GpsSystem.java:72-94`: мітки `<runDir>/enoughvisuals/gps.json`.
- `CosmeticCatalog.java:107-132,210-244,302-348`: користувацькі 3D-моделі у `<runDir>/cloudvisuals/cosmetics/{hats,wings,pets}/` та стан у `<runDir>/cloudvisuals/cosmetics.json`.
- `AccountRepository.java:25-27,109-127`: локальні оффлайн-акаунти у `<configDir>/enoughvisuals/accounts.json` (зберігає лише `name`, `uuid`, `createdAt` — без паролів і токенів доступу).
- `InventoryLayoutManager.java:34,499-520`: пресети інвентарю у `<configDir>/enoughvisuals/inventory_layouts.json`.
- `MediaSessionSupport.java:68-69,91,118,170-173`: crash-sentinel файл `<configDir>/enoughvisuals/nowplaying-native.crash`.
- Відкриття директорій у файловому менеджері ОС через `Util.getOperatingSystem().open(...)`: `CfgCommand.java:105`, `ConfigsScreen.java:211`, `IntegratedToolPage.java:981`, `CosmeticsToolPage.java:310`.

#### Шляхи та файли ПОЗА власною папкою конфігів/кешу мода (ПІДВИЩЕНА УВАГА)
1. **`src/main/java/fun/enoughvisuals/systems/network/HwidUtil.java:67-70,114-122`** *(скомпільований, але наразі мертвий/невикликаний клас)*:
   - Читає системні ідентифікатори Linux **`/etc/machine-id`** (`L67`) та **`/var/lib/dbus/machine-id`** (`L69`).
   - Як fallback створює директорію та пише файл **`~/.enoughvisuals/hwid`** у домашній директорії користувача (`user.home`, `L114-122`) — поза директорією Minecraft!
2. **`src/main/java/fun/enoughvisuals/systems/network/LauncherNetworkClient.java:52-58`**:
   - Читає файл **`<gameDir>/enoughvisuals-dev.properties`** у корені ігрової директорії для витягування `funtime.events.api-key`.
3. **`src/main/java/fun/enoughvisuals/EnoughCore.java:256-263`**:
   - При першому запуску **примусово перезаписує `options.txt` Minecraft** (`guiScale=2`, `fullscreen=true`, викликає `toggleFullscreen()` та `client.options.write()`).
4. **`src/main/java/dev/redstones/mediaplayerinfo/impl/win/WindowsMediaPlayerInfo.java:23-39`**:
   - Створює тимчасову директорію в системному temp (`Files.createTempDirectory("mediaplayerinfo-")`), розпаковує туди `MediaPlayerInfo.dll` з ресурсів JAR і намагається видалити її (на Windows видалення завантаженої DLL провалюється, тому спрацьовує `deleteOnExit()`, що часто залишає файли в `%TEMP%`).
5. **`src/main/java/fun/enoughvisuals/utils/system/MediaSessionSupport.java:154-158`**:
   - Перевіряє наявність системного файлу **`%SystemRoot%\System32\Windows.Media.MediaControl.dll`** (`C:\Windows\System32`).
6. **`src/main/java/fun/enoughvisuals/systems/network/DiscordPresenceService.java:248-252,266,284-303`**:
   - Звертається до системних шляхів `\\.\pipe\discord-ipc-*` (Windows) та `XDG_RUNTIME_DIR`, `TMPDIR`, `TMP`, `TEMP`, `/tmp` (Unix).

### 2.2. Запуск зовнішніх процесів (`ProcessBuilder` / `Runtime.exec`)

- **`src/main/java/fun/enoughvisuals/systems/network/HwidUtil.java:80-84,101-104,148-160`**:
  - **Windows (`L80-84`):** запускає `reg query HKLM\SOFTWARE\Microsoft\Cryptography /v MachineGuid`.
  - **macOS (`L101-104`):** запускає `/bin/sh -c "ioreg -rd1 -c IOPlatformExpertDevice | awk -F'\"' '/IOPlatformUUID/{print $4}'"`.
  - **Статус:** наразі жоден інший клас у `src/` не викликає `HwidUtil.get()`, але клас **компілюється і потрапляє в релізний JAR**. Крім того, `process.waitFor()` (`L159`) не має таймауту.
- Інших викликів `ProcessBuilder` або `Runtime.getRuntime().exec` у скомпільованому коді немає.

### 2.3. Нативні бібліотеки, JNI та JNA

1. **`src/main/resources/mediaplayerinfo/natives/win/MediaPlayerInfo.dll` + `src/main/java/dev/redstones/mediaplayerinfo/impl/win/WindowsMediaPlayerInfo.java:19,25-31` + `WindowsMediaSession.java:36-57`**:
   - **Непрозорий скомпільований PE-бінарник (Windows DLL)** (Java-обгортка декомпільована через CFR 0.152 — `WindowsMediaPlayerInfo.java:2`).
   - Викликає **`System.load(dllFile.toAbsolutePath().toString())`** (`L31`) у `static`-блоці на Windows, надаючи 9 `native`-методів JNI (читання та керування системними медіасесіями: `getMediaSessions`, `play`, `pause`, `playPause`, `stop`, `next`, `previous`, `swapCycle`, `getCycleType`).
   - Відомий ризик нативного крашу JVM (`EXCEPTION_UNCAUGHT_CXX_EXCEPTION` на обрізаних збірках Windows), пом'якшений `MediaSessionSupport.java`.
2. **`src/main/resources/natives/windows-x86_64/enough_cef_audio.dll`** (вихідник у `native/cef-audio/cef_audio_bridge.cpp`):
   - **Мертвий бінарник DLL**, який досі пакується у фінальний JAR через `processResources` (`build.gradle:72-75`), хоча жоден Java-клас його не завантажує.
3. **`src/main/java/fun/enoughvisuals/utils/system/TitleBarHelper.java:3-6,36-41,50`**:
   - Використовує JNA `Native.load("dwmapi", DwmApi.class)` для виклику Win32 `DwmSetWindowAttribute` (темний заголовок вікна на Windows).
4. **`src/main/java/fun/enoughvisuals/utils/system/WindowsRuntimeProbe.java:32-34`**:
   - Використовує JNA `Advapi32Util.registryKeyExists(WinReg.HKEY_LOCAL_MACHINE, "SOFTWARE\\Microsoft\\WindowsRuntime\\ActivatableClassId\\Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager")` (лише читання одного ключа реєстру Windows).

### 2.4. Рефлексія, криптографія та збір системних даних

- **Рефлексія:**
  - **`src/main/java/fun/enoughvisuals/EnoughCore.java:353-357`**: `CustomFontRenderer.class.getDeclaredMethod("init", int.class)` + `fallback.setAccessible(true)` + `fallback.invoke(null, 0)` (застарілий fallback при `NoSuchMethodError`).
  - `Class.forName`, `MethodHandles`, `sun.misc.Unsafe` у скомпільованому коді **відсутні**.
- **Підміна сесії Minecraft через Mixin Accessor:**
  - **`src/main/java/fun/enoughvisuals/systems/accounts/AccountSessionManager.java:74-78`** + **`MinecraftClientAccessor.java:16-21`**: використовує `@Mutable @Accessor("session")` і `@Mutable @Accessor("profileKeys")` для локального перемикання на оффлайн-акаунти (`Session` з порожнім accessToken `""` та `ProfileKeys.MISSING`).
- **Жорстко зашитий ключ шифрування:**
  - **`src/main/java/fun/enoughvisuals/systems/config/ConfigSystem.java:741-768`**: `portableKey()` генерує детермінований AES-256-GCM ключ із константних рядків (`"EV" + 0x2A + "portable-config" + 0x71 + "enough.visuals"`) для розшифровки старих конфігів (лише обфускація, не криптографічний захист).
- **Збір системної інформації / змінних оточення:**
  - `HwidUtil.java:52,58,126,187,196`: `os.name`, `os.arch`, `user.name`, `user.home`, MachineGuid / `/etc/machine-id` / `IOPlatformUUID` (не викликається).
  - `LauncherNetworkClient.java:32-33`: читає env `ENOUGHVISUALS_FUNTIME_EVENTS_API_KEY` та системну властивість `enoughvisuals.funtimeEvents.apiKey`.
  - `DiscordPresenceService.java:241,284-296,366`: `os.name`, `XDG_RUNTIME_DIR`, `TMPDIR`, `TMP`, `TEMP`, `ProcessHandle.current().pid()`.
  - `MediaSessionSupport.java:109,113,154`: `enough.nowplaying.disabled`, `os.name`, `SystemRoot`.
  - `TitleBarHelper.java:26`, `MediaPlayerInfo.java:17`: `os.name`.

---

## 3. Міксини, хуки та нутрощі Minecraft / Fabric

### 3.1. Звірка `enoughvisuals.mixins.json` із `src/`

- Конфіг: `src/main/resources/enoughvisuals.mixins.json` (`required: true`, `defaultRequire: 1`, `overwrites.requireAnnotations: true`).
- Задекларовано в `enoughvisuals.mixins.json`: **59** міксинів (усі 59 існують у `src/`, відсутніх класів немає).
- Знайдено `@Mixin`-класів у `src/main/java/fun/enoughvisuals/`: **61**.
- **2 orphan-міксини (існують у `src/`, але НЕ зареєстровані в `enoughvisuals.mixins.json` — фактично мертвий код):**
  1. `src/main/java/fun/enoughvisuals/mixins/minecraft/client/network/ClientPlayNetworkHandlerMixin.java` (`@Mixin(ClientPlayNetworkHandler.class)`, `@Inject(onEntityStatus)` для `TotemTracker.recordTotemUse`).
  2. `src/main/java/fun/enoughvisuals/mixins/minecraft/client/render/entity/EntityRendererMixin.java` (`@Mixin(EntityRenderer.class)`, `@Inject(renderLabelIfPresent)` для суфіксу `TotemTracker`).
  - *Наслідок:* модуль `TotemTracker` не отримує пакетів спрацювання тотемів і не додає суфікс до нікнеймів.
- **`@Overwrite`:** **0 використань** у всій кодовій базі.
- **Небезпечні `@Redirect`:** **4 використання** (несумісні з іншими модами, що роблять `@Redirect` на ту ж ціль).

### 3.2. Повний перелік `@Mixin`-класів, точок входу та ризиків

#### A. Accessors / Invokers (10 активних)
| Файл | Цільовий клас | Анотації (`рядок`) | Ризик |
|---|---|---|---|
| `mixins/accessors/CreativeSlotAccessor.java` | `CreativeInventoryScreen$CreativeSlot` | `@Accessor("slot")` (`L11`) | Низький (приватний inner-клас, чутливий до оновлень MC). |
| `mixins/accessors/GameOptionsAccessor.java` | `GameOptions` | `@Accessor("fullscreenResolution")` (`L9`) | Низький. |
| `mixins/accessors/GameRendererAccessor.java` | `GameRenderer` | `@Invoker("getFov")` (`L13`), `@Accessor("guiRenderer")` (`L16`), `@Accessor("fogRenderer")` (`L19`) | Середній (внутрішні поля рендера 1.21.11, чутливі до оновлень MC). |
| `mixins/accessors/GlBackendAccessor.java` | `GlBackend` | `@Accessor("bufferManager")` (`L10`) | Середній (внутрішній Blaze3D OpenGL backend; несумісний із альтернативними Vulkan/non-GL бекендами на кшталт VulkanMod). |
| `mixins/accessors/GlCommandEncoderAccessor.java` | `GlCommandEncoder` | `@Accessor("currentPipeline")` (`L11`), `@Accessor("currentProgram")` (`L14`) | Середній (прямий скид кешованого стану OpenGL-енкодера в `GlBridge`; ризик конфлікту з Iris/VulkanMod). |
| `mixins/accessors/HandledScreenAccessor.java` | `HandledScreen` | `@Accessor("x")` (`L10`), `@Accessor("y")` (`L13`), `@Accessor("focusedSlot")` (`L16`) | Низький. |
| `mixins/accessors/ItemCooldownEntryAccessor.java` | `ItemCooldownManager$Entry` | `@Accessor("endTick")` (`L9`) | Низький. |
| `mixins/accessors/ItemCooldownManagerAccessor.java` | `ItemCooldownManager` | `@Accessor("entries")` (`L12`), `@Accessor("tick")` (`L15`) | Низький. |
| `mixins/accessors/MinecraftClientAccessor.java` | `MinecraftClient` | `@Accessor("itemUseCooldown")` (`L13`), `@Mutable @Accessor("session")` (`L17`), `@Mutable @Accessor("profileKeys")` (`L21`), `@Mutable @Accessor("framebuffer")` (`L25`) | Середній (підміна `session`/`framebuffer` може конфліктувати з іншими модами авторизації або пост-шейдерами). |
| `mixins/accessors/PersistentProjectileEntityAccessor.java` | `PersistentProjectileEntity` | `@Invoker("isInGround")` (`L9`) | Низький. |

#### B. Клієнт, ввід, мережа, сутності, світ (20 активних + 1 orphan)
| Файл | Цільовий клас | Точки входу (`рядок`) | Ризики крашу / конфлікту |
|---|---|---|---|
| `mixins/minecraft/client/KeyInputMixin.java` | `Keyboard` | `@Inject(onKey, HEAD)` (`L32`) | Низький (`input != null` перевіряється). |
| `mixins/minecraft/client/MouseMixin.java` | `Mouse` | `@Redirect(updateMouse -> ClientPlayerEntity.changeLookDirection)` (`L28`); `@Inject(onMouseButton, HEAD)` (`L37`); `@Inject(onMouseScroll, HEAD, cancellable)` (`L56`) | **HIGH (конфлікт):** `@Redirect` на `changeLookDirection` крашить гру при сумісності з будь-яким іншим модом Freelook/Camera/Zoomify. |
| `mixins/minecraft/client/MinecraftClientPvPSaveMixin.java` | `MinecraftClient` | `@Inject(scheduleStop / disconnectWithSavingScreen / disconnectWithProgressScreen, HEAD, cancellable)` (`L14,23,32`) | Низький (блокує вихід у PvP, якщо модуль увімкнений). |
| `mixins/minecraft/client/MinecraftClientRenderMixin.java` | `MinecraftClient` | `@Inject(render, HEAD)` (`L12`) | Низький (`Optimization.tickFrame()`). |
| `mixins/minecraft/client/WindowTitleMixin.java` | `MinecraftClient` | `@Inject(getWindowTitle, HEAD, cancellable)` (`L13`) | Низький (перезаписує заголовок вікна). |
| `mixins/minecraft/client/option/InactivityFpsLimiterOptimizationMixin.java` | `InactivityFpsLimiter` | `@Inject(update, HEAD, cancellable)` (`L12`) | Низький (повертає `260` FPS при активній опції). |
| `mixins/minecraft/client/network/ClientPlayNetworkHandlerDeathCordsMixin.java` | `ClientPlayNetworkHandler` | `@Inject(onEntityStatus, HEAD)` (`L16`) | **HIGH (потокобезпека / Netty):** виконується **ДО `NetworkThreadUtils.forceMainThread`** — викликається на Netty I/O потоці та звертається до `mc.world`, `packet.getEntity(mc.world)` і `DeathCords.onDeath()` поза головним потоком (і двічі за пакет!). |
| `mixins/minecraft/client/network/ClientPlayNetworkHandlerPvPSaveMixin.java` | `ClientPlayNetworkHandler` | `@Inject(onEntityDamage, HEAD)` (`L14`); `@Inject(sendChatCommand, HEAD, cancellable)` (`L19`) | **HIGH (потокобезпека / Netty):** `onEntityDamage` виконується на Netty I/O потоці до `forceMainThread`, викликаючи `PvPSave.confirmDamage(...)` двічі й потенційно читаючи стан світу/гравця не з головного потоку. |
| `mixins/minecraft/client/network/ClientPlayNetworkHandlerMixin.java` *(ORPHAN)* | `ClientPlayNetworkHandler` | `@Inject(onEntityStatus, HEAD)` (`L22`) | **MEDIUM (мертвий код):** не підключений у `enoughvisuals.mixins.json`, ламає `TotemTracker`. |
| `mixins/minecraft/client/network/ClientPlayerInteractionManagerMixin.java` | `ClientPlayerInteractionManager` | `@Inject(attackEntity, HEAD, cancellable)` (`L26`); `@Inject(interactItem, HEAD)` (`L44`); `@Inject(clickSlot, HEAD, cancellable)` (`L52`) | Низький (`FakePlayer`, `TrapTimer`, `LockSlot`). |
| `mixins/minecraft/client/network/MixinClientPlayerEntity.java` | `ClientPlayerEntity` | `@Inject(swingHand, HEAD)` (`L19`); `@Inject(dropSelectedItem, HEAD, cancellable)` (`L28`) | Низький. |
| `mixins/minecraft/client/sound/MixinSoundSystem.java` | `SoundSystem` | `@Inject(play(SoundInstance), HEAD, cancellable)` (`L14`) | Низький (приглушення звуків). |
| `mixins/minecraft/client/particle/MixinParticleManager.java` | `ParticleManager` | `@Inject(addEmitter x2, addParticle, HEAD, cancellable)` (`L19,26,33`) | Низький (`NoRender` / `CritParticles`). |
| `mixins/minecraft/client/world/ClientWorldPropertiesMixin.java` | `ClientWorld.Properties` | `@ModifyReturnValue(getTimeOfDay, RETURN)` (`L14`) | Низький (безпечно повертає `original`). |
| `mixins/minecraft/client/world/MixinClientWorld.java` | `ClientWorld` | `@Inject(addBlockBreakParticles, HEAD, cancellable)` (`L19`); `@Inject(playSound, HEAD, cancellable)` (`L26`) | Низький. |
| `mixins/minecraft/world/WorldCustomWeatherMixin.java` | `World` | `@Inject(getTimeOfDay / getRainGradient / getThunderGradient, HEAD, cancellable)` (`L14,23,33`) | Низький (обмежено перевіркою `instanceof ClientWorld`). |
| `mixins/minecraft/world/LeavesBlockOptimizationMixin.java` | `AbstractBlock` | `@Inject(isSideInvisible, HEAD, cancellable)` (`L17`) | **MEDIUM (Sodium):** впливає на culling граней листя в мешерах Sodium; при зміні налаштування без перебудови чанків можливі візуальні артефакти, а в гарячому циклі побудови чанків викликається мільйони разів. |
| `mixins/minecraft/entity/LivingEntityJumpMixin.java` | `LivingEntity` | `@Inject(jump, TAIL)` (`L16`) | Низький (фільтрує `ClientPlayerEntity`). |
| `mixins/minecraft/entity/LivingEntitySwingMixin.java` | `LivingEntity` | `@Inject(getHandSwingDuration, RETURN, cancellable)` (`L15`) | Низький. |

#### C. 3D-рендер, камера, туман, небо, сутності та предмети (11 активних + 1 orphan)
| Файл | Цільовий клас | Точки входу (`рядок`) | Ризики крашу / конфлікту |
|---|---|---|---|
| `mixins/minecraft/client/render/CameraMixin.java` | `Camera` | `@Redirect(update -> setRotation)` (`L26`); `@Inject(update, HEAD)` (`L36`); `@ModifyArg(update -> clipToSpace, index=0)` (`L46`); `@Inject(getSubmersionType, RETURN, cancellable)` (`L60`) | **HIGH (конфлікт):** `@Redirect` на `Camera.setRotation` ламає сумісність з іншими модами камери/Freelook/Perspective. |
| `mixins/minecraft/client/render/GameRendererMixin.java` | `GameRenderer` | `@Inject(render, HEAD, cancellable)` (`L38`); `@Inject(renderWorld -> INVOKE renderHand / AFTER)` (`L43,49`); `@Inject(tiltViewWhenHurt, HEAD, cancellable)` (`L56`); `@Inject(getFov, RETURN, cancellable)` (`L63`); `@Inject(getBasicProjectionMatrix, HEAD, cancellable)` (`L76`) | **MEDIUM (Iris/Sodium):** скасування `GameRenderer.render()` при `!Optimization.shouldRenderFrame()` (`L38-41`) може порушити синхронізацію кадрів Iris/Sodium; `getBasicProjectionMatrix` (`L84`) ігнорує `4.0F` far-plane множник vanilla та інші моди проєкції. `renderHand` ін'єкція (`defaultRequire=1`) може конфліктувати з модами, що замінюють рендер руки. |
| `mixins/minecraft/client/render/FogRendererMixin.java` | `FogRenderer` | `@Inject(getFogColor, RETURN, cancellable)` (`L25`); `@Inject(applyFog, HEAD / RETURN)` (`L39,49`); `@WrapOperation(applyFog -> applyFog(...))` (`L59`) | **MEDIUM (Iris / мутація кешу):** `getFogColor` (`L35`) повертає напряму спільний мутабельний `Vector4f` (`WorldTweaks.cachedFogColor`); якщо vanilla або Iris мутують повернутий вектор, колір туману зіпсується. Також Iris часто перехоплює `FogRenderer`. |
| `mixins/minecraft/client/render/SkyRenderingMixin.java` | `SkyRendering` | `@Inject(updateRenderState, TAIL)` (`L16`) | Низький (Iris може ігнорувати `SkyRenderState` при активному шейдерпаку). |
| `mixins/minecraft/client/render/MixinWorldRenderer.java` | `WorldRenderer` | `@Inject(render, HEAD)` (`L22`); `@Inject(render, RETURN)` (`L37`); `@Inject(renderWeather, HEAD, cancellable)` (`L52`) | Середній (сигнатура `WorldRenderer.render` у 1.21.11 тісно зав'язана на версію; захоплює матриці до шейдер-пайплайна Iris). |
| `mixins/minecraft/client/render/LivingEntityRendererMixin.java` | `LivingEntityRenderer` | `@Inject(render, HEAD / INVOKE setAngles AFTER / RETURN)` (`L33,62,79`) | Середній (`enough$customSphereSkinOriginalHeadProfile` — поле на екземплярі рендерера; при вкладеному рендері сутностей у GUI/світі стан може перезаписатися). |
| `mixins/minecraft/client/render/LivingEntityRendererHitColorMixin.java` | `LivingEntityRenderer` | `@Inject(render, HEAD / RETURN)` (`L32,41`); `@WrapOperation(render -> submitModel)` (`L50`) | Середній (перемикає `RenderLayer` на `entityCutoutNoCull(WHITE_TEXTURE)` — при активних Iris-шейдерах можлива некоректна підсвітка; при винятку між `HEAD` і `RETURN` глобальний `HitColor.setEntityHurt(true)` може залипнути). |
| `mixins/minecraft/client/render/EquipmentRendererMixin.java` | `EquipmentRenderer` | `@WrapOperation(render -> submitModel)` (`L19`) | Низький (залежить від глобального прапорця `HitColor.isEntityHurt()`). |
| `mixins/minecraft/client/render/entity/ItemEntityRendererMixin.java` | `ItemEntityRenderer` | `@Inject(render, HEAD / RETURN)` (`L21,33`) | Середній (поле `enoughvisuals$itemPhysicsPushed` на екземплярі; при винятку всередині `render` `matrices.pop()` не виконається). |
| `mixins/minecraft/client/render/entity/EntityRendererMixin.java` *(ORPHAN)* | `EntityRenderer` | `@Inject(renderLabelIfPresent, HEAD)` (`L20`) | **MEDIUM (мертвий код):** не зареєстровано в `enoughvisuals.mixins.json`. |
| `mixins/minecraft/client/render/item/HeldItemRendererMixin.java` | `HeldItemRenderer` | `@Inject(renderFirstPersonItem, HEAD, cancellable)` (`L31`); `@Inject(renderFirstPersonItem, RETURN)` (`L85`) | Середній (скасування ванільного `renderFirstPersonItem` при `SwingAnimation` ламає сумісність з модами кастомних анімацій предметів/щитів/луків; `enough$viewModelPushed` не скидається в `finally` при винятку). |
| `mixins/minecraft/client/render/item/HeadModelRendererMixin.java` | `PlayerHeadModelRenderer` | `@Inject(getData, RETURN, cancellable)` (`L21`) | Низький. |

#### D. GUI, HUD, шрифти, екрани та віджети (19 активних)
| Файл | Цільовий клас | Точки входу (`рядок`) | Ризики крашу / конфлікту |
|---|---|---|---|
| `mixins/minecraft/client/font/TextRendererNameProtectMixin.java` | `TextRenderer` | 6× `@ModifyVariable(draw x3, getWidth x3, HEAD, argsOnly)` (`L15,20,25,30,35,40`) | Низький (викликається на кожен рядок тексту у грі; швидкий вихід при вимкненому `NameProtect`). |
| `mixins/minecraft/client/gui/DrawContextNameProtectMixin.java` | `DrawContext` | 9× `@ModifyVariable(drawCenteredTextWithShadow x3, drawTextWithShadow x3, drawText x3, HEAD, argsOnly)` (`L15..55`) | Низький (дублює перехоплення `TextRenderer` для `DrawContext`). |
| `mixins/minecraft/client/gui/hud/ChatHudMixin.java` | `ChatHud` | `@ModifyVariable(addMessage, HEAD, argsOnly)` (`L61`); `@Inject(addMessage, RETURN)` (`L73`); `@Inject(render, HEAD, cancellable / RETURN)` (`L98,196`) | Середній (повна заміна `ChatHud.render` при увімкненій анімації чату — конфлікт із модами чату на кшталт ChatHeads / BetterChat). |
| `mixins/minecraft/client/gui/hud/DebugHudMixin.java` | `DebugHud` | `@Inject(shouldShowDebugHud, RETURN, cancellable)` (`L25`); `@Inject(drawText, HEAD / RETURN)` (`L40,55`) | Низький (`popMatrix` захищений прапорцем, окрім випадку винятку всередині `drawText`). |
| `mixins/minecraft/client/gui/hud/InGameHudMixin.java` | `InGameHud` | `@Inject(render HEAD/TAIL)` (`L58,218`); `@Inject(renderScoreboardSidebar HEAD/RETURN)` (`L73,82`); `@Inject(renderPortalOverlay HEAD)` (`L87`); `@Inject(renderHotbar HEAD/TAIL)` (`L94,144`); 2× `@WrapOperation(renderMainHud -> renderHotbar / renderStatusBars)` (`L152,179`); `@Inject(renderOverlay HEAD)` (`L211`); `@Inject(renderPlayerList HEAD)` (`L243`); `@Inject(renderCrosshair HEAD)` (`L298`) | Середній (багато точок входу в `InGameHud`; скасування `renderHotbar`/`renderPlayerList`/`renderCrosshair` конфліктує з іншими HUD-модами; `render` HEAD викликає FBO-блюр `GlassUtil.beginFrame()`). |
| `mixins/minecraft/client/gui/hud/MixinBossBarHud.java` | `BossBarHud` | `@ModifyVariable(render, STORE, ordinal=1)` (`L26`); `@Inject(render, HEAD)` (`L42`) | **MEDIUM (крихкий байткод):** `moveBossBarDown` (`L26-35`) є порожнім **no-op** (`return y;`), але жорстко вимагає `STORE` змінної `ordinal = 1` (`defaultRequire = 1`) — зайвий ризик крашу при конфлікті або патчі MC. |
| `mixins/minecraft/client/gui/hud/MixinInGameOverlayRenderer.java` | `InGameOverlayRenderer` | `@Inject(renderFireOverlay, HEAD, cancellable)` (`L16`) | Низький. |
| `mixins/minecraft/client/gui/hud/PlayerListHudInsetMixin.java` | `PlayerListHud` | `@Inject(render, HEAD)` (`L39`) | Низький. |
| `mixins/minecraft/client/gui/hud/PlayerListHudNameProtectMixin.java` | `PlayerListHud` | `@Inject(getPlayerName, RETURN, cancellable)` (`L15`) | Низький. |
| `mixins/minecraft/client/gui/screen/ChatScreenMixin.java` | `ChatScreen` | `@Inject(init HEAD)` (`L52`); 4× `@Inject(render INVOKE fill/Screen.render)` (`L57,72,82,96`); `@Inject(render TAIL)` (`L105`); `@Inject(mouseClicked / mouseScrolled / keyPressed / sendMessage x3 / removed, HEAD)` (`L126..234`) | Середній (4 `INVOKE`-хуки в `ChatScreen.render` з `push`/`pop` матриць — чутливі до змін рендеру чату іншими модами). |
| `mixins/minecraft/client/gui/screen/GameMenuScreenPvPSaveMixin.java` | `GameMenuScreen` | `@Inject(init, TAIL)` (`L19`); `@Inject(renderBackground, HEAD, cancellable)` (`L42`) | Низький. |
| `mixins/minecraft/client/gui/screen/HandledScreenMixin.java` | `HandledScreen` | 3× `@Inject(render, TAIL)` (`L26,99,117`); `@Inject(mouseClicked, HEAD, cancellable)` (`L32`); `@Inject(drawSlot, TAIL)` (`L48`); `@Inject(drawMouseoverTooltip, HEAD, cancellable)` (`L82`) | Низький (можливий конфлікт тултіпів із ShulkerBoxTooltip / REI / EMI). |
| `mixins/minecraft/client/gui/screen/InventoryScreenHideMixin.java` | `InventoryScreen` | `@Inject(render / renderBackground, HEAD, cancellable)` (`L14,21`) | Низький (`renderBackground` має `require = 0`). |
| `mixins/minecraft/client/gui/screen/ScreenBackgroundMixin.java` | `Screen` | `@Inject(renderBackground / renderInGameBackground, HEAD, cancellable)` (`L19,35`) | Середній (глобальний хук на всі `Screen`; викликає `GlassUtil.drawScreenBackgroundBlur`). |
| `mixins/minecraft/client/gui/screen/SplashOverlayMixin.java` | `SplashOverlay` | `@Inject(init, TAIL)` (`L39`); 2× `@Redirect(render -> fill / drawTexture)` (`L67,76`); `@Inject(renderProgressBar, HEAD, cancellable)` (`L88`); `@Inject(render, TAIL)` (`L95`) | **HIGH (конфлікт):** 2× `@Redirect` у `SplashOverlay.render` крашать гру разом із будь-яким іншим модом кастомного splash-екрану. |
| `mixins/minecraft/client/gui/screen/TitleScreenMixin.java` | `TitleScreen` | `@Inject(init, TAIL)` (`L13`) | Середній (підміняє `TitleScreen` на `CustomMainMenuScreen`; конфліктує з іншими модами головного меню). |
| `mixins/minecraft/client/gui/widget/PressableWidgetStyleMixin.java` | `PressableWidget` | `@Inject(renderWidget, HEAD, cancellable)` (`L18`) | Низький (обмежено `VanillaScreenStyle.shouldStyleButton`, лише `GameMenuScreen`). |
| `mixins/minecraft/client/gui/widget/SliderWidgetStyleMixin.java` | `SliderWidget` | `@Inject(renderWidget, HEAD, cancellable)` (`L20`) | Низький. |
| `mixins/minecraft/client/gui/widget/TextFieldWidgetAnimationMixin.java` | `TextFieldWidget` | `@Inject(renderWidget, HEAD, cancellable)` (`L39`) | Низький (обмежено полем чату). |
| `mixins/minecraft/client/gui/widget/TextWidgetStyleMixin.java` | `AbstractTextWidget` | `@Inject(renderWidget, HEAD, cancellable)` (`L18`) | Низький. |

### 3.3. Хуки Fabric API (`.register(...)`)

- `Enough.java:16` — `ClientLifecycleEvents.CLIENT_STARTED`
- `EnoughCore.java:63,64,150,162,164,166,168,170,172` — 9 окремих слухачів `ClientTickEvents.END_CLIENT_TICK` (включно з `NowPlayingService.getNowPlaying()` на кожен тік)
- `EnoughCore.java:146` — `HudRenderCallback.EVENT`
- `EnoughCore.java:174,187` — `ClientReceiveMessageEvents.GAME` та `CHAT`
- `EnoughCore.java:237` — `ClientLifecycleEvents.CLIENT_STOPPING`
- `WorldRenderEngine.java:64` — `WorldRenderEvents.END_MAIN` (монолітний 3D-пайплайн)
- **Поза `WorldRenderEngine` залишилися 2 окремі 3D-реєстрації та 3 окремі HUD/чат-реєстрації:**
  - `FTHelper.java:66-67` (`WorldRenderEvents.END_MAIN`, `HudRenderCallback.EVENT`)
  - `Prediction.java:71` (`WorldRenderEvents.END_MAIN`)
  - `HitParticles.java:171` (`HudRenderCallback.EVENT`)
  - `AutoAccept.java:36-37` (`ClientReceiveMessageEvents.GAME`, `CHAT`)

---

## 4. Парсинг зовнішніх даних, потокобезпека та ризики крашів / рендеру

### 4.1. Парсинг зовнішніх даних (JSON, текстури, скіни, конфіги, 3D-моделі)

1. **`GpsSystem.java:79-83,100,107`**:
   - `GSON.fromJson(reader, List<Waypoint>)` (`L79`): при битому `gps.json` із `[null]` додає `null`-елементи у `waypoints` -> ризик NPE при рендері/ітерації.
   - `mc.getCurrentServerEntry().address.toLowerCase()` (`L100`): немає перевірки `address != null` -> NPE на серверах/Realm без адреси.
   - `Pattern.compile(...)` (`L107`): компілює regex при кожному виклику `getCurrentScope()`.
2. **`Macros.java:98-111`**:
   - `object.get("key").getAsInt()` та `object.get("action").getAsString()` (`L104-105`) не перевіряють `isJsonPrimitive()`. Один пошкоджений елемент (`{"key": null}`) викидає `UnsupportedOperationException` і скасовує завантаження всіх наступних макросів.
3. **`MenuBackgroundManager.java:98,133`**:
   - `Files.move(..., ATOMIC_MOVE)` (`L133`) **не перехоплює `AtomicMoveNotSupportedException`** — на частині ФС / при блокуванні антивірусом на Windows завантаження фону завжди падатиме з помилкою.
   - Позитивно: розмір файлу обмежений `12 MB` (`L53,119,125`), `NativeImage` закривається у `catch` (`L150`).
4. **`MenuBackgroundPreviewCache.java:63-64,69`**:
   - При помилковому HTTP-статусі (`!= 2xx`) або перевищенні `512 KB` виконує `return` без `REQUESTED.remove(entry)` — прев'ю назавжди лишається незавантаженим до перезапуску клієнта.
5. **`CosmeticCatalog.java:302-304` & `BedrockCosmeticModel.java:168-299`**:
   - Завантажує довільні користувацькі файли `model.json` / `texture.png` з `<runDir>/cloudvisuals/cosmetics/` без обмеження розміру файлу (величезний JSON або Base64 у полі `texture` може призвести до OOM).
   - `BedrockCosmeticModel.java:186`: `geometries.get(0).getAsJsonObject()` безпечно обгорнутий у `try/catch (Exception)` у `parse()` (`L173`), повертає `null`.
6. **`CompactConfigCodec.java:110-148`**:
   - **Добре захищений:** перевіряє `MAGIC`, `FORMAT_VERSION`, лімітує декомпресію `MAX_INFLATED_BYTES` (захист від zip-bomb), валідує `CRC32` та довжину таблиці рядків перед алокацією `new byte[length]`.
7. **`CustomSphereSkin.java:50-58,97-102`**:
   - Приймає довільний Base64 рядок до 2048 символів у `customCode` без валідації формату Base64/JSON перед створенням `Property("textures", value)` (у разі битого рядка викликає помилки декодування в authlib при спробі завантажити текстуру голови).
8. **`PlayerHud.java:195-231`**:
   - Декодує обкладинку треку (`byte[] artwork`) з нативної `MediaPlayerInfo.dll` через `NativeImage.read(...)` з fallback на `javax.imageio.ImageIO.read(...)` **на рендер-потоці** (при великій обкладинці AWT/ImageIO і попіксельне копіювання `L222-226` можуть дати відчутний фриз кадру).
9. **`ClientLanguage.java:426-446`**:
   - Перевіряє `isJsonArray()` / `isJsonPrimitive()` при парсингу відповіді Google Translate, обгорнуто в `try/catch`, але покладається на те, що Google Translate не змінить/не видалить приватний розділювач `\uE000\uE001`.

### 4.2. Потокобезпека (Concurrency & Thread Safety)

1. **`EventFeedService.java:72,99,107,335-343,424-447`** (**HIGH**):
   - `private final Map<String, DeadlineState> deadlines = new HashMap<>()` — несинхронізована `HashMap`.
   - `onClientTick()` (`L99,107`) викликає `deadlines.clear()` **без `synchronized`** на клієнтському потоці, тоді як `resolveDeadline()` (`L335`) та `publish()` (`L424,445`) читають/пишуть/видаляють ключі з `deadlines` із фонових `CompletableFuture` / `HttpClient` потоків -> ризик `ConcurrentModificationException` або пошкодження внутрішньої структури `HashMap`.
2. **`ClientPlayNetworkHandlerDeathCordsMixin.java:16-28` & `ClientPlayNetworkHandlerPvPSaveMixin.java:14-17`** (**HIGH**):
   - Ін'єкції в `@At("HEAD")` обробників пакетів `onEntityStatus` / `onEntityDamage` виконуються на **Netty I/O потоці** до `forceMainThread`, звертаючись до клієнтських об'єктів `mc.world`, `mc.player`, `DeathCords`, `PvPSave` без синхронізації та без перевірки `mc.isOnThread()`.
3. **`CosmeticSyncClient.java:244-247`** (**MEDIUM**):
   - `BY_UUID.clear(); BY_UUID.putAll(nextUuid);` (і аналогічно `BY_NAME`) на `ConcurrentHashMap` виконується неатомарно кожні 3 секунди — рендер-потік може побачити порожню мапу між `clear()` і `putAll()`, спричиняючи мерехтіння (зникнення на 1 кадр) косметики інших гравців.
4. **`NowPlayingService.java:50,81-89`** (**MEDIUM**):
   - Несинхронізований check-then-act `if (!booted) { booted = true; ... TRACKER.start(); }`.
   - Перший виклик `NowPlayingService.getNowPlaying()` (з `EnoughCore.java:172` у `END_CLIENT_TICK`) виконує `MediaSessionSupport.isAvailable()` **синхронно на головному потоці** (перевірка файлів у `System32` + JNA запит до Windows Registry).
5. **`DiscordPresenceService.java:212-218,187`** (**MEDIUM**):
   - Блокуюче читання з Unix socket / Windows named pipe без таймауту. При зависанні IPC клієнта Discord єдиний потік `EnoughVisuals-DiscordRPC` зависне назавжди (хоча й не блокує гру, бо це daemon-потік).
6. **`FriendRepo.java:25,219-267`** (**LOW**):
   - Статичний `FRIENDS = new HashSet<>()` несинхронізований; `ensureLoaded()` раз на секунду робить синхронні виклики ФС (`Files.createDirectories`, `Files.getLastModifiedTime`, `Files.readAllLines`) прямо на потоці виклику (чат/рендер/тік).

### 4.3. Алокації та важкі операції в циклі рендеру

1. **`ShaderManager.java:137,259`** (**MEDIUM**):
   - `GL30.glGetInteger(GL_VERTEX_ARRAY_BINDING)` (`L137`) та `GL20.glGetInteger(GL_CURRENT_PROGRAM)` (`L259`) викликаються **на кожен виклик `drawTexturedQuad` / `useProgram`** у GUI/HUD — синхронні `glGet*` запити створюють пайплайн-столи (GPU driver sync stalls).
2. **`TargetSoulRenderer.java:73-77`** (**MEDIUM**):
   - Викликає `GL11.glIsEnabled` (×3) і `GL11.glGetInteger(GL_DEPTH_FUNC)` на кожен рендер TargetESP.
3. **`GlassUtil.java:157-159`**:
   - Викликає 3× `GL11.glIsEnabled(...)` щокадру в `beginFrame()`.
4. **`RenderUtil.java:934-937,963`** (**LOW-MEDIUM**):
   - Алокує 4 нові `new Vector4f(...)` на кожен виклик прямокутника/шейдера та 1 `new Vector4f(...)` у `L963` (підвищений тиск на GC при відкритому ClickGUI / HUD).
5. **`BedrockCosmeticModel.java:541,565,619,631` & `CosmeticWorldRenderer.java:215,263`** (**LOW-MEDIUM**):
   - Щокадрові алокації `new Matrix4f(...)` на кожну кістку (`renderBone`) і кожен повернутий куб 3D-косметики.
6. **`ItemLight.java:190`, `Prediction.java:592`, `HitParticles.java:486`** (**LOW**):
   - Алокації `new Vector4f(...)` на кожну сутність/частинку при проєкції 3D→2D.
7. **`EventFeedService.java:120,289-296`** (**LOW-MEDIUM**):
   - Кожні 10 тіків викликає `refreshFuntimeSnapshot()` на головному потоці; також `items.stream().anyMatch(...)` (`L112`) алокує стрім на кожному клієнтському тіку.

---

## 5. Зведена таблиця ризиків

### HIGH

| ID | Category | File:Line | What It Does | Why It Matters |
|---|---|---|---|---|
| **H-01** | Native / Supply Chain | `src/main/java/dev/redstones/mediaplayerinfo/impl/win/WindowsMediaPlayerInfo.java:23-31` & `src/main/resources/mediaplayerinfo/natives/win/MediaPlayerInfo.dll` | Розпаковує скомпільовану Windows DLL у системний `%TEMP%` і завантажує її через `System.load(...)` (декомпільована обгортка CFR). | Непрозорий бінарний код із повними правами процесу JVM; відомий ризик хард-крашу JVM (`EXCEPTION_UNCAUGHT_CXX_EXCEPTION`) на обрізаних Windows-збірках і залишення тимчасових DLL у `%TEMP%`. |
| **H-02** | Mixin / Concurrency | `src/main/java/fun/enoughvisuals/mixins/minecraft/client/network/ClientPlayNetworkHandlerDeathCordsMixin.java:16-28` & `ClientPlayNetworkHandlerPvPSaveMixin.java:14-17` | Ін'єктуються в `@At("HEAD")` методів `onEntityStatus` та `onEntityDamage` без перевірки `mc.isOnThread()`. | Виконуються **на Netty I/O потоці** до `NetworkThreadUtils.forceMainThread` (і повторно на main thread), звертаючись до `mc.world`, `mc.player`, `DeathCords` і `PvPSave` небезпечно з точки зору потоків -> ризик `ConcurrentModificationException`, NPE або подвійних спрацювань. |
| **H-03** | Concurrency | `src/main/java/fun/enoughvisuals/systems/events/EventFeedService.java:72,99,107,335-343,445` | Використовує звичайну `HashMap` (`deadlines`): `onClientTick()` очищає її без блокування, а фонові потоки пишуть/читають її під `synchronized`. | Стан гонки між main thread і async `HttpClient`/`CompletableFuture` потоками -> ризик `ConcurrentModificationException` або пошкодження хеш-таблиці. |
| **H-04** | Mixin Conflict | `src/main/java/fun/enoughvisuals/mixins/minecraft/client/MouseMixin.java:28-35` & `mixins/minecraft/client/render/CameraMixin.java:26-34` | Використовують `@Redirect` на `ClientPlayerEntity.changeLookDirection` та `Camera.setRotation`. | `@Redirect` не композується: встановлення будь-якого іншого моду камери/Freelook/Zoomify призведе до падіння гри при запуску. |
| **H-05** | Mixin Conflict | `src/main/java/fun/enoughvisuals/mixins/minecraft/client/gui/screen/SplashOverlayMixin.java:67-86` | Використовує 2× `@Redirect` на `DrawContext.fill` та `DrawContext.drawTexture` у `SplashOverlay.render`. | Несумісність і краш при запуску разом з іншими модами кастомного splash-екрану. |
| **H-06** | System / Process / Privacy | `src/main/java/fun/enoughvisuals/systems/network/HwidUtil.java:67-70,80-126,148-160` | Містить компільований код збору HWID (запускає `reg query` / `/bin/sh -c ioreg`, читає `/etc/machine-id`, пише `~/.enoughvisuals/hwid`). | Попри те, що клас зараз не викликається, він потрапляє в релізний JAR, містить `ProcessBuilder` без таймауту та доступ поза папкою Minecraft — червоний прапор для антивірусів і рев'юерів безпеки. |

### MEDIUM

| ID | Category | File:Line | What It Does | Why It Matters |
|---|---|---|---|---|
| **M-01** | Outbound Network / Supply Chain | `src/main/java/fun/enoughvisuals/ui/mainmenu/MenuBackgroundManager.java:52,114-133` & `MenuBackgroundPreviewCache.java:30,60-64` | Завантажує фони з зовнішнього GitHub `Wounsee/storage` і проганяє прев'ю через сторонній проксі `https://wsrv.nl/`. | Зовнішня залежність від стороннього акаунту та проксі-сервісу; `MenuBackgroundManager:133` не обробляє `AtomicMoveNotSupportedException`, а `MenuBackgroundPreviewCache:63-64` назавжди блокує retry при HTTP-помилці. |
| **M-02** | Network / Security | `tools/cosmetic_sync_server.py:22,48,106-121,129-133` & `CosmeticSyncClient.java:58,171-186` | Python sync-сервер слухає `0.0.0.0:8765` по відкритому HTTP без автентифікації, rate-limit, обмеження розміру `ROOMS` і socket timeout. | При прокиданні в інтернет будь-хто може підмінити UUID/косметику або забити пам'ять/потоки сервера (DoS / slowloris). |
| **M-03** | Orphan Mixins | `src/main/java/fun/enoughvisuals/mixins/minecraft/client/network/ClientPlayNetworkHandlerMixin.java:16` & `mixins/minecraft/client/render/entity/EntityRendererMixin.java:17` | Два `@Mixin`-класи для `TotemTracker` відсутні в `src/main/resources/enoughvisuals.mixins.json`. | Модуль `TotemTracker` фактично зламаний (не отримує тотем-пакетів і не малює суфікс над головою). |
| **M-04** | Mixin / Render Compatibility | `src/main/java/fun/enoughvisuals/mixins/minecraft/client/render/GameRendererMixin.java:38-41,76-87` & `FogRendererMixin.java:25-37,59-86` | Скасовує `GameRenderer.render()` при frame-skip; підміняє матрицю проєкції; повертає напряму мутабельний `Vector4f` із `WorldTweaks` у `FogRenderer.getFogColor`. | Ризик розсинхронізації/артефактів із Iris/Sodium і тихої мутації кешованого кольору туману, якщо викликач змінить повернутий `Vector4f`. |
| **M-05** | Mixin Fragility | `src/main/java/fun/enoughvisuals/mixins/minecraft/client/gui/hud/MixinBossBarHud.java:26-35` | Порожній `@ModifyVariable(STORE, ordinal=1)` (`return y;`) із `defaultRequire=1`. | Нульова користь при постійному ризику падіння запуску при конфлікті або мінорному оновленні Minecraft. |
| **M-06** | Concurrency / Render | `src/main/java/fun/enoughvisuals/systems/cosmetic/CosmeticSyncClient.java:244-247` | Оновлює `BY_UUID` і `BY_NAME` через послідовні `clear()` + `putAll()`. | Створює вікно гонки кожні 3 с, під час якого рендер-потік бачить порожні мапи й косметика гравців блимає на 1 кадр. |
| **M-07** | Network / IPC Hang | `src/main/java/fun/enoughvisuals/systems/network/DiscordPresenceService.java:187,212-218` | Блокуючі `readFully` / `writeAll` на Unix socket і Windows named pipe без таймаутів. | Зависання Discord IPC назавжди блокує фоновий потік `EnoughVisuals-DiscordRPC` без перепідключення. |
| **M-08** | Native Bloat / Dead Binary | `src/main/resources/natives/windows-x86_64/enough_cef_audio.dll` & `build.gradle:49,58-59,72-75` | У фінальний JAR пакуються невикористовувана DLL `enough_cef_audio.dll` і невикористовувана залежність `jDRPC:v1.0.0`. | Зайва поверхня атаки/довіри (сторонні бінарники в JAR без потреби) і зайвий розмір артефакту. |
| **M-09** | Render Stalls | `src/main/java/fun/enoughvisuals/utils/render/ShaderManager.java:137,259` & `TargetSoulRenderer.java:73-77` | Виконують `glGetInteger` / `glIsEnabled` у гарячих функціях малювання GUI/3D. | Синхронізація OpenGL-драйвера (pipeline stalls), особливо помітно на NVIDIA/Intel драйверах при великій кількості віджетів. |
| **M-10** | Parsing / Crash Risk | `src/main/java/fun/enoughvisuals/systems/gps/GpsSystem.java:79-83,100` & `Macros.java:104-105` | Немає перевірки `address != null` (`GpsSystem:100`), немає фільтрації `null`-елементів із `gps.json` (`L82`), немає перевірки `isJsonPrimitive()` у `Macros:104-105`. | Потенційний NPE на серверах без адреси або при битому `gps.json`; один битий запис у макросах ламає завантаження решти списку. |
| **M-11** | Filesystem / UX | `src/main/java/fun/enoughvisuals/EnoughCore.java:250-265` | При першому запуску змінює `guiScale=2`, `fullscreen=true` і перезаписує `options.txt`. | Неочікувана зміна глобальних налаштувань Minecraft користувача за межами конфігів мода. |
| **M-12** | Main-Thread I/O | `src/main/java/fun/enoughvisuals/utils/system/NowPlayingService.java:81-88` & `ui/hud/PlayerHud.java:199-231` | Перший `MediaSessionSupport.isAvailable()` (System32 + Windows Registry через JNA) виконується на main thread; `PlayerHud` декодує `ImageIO` обкладинку на рендер-потоці. | Одноразові мікрофризи при першому тіку/зміні треку на Windows. |

### LOW

| ID | Category | File:Line | What It Does | Why It Matters |
|---|---|---|---|---|
| **L-01** | Render Allocations | `src/main/java/fun/enoughvisuals/utils/render/RenderUtil.java:934-937,963` & `BedrockCosmeticModel.java:541,565,619,631` & `CosmeticWorldRenderer.java:215,263` | Алокують `new Vector4f` і `new Matrix4f` на кожен прямокутник / кістку 3D-моделі в циклі рендеру. | Підвищений тиск на Garbage Collector під час тривалої гри або відкритого ClickGUI. |
| **L-02** | Parsing / DoS | `src/main/java/fun/enoughvisuals/systems/cosmetic/CosmeticCatalog.java:302-304` & `BedrockCosmeticModel.java:286-293` | Читає локальні кастомні `model.json` і декодує вбудований Base64 `texture` без ліміту розміру. | Пошкоджений або аномально великий локальний файл косметики може викликати OOM. |
| **L-03** | Mixin State Safety | `src/main/java/fun/enoughvisuals/mixins/minecraft/client/render/item/HeldItemRendererMixin.java:78-94` & `ItemEntityRendererMixin.java:21-39` & `LivingEntityRendererHitColorMixin.java:32-48` | Використовують булеві прапорці на екземплярі/статиці між `HEAD` і `RETURN` без `try/finally`. | Якщо всередині ванільного методу станеться виняток, `MatrixStack` або глобальний `HitColor.isEntityHurt()` можуть розсинхронізуватися. |
| **L-04** | Filesystem / Render Thread | `src/main/java/fun/enoughvisuals/systems/friends/FriendRepo.java:25,219-267` & `GpsSystem.java:107` | Несинхронізований `HashSet` друзів + перевірка `Files.getLastModifiedTime` раз на 1 с на потоці виклику; перекомпіляція regex у `GpsSystem.getCurrentScope()`. | Зайвий синхронний I/O на клієнтському потоці та зайві алокації `Pattern`. |
| **L-05** | Skin Parsing | `src/main/java/fun/enoughvisuals/systems/modules/modules/utils/CustomSphereSkin.java:50-58,97-102` | Передає користувацький Base64 рядок у `PropertyMap("textures")` без перевірки синтаксису Base64/JSON. | Битий рядок викликає повторювані помилки декодування в authlib при рендері голів. |
| **L-06** | Architecture | `src/main/java/fun/enoughvisuals/systems/modules/modules/utils/FTHelper.java:66` & `visual/Prediction.java:71` | Реєструють власні слухачі `WorldRenderEvents.END_MAIN` окремо від `WorldRenderEngine`. | Випадають із єдиного батчингу `GlBridge.beginWorldPass()` / `endWorldPass()` у `WorldRenderEngine`. |
| **L-07** | Legacy Crypto / Reflection | `src/main/java/fun/enoughvisuals/systems/config/ConfigSystem.java:760-768` & `EnoughCore.java:353-357` | Захардкоджений AES-ключ для старих конфігів; `getDeclaredMethod` + `setAccessible(true)` fallback для шрифтів. | Не є критичною вразливістю (тільки локальні конфіги/fallback), але варто знати при підтримці коду. |

### INFO

| ID | Category | File:Line | What It Does | Why It Matters |
|---|---|---|---|---|
| **I-01** | Dead Source Tree | `src/main/java/fun/wounsee/cosmetic/**` & `build.gradle:68` & `cosmetic-build/**` & `libs/mcef.jar` | У репозиторії лежить нескомпільований форк Figura (з `WebSocket` і Lua `HttpRequestsAPI`) та старі артефакти в `libs/` і `cosmetic-build/`. | Не потрапляє у скомпільований `cloudvisuals-0.1 BETA.jar` (виключено в `build.gradle:68`), але може вводити в оману під час автоматичних сканів репозиторію. |
| **I-02** | Outbound APIs (Expected) | `EventFeedService.java:47-48,269-275`, `ClientLanguage.java:48`, `DiscordPresenceService.java:240-306` | Офіційні/функціональні клієнти HolyWorld API, FunTime Events SDK (opt-in по ключу), Google Translate (при виборі не-вбудованої мови), локальний Discord IPC. | Поводяться відповідно до заявленого функціоналу; телеметрії, кіл-світчів або прихованих звернень на `enoughvisuals.fun` не виявлено (`RemoteConfig.java` є локальною заглушкою). |
| **I-03** | Mixin Verification | `src/main/resources/enoughvisuals.mixins.json:1-73` | 59/59 задекларованих міксинів валідні, 0 `@Overwrite`, захист path traversal у `ConfigSystem.normalizeName()` (`L681-699`), захист від zip-bomb у `CompactConfigCodec.decode()` (`L125`). | Хороший базовий рівень безпеки конфігів і структури міксинів. |
