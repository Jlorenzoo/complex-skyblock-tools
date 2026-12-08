<div align="center">

![Complexify Banner](assets/banner.png)

<img src="assets/logo.png" width="85" alt="Complexify Logo" />

# Complexify 2.0

**The Precision Quality-of-Life HUD & Telemetry Suite for Complex Gaming Skyblock**

[![Release 2.0](https://img.shields.io/badge/Release-2.0-ED1C24?style=for-the-badge)](#installation)
[![Minecraft 1.21.11](https://img.shields.io/badge/Minecraft-1.21.11-white?style=for-the-badge&logo=minecraft&logoColor=black)](#installation)
[![Fabric Loader](https://img.shields.io/badge/Fabric-0.18.4+-ED1C24?style=for-the-badge&logo=fabric&logoColor=white)](#installation)
[![Java 21](https://img.shields.io/badge/Java-21-white?style=for-the-badge&logo=openjdk&logoColor=black)](#installation)
[![License: MIT](https://img.shields.io/badge/License-MIT-ED1C24?style=for-the-badge)](LICENSE)
[![Server: Complex Gaming](https://img.shields.io/badge/Server-Complex_Gaming-white?style=for-the-badge)](#)

</div>

---

## Installation

- **Modpack (Recommended):**
  - **1.21.11:** Prism Launcher ([`.zip`](https://github.com/Jlorenzoo/complex-skyblock-tools/releases/download/v2.0.259/Full-Pack-Prism-1.21.11.zip)) &nbsp;-&nbsp; Modrinth App ([`.mrpack`](https://github.com/Jlorenzoo/complex-skyblock-tools/releases/download/v2.0.259/Full-Pack-Modrinth-1.21.11.mrpack))
  - **26.2:** Prism Launcher ([`.zip`](https://github.com/Jlorenzoo/complex-skyblock-tools/releases/download/v2.0.259/Full-Pack-Prism-26.2.zip)) &nbsp;-&nbsp; Modrinth App ([`.mrpack`](https://github.com/Jlorenzoo/complex-skyblock-tools/releases/download/v2.0.259/Full-Pack-Modrinth-26.2.mrpack))
- **Standalone JAR** *(drop into `.minecraft/mods`, requires Fabric Loader 0.18.4+ & Java 21 for 1.21.11, or Fabric Loader 0.19.5+ & Java 25 for 26.2)*:
  - Minecraft 1.21.11 ([`.jar`](https://github.com/Jlorenzoo/complex-skyblock-tools/releases/download/v2.0.259/skyblock-toolkit-2.0.259+mc1.21.11.jar)) &nbsp;-&nbsp; Minecraft 26.2 ([`.jar`](https://github.com/Jlorenzoo/complex-skyblock-tools/releases/download/v2.0.259/skyblock-toolkit-2.0.259+mc26.2.jar)) &nbsp;-&nbsp; [All releases](https://github.com/Jlorenzoo/complex-skyblock-tools/releases)
- **Lunar Client (Minecraft 1.21.11):** Download [`Complexify-Lunar-1.21.11.mrpack`](https://github.com/Jlorenzoo/complex-skyblock-tools/releases/download/v2.0.259/Complexify-Lunar-1.21.11.mrpack) (see [all releases](https://github.com/Jlorenzoo/complex-skyblock-tools/releases) for newer patches). In Lunar, choose **Create Profile → Import from Filesystem**. When Lunar asks about unverified files, **Install All Files** keeps the official Complexify jar and Fabric API in the profile. Open Complexify in-game with `/complexify` or rebind the menu key under **Options → Controls → Key Binds** if Lunar uses Right Shift.
- **Upgrading from 1.x:** Complexify includes a built-in in-game auto-updater — click the update banner in chat (or run `/complexify update`) and restart Minecraft to jump straight to 2.0 while preserving all settings and stats history.

---

## What's New in 2.0

- **Complete UI & Branding Redesign:** Smooth custom TTF typography, crisp 9-slice cards, HD item/sprite icons, inline HUD style previews, instant **Dark & Light** theme toggle, and a full **Drag-and-Drop HUD Editor** with automatic edge anchoring.
- **Unified Earnings Stack & Backtick Breakdown:** Combines `Money/h`, `XP/h`, and `Harvest/h` into one reorderable HUD stack with 5 visual styles — hold **`` ` ``** (Backtick) anytime for an itemized hourly payout breakdown.
- **Auction House & Seasonal Slot Overlays:** Hold **`Tab`** inside `/ah` or `/bw` for subtle behind-item **green / amber / red** market price glows and crisp white tier numbers (`1–10`) in the top-left corner of seasonal items.
- **Current Haul & Live Fish Market:** Hold **`` ` ``** in any chest or shulker for live **This chest** and **Current Haul** valuation comparing `/sell` bonuses, Artisan fish grades, live `/pw` Fish Market offers, GC exchange offers, and booster profit verdicts.
- **Per-Island Gold Shard Bank Tracker:** Automatically tracks shard deposits and minion withdrawals across islands into draggable HUD groups with crimson low-balance warnings.
- **Floating Fishing Catch Popups:** Instant capsule/badge popups at the bobber the moment fish or bonus drops land, reconciled across world spawns, inventory pickups, and chat rewards.
- **Per-Island Chef Timers:** Auto-starts independent countdowns on ingredient deposits, persists across proxy teleports, and alerts you with Next-only badges, sounds, and toasts.
- **Redesigned Rune Cooldowns & Treasure Tracker:** 6 clean HUD styles replacing bulky server text displays, per-ability readiness chimes, silent background `/treasurechest` syncing, dyed shulker capacities, and loot pool matching.

---

## Controls & Shortcuts

| Input | Action |
| :--- | :--- |
| **`Right Shift`** *(or `Esc` → Complexify / `/complexify`)* | Open the Complexify 2.0 settings hub |
| **`/complexify hud`** *(or **Edit HUD** button)* | Drag, resize (scroll), reorder, and toggle visibility of every HUD widget |
| **`Ctrl+F` / `Cmd+F`** | Focus the settings search bar (`Esc` clears search before closing) |
| **Hold `` ` `` (Backtick)** *(gameplay)* | Expand the live **Earnings Breakdown** card (purse, shards, Vote Keys, Realm crops) |
| **Hold `` ` `` (Backtick)** *(chest / shulker)* | Show **This chest** & **Current Haul** panels with **Add to Haul** & **Reset Haul** |
| **Hold `Tab`** *(`/ah` or `/bw`)* | Show behind-item market price glows (green / amber / red) & seasonal tier numbers |
| **Hold `Tab`** *(over any item)* | Pin tooltip, drag-select & copy formatted codes (`Ctrl+C`, add `Shift` for plain text) or view crate origin |
| **`F6`** *(tap / hold + scroll wheel)* | Toggle **Blackout Focus Mode**; hold + scroll adjusts dimming opacity (5% per notch) |
| **`B`** *(default)* | Toggle **Fullbright** across caves and dimensions |
| **Sell All Keybind** *(unbound by default)* | One-press `/sellall` shortcut configurable in **Utilities → Keybinds** |

---

## Features

All gameplay HUDs support independent style presets, 60%–150% scaling, edge-aware anchoring, and clean Dark & Light hub theming via **Right Shift → HUD & Overlays** or **`/complexify hud`**.

---

### 2.0 Settings Hub & Drag-and-Drop HUD Editor

<div align="center">
  <img src="assets/screenshots/hub-redesign.gif" width="720" alt="Complexify 2.0 Settings Hub & Edit HUD" />
</div>

- **Organized 3-Group Sidebar:** **Gameplay** (*Trackers, Fishing*), **Economy** (*Boosters, Current Haul, Stats, Prices*), and **Interface** (*HUD & Overlays, Utilities*).
- **Live Style Previews:** Pick HUD layouts (`Unified card`, `Floating pill`, `Slim strips`, `Clean text`, `Top bar`, etc.) right next to their settings with real rendered previews.
- **Drag-and-Drop HUD Editor (`/complexify hud`):** Drag widgets anywhere, scroll over supported widgets to resize (`60%–150%`), reorder Earnings rows with arrow buttons, and click the eye icon to show or hide elements. Widgets automatically anchor to the nearest screen edge.
- **Live Appearance Overrides:** Edit `config/complexify-appearance.json` to hot-reload custom menu dimensions, radius, wording, or 18-field Dark/Light palettes without restarting Minecraft.

---

### Real-Time Income, Harvest & XP Trackers

<div align="center">
  <img src="assets/screenshots/income-tracker.gif" width="720" alt="Real-Time Income, XP & Harvest Trackers" />
</div>

- **Unified Earnings Stack:** Displays live **`Money/h`**, **`XP/h`**, and **`Harvest/h`** in one reorderable stack under **Trackers**, with 5 visual styles (`Clean text`, `Unified card`, `Slim strips`, `Top bar`, `Classic pills`).
- **Multi-Source Valuation:** Combines purse & sell-wand revenue with **Gold Shards**, **Vote Keys**, and **Realm crop** payouts — badge icons (`Gold Nugget`, `Tripwire Hook`, `Golden Hoe`) indicate active valuation sources.
- **Backtick Breakdown (`Hold `` ` `` `):** Expands a detailed breakdown card during gameplay showing Base + Boosted cash, shard rate × price, Vote Keys/hr, and Realm crop value with percentage share.
- **Zero-Command Telemetry:** Reads received scoreboard, chat, and action-bar updates without ever sending automated `/bal` commands.

---

### Fishing Signals, Catch Popups & Seasonal Rods

<div align="center">
  <img src="assets/screenshots/ingame-fishing-signals.gif" width="720" alt="Fishing Catch Popups & Rod Signals" />
</div>

- **Instant Floating Catch Popups:** Renders smooth capsule pills (`Floating pill`, `Borderless text`, or `Glass badge`) the instant a fish or drop spawns at your bobber, reconciling world spawns, inventory pickups, and chat rewards so items never duplicate.
- **Custom Bite Sound & Gain (`100%–900%`):** 12 crisp bite cues including `Pebble splash` (default), `Bobber dip`, `Water strike`, `Double knock`, `Muted splash`, `Hollow plop`, `Wooden tap`, `Cork pop`, `Water drop`, and more under **Fishing → Regular**.
- **Void Rod Telemetry (`Fishing → Void Rod`):** Instant **30-block max-depth chime**, **line-snap alert**, and **depleted area warning** audio cues.
- **Oni Rod Cursed Energy (`Fishing → Oni Rod`):** Reads the Cursed Energy boss bar and plays rising approach cues at 2 catches left, 1 catch left, and a full-energy chime at max charge.
- **Live Catch Valuation (`$/h`):** Rolling hourly fishing estimate powered by your choice of `/pw` Fish Market or `/sell` shop rates.

---

### Auction House Price Glows & Seasonal Tier Badges

<div align="center">
  <img src="assets/screenshots/auction-overlays.gif" width="720" alt="Auction House Price Glows & Seasonal Tier Badges" />
</div>

- **Tab-Only Slot Overlays:** Hold **`Tab`** inside `/ah` or `/bw` to reveal overlays while keeping menus spotless the rest of the time.
- **Market Price Glows:** Subtle rounded behind-item glows compare each listing against Complex's 7-day market average — **emerald green** below average (deals), **warm amber** within your configurable neutral range (`±5%` to `±50%`, default `±20%`), and **crimson red** above average.
- **Seasonal Tier Numbers:** Crisp white tier numbers (`1–10`) appear in the top-left slot corner on seasonal/crate gear across container screens, configurable under **HUD & Overlays → Auction & item overlays**.

---

### Current Haul, Chest Scanner & Live Fish Market

<div align="center">
  <img src="assets/screenshots/current-haul.gif" width="720" alt="Current Haul Chest Scanner & Valuation" />
</div>

- **In-Chest Live Overlay (`Hold `` ` `` `):** Hold Backtick inside any chest or shulker to display **This chest** on the left (updating live as you move items) and **Current Haul** on the right, with **Add to Haul** and two-click **Reset Haul** controls.
- **Full Shulker & Artisan Scanning:** Reads loose fish, cooked fish, nested shulkers (up to 34,560+ fish per chest), and **Artisan grades** from their `Sell Value` tooltip lines with grade-colored subtotals.
- **Sell Bonuses & Booster Profit Verdict:** Configure 5 independent `/sell` toggles (`+200% Booster`, `+15% Mission`, `+5% Pharaoh`, `+10% Pond`, `+10% Outpost PvP`) and compare `/sell` against the best `/pw` player-shop total in **IGM** and rounded **GC** — plus a clear profit/loss verdict against a 15 GC paid booster.

---

### Per-Island Gold Shard Bank Tracker

<div align="center">
  <img src="assets/screenshots/bank-tracker.png" width="720" alt="Per-Island Gold Shard Bank Tracker" />
</div>

- **Automatic Balance Parsing:** Tracks per-island Gold Shard deposits and minion refills automatically from chat under **Trackers → Bank tracker**.
- **Draggable HUD Groups:** Create named HUD groups (e.g. `Main Islands`), assign islands between groups, reorder or drag each group independently in **Edit HUD**, and scale cleanly.
- **Low-Balance Crimson Alerts:** Islands falling below your configurable shard threshold highlight in crimson red, with an option to only display groups that have an island under threshold.

---

### Treasure Chest Event Tracker

<div align="center">
  <img src="assets/screenshots/ingame-treasure-hud.png" width="720" alt="Treasure Chest Event Countdown & Loot Tracker" />
</div>

- **Silent Auto-Sync (`/treasurechest`):** Automatically queries `/treasurechest` in the background on load and cycle rollover without opening any visible screen, accurately tracking countdowns and **Treasure Chest Spawned** state across proxy teleports (`/is`, `/pw`, `/tomb`, `/realm`, `/spawn`).
- **Dyed Shulkers & Opens Left:** Displays discovered chests in **Rare**, **Epic**, **Legendary**, and **Mythical** order with dyed shulker icons, locations, and remaining opens (`3` for Rare/Epic, `2` for Legendary/Mythical).
- **Loot Pool Inference & Item Icons:** Matches shard reward ranges and broadcasts to eligible chests and renders observed server item icons (e.g. `110 shards (rare/epic)`, `Pharaoh's Sword (mythical)`).
- **Last-30-Seconds Mode & Styles:** Optional **Only show last 30 seconds** filter plus 5 HUD styles under **HUD & Overlays → Treasure chests**.

---

### Per-Island Chef Timers

<div align="center">
  <img src="assets/screenshots/ingame-chef-hud.gif" width="720" alt="Per-Island Chef Countdowns & Alerts" />
</div>

- **Auto-Start on Ingredient Deposit:** Detects Chef menus and server deposit messages (`✔ Deposited N ingredients`), binding each timer to its current island via scoreboard/teleport tracking.
- **Multi-Island & Next-Only Modes:** View every active island countdown at once or switch to **Next chef only** (`+N` badge) to keep your HUD compact across islands and Realm trips.
- **Ready Toasts, Flash & Sound:** Configurable duration (default `6h`) with optional sound cue, border vignette flash, and toast banner when any island's Chef finishes.

---

### Booster Timers & Coconut Activation Alerts

<div align="center">
  <img src="assets/screenshots/ingame-booster-hud.png" width="720" alt="Booster Countdown Timers & Coconut Toast" />
</div>

- **Independent Money & XP Clocks:** Separate green **Money** and purple **XP** countdown bars with 5 HUD styles (`Unified card`, `Floating pills`, `Slim strips`, `Clean text`, `Classic bars`), optional item icons, and server vs. personal booster tracking.
- **5-Second Expiry Reminder:** Subtle pulsing border reminder before active multipliers drop.
- **Coconut Threshold Chime & Toast (`Boosters → Coconuts`):** Plays a chime and slides in a toast banner once your coconut reaches your minimum percentage threshold (`0%` default alerts on all personal money boosts).
- **Bonus History (`Boosters → History`):** Logs coconut procs and booster earnings history per session.

---

### Rune Cooldowns & Bone Leggings HUD

<div align="center">
  <img src="assets/screenshots/ingame-seasonal-icons.png" width="720" alt="Rune Cooldowns & Bone Leggings HUD" />
</div>

- **6 Reflowed Rune HUD Styles (`HUD & Overlays → Runes & Gear`):** Replace Complex's floating world text displays with clean `Compact bars`, `Detailed cards`, `Unified block`, `Inline bar`, `Icon badges`, or `Minimal text` featuring equipped tool icons, or keep `Server cards`.
- **Independent Readiness Chimes:** Separate audio toggles for **Soulmate**, **Shuffle Deck**, and **Other seasonal abilities** with a selectable/previewable chime.
- **Bone Leggings Indicator:** Renders the actual captured leggings sprite (with dye & glint) overlaid with native **Speed** (boot) or **Regen** (heart) badges and an optional audio cue on Burning Rush ignition.

---

### Seasonal Tool History & Rate Tests

<div align="center">
  <img src="assets/screenshots/seasonal-history.png" width="720" alt="Stats Item History & Rate Tests" />
</div>

- **Zero-Setup Tool Ledger (`Stats → Item stats`):** Automatically recognizes earning tools (Oni Rod, Harvest Hoe, Void Pickaxe, etc.) once they produce positive cash, crops, shards, or catches — preserving custom server UUIDs, item models, and tooltips.
- **Area Breakdown (`All` / `Overworld` / `Realm`):** Splits and compares hourly cash, Gold Shards, crops, and catches across **Overworld** and **Pharaoh's Realm** sessions.
- **Timed Rate Tests (`Stats → Rate tests`):** Run **1m**, **5m**, or **Free-run** benchmarks measuring Money and Minecraft XP simultaneously, with an **Include XP boosters** toggle to isolate raw base efficiency.

---

### Live & Shared Economy Pricing

All pricing lives under **Right Shift → Prices** (`Farming & GC`, `Fish (/pw)`, `Fish (/sell)`, `Shared`):

- **Live Skyblock Fish Market (`/api/market`):** Automatically syncs top `/pw` shulker quotes and buyer warps on first use, when Prices opens, and every 12 hours — or switch off to enter manual `/pw` rates.
- **Fish Shop Scanner (`/shop 5`):** One-click **Open Fish Shop** reads all raw & cooked `/sell` quotes automatically (with opt-in **Daily fish price refresh** in the background while idle), falling back to published base rates or manual overrides.
- **Shared Community Price List (`Prices → Shared`):** Syncs community-updated item prices, GC exchange rates (`80M` default), and server-shop observations across Complexify 2.0 clients automatically.
- **Flexible Units & Currencies:** Toggle each item independently between **IGM** and **GC**, price shards/Vote Keys/fish per **piece**, **stack (64)**, or **shulker (1,728)**, and price Realm crops per **100K** or **1M** harvested crops.

---

### Clear Harvest Crop Visibility

<div align="center">
  <img src="assets/screenshots/ingame-clear-harvest.png" width="720" alt="Clear Harvest In-Game Crop Comparison" />
</div>

- **Instant Ripe Crop Contrast:** Built-in resource pack **90% desaturates & 25% darkens** immature wheat, carrots, potatoes, nether wart, and beetroots while keeping fully grown crops vibrant.
- **1-Click In-Game Toggle:** Toggle dynamically without leaving the server under **Right Shift → Utilities → Display & AFK → Clear Harvest textures**.

---

### Native Chat Selection & Formatted Tooltip Copy

<div align="center">
  <img src="assets/screenshots/ingame-chat-selection.gif" width="720" alt="Native Chat Text Selection & Clipboard Copy" />
</div>

- **Desktop-Style Chat Selection:** Click and drag across chat lines, double-click to select a word, triple-click to select a whole line, and copy with **`Ctrl+C` / `Cmd+C`** while preserving clickable `/commands` and links.
- **Formatted Tooltip Drag-Copy:** Hover any item in a container or inventory, hold **`Tab`** to pin the tooltip, drag across lines, and press **`Ctrl+C`** (`Cmd+C`) to copy exact server symbols and color/hex codes (`&c`, `&#54ACD2`, `&l`) for `/addloreline` — add **`Shift`** to copy plain text.
- **Extended Crate Tooltips:** Hold **`Tab`** over supported crate gear to inspect its original recipient and issue timestamp.

---

### Blackout Focus Mode (`F6`) & Quality-of-Life Utilities

<div align="center">
  <img src="assets/screenshots/ingame-blackout.png" width="720" alt="Blackout AFK Mode" />
</div>

- **Blackout Focus Mode (`F6`):** Tap `F6` to dim the screen (`0%–100%`) to prevent OLED burn-in and glare during AFK farming or fishing. Hold `F6` + mouse wheel adjusts opacity in `5%` notches; incoming chat, audio chimes, and `Right Shift` menu access remain active.
- **Display & AFK Toggles (`Utilities → Display & AFK`):** Built-in **Fullbright** (`B`), **Potion icons** visibility toggle, and passive **Overlay chat** filter during blackout.
- **Simple Voice Chat & Spotify Music HUD:** Optional `MUSIC + MIC` status pill showing active Simple Voice Chat state (Proximity, Group, Muted, PTT) and currently playing music.
- **Auction Sale Alerts & Custom Sound Library (`Utilities → Chat & Sounds`):** Customize alert sounds and volumes (`0%–300%`) independently for fishing bites, Void depth/snap/depleted cues, Oni Cursed Energy steps, coconut procs, Chef timers, Rune cooldowns, Bone Leggings ignition, and Auction House sales.
- **Auto-Join & Server Pack Preload (`Utilities → Updates`):** Optional startup auto-join to Complex Hub or Complex Skyblock with automatic cached Complex server resource-pack preloading and 1-click mod updates (`/complexify update`).

---

## Building from Source

Requirements: **Python 3** and **Java 21** (or **Java 25** for the legacy `--minecraft 26.2` target).

```bash
# Clone the full Git history (required for commit-count versioning)
git clone https://github.com/Jlorenzoo/complex-skyblock-tools.git
cd complex-skyblock-tools

# Build the 1.21.11 mod JAR and run all 36 Java regression suites
python3 build.py

# Run Python verification suites
python3 tests/test_installer.py
python3 tests/test_updater.py
python3 tests/test_voicechat.py
python3 tests/test_profile_migration.py
python3 tests/test_package_pack.py
python3 tests/test_patch_delivery.py
```

For launcher migration, live appearance hot-reloading, and isolated Xvfb menu verification, see [DEVELOPMENT.md](DEVELOPMENT.md).

---

## License & Community

- Distributed under the [MIT License](LICENSE).
- Built with ❤️ for the **Complex Gaming** community.
