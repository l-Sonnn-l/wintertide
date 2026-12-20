<div align="center">

<img src="src/main/resources/assets/wintertide/icon.png" width="128" alt="Wintertide Icon" />

# Wintertide

**A cozy, fully customizable winter & New Year atmosphere mod for Minecraft — 100% client-side.**

![Environment](https://img.shields.io/badge/environment-client-56c5ff?style=flat-square)
![Loader](https://img.shields.io/badge/loader-Fabric-dbd0b4?style=flat-square)
![Minecraft](https://img.shields.io/badge/minecraft-26.3-62b47a?style=flat-square)
![Java](https://img.shields.io/badge/java-25%2B-f89820?style=flat-square)
![License](https://img.shields.io/badge/license-MIT-blue?style=flat-square)

</div>

---

Wintertide brings snowstorms, glowing northern lights, festive music, winter-themed menus, and cozy seasonal details to your game — with **no server installation required**.

Every single feature can be toggled individually, tuned to your taste, or switched instantly using global presets.

> **AI Disclosure:** Artificial intelligence (AI) tools were **partially used** during the development of Wintertide — including assistance with coding, refactoring, debugging shader compatibility, and developing the procedural panorama renderer. All features, configs, and builds were reviewed, tested in-game, and finalized by the author.

---

## Features

| Feature | What it does |
| :--- | :--- |
| **3D Snowfall & Weather** | Two-layer falling snow across Overworld biomes with dynamic weather cycles (clear skies → light snow → snowfall → blizzard). |
| **World Snow Cover** *(optional)* | Client-side snow cover with layered relief, shore ice, foliage tinting, and optional Voxy LOD integration. Off by default. |
| **Procedural 3D Aurora** | Multi-layered wavy northern lights curtains rendered with additive blending so stars shine right through, styled with subtle Minecraft pixel steps. |
| **New Year Lobby Panorama** | Custom Bare Bones / Minecraft Live–style winter village panorama with a decorated spruce tree, northern lights, and players celebrating in the snow. Toggleable back to vanilla anytime. |
| **Winter Menus & HUD** | Festive menu snowfall and garlands plus `Frost Glass`, `New Year`, `Pixel Art`, and `Vanilla` styles for the hotbar, offhand, and containers. |
| **Music & Ambient** | Cozy winter/holiday music replacement, custom playlists, shuffle/loop controls, optional wind & snow-crunch footsteps, and an animated Now Playing widget. |
| **Atmospheric Grading** | Adjustable winter color grading (`Frosty Morning`, `Cozy Evening`, `Winter Tale`, `Arctic`, `Off`) that automatically softens when Iris shaderpacks are active. |
| **Seasonal Effects** | Cold breath vapor, fading snow footprints, cozy indoor/fire warmth shift, and blizzard frost vignette. |
| **Festive Extras** *(optional)* | Spruce tree garlands, Santa hats, shooting stars, sky fireworks, and a live New Year countdown widget. Off by default. |

---

## Settings & Interface

- Modern frosted **Liquid Glass** settings screen with live world backdrop blur and smooth animations.
- 5 built-in UI themes: `Midnight Frost`, `New Year Santa`, `Aurora Night`, `Obsidian Ice`, and `Light Frost`.
- Optional **Mod Menu** integration.
- Built-in localizations: **English**, **Russian**, **Ukrainian**, and **German**.

<details>
<summary><b>Global Presets</b></summary>

- **Full Immersion** — heavy snowfall, dynamic weather, client-side world snow cover, music widget, full atmospheric grading, and festive effects.
- **Balanced** — cozy dynamic snowfall, breath vapor, footprints, procedural aurora, frosted HUD/UI, and winter grading.
- **Max FPS** — lightweight snowfall with heavy visual extras disabled and minimal overhead.
- **Vanilla** — cleanly pauses all mod effects and restores vanilla visuals.

</details>

<details>
<summary><b>Requirements & Compatibility</b></summary>

- **Client-side only** (`environment: client`) — works on vanilla and modded servers.
- **Required:** Fabric Loader `>= 0.20.1`, Fabric API, Java `25+`, Minecraft `26.3`.
- **Optional / Compatible:**
  - **Sodium** — fully compatible.
  - **Iris Shaders** — shader-aware tone grading & aurora brightness, plus proper terrain normal handling for client-side snow cover.
  - **Voxy** — optional LOD shader snow integration when world snow cover is enabled.
  - **Mod Menu** — opens the settings screen directly from the Mods list.
  - **External audio downloader (`yt-dlp`)** — strictly opt-in, disabled by default.

</details>

## Building from Source

Requires **Java 25+**.

```bash
./gradlew build
```

The compiled mod JAR will be output to `build/libs/`.

## Credits & License

- **Author:** Son_n_n
- **License:** [MIT](LICENSE)
- **Font:** Ubuntu Font Family (`ui_regular.ttf`, `ui_medium.ttf`, `ui_bold.ttf`) by Dalton Maag / Canonical, licensed under the [Ubuntu Font Licence 1.0](https://ubuntu.com/legal/font-licence).
- **AI Notice:** AI tools were partially used for code/refactoring assistance, shader compatibility debugging, and the procedural lobby panorama renderer.
