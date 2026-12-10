# Complexify — Design System & Style Guide

Welcome to the **Complexify** design guide. This document establishes the visual language, design principles, color tokens, HUD specifications, and interface standards for all Complexify modules.

---

## 1. Brand Identity & Philosophy

Complexify’s visual identity is inspired by high-performance esports HUDs and modern precision instrumentation, as seen in [`assets/logo.png`](assets/logo.png) and [`assets/banner.png`](assets/banner.png).

```
   ┌─────────────────────────────────────────────────────────────┐
   │                     [ TELEMETRY ]                           │
   │                          ▲                                  │
   │                    /───────────\                            │
   │                   /  COMPLEXIFY \   ◄── Bold Crimson Red    │
   │                  │  CLIENT SUITE │  ◄── Crisp Pure White    │
   │                   \─────────────/                           │
   │                          ▼                                  │
   │               Carbon Slate & Crimson Glow                   │
   └─────────────────────────────────────────────────────────────┘
```

### Core Principles
1. **Separation of HUD and Menu**:
   - **In-Game Gameplay HUD**: Green money and purple XP timers, neutral stat pills and white readouts. The optional final-five-second cue keeps the timer's identity and uses a soft outline rather than an urgent red flash.
   - **Modpack Menu & Hub**: The unified Crimson Red and Crisp White brand theme.
2. **Dark-Room Balance (Anti-Eye Strain)**:
   - Keep large surfaces neutral; reserve vivid crimson and white for small controls and branding.
   - Structural rails and selected markers use artwork crimson (`#E5254A`); text accents use contrast-adjusted crimson and rose.
   - Text uses crisp silver-white (`#F5F6FA`) and handles use white with gentle luminance to keep late-night sessions comfortable in completely dark rooms.
3. **Official Modpack Branding**:
   - The official emblem from [`assets/logo.png`](assets/logo.png) (with transparent background) is embedded directly into the header/sidebar of the toolkit UI.

---

## 2. Color Palette & Tokens

All menu colors are defined in [`ToolkitPalette.java`](src/main/java/com/skyblocktoolkit/ToolkitPalette.java), selected through `ToolkitTheme.palette()`. Avoid fixed menu colors so both modes remain consistent.

The menu header switches between **Dark mode** and **Light mode** using a compact pill with a sun on the left and a crescent moon on the right. Both icons remain visible; a crimson segment with a white icon marks the active mode. The control retains its current mode label for narration and a tooltip describing the next mode. Dark remains the default; the choice persists as `lightMode` in `skyblocktoolkit.json`. Changing it rebuilds the current page immediately without changing its scroll position or other module settings.

| Palette accessor | Dark / red | Light / red | Purpose |
| :--- | :--- | :--- | :--- |
| `panel()` | `#101218` | `#F4F5F9` | Main panel |
| `sidebar()` | `#0A0B0F` | `#ECEEF4` | Sidebar |
| `surface()` | `#171A23` | `#FFFFFF` | Controls and fields |
| `hover()` | `#202431` | `#F0F2F8` | Hover / focus fill |
| `text()` | `#F5F6FA` | `#14171F` | Primary text |
| `muted()` | `#9BA3B5` | `#50586B` | Secondary text |
| `accent()` | `#FF5C78` | `#BE183B` | Brand, selection, focus |
| `accentSurface()` | `#2B121B` | `#FCEBEF` | Selected navigation fill |
| `accentTrack()` | `#E5254A` | `#D81E42` | Enabled switch / slider |
| `border()` | `#262B38` | `#D5DAE5` | Subtle panel / control edge |
| `error()` | `#FF6B81` | `#B01938` | Invalid input |

The hub uses the official shield emblem, neutral surfaces and a thin rounded frame. Desktop navigation uses small icons alongside the category labels. The active category uses a crimson marker and a tinted fill. Compact layouts keep the theme switch and use a single row of short category labels. Section tabs sit above the scrolling settings and keep a crimson underline on the selected section.

Light mode uses an off-white canvas, white controls and deep ink text. Dark mode uses an obsidian canvas with a slightly lighter surface for controls. Rounded borders and a subtle top highlight distinguish cards from the panel. Toggles and slider thumbs stay white against their tracks. History, rate tests, inputs and detail screens use the same palette.

`ToolkitPaletteTest` checks at least 4.5:1 contrast for primary and secondary text across menu surfaces, selected navigation, invalid input and colored timer status. Money/XP status text uses darker semantic colors in light mode; the gameplay HUD keeps its existing green/purple identity.

---

## 3. In-Game HUD Architecture

HUD elements remain clean, neutral, and easy on the eyes during active gameplay, farming, and fishing.

### 3.1. The Booster Progress Bars
- Money and XP have independent clocks and visibility settings. Render only enabled, active effects, money first and XP beneath it with a 24px row spacing. A single visible effect occupies the first row.
- Money uses `ToolkitTheme.MONEY_TIMER` (sage green), XP uses `ToolkitTheme.XP_TIMER` (soft purple); each has matching track/highlight/shadow tokens.
- The optional five-second reminder starts disabled. When enabled, append a muted `· ending` cue and a slowly pulsing, low-opacity outline to that timer only. Keep its identifying color; do not flash the screen or play audio.
- The HUD editor previews both effects, with separate eye controls and a shared draggable anchor.
- **Dimensions**: `104px` wide × `5px` high (with 1px outer black contour).
- **Segment Dividers**: Quarter notches at 25%, 50%, and 75% (`0x80000000`).
- **Label Typography**: `Money +39%: §f0m 42s` / `XP +150%: §f2m 10s`, with a type-colored prefix and white duration.

### 3.2. Booster Notifications

Activation, coconut and ending banners use a compact 30px-high toast near the top edge, away from the crosshair. Use regular-size sentence-case text, a muted detail line, and a tiny sage/purple status mark. In gameplay, the toast uses translucent obsidian glass (`0xD80D0F14` with `0x28FFFFFF` border); when over any open screen, it switches to opaque obsidian (`0xF40B0D12`) with a `0x44FFFFFF` border and subtle drop shadow. When menu top/side margins are too tight, `ToolkitScreen` toasts anchor cleanly in the empty header space to the left of the sun/moon theme switch (bounded between the page title and switch) rather than overlapping body controls. Fit long source names to the viewport with an ellipsis and fade text together with the surface. Existing banner/flash preferences and timing remain independent.

### 3.3. Rate Test & Stat Overlays
- **Pill & Card Containers**:
  - Background: `0x980B0D12` (`HUD_GLASS_BG`, obsidian translucent pill) / `0xB80B0D12` (`HUD_GLASS_CARD` for multi-line overlays).
  - Border: `1px` chamfered/rounded outline `0x26FFFFFF` (`HUD_GLASS_BORDER`).
  - Padding: Single-line readout pills use `3px` horizontal padding (`x - 3, y - 2, w + 6, 13`), while `TreasureChestTracker` multi-line glass cards use symmetric `5px` horizontal and `4px` vertical padding (`-5, -4, w + 10, rows * 12 + 5`).
- **Labeling**:
  - Running: `§eRate Test: §f{mm:ss} §7({rate}/h)`
  - Prep Countdown: `§eStarting in §c§l{n}s...`
  - Completed: `§aTest Done: §a§l{rate}/h`

- **Crop Average**: `Crops (60s): ${rate}/h` in clean neutral white `0xFFFFFFFF`, adaptively calculating over active duration up to 60s.
- **Fishing Estimate**: `Fishing est. ({window}): ${rate}/h` in clean neutral white `0xFFFFFFFF`.
- **XP Average**: `XP (60s): {rate} XP/h` or `XP base (60s): {rate} XP/h`, with independent visibility and position, throttled to 1-second display updates and adaptively calculating over active duration up to 60s. It can appear alongside either money HUD; the XP booster preference is shared with the Minecraft XP rate-test view.
- All three HUD elements support click-and-drag re-positioning via the HUD Layout Canvas (`Shift` menu → **Edit HUD**), preserving the `10x10` visibility eye pill at `x + pw + 5`.
- Rate tests offer segmented, bordered **Money** and **Minecraft XP** tabs, the existing duration choices, and a palette-backed **Include XP boosters** pill for XP. Both measures share the same sample clock. The XP view shows actual or base XP/hour, XP gained and booster bonus. Compact screens scroll the body while keeping Start/Stop and Done fixed. HUD previews stay outside the rate-test controls.

---

## 4. Menu & Lunar-Style Navigation Hub

The desktop sidebar keeps related destinations together. A fresh menu opens to Farming. Each category opens directly to its first or last selected section.

| Group | Category | Sections |
| :--- | :--- | :--- |
| Gameplay | Farming | Crops & HUDs, Shards & Realm |
| Gameplay | Fishing | Regular, Void Rod, Oni Rod |
| Gameplay | Boosters | Timers & alerts, Coconuts, History |
| Economy | Current Haul | Saved chest scans, /sell and /pw values, booster comparison, sell bonuses |
| Economy | Stats | Item stats, Rate tests, XP & Mining |
| Economy | Prices | Farming & GC, Fish (Shop, Player shops, History), Shared |
| Interface | HUD & Overlays | All HUDs, Earnings & Voice, Runes & Gear, Treasure |
| Interface | Utilities | Keybinds, Display & AFK, Chat & Sounds, Updates |

The hub fits a 600 × 400 GUI-pixel frame by default. When the frame is narrower than 480 pixels or shorter than 310 pixels, the categories move to a compact row with shorter labels. Compact section tabs keep full names for narration and tooltips.

Use 20px control targets with a 30px row rhythm. Described toggles use a 28px target, with muted helper text below the title and the switch aligned to the right. Sliders and short fields align to the right. Item cards retain native item rendering.

Section tabs and detail breadcrumbs stay fixed while settings scroll. History activations and item sessions use breadcrumbs to return to their lists. Escape clears a search or returns from a detail before closing the menu. Close and Edit HUD stay in the footer. Resetting the HUD positions, booster history or Current Haul requires confirmation.

Search looks across categories and opens live settings under clickable category and section headings. Ctrl+F or Cmd+F focuses it. Clearing the query restores the previous section and scroll position. A search result heading opens its section or detail page. Style and sound buttons beside their switches open dedicated controls. A style picker shows one live preview. Back restores the source section and scroll, including after using Edit HUD. Page Up and Page Down scroll the body when an input is unfocused.

### 4.1. Navigation Tabs
- **Default State**: Transparent surface and `palette().muted()` text.
- **Hover State**: `palette().surface()` rounded pill.
- **Selected Tab**:
  - Text: `palette().accent()`, with a `1px` `palette().accent()` focus ring only when keyboard-focused.
  - Inner fill: `palette().accentSurface()`.
  - Marker: subtle `2px` left crimson pill (`palette().brand()`) on sidebar tabs, or bottom crimson underline on compact horizontal tabs.

### 4.2. Toggle Switches
- **Track**: `24px` × `12px` rounded capsule.
  - Off: `palette().track()` with a `1px` `palette().border()` edge.
  - On: `palette().accentTrack()`.
- **Slider Thumb**: `8px` × `8px` rounded pill.
  - Both states: `palette().onAccent()`, with position indicating off/on.

### 4.3. Sliders
- **Track Background**: `palette().track()`.
- **Filled Track**: `palette().accentTrack()`.
- **Slider Knob**: `4px` × `6px` thumb using `palette().accent()`. Keep the track and percentage on the right, aligned with other setting values; mouse input must map to the visible track.

---

## 5. Minecraft Formatting Codes Reference

When writing in-game messages, tooltips, or HUD labels, adhere to this formatting standard:

| Code | Color Name | Standard Use |
| :--- | :--- | :--- |
| `§c` | Red (Crimson) | Brand tags, active multipliers (`§c+39%`), alert headers. |
| `§f` | White | Quantities, countdown timers, earnings amounts (`§f$1.2M/h`). |
| `§7` | Gray | Unit suffixes, secondary annotations (`§7/h`, `§7(60s)`). |
| `§8` | Dark Gray | Dividers, subtle brackets (`§8|`, `§8[`). |
| `§e` | Yellow | Temporary warnings or pending countdowns. |
| `§l` | Bold | Emphasized numbers or critical alerts. |

---

## 6. Implementation Checklist for New Features

When creating or modifying screens and HUD widgets:
1. **Always use [`ToolkitTheme`](src/main/java/com/skyblocktoolkit/ToolkitTheme.java)** for colors rather than raw hex literals.
2. **Keep HUD rendering lightweight**: use native `GuiGraphicsExtractor` primitives (`fill`, `outline`, `text`), avoiding heavy texture loads or allocations during the render loop.
3. **Respect both themes**: use `palette().accent()` for interactive accents, `text()` / `muted()` for content, and the corresponding surface tokens for containers. Avoid Minecraft's dark text shadows on light menu buttons.
4. **Ensure drag-and-drop support**: any new persistent HUD element should be registered with `ToolkitLayout` / `BoosterHudOverlay` so users can position it freely.
