<div align="center">

![Complexify Banner](assets/banner.png)

<img src="assets/logo.png" width="85" alt="Complexify Logo" />

# Complexify

**Skyblock HUDs, trackers, and quality-of-life tools for Complex Gaming.**

[![Minecraft 1.21.11](https://img.shields.io/badge/Minecraft-1.21.11-white?style=for-the-badge&logo=minecraft&logoColor=black)](#installation)
[![Fabric Loader](https://img.shields.io/badge/Fabric-0.18.4+-ED1C24?style=for-the-badge&logo=fabric&logoColor=white)](#installation)
[![Java 21](https://img.shields.io/badge/Java-21-white?style=for-the-badge&logo=openjdk&logoColor=black)](#installation)
[![License: MIT](https://img.shields.io/badge/License-MIT-ED1C24?style=for-the-badge)](LICENSE)
[![Server: Complex Gaming](https://img.shields.io/badge/Server-Complex_Gaming-white?style=for-the-badge)](#)

</div>

---

## Installation

- **Modpack (Recommended):**
  - **1.21.11:** [Prism Launcher (`.zip`)](https://github.com/Jlorenzoo/complex-skyblock-tools/releases/download/v2.0.261/Full-Pack-Prism-1.21.11.zip) &nbsp;-&nbsp; [Modrinth App (`.mrpack`)](https://github.com/Jlorenzoo/complex-skyblock-tools/releases/download/v2.0.261/Full-Pack-Modrinth-1.21.11.mrpack)
  - **26.2:** [Prism Launcher (`.zip`)](https://github.com/Jlorenzoo/complex-skyblock-tools/releases/download/v2.0.261/Full-Pack-Prism-26.2.zip) &nbsp;-&nbsp; [Modrinth App (`.mrpack`)](https://github.com/Jlorenzoo/complex-skyblock-tools/releases/download/v2.0.261/Full-Pack-Modrinth-26.2.mrpack)
- **Standalone Mod** *(drop into `.minecraft/mods`, requires Fabric Loader 0.18.4+ & Java 21 for 1.21.11, or Fabric Loader 0.19.5+ & Java 25 for 26.2)*:
  - [Minecraft 1.21.11 (`.jar`)](https://github.com/Jlorenzoo/complex-skyblock-tools/releases/download/v2.0.261/skyblock-toolkit-2.0.261+mc1.21.11.jar) &nbsp;-&nbsp; [Minecraft 26.2 (`.jar`)](https://github.com/Jlorenzoo/complex-skyblock-tools/releases/download/v2.0.261/skyblock-toolkit-2.0.261+mc26.2.jar) &nbsp;-&nbsp; [All releases](https://github.com/Jlorenzoo/complex-skyblock-tools/releases)
- **Lunar Client (Minecraft 1.21.11):** Download the [Lunar Client modpack (`.mrpack`)](https://github.com/Jlorenzoo/complex-skyblock-tools/releases/download/v2.0.261/Complexify-Lunar-1.21.11.mrpack). In Lunar, open **Create Profile → Import from Filesystem** and choose **Install All Files** when prompted. Open Complexify in-game with `/complexify` (or change the keybind if Lunar already uses Right Shift).
- **In-Game Updater:** New releases show an update banner in chat. Run `/complexify update` or click the banner to download and apply updates when you restart Minecraft.

---

## Controls & Shortcuts

| Key / Command | What it does |
| :--- | :--- |
| **`Right Shift`** *(or `/complexify`)* | Open the Complexify settings menu |
| **`/complexify hud`** *(or **Edit HUD** button)* | Drag, resize (scroll), reorder, and hide any HUD element |
| **`Ctrl+F` / `Cmd+F`** | Search settings (`Esc` clears search before closing) |
| **Hold `` ` `` (Backtick)** *(in-game)* | Open the live hourly earnings breakdown |
| **Hold `` ` `` (Backtick)** *(in a chest, shulker, hopper, dispenser or dropper)* | Show the open container and **Current Haul** fish totals |
| **Hold `Tab`** *(in `/ah` or `/bw`)* | Show market price glows and item tier numbers |
| **Hold `Tab`** *(over any item)* | Pin the tooltip to drag-copy text or formatting codes (`Ctrl+C`), or see crate info |
| **`F6`** *(tap / hold + scroll wheel)* | Toggle Blackout screen dimming; hold + scroll adjusts darkness |
| **`B`** *(default)* | Toggle Fullbright |
| **Sell All keybind** *(unbound by default)* | Run `/sellall` with one key (set in **Utilities → Keybinds**) |

---

## Features

---

### Settings Menu & HUD Editor

<div align="center">
  <img src="assets/screenshots/hub-redesign.gif" width="720" alt="Complexify Settings Menu & HUD Editor" />
</div>

- **Organized Categories:** Grouped into **Gameplay** (*Trackers, Fishing*), **Economy** (*Boosters, Current Haul, Stats, Prices*), and **Interface** (*HUD & Overlays, Utilities*).
- **Dark & Light Themes:** Switch between Dark and Light modes anytime, with live HUD style previews right next to each setting.
- **Edit HUD (`/complexify hud`):** Drag widgets anywhere on screen, scroll over supported HUDs to resize (`60%–150%`), reorder earnings rows, or click the eye icon to hide what you do not need.
- **Custom Menu Colors:** Edit `config/complexify-appearance.json` to change menu colors, sizes, or corner radius without restarting.

---

### Live Earnings, XP & Harvest

<div align="center">
  <img src="assets/screenshots/income-tracker.gif" width="720" alt="Live Earnings, XP & Harvest HUD" />
</div>

- **Top Bar Layout (Default):** Shows your hourly **Money**, **Harvest**, and optional **XP** in one compact top-left bar (`Top bar`, with `Clean text`, `Unified card`, `Slim strips`, and `Classic pills` also available).
- **Counts Extra Drops:** Combines cash/sell-wand income with **Gold Shards**, **Vote Keys**, and **Realm crops**, with small icons showing which sources are active.
- **Hold Backtick (`) for Breakdown:** Reveals base + boosted money, shards/hr, Vote Keys/hr, and Realm crop value with each source's percentage share.
- **Passive Tracking:** Reads scoreboard, chat, and action-bar updates without sending extra commands.

---

### Fishing Catch Popups & Alerts

<div align="center">
  <img src="assets/screenshots/ingame-fishing-signals.gif" width="720" alt="Fishing Catch Popups Above Hotbar & Rod Alerts" />
</div>

- **Catch Popups Above Your Hotbar:** Displays each caught fish or bonus drop centered directly above your hotbar (`Floating pill`, `Borderless text`, or `Glass badge`). Checks world drops, inventory updates, and chat so catches never appear twice.
- **Custom Bite Sounds:** Choose from 12 bite sounds (`Pebble splash`, `Bobber dip`, `Hollow plop`, and more) with volume boost under **Fishing → Regular**.
- **Void Rod Alerts (`Fishing → Void Rod`):** Plays alerts at **30m max depth**, when a line snaps, or when the area is depleted.
- **Oni Rod Cursed Energy (`Fishing → Oni Rod`):** Tracks Cursed Energy progress with chimes at 2 catches left, 1 catch left, and full energy.
- **Live Fishing $/h:** Estimates your hourly fishing profit using `/pw` Fish Market or `/sell` shop prices.

---

### Auction House Price Glows & Tier Numbers

<div align="center">
  <img src="assets/screenshots/auction-overlays.gif" width="720" alt="Auction House Price Glows & Tier Numbers" />
</div>

- **Hold `Tab` in `/ah` or `/bw`:** Overlays only show while holding `Tab`, keeping menus clean during normal browsing.
- **Green, Amber & Red Glows:** Compares each listing against the 7-day market average — **green** below average, **amber** near average (`±20%` default, adjustable `±5%`–`±50%`), and **red** above average.
- **Item Tier Numbers:** Shows clear white tier numbers (`1–10`) in the top-left corner of seasonal items (configurable in **HUD & Overlays**).

---

### Overview & Fish Price History

- **Overview:** Open with `/complexify overview` or the first menu tab. Pin Gold Shard Banks, individual bank groups, Chef Timers, and a compact Current Haul summary without changing your in-game HUD.
- **Prices → Fish History:** Graphs the last 30 days of unboosted server `/sell` observations. Each point averages one cooked cod, one cooked salmon, one pufferfish, and one tropical fish. High/low compares with the preceding 30 days once three earlier checks exist.
- **Shared checks:** The Fish Market site supplies hourly shop quotes. You can still open `/shop 5` for a local manual reading. Gaps without a saved scan remain blank.

### Current Haul & Chest Scanner

<div align="center">
  <img src="assets/screenshots/current-haul.gif" width="720" alt="Current Haul Chest Scanner & Fish Market Comparison" />
</div>

- **Hold Backtick (`) in storage containers:** Shows fish in the open container and its readable shulkers on the left (updates as you move fish) and **Current Haul** on the right with **Add to Haul** and two-click **Reset Haul** buttons.
- **Scans Nested Shulkers & Artisan Fish:** Counts loose fish, cooked fish, fish inside shulker boxes, and **Artisan fish** bonus percentages from their tooltips.
- **`/sell` vs. `/pw` & Booster Check:** Applies your selected `/sell` bonuses (`+200% Booster`, `+15% Mission`, `+5% Pharaoh`, `+10% Pond`, `+10% Outpost PvP`), compares against live `/pw` player-shop rates in cash and GC, and shows whether a 15 GC booster is worth it.

---

### Island Gold Shard Banks

<div align="center">
  <img src="assets/screenshots/bank-tracker.png" width="720" alt="Island Gold Shard Bank Tracker" />
</div>

- **Updates Automatically:** Tracks shard deposits and minion refills from chat across your islands under **Trackers → Bank tracker**.
- **Custom Island Groups:** Group islands together (for example `Alt 1's Island`, `Alt 2's Island`, `Alt 3's Island`), rename groups, and drag each group independently in **Edit HUD**.
- **Red Low-Balance Highlight:** Marks any island below your shard threshold in red, with an option to only show groups that need refilling.

---

### Treasure Chest Timer & Tracker

<div align="center">
  <img src="assets/screenshots/ingame-treasure-hud.png" width="720" alt="Treasure Chest Timer & Active Chests vs Opened Loot" />
</div>

- **Auto-Syncs `/treasurechest`:** Silently reads the spawn countdown when you join or roll over a cycle, and handles **Spawned** status across `/is`, `/pw`, `/tomb`, `/realm`, and `/spawn`.
- **Active Chests vs. Opened Loot:** Discovered chests left to find (**Rare**, **Epic**, **Legendary**, **Mythical**) stay bright on top with dyed shulker icons and remaining opens, while already-opened rewards appear smaller and dimmed under **Opened** so you never mistake them for an unfound chest.
- **Loot Matching:** Matches shard amounts and chat broadcasts to the right chests and shows item icons next to found loot.
- **Last-30-Seconds Filter:** Optional **Only show last 30s** mode plus 5 HUD styles under **HUD & Overlays → Treasure chests**.

---

### Island Chef Timers

<div align="center">
  <img src="assets/screenshots/ingame-chef-hud.gif" width="720" alt="Island Chef Countdowns & Ready Toast" />
</div>

- **Starts Automatically:** Begins an island's Chef countdown from Chef deposit chat messages (`Alt 1's Island`, `Alt 2's Island`, etc.) and keeps ticking while you visit other islands or Realm.
- **All Islands or Next-Only Mode:** Show every active countdown at once or switch to **Next chef only** (`+N` badge) to save screen space.
- **Ready Alerts:** Plays a sound, optionally flashes screen borders, and shows a toast banner when any island's Chef is ready.

---

### Booster Timers & Coconut Alerts

<div align="center">
  <img src="assets/screenshots/ingame-booster-hud.png" width="720" alt="Money & XP Booster Timers & Coconut Toast" />
</div>

- **Separate Money & XP Bars:** Shows green **Money** and purple **XP** countdowns with 5 style options (`Unified card`, `Floating pills`, `Slim strips`, `Clean text`, `Classic bars`).
- **5-Second Reminder:** Pulses a subtle border right before an active booster runs out.
- **Coconut Alerts (`Boosters → Coconuts`):** Plays a chime and shows a toast when your coconut proc hits your chosen percentage threshold (`0%` default).
- **Booster History (`Boosters → History`):** Saves a log of coconut procs and booster earnings.

---

### Rune Cooldowns & Bone Leggings

<div align="center">
  <img src="assets/screenshots/ingame-seasonal-icons.png" width="720" alt="Rune Cooldowns Block & Bone Leggings Icons" />
</div>

- **Matches Your Earnings Bar (Default):** Replaces bulky floating server rune displays with the clean dark **Unified block** (`Compact bars`, `Detailed cards`, `Inline bar`, `Icon badges`, `Minimal text`, or `Server cards` also available).
- **Ready Sounds per Rune:** Separate toggles for **Soulmate**, **Shuffle Deck**, and other rune abilities with customizable sounds.
- **Bone Leggings Icon Badge:** Displays your dyed leggings sprite with a **Speed** or **Regen** icon and an optional ignition chime.

---

### Tool Stats & Rate Tests

<div align="center">
  <img src="assets/screenshots/seasonal-history.png" width="720" alt="Item Stats & Session History" />
</div>

- **Automatic Tool Tracking (`Stats → Item stats`):** Tracks `$/h`, Gold Shards, crops, and catches separately for each rod, hoe, or pickaxe once it starts earning.
- **Area Filter (`All` / `Overworld` / `Realm`):** Compare how much a tool makes in Overworld vs. Pharaoh's Realm.
- **Timed Rate Tests (`Stats → Rate tests`):** Run **1m**, **5m**, or **Free-run** tests for Money and XP, with a toggle to include or exclude XP boosters.

---

### Fish & Item Prices

All item and currency settings are under **Right Shift → Prices** (`Farming & GC`, `Fish (/pw)`, `Fish (/sell)`, `Shared`):

- **Live `/pw` Fish Market:** Pulls current player-shop fish prices and buyer warps automatically. Edit shared offers in **Prices → Fish (/pw)**, or turn off live estimates to use manual values.
- **`/shop 5` Fish Shop Reader:** Click **Open Fish Shop** to scan current `/sell` raw and cooked fish prices (plus optional background daily refresh).
- **Shared Price List:** Syncs community item prices and GC rates (`80M` default) automatically, with per-item toggles between **IGM / GC**, **piece / stack (64) / shulker (1,728)**, and **100K / 1M crops**.

---

### Clear Harvest Crop Visibility

<div align="center">
  <img src="assets/screenshots/ingame-clear-harvest.png" width="720" alt="Clear Harvest Ripe Crop Contrast" />
</div>

- **Easy Ripe Crop Contrast:** Desaturates and darkens immature wheat, carrots, potatoes, nether wart, and beetroots so fully grown crops stand out immediately.
- **1-Click Toggle:** Turn it on or off anytime in **Utilities → Display & AFK → Clear Harvest textures**.

---

### Chat Selection & Item Tooltip Copy

<div align="center">
  <img src="assets/screenshots/ingame-chat-selection.gif" width="720" alt="Chat Text Selection & Copy" />
</div>

- **Select & Copy Chat:** Click and drag across chat messages, double-click a word, triple-click a line, and press **`Ctrl+C` / `Cmd+C`** without breaking clickable links or commands.
- **Copy Formatted Item Lore:** Hover over any item, hold **`Tab`**, drag across lines, and press **`Ctrl+C`** (`Cmd+C`) to copy exact color/hex codes (`&c`, `&#54ACD2`, `&l`) for `/addloreline` — add **`Shift`** for plain text.
- **Crate Gear Info:** Hold **`Tab`** on crate items to check the original owner and date when present.

---

### Blackout Mode (`F6`) & Extras

<div align="center">
  <img src="assets/screenshots/ingame-blackout.png" width="720" alt="Blackout AFK Screen Dimming" />
</div>

- **Blackout Screen Dim (`F6`):** Tap `F6` to dim your screen (`0%–100%`) while AFK farming or fishing; hold `F6` + mouse wheel to adjust darkness in `5%` steps while sounds, chat, and `Right Shift` still work.
- **Display Toggles (`Utilities → Display & AFK`):** Built-in **Fullbright** (`B`), **Potion icons** toggle, and optional **Overlay chat** during Blackout.
- **Voice & Music HUD:** Optional `MUSIC + MIC` badge showing Simple Voice Chat status and currently playing music.
- **Custom Sounds (`Utilities → Chat & Sounds`):** Choose sounds and volumes (`0%–300%`) for fishing cues, Void/Oni rod alerts, coconuts, Chef timers, Rune cooldowns, Bone Leggings, and `/ah` sale notifications.
- **Auto-Join & Pack Preload (`Utilities → Updates`):** Optional auto-join to Complex Hub or Skyblock with cached server resource pack preloading.

---

## Building from Source

Requires **Python 3** and **Java 21** (or **Java 25** for the `--minecraft 26.2` target).

```bash
# Clone with full history (used for build versioning)
git clone https://github.com/Jlorenzoo/complex-skyblock-tools.git
cd complex-skyblock-tools

# Build the 1.21.11 jar and run all 36 Java tests
python3 build.py

# Run Python test suites
python3 tests/test_installer.py
python3 tests/test_updater.py
python3 tests/test_voicechat.py
python3 tests/test_profile_migration.py
python3 tests/test_package_pack.py
python3 tests/test_patch_delivery.py
```

See [DEVELOPMENT.md](DEVELOPMENT.md) for launcher setup, appearance config, and isolated display tests.

---

## License & Community

- Licensed under the [MIT License](LICENSE).
- Built for the **Complex Gaming** community.
