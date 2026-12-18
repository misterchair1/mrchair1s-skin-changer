# MrChair1's Skin Changer
**(Copyright verification for case 0-3554000041447 (Martin Viktor))**
A Fabric and NeoForge mod for switching custom skins and capes in-game, with cross-loader multiplayer sync.

[Modrinth](https://modrinth.com/mod/mrchair1s-skin-changer) | [CurseForge](https://www.curseforge.com/minecraft/mc-mods/mrchair1s-skin-changer) | [Discord](https://discord.gg/RgaQ555vXq) | [YouTube](https://www.youtube.com/@MrChair1) | [Ko-fi](https://ko-fi.com/mrchair1)

## Features

- **Skin & Cape Library:** Manage local PNG skins and capes with search, sorting, filtering, drag-to-reorder, and in-game rename/delete.
- **3D Preview & Model Overrides:** Preview skins and capes before applying them, and set per-skin arm models (`Auto`, `Wide`, `Slim`).
- **Loadouts:** 3 slots for saving skin, cape, and model combinations.
- **Fetch:** Download skins and capes in-game using a Minecraft username or a direct PNG URL.
- **Real Skin Vision:** Client-side toggle to hide custom overlays and see players' actual Mojang skins and capes (optionally including yourself).
- **Keybinds & Notifications:** Controls shortcuts for loadouts, random skin, toggling your cape, resets, and opening menus, with HUD notifications.
- **Persistence:** Equipped skins, arm models, and capes carry over across restarts and world switches.

## Commands

All commands are client-side with tab-completion for local skin and cape files. Use `/mrchair1sskinchanger` or `/msc` (only registered if no other mod or plugin claims `/msc`).

| Command | Description |
| :--- | :--- |
| `/msc help` | Lists available commands in chat |
| `/msc skin <name> [auto \| wide \| slim]` | Equips a local skin with an optional model override |
| `/msc cape <name>` | Equips a local cape |
| `/msc loadout <1 \| 2 \| 3 \| next>` | Applies a loadout or cycles to the next filled slot |
| `/msc reset [skin \| cape \| all]` | Resets active skin, cape, or both |
| `/msc toggle cape` | Hides your active cape and restores it next time |
| `/msc random` | Equips a random valid skin |
| `/msc vision [on \| off \| toggle]` | Controls Real Skin Vision |
| `/msc fetch <skin \| cape> <source>` | Fetches a skin or cape from a username or URL |
| `/msc open [menu \| loadouts \| fetch \| settings]` | Opens a mod screen |

## Installation

1. Install **Fabric** (Fabric Loader + Fabric API) or **NeoForge** for Minecraft `26.2`, `26.3`, or `26.4`.
2. Download the matching `.jar` for your loader from [Modrinth](https://modrinth.com/mod/mrchair1s-skin-changer) or [CurseForge](https://www.curseforge.com/minecraft/mc-mods/mrchair1s-skin-changer).
3. Drop it into your Minecraft `mods` folder.

## Building from Source

This Stonecutter multi-loader workspace builds **Fabric** and **NeoForge** targets for Minecraft `26.2`, `26.3`, and `26.4` from the shared codebase (requires Java 25).

Snapshot build:

```bash
./gradlew buildAndCollect
```

Release build (without `-SNAPSHOT`):

```bash
MOD_IS_RELEASE=true ./gradlew buildAndCollect
```

Collected output `.jar` files go to `build/libs/<version>/`.

## Bug Reports

Open an issue in the Issues tab. You can grab your version info using **Settings > Info (`i`) > Copy Info** in-game.

## License

Copyright (c) 2026 MrChair1. All Rights Reserved.

This repo is public for transparency and bug reporting. Do not copy, redistribute, re-upload, or reuse code or assets without written permission.
