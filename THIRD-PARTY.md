# Third-Party Notices & Origins

All modules in Skyblock Toolkit are original work authored by Jeremy (MIT License):

1. **Skyblock Toolkit Hub & Layouts**: Original work by Jeremy.
2. **Chat Selection & Copy (`com.skyblocktoolkit.chat`)**: Native, clean-room implementation written by Jeremy from scratch. (Replaces any previous external chat selection mods).
3. **Booster Code**: Developed from Money Booster HUD by Jeremy (MIT).
4. **Fishing Signals**: Developed from Fishing Pings by Jeremy (MIT).

## Menu typeface

[Inter 4.1](https://github.com/rsms/inter/releases/tag/v4.1) by Rasmus Andersson and the Inter Project Authors is distributed under the [SIL Open Font License 1.1](src/main/resources/assets/skyblocktoolkit/font/ofl.txt). The unmodified Medium and SemiBold TTFs from the release are packaged as `ui.ttf` and `ui_bold.ttf`. The license and copyright notice ship with the fonts.

## Pack dependency: Simple Voice Chat

The Prism pack includes the unmodified **Simple Voice Chat** mod by **Max Henkel**,
as a separate jar. It is not part of the toolkit's source or license.

- Project and download: https://modrinth.com/plugin/simple-voice-chat
- Source and license: https://github.com/henkelmax/simple-voice-chat
- Modpack permission (with credit): https://modrepo.de/minecraft/voicechat/faq
- Pinned Fabric release and download checksum: `modpack/voicechat.json`.

The mod is All Rights Reserved; its bundled third-party notices remain in its jar.

## Full Fabric 26.2 teammate pack

`modpack/fabric-26.2.json` pins the upstream downloads and SHA-512 hashes. Each
dependency remains a separate, unmodified jar with its own license and notices:

- Fabric API — FabricMC contributors, Apache-2.0: https://modrinth.com/mod/fabric-api
- Simple Voice Chat — Max Henkel, credited above.
- Litematica — masa and sakura-ryoko, LGPL-3.0: https://modrinth.com/mod/litematica
- MaLiLib — masa and sakura-ryoko, LGPL-3.0: https://modrinth.com/mod/malilib
- ChatShot — DeDiamondPro, LGPL: https://modrinth.com/mod/chatshot
- YetAnotherConfigLib (YACL) — isXander and contributors, LGPL-3.0-or-later: https://modrinth.com/mod/yacl

The Modrinth pack downloads dependencies directly from their upstream CDN.
Minecraft and Fabric Loader are downloaded by the launcher and are not bundled.
