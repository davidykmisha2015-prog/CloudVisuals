<div align="center">

<img src="src/main/resources/assets/enough/logo/icon.png" width="96" alt="AzureClient">

# AzureClient

**PvP, utility & visual Fabric client for Minecraft 1.21.11** — fork of [EnoughVisuals](https://github.com/Wounsee/enoughvisuals-1.21)

![Version](https://img.shields.io/badge/Version-1.0.1%20BETA-38BDF8?style=flat-square)
![Minecraft](https://img.shields.io/badge/Minecraft-1.21.11-62B47A?style=flat-square)
![Fabric](https://img.shields.io/badge/Fabric-0.18.4-DBD0B4?style=flat-square)
![Java](https://img.shields.io/badge/Java-21-E76F00?style=flat-square)
![License](https://img.shields.io/badge/License-GPL--3.0-8A8F98?style=flat-square)

**[🇬🇧 English](#english)** · **[🇺🇦 Українська](#українська)** · **[📊 Stats](#stats)**

</div>

---

<a id="english"></a>

## 🇬🇧 English

**AzureClient** is an independent, offline-first **Minecraft 1.21.11** Fabric client & fork of [EnoughVisuals](https://github.com/Wounsee/enoughvisuals-1.21), cleaned of legacy backends and telemetry, featuring a monolithic 3D render pipeline, hotbar bind templates, visuals, and lightweight 3D cosmetics.

### Features
- **ClickGUI (`Right Shift`)** — frosted-glass UI with **Window** and **Lists** modes (`Client → HUD → Menu Style`), custom main menu, Azure theme, and `UK / EN / RU` languages.
- **Hotbar Tools** — **BindTemplate** (switchable hotbar slot keybind presets with names, badge colors, and quick hotkeys) & **SlotMarker** (displays letters, digits, mouse buttons, and modifiers on hotbar & inventory slots).
- **Visuals & Shaders** — monolithic `WorldRenderEngine` powering `JumpCircle`, `ChinaHat`, `TargetESP`, `ShaderHands`, `WorldTweaks`, `Blur`, `Animations`, `Trails`, `FreeLook`, and more.
- **Customizable HUD** — draggable Watermark (every element toggleable), Target HUD, Effects, Binds, Cooldowns, Armor, Inventory, Media Player, Custom Hotbar.
- **3D Cosmetics & Sync** — 26 built-in animated Bedrock models (hats, wings, pets), custom folder `.minecraft/cloudvisuals/cosmetics/`, and opt-in friend sync (`Client → CosmeticSync` + `tools/cosmetic_sync_server.py`).
- **Utilities** — cross-platform `DiscordRPC` (Linux/Windows/macOS), GPS waypoints & event sounds, Friends, Macros, Configs, `PvPSave`, `Optimization`.

### Install & Build
1. Install **Fabric Loader 0.18.4+** and **Fabric API** for **Minecraft 1.21.11**.
2. Drop `azureclient-1.0.1 BETA.jar` into `mods/` and press **Right Shift** in-game.
3. Build from source (JDK 21): `./gradlew remapJar`

---

<a id="українська"></a>

## 🇺🇦 Українська

**AzureClient** — незалежний клієнт для **Minecraft 1.21.11 (Fabric)** і форк [EnoughVisuals](https://github.com/Wounsee/enoughvisuals-1.21), очищений від мертвого бекенду та реклами, із монолітним 3D-рендером, шаблонами біндів хотбару, візуалами та легкою 3D-косметикою.

### Можливості
- **ClickGUI (`Right Shift`)** — скляний інтерфейс із двома режимами **Window** та **Lists** (`Клієнт → HUD → Режим меню`), кастомне головне меню, лазурова тема та мови `UK / EN / RU`.
- **Інструменти хотбару** — **BindTemplate** (шаблони розкладок клавіш хотбару з назвами, кольорами позначок та швидким перемиканням) і **SlotMarker** (літери, цифри, кнопки миші й модифікатори на слотах хотбару та інвентарю).
- **Візуали й шейдери** — монолітний `WorldRenderEngine`: `JumpCircle`, `ChinaHat`, `TargetESP`, `ShaderHands`, `WorldTweaks`, `Blur`, `Animations`, `Trails`, `FreeLook` та інше.
- **Налаштовуваний HUD** — Ватермарка (вимикається кожен елемент аж до лого), Target HUD, Ефекти, Бінди, Кулдауни, Броня, Інвентар, Медіаплеєр, Кастомний хотбар.
- **3D-косметика і синхронізація** — 26 вбудованих анімованих Bedrock-моделей (капелюхи, крила, улюбленці), папка для своїх моделей `.minecraft/cloudvisuals/cosmetics/` та ручна синхронізація з друзями (`Клієнт → CosmeticSync` + `tools/cosmetic_sync_server.py`).
- **Утиліти** — кросплатформний `DiscordRPC` (Linux/Windows/macOS), GPS-мітки зі звуками, Друзі, Макроси, Конфіги, `PvPSave`, `Optimization`.

### Встановлення та збірка
1. Встановіть **Fabric Loader 0.18.4+** та **Fabric API** для **Minecraft 1.21.11**.
2. Закиньте `azureclient-1.0.1 BETA.jar` у папку `mods/` — меню на **Right Shift**.
3. Збірка з коду (JDK 21): `./gradlew remapJar`

---

<a id="stats"></a>

## 📊 Project Statistics / Статистика

| Metric / Показник | Value / Значення |
| :--- | :---: |
| **Version / Minecraft** | `1.0.1 BETA` · `MC 1.21.11` (`Fabric 0.18.4`, `Java 21`) |
| **Java Files / Java-файлів** | **263** (`49,000+` lines) |
| **Mixins / Міксинів** | **60** (`@Overwrite: 0`, `@Redirect: 0`) |
| **GLSL Shaders / Шейдерів** | **57** |
| **Modules / Модулів** | **73** (`Visual` · `Utils` · `Client`) |
| **HUD / 3D Cosmetics** | **10** HUD elements · **26** 3D models (`4` hats, `8` wings, `14` pets) |
| **Languages / Мов** | **3** (`uk_ua`, `en_us`, `ru_ru`) |

<div align="center">

Based on [EnoughVisuals](https://github.com/Wounsee/enoughvisuals-1.21) · Licensed under [GNU GPL v3](LICENSE)

</div>
