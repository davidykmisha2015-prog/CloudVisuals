<div align="center">

<img src="src/main/resources/assets/enough/logo/icon.png" width="96" alt="CloudVisuals">

# CloudVisuals

**Visual & utility Fabric client for Minecraft 1.21.11** — fork of [EnoughVisuals](https://github.com/Wounsee/enoughvisuals-1.21)

![Version](https://img.shields.io/badge/Version-0.1%20BETA-7F94DD?style=flat-square)
![Minecraft](https://img.shields.io/badge/Minecraft-1.21.11-62B47A?style=flat-square)
![Fabric](https://img.shields.io/badge/Fabric-0.18.4-DBD0B4?style=flat-square)
![Java](https://img.shields.io/badge/Java-21-E76F00?style=flat-square)
![License](https://img.shields.io/badge/License-GPL--3.0-8A8F98?style=flat-square)

**[🇬🇧 English](#english)** · **[🇺🇦 Українська](#українська)** · **[📊 Stats](#stats)**

</div>

---

<a id="english"></a>

## 🇬🇧 English

**CloudVisuals** is an independent, offline-first **Minecraft 1.21.11** Fabric port & fork of [EnoughVisuals](https://github.com/Wounsee/enoughvisuals-1.21), cleaned of legacy backends and telemetry, with new visuals, UI modes, and lightweight 3D cosmetics.

### Features
- **ClickGUI (`Right Shift`)** — frosted-glass UI with **Window** and **Lists** modes (`Client → HUD → Menu Style`), custom main menu, and `UK / EN / RU` languages.
- **Visuals & Shaders** — `JumpCircle`, `ChinaHat`, `TargetESP`, `ShaderHands`, `WorldTweaks`, `Blur`, `Animations`, `Trails`, `FreeLook`, and more.
- **Customizable HUD** — draggable Watermark (every element toggleable), Target HUD, Effects, Binds, Cooldowns, Armor, Inventory, Media Player, Custom Hotbar.
- **3D Cosmetics & Sync** — 26 built-in animated Bedrock models (hats, wings, pets), custom folder `.minecraft/cloudvisuals/cosmetics/`, and opt-in friend sync (`Client → CosmeticSync` + `tools/cosmetic_sync_server.py`).
- **Utilities** — cross-platform `DiscordRPC` (Linux/Windows/macOS), GPS waypoints & event sounds, Friends, Macros, Configs, `Optimization`.

### Install & Build
1. Install **Fabric Loader 0.18.4+** and **Fabric API** for **Minecraft 1.21.11**.
2. Drop `cloudvisuals-0.1 BETA.jar` into `mods/` and press **Right Shift** in-game.
3. Build from source (JDK 21): `./gradlew remapJar`

---

<a id="українська"></a>

## 🇺🇦 Українська

**CloudVisuals** — незалежний порт на **Minecraft 1.21.11 (Fabric)** і форк [EnoughVisuals](https://github.com/Wounsee/enoughvisuals-1.21), очищений від мертвого бекенду та реклами, з новими візуалами, режимом меню та легкою 3D-косметикою.

### Можливості
- **ClickGUI (`Right Shift`)** — скляний інтерфейс із двома режимами **Window** та **Lists** (`Клієнт → HUD → Режим меню`), кастомне головне меню та мови `UK / EN / RU`.
- **Візуали й шейдери** — `JumpCircle`, `ChinaHat`, `TargetESP`, `ShaderHands`, `WorldTweaks`, `Blur`, `Animations`, `Trails`, `FreeLook` та інше.
- **Налаштовуваний HUD** — Ватермарка (вимикається кожен елемент аж до лого), Target HUD, Ефекти, Бінди, Кулдауни, Броня, Інвентар, Медіаплеєр, Кастомний хотбар.
- **3D-косметика і синхронізація** — 26 вбудованих анімованих Bedrock-моделей (капелюхи, крила, улюбленці), папка для своїх моделей `.minecraft/cloudvisuals/cosmetics/` та ручна синхронізація з друзями (`Клієнт → CosmeticSync` + `tools/cosmetic_sync_server.py`).
- **Утиліти** — кросплатформний `DiscordRPC` (Linux/Windows/macOS), GPS-мітки зі звуками, Друзі, Макроси, Конфіги, `Optimization`.

### Встановлення та збірка
1. Встановіть **Fabric Loader 0.18.4+** та **Fabric API** для **Minecraft 1.21.11**.
2. Закиньте `cloudvisuals-0.1 BETA.jar` у папку `mods/` — меню на **Right Shift**.
3. Збірка з коду (JDK 21): `./gradlew remapJar`

---

<a id="stats"></a>

## 📊 Project Statistics / Статистика

| Metric / Показник | Value / Значення |
| :--- | :---: |
| **Version / Minecraft** | `0.1 BETA` · `MC 1.21.11` (`Fabric 0.18.4`, `Java 21`) |
| **Java Files / Java-файлів** | **261** (`47,574` lines) |
| **Mixins / Міксинів** | **61** (`3,776` lines) |
| **GLSL Shaders / Шейдерів** | **57** (`3,251` lines) |
| **Modules / Модулів** | **72** (`Visual` · `Utils` · `Client`) |
| **HUD / 3D Cosmetics** | **10** HUD elements · **26** 3D models (`4` hats, `8` wings, `14` pets) |
| **Languages / Мов** | **3** (`uk_ua`, `en_us`, `ru_ru`) |

<div align="center">

Based on [EnoughVisuals](https://github.com/Wounsee/enoughvisuals-1.21) · Licensed under [GNU GPL v3](LICENSE)

</div>
