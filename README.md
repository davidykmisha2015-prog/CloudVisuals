<div align="center">

<img src="src/main/resources/assets/enough/logo/icon.png" width="112" alt="CloudVisuals Logo">

# CloudVisuals

**Modern visual & utility client for Minecraft 1.21.11 (Fabric)**
*Сучасний візуальний та утилітарний клієнт для Minecraft 1.21.11 (Fabric)*

![Version](https://img.shields.io/badge/Version-0.1%20BETA-7F94DD?style=flat-square)
![Minecraft](https://img.shields.io/badge/Minecraft-1.21.11-62B47A?style=flat-square)
![Fabric](https://img.shields.io/badge/Fabric-0.18.4-DBD0B4?style=flat-square)
![Java](https://img.shields.io/badge/Java-21-E76F00?style=flat-square)
![License](https://img.shields.io/badge/License-GPL--3.0-8A8F98?style=flat-square)

**[🇬🇧 English](#english)** · **[🇺🇦 Українська](#українська)** · **[📊 Statistics / Статистика](#project-statistics--статистика-проєкту)**

</div>

---

<a id="english"></a>

## 🇬🇧 English

**CloudVisuals** is a clean, lightweight, offline-first visual mod for **Minecraft 1.21.11 (Fabric)** with a custom frosted-glass interface, GLSL world shaders, customizable HUD, animated 3D Bedrock cosmetics, optional friend cosmetic sync, and cross-platform Discord RPC — free of legacy kill-switches, forced server ads, or bloated runtime engines.

### Key Features

- **Custom Interface & Dual ClickGUI (`Right Shift`)**
  - **Window & Lists modes** — switch live inside `Client → HUD → Menu Style` between the classic sidebar window and draggable vertical category lists (`Visuals`, `Utils`, `Client`) with a floating bottom dock.
  - **Custom Main Menu** — asymmetric CloudVisuals layout with background picker, account switcher, and language picker (`UK` / `EN` / `RU`).
  - **Crisp Typography** — MTSDF Inter font atlas + Solar icon set + Kawase glass blur.
- **Customizable HUD**
  - Fully draggable **Watermark** (toggle every element down to the logo), **Target HUD**, **Effects**, **Binds**, **Cooldowns**, **Media Player**, **Notifications**, **Armor**, **Inventory**, and **Custom Hotbar**.
- **Visuals & GLSL Shaders**
  - **JumpCircle** (gravitational ripple shader on jump), **ChinaHat** (two-pass frosted glass & neon bloom shader), **TargetESP** (souls & crystals), **ShaderHands**, **WorldTweaks** (custom time, weather, fog, and sky color), **Blur** (smooth background blur behind ClickGUI and game menus), **Animations**, **Trails**, **JumpCube**, **HitParticles**, **KillEffect**, **FreeLook**, **Crosshair**, and more.
- **Lightweight 3D Cosmetics & Optional Sync**
  - **26 built-in animated Bedrock 3D models** (4 hats, 8 animated wings, 14 animated floating pets) with live 3D rotating previews in the **Cosmetics** tab.
  - Drop your own Blockbench/Bedrock models (`model.json` + `texture.png`) into `.minecraft/cloudvisuals/cosmetics/{hat,wings,pet}/<name>/`.
  - **Opt-in `CosmeticSync`** (`Client → CosmeticSync`) — disabled by default (zero network traffic). Turn it on with your own sync server (`tools/cosmetic_sync_server.py`) so friends can see each other's hats, wings, and pets in real time.
- **Utilities & Integrations**
  - **Discord RPC** (cross-platform: Linux native / Flatpak / Snap / Vesktop / Equibop, macOS, and Windows), **Waypoints / GPS & Events** (with custom sound alerts), **Friends**, **Macros**, **Configs**, **Inventory Manager**, **NameProtect**, **StreamerMode**, **Optimization**, and **PvPSave**.

### Installation

1. Install [Fabric Loader](https://fabricmc.net/use/) **0.18.4+** for **Minecraft 1.21.11**.
2. Place [Fabric API](https://modrinth.com/mod/fabric-api) (`0.141.0+1.21.11` or newer) and `cloudvisuals-0.1 BETA.jar` into your `mods` folder.
3. Launch the game and press **Right Shift** to open ClickGUI.

### Running Cosmetic Sync (Optional)

Start the zero-dependency Python 3 server on your machine or VPS:

```bash
python3 tools/cosmetic_sync_server.py --host 0.0.0.0 --port 8765
```

Expose port `8765` (for example with `cloudflared tunnel --url http://127.0.0.1:8765`, `ssh -R 80:localhost:8765 nokey@localhost.run`, or Tailscale/ZeroTier), paste the URL into **Client → CosmeticSync → Server**, and enable the module.

### Building from Source

Requires **JDK 21**:

```bash
./gradlew remapJar       # output: build/libs/cloudvisuals-0.1 BETA.jar
./gradlew runClient      # launch dev client
```

---

<a id="українська"></a>

## 🇺🇦 Українська

**CloudVisuals** — легкий, чистий візуальний клієнт для **Minecraft 1.21.11 (Fabric)** із власним скляним інтерфейсом, GLSL-шейдерами, гнучким HUD, анімованою 3D-косметикою, опційною синхронізацією косметики між друзями та кросплатформним Discord RPC — повністю без мертвих бекендів, kill-switch та нав'язливої реклами.

### Основні можливості

- **Кастомний інтерфейс та два режими ClickGUI (`Right Shift`)**
  - **Режими `Window` та `Lists`** — перемикаються миттєво на льоту в `Клієнт → HUD → Режим меню`: класичне вікно з боковою панеллю або перетягувані вертикальні списки категорій (**Візуали**, **Утиліти**, **Клієнт**) із нижньою скляною панеллю інструментів.
  - **Головне меню CloudVisuals** — асиметричний макет із кнопками справа зверху, вибором фону, менеджером акаунтів і вибором мови (**Українська** / **English** / **Русский**).
  - **Чітка графіка** — MTSDF-шрифт Inter, іконки Solar і м'який Kawase-блюр.
- **Гнучкий HUD**
  - Повністю налаштовувана **Ватермарка** (можна вимкнути будь-який елемент аж до логотипу), **Target HUD**, **Ефекти**, **Бінди**, **Кулдауни**, **Медіаплеєр**, **Сповіщення**, **Броня**, **Інвентар** та **Кастомний хотбар**.
- **Візуали та GLSL-шейдери**
  - **JumpCircle** (гравітаційне кільце при стрибку), **ChinaHat** (двопрохідний шейдер матового скла + неоновий bloom), **TargetESP** (привиди й кристали), **ShaderHands**, **WorldTweaks** (час доби, погода, туман і колір неба), **Blur** (плавне розмиття фону в ClickGUI та меню гри), **Animations**, **Trails**, **JumpCube**, **HitParticles**, **KillEffect**, **FreeLook**, **Crosshair** тощо.
- **Легка 3D-косметика та синхронізація**
  - **26 вбудованих анімованих 3D-моделей** формату Bedrock (4 капелюхи, 8 пар крил, 14 улюбленців) із живим 3D-прев'ю прямо на картках у вкладці **Косметика**.
  - Підтримка власних моделей із Blockbench (`model.json` + `texture.png`) у папці `.minecraft/cloudvisuals/cosmetics/{hat,wings,pet}/<назва>/`.
  - **Модуль `CosmeticSync`** (`Клієнт → CosmeticSync`) — вимкнений за замовчуванням (ручне вмикання, 0 трафіку поки вимкнений). Піднімаєте легкий `tools/cosmetic_sync_server.py`, вписуєте адресу — і друзі бачать ваші капелюхи, крила та улюбленців у реальному часі.
- **Утиліти та інтеграції**
  - **Discord RPC** (працює на Linux — нативний Discord, Flatpak, Snap, Vesktop, Equibop — а також Windows і macOS), **Мітки (GPS) та Події** (із кастомними звуками додавання/видалення), **Друзі**, **Макроси**, **Конфіги**, **Інвентарі**, **NameProtect**, **StreamerMode**, **Optimization**, **PvPSave**.

### Встановлення

1. Встановіть [Fabric Loader](https://fabricmc.net/use/) **0.18.4+** для **Minecraft 1.21.11**.
2. Закиньте [Fabric API](https://modrinth.com/mod/fabric-api) (`0.141.0+1.21.11` або новіше) та `cloudvisuals-0.1 BETA.jar` у папку `mods`.
3. Запустіть гру — меню відкривається клавішею **Right Shift**.

### Запуск синхронізації косметики (за бажанням)

Запустіть легкий сервер на Python 3 (без зовнішніх бібліотек):

```bash
python3 tools/cosmetic_sync_server.py --host 0.0.0.0 --port 8765
```

Прокиньте порт `8765` (через `cloudflared tunnel --url http://127.0.0.1:8765`, `ssh -R 80:localhost:8765 nokey@localhost.run` або Tailscale/ZeroTier), вставте посилання в **Клієнт → CosmeticSync → Сервер** та увімкніть модуль.

### Збірка з вихідного коду

Потрібен **JDK 21**:

```bash
./gradlew remapJar       # зібраний JAR: build/libs/cloudvisuals-0.1 BETA.jar
./gradlew runClient      # запуск клієнта в dev-режимі
```

---

<a id="project-statistics--статистика-проєкту"></a>

## 📊 Project Statistics / Статистика проєкту

| Metric / Показник | Value / Значення |
| :--- | :---: |
| **Current Version / Версія** | `0.1 BETA` |
| **Minecraft / Fabric / Java** | `1.21.11` · `Fabric 0.18.4+` · `Java 21` |
| **Active Java Source Files / Java-файлів** | **261** (`47,574` lines / рядків) |
| **Mixins / Міксинів** | **61** (`3,776` lines / рядків) |
| **GLSL Shaders / GLSL-шейдерів** | **57** (`20` `.vsh` + `37` `.fsh`, `3,251` lines / рядків) |
| **Registered Modules / Зареєстрованих модулів** | **72** (`Visual`, `Utils`, `Client`) |
| **HUD Elements / Елементів HUD** | **10** |
| **Built-in 3D Cosmetics / Вбудованої 3D-косметики** | **26** (`4` hats · `8` wings · `14` pets) |
| **Sync Server / Сервер синхронізації** | **1** Python 3 script (`144` lines, zero deps) |
| **Languages / Мов інтерфейсу** | **3** (`uk_ua`, `en_us`, `ru_ru`) |

### Project Layout / Структура проєкту

```text
src/main/java/fun/enoughvisuals/
├── EnoughCore.java          # Client bootstrap, module & render registration
├── Info.java                # Brand name, version, window title
├── systems/
│   ├── cosmetic/            # Bedrock 3D model parser, catalog, world renderer & sync client
│   ├── modules/             # 72 modules (visual / utils / client) + settings API
│   ├── hud/                 # Drag-and-drop HUD engine & hotbar renderer
│   ├── config/              # Encrypted portable config system
│   ├── gps/, friends/, events/, inventory/, network/
├── ui/
│   ├── clickgui/            # Dual-mode ClickGUI (Window + Lists), Cosmetics & Tools pages
│   ├── hud/                 # 10 draggable HUD widgets
│   └── screen/              # Custom CloudVisuals main menu, pickers, account switcher
├── utils/
│   ├── render/              # GlBridge (1.21.11 OpenGL bridge), Kawase glass blur, shaders
│   ├── font/                # MTSDF Inter font renderer & Solar icons
│   └── sound/, system/, player/
└── mixins/                  # 61 Fabric mixins for Minecraft 1.21.11
tools/
└── cosmetic_sync_server.py  # Standalone multi-player cosmetic sync server
cloud_logo.svg               # Master vector CloudVisuals logo
```

---

<div align="center">

Licensed under [GNU GPL v3](LICENSE)

</div>
