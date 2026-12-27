# Developing Complexify

This is the source repository for the Minecraft 1.21.11 Fabric client mod, `skyblocktoolkit`. Open the repository folder as the coding project's root so its source, Git branch and `AGENTS.md` are available together.

The timer model lives in `BoosterTimers.java`. Money and XP have separate clocks and sidebar parsing. A parsed activation's exact percentage and duration stay authoritative until a new activation or disconnect; stale sidebar percentages, minute buckets and persistent labels cannot extend it. Known timers become inactive at their deadline, which also stops money bonus attribution and finishes history. Joining mid-effect still uses sidebar estimates or, without a duration, the sidebar's presence and removal grace. The legacy `BoosterManager` accounting methods refer to money only; XP activations must never replace the money ledger or count as a money boost. Hidden HUDs continue tracking. Visible active timers pack into money-then-XP rows. The five-second reminder is optional and disabled by default.

**Boosters** includes a coconut money sound (enabled by default) and a minimum booster percentage (default 0, meaning every money boost). The threshold is inclusive: 50 alerts for +50% and above. It requires a personal money activation correlated with a recently used coconut; XP, server boosters, other items and sidebar polling do not trigger it. Sound preview respects Minecraft's UI/master volume. **Sell all key** is available under Utilities → Keybinds, or Minecraft Controls → Skyblock Toolkit → Sell All (/sellall). It starts unbound, persists in Minecraft's `options.txt`, and sends one command for a consumed press during gameplay. Open screens and disconnected clients discard presses. Escape cancels toolkit key capture; Delete/Backspace unbinds it.

Hourly rate tests collect both money and Minecraft XP during the same 1-minute, 5-minute or free-run sample. Open **Stats → Rate tests**, select **Minecraft XP**, and use **Include XP boosters** to switch between actual gains and estimated base XP. XP uses the vanilla level/progress bar converted to points across level-ups; initial values, losses, death and reconnects establish new baselines rather than income. Base XP divides each gain by the XP booster multiplier active when observed. It removes the detected XP booster only. Spending and withdrawing XP are reflected as bar changes; XP gained from a withdrawal or command cannot be distinguished from earned XP. The optional 10-second XP/hour HUD and its booster preference are available under Mining, with independent visibility and placement in Edit HUD. Money accounting and its shop reconciliation remain independent.

Bone Leggings shows one server-item sprite with one mode badge: Minecraft's original Speed or Regeneration effect sprite, overlapping the bottom-right corner of the leggings. Badges render the native effect textures at 16×16 with their original colors and respect resource-pack overrides. A small rounded slate backing and a thin cyan (Speed) or rose (Regen) rim keep the mode visible against dark or busy scenery; the rest of the HUD remains transparent by default. The item has two mutually exclusive modes: it starts in regeneration, even when an ordinary Speed potion, beacon or other item is active. A personal Burning Rush ignition message while wearing the leggings selects Speed for any Roman-numeral tier. The server's cooldown message, unequipping the leggings or disconnecting returns the display to Regen. The mode persists between those messages even if the vanilla Speed effect expires or refreshes. There are no idle or combined states, and no duplicate leggings icons. The optional glass background remains off by default. Alternate display styles provide the mode name or just the mode badge. HUD editor bounds reserve the same space for both modes. The complete named server item stack is captured even while the HUD is hidden, retaining model components, leather dye and enchantment glint; the Seasonal card shares that same stack. Gray chainmail is only the fallback before a matching item has been observed in the current client session.

Farming keeps crop visibility and its HUD toggle together. Utilities → Keybinds owns the sell-all shortcut selector. Stats → XP & Mining owns Minecraft XP settings. Fishing has dedicated sections for the Void Rod and Oni Rod. Bone Leggings lives under HUD & Overlays. Occasional settings use named details groups within their topic. The XP HUD appears only after a measured gain and hides after five seconds without another gain. Snapped-line and ready-to-reel depth cues require a held fishing rod named Void Rod.

**HUD & Overlays → mcMMO timers** is on by default on Complex. Right-click a tool, then hit a matching block or mob within four seconds. The draggable HUD shows the active skill, then the held tool's cooldown. Green Terra, Super Breaker, Giga Drill Breaker, Tree Feller, Skull Splitter, Serrated Strikes and Berserk have separate clocks. The two axe abilities use the target to distinguish them. Switching to another tool of the same kind keeps its cooldown. Edit HUD and the main switch control visibility. Tracking continues while hidden.

A tilde marks estimates. A matching interaction can start an estimate even if the server denies the ability silently. Personal action-bar and system notices, a nearby activation sound after tool preparation, and a distinct Haste increase help correct the estimate. The mod never sends skill commands. Default estimates are 22 seconds active and 240 seconds of cooldown. Under **Edit**, choose an ability and set both times in seconds for your level and perks. Manual lengths override session estimates from skill stats or measured activations. Use **Clear this timer** after a false start. Disconnecting clears the timers and observations. Run `python3 tests/run_menu_linux.py --mcmmo --profile PATH` on the isolated Linux test host for settings and editor checks.

**HUD & Overlays → Cooldowns** has independent sound switches for **Soulmate**, **Shuffle Deck**, and **Other seasonal abilities**, all off by default. Choose or preview the shared chime on the same page. Complexify reads Complex's ability cards and personal rune messages, tracks each observed cooldown independently, plays one chime for completions in the same tick, and clears timers when the client changes servers or disconnects. Any rune tier can use its displayed countdown. Soulmate and Shuffle Deck can also start timers from their activation messages alone. The tracker accepts personal rune messages delivered as system or profileless chat and ignores old card readings immediately after an activation. A completed cycle still chimes if a new activation arrives before the next tick. The chime and its preview follow Minecraft’s UI and master volume.

**HUD & Overlays → Cooldowns** has a **Show rune cooldowns** switch. The switch preserves the selected display style, size and position. The eye in Edit HUD controls the same preference. **Server cards** uses Complex's original display. **Custom cards** shows compact rows with the server's rune names and remaining times, replacing the linked server card artwork, icons and progress bars. Drag the preview in Edit HUD to reposition it and scroll over the preview to resize it from 60% to 150%. Moving or resizing selects Custom cards. The sound switches work independently of HUD visibility.

Fishing → Regular has **Bite sound volume** (200% default, 900% maximum, 100% vanilla), **Catch popup** (enabled by default, with style options for borderless Floating pill / Borderless text, position presets for Above hotbar / Top left / Top right, live preview, and Edit HUD dragging), and a shortcut to **Fishing → Oni Rod**. Catch popups detect newly spawned caught fish and item entities at the bobber the moment a catch happens (before the item reaches your inventory) and reconcile chat rewards, world spawns, and inventory pickups so drops never duplicate, appending `xN` whenever more than one is caught in the same catch. The **Oni Rod full-energy chime** is on by default. The bite slider scales the vanilla bobber splash near your own hook while using a non-Void fishing rod. The **Bite sound** dropdown offers Bobber dip, Water strike, Double knock, Muted splash, Hollow plop, Wooden tap, Pebble splash, Ripple tick, Cork pop, Short splash, Vanilla splash and Water drop. **Preview bite sound** uses the current bite volume. Pebble splash is the default for new configs. Saved choices carry forward, including the old Vanilla splash setting and the conversion of Low ping to Water drop. Custom bite sounds follow the splash category and master volume and play without distance attenuation. The Oni cues read both numbers from the Cursed Energy boss bar. Two short notes rise as the observed charge step puts the bar an estimated two catches and then one catch from full. The longer chime plays once at the displayed maximum. The cues rearm when the bar reports a lower amount or disappears for at least a second. **Stats** shows gold shard totals and rates per hour and minute for each tool and session. Oni Rod counts come from personal Cursed Spirits and Gold Fish system reward messages received while the rod is in the main hand.

**Utilities → Sounds** selects and previews the sound for fishing bites, reel depth, snapped lines, depleted areas, each of the three Oni charge cues, coconut activations, auction sales, and Bone Leggings speed. Use the **Alert event** and **Alert sound** dropdowns to jump directly to a choice. The Fishing and Auction notifications sound controls also use dropdowns. Each alert saves its own selection. The existing feature previews use the same sound path as the library and the gameplay event, with the current volume and gain. The new defaults distinguish an upward cue, a warning, and confirmation. Classic choices are available in the selector. The five original auction sounds are still available under Auction notifications. Previously selected auction tones other than the old default Pling carry over. The preview button never fires the corresponding gameplay event or sends a command.

Muted splash, Hollow plop, and Wooden tap are pitched down and filtered from CC0 recordings by [VacekH](https://freesound.org/people/VacekH/sounds/189504/), [Elfman-Rox](https://freesound.org/people/Elfman-Rox/sounds/156907/), and [Krokulator](https://freesound.org/people/Krokulator/sounds/652615/). Bobber dip and Water strike use single CC0 impacts from [el_boss](https://freesound.org/people/el_boss/sounds/853278/) and [cribbler](https://freesound.org/people/cribbler/sounds/440432/). Double knock layers two differently pitched copies of the Wooden tap recording. The other bundled water and cork effects are edited CC0 samples from [deadrobotmusic](https://freesound.org/people/deadrobotmusic/sounds/609953/), [ssierra1202](https://freesound.org/people/ssierra1202/sounds/391948/), [milcahrawr](https://freesound.org/people/milcahrawr/sounds/622150/), [qubodup](https://freesound.org/people/qubodup/sounds/737233/), and [florianreichelt](https://freesound.org/people/florianreichelt/sounds/683102/). The other new effects are mastered or layered from Kenney's CC0 [Interface Sounds](https://kenney.nl/assets/interface-sounds) and [RPG Audio](https://kenney.nl/assets/rpg-audio). The isolated menu smoke test exercises every new sound event and preview route.

Farming → **Include gold shards in income** is off by default. Set **Gold shard** under **Prices** (accepts `125k`, `2m`) to add estimated item value to the crop HUD and Money rate tests. The Farming section shows the current connection's shard count and a rolling shard/hour rate; each rate test counts its own shards, so matching tests in normal farming and realms can be compared. Holy Cultivation and Withering Plague reward messages are parsed from observed server formats. Silent drops are detected from increases in the player's own inventory while holding a hoe and harvesting (sidebar activity or attack held), with menus excluded. Chat and inventory observations are reconciled within three seconds. Existing inventory, spending, chest transfers, fishing/mining reward messages and treasure broadcasts are not income. Picked-up shards during active farming can be included; inventory changes do not identify their source. Shard estimates never enter cash balances, booster bonus/history or XP; the cash booster preference does not multiply shard value. Tracking continues with inclusion off, and toggling/repricing recomputes the estimate. Connection changes clear inventory baselines and the rolling shard sample.

The settings hub opens to Overview on a fresh profile. Its sidebar starts with Overview, then groups Trackers and Fishing under Gameplay, Boosters, Current Haul, Stats and Prices under Economy, and HUD & Overlays and Utilities under Interface. Categories open directly to their first or last selected section. The menu key, launcher button and bare command restore the last view, including the scroll position, search, expanded details and any available item or history detail. Section tabs and detail breadcrumbs stay fixed while the content scrolls. Escape clears a search or returns from a detail before closing the menu. Ctrl+F / Cmd+F focuses search, where live controls can be edited directly. Keep the menu labels and sections in `ToolkitSearch` in sync. The offline menu check exercises every section in both themes and layouts, indexed settings, search and slider hit geometry.

**Prices** opens directly to the earnings values. **1 GC in IGM** starts at 80M. Each item starts in IGM and can switch independently to GC, using the exchange rate to carry over its current value. Changing the exchange rate later reprices GC quotes. Gold Shards, Vote Keys and manual player-warp quotes independently support prices per piece, stack (64 items) or full shulker (1,728 items). Existing quotes start per piece and switching units preserves their current value. Realm crops can switch between prices per 100K or 1M harvested crops, with the displayed amount rescaled to preserve the same value. Existing fish, shard and Vote Key prices carry over in IGM, and existing Realm prices stay per 1M. The earnings breakdown uses the selected crop and reward batch sizes.

**Use Fish Market prices** is on by default. Complexify reads the public `/api/market` feed from [Skyblock Fish Market](https://skyblock-fish-market.jlorenzoo.chatgpt.site/) on first use, whenever Prices opens, and once a minute while in-game or with the toolkit open. The menu shows the highest offered IGM per shulker and its `/pw` for each fish. **Fish Market offers** lists the ranked buyers for each fish. Expand a fish to see recent shop captures alongside manual offers. Each warp has one buyer row per fish category, with the latest per-fish and shulker quote for each raw or cooked variant in its details. The ranking uses the best full-shulker equivalent. Sale listings are available from the selling filter in Observed player shops. Use Current Haul for inventory totals. Manual entries can be edited with a revision-checked save for the selected fish. The in-game form takes IGM amounts such as `640k` or `16m`. Stale edits never overwrite the new site value. The player-warp quotes are normalized per fish for estimates. A failed refresh keeps the last market snapshot for the current client session. Before the first successful sync, the mod uses saved manual prices. Turning off the switch lets you edit and use those prices directly. The calculator and the toolkit share the same IGM per GC rate. Edits from either place apply on the next price refresh. **Track opened fish shops** reads public buy and sell offers when you open a recognized Complex player shop. A confirmed warp keeps its name and typed command through the server transfer. After a restart, the island sidebar can identify the island. Read offers are saved locally and recent pending uploads resume when the mod starts again. It never clicks or trades. Only the warp/island, shop owner, supported fish, exact unit, side, quantity, unit price, and observation time are sent; the actual typed warp command is included only when known. The calculator uses recent qualifying buy offers for its sale estimate. **Observed player shops** also lists recent captures by direction.

**Prices → Fish (/sell)** has one **Open Fish Shop** button. It opens `/shop 5` and reads the per-fish SELL lines without hovering. When the list shows two prices, Complexify records the first, before personal bonuses. **Use current shop prices** uses the last available quote and falls back to the [published base price](https://www.mc-complex.com/forums/vanilla/wiki-page/22/how-to-make-money-in-minecraft-skyblock-2026/). Editing an amount sets a manual override, and entering 0 leaves that fish unpriced. Bulk scanning preserves overrides. The Fish Market site supplies shared hourly shop quotes. Local manual scans still update your prices but do not upload quotes. A failed site request keeps the last saved prices. Clear the price field to restore automatic pricing. Opening an individual shop manually still reads its **Sell 1** control and shows the payout and estimate in the tooltip. **Fish estimate source** chooses between player-warp and server shop rates for Fishing and Oni Rod. **Current Haul** uses server shop rates for its `/sell` totals.

**Prices → Shared prices** reports the status of the public price list hosted by the Skyblock Fish Market site. All updated clients read it automatically at startup and once a minute. Edits to price amounts, currency and quantity units, the GC rate, and fresh server-shop observations update the list. The service validates edits and checks the list’s revision before writing. Clients keep using their saved values during an outage. Players choose their own estimate sources and earnings bonus toggles.

**Prices → Fish History** shows the same Amsterdam calendar days as the [public Fish History feed](https://skyblock-fish-market.jlorenzoo.chatgpt.site/). The last good shared snapshot remains readable during an outage. If no shared observations are available, the chart shows local checks instead. A history day requires a complete batch of the unboosted cooked cod, cooked salmon, pufferfish, and tropical fish shop quotes. The recorder sends these existing quote fields with the same observation time using the price sync above; there is no separate history upload, and no player name, account ID, or haul is included. Manual scans of the fish list can also supply a complete batch. Days without a real observation remain gaps.

Hold the **Earnings details** key (Backtick by default) in a chest, shulker, hopper, dispenser or dropper to see both totals beside the inventory. The left panel counts loose fish and fish inside readable shulkers as items move. Scans exclude the player inventory. **Current Haul** on the right shows saved scans. Both show fish counts, base and bonus-adjusted server sell estimates, and the best player-shop estimate. A tilde marks a partial total. Skipped shulkers are listed separately. Profit compares the counted fish after the full booster cost, with a tilde if boxes were skipped. Missing rates for counted fish block the comparison. **Add to Haul** saves the open container. Click **Reset Haul** below the right-hand total, then click **Confirm** to clear the saved scans. Release the key to cancel. You can scan the same container again after a reset. Outside containers, hold the same key during play or in the survival inventory to see **Your inventory**: hotbar, storage, offhand and readable shulkers. This live estimate does not add anything to saved Current Haul.

Current Haul records Artisan grades from the item name and their percentage from the item's **Sell Value** tooltip line, including fish inside shulkers. Each graded row shows only `Artisan <fish> (+bonus%)` coloured by grade (for example `Artisan Cod (+20%)` in green for Uncommon). The estimated subtotal is the count multiplied by the configured base price and the grade's percentage of normal value. If the tooltip percentage is missing, the scanner recognizes the documented Crude, Common, Uncommon and Mythical values and the observed 140% Rare value. An unrecognized percentage leaves that row unpriced. Remove and re-add older listings to capture their grade information. The summary shows base `/sell`, `/sell` with selected bonuses, and the best player-shop total in IGM and GC. Player-shop prices exclude Artisan bonuses. **Booster profit** shows the verdict, cost and how much the paid booster gains or loses against the better of unboosted `/sell` with selected free bonuses and the player-shop payout. The panel opens with compact fish counts and per-fish values above the payout totals, using two columns where the labels and amounts fit. Saved scans list the container name, fish count, estimated value and scan time. To refresh a saved scan, remove it with the corner cross and add the container again. The trash icon in the header asks for confirmation before clearing all scans. **Sell bonuses** saves five independent toggles. The +200% booster, +15% mission and +5% pharaoh start enabled for a 320% payout. The +10% Pond and +10% Outpost PvP bonuses start disabled. Selected bonuses add together on top of the 100% base. Cod and salmon each share a `/pw` rate across raw and cooked forms. The highest market quote per fish applies to the whole count, even a single fish when the highest rate comes from a shulker quote. The GC offer divides the complete player-shop total by the configured IGM per GC and rounds to the nearest whole GC, with halfway values rounded up.

**HUD & Overlays → Treasurechest timer** is an opt-in treasure module. With **Auto-sync timer (/treasurechest)** enabled (default), Complexify silently reads `/treasurechest` in the background once Skyblock loads (without requiring you to stop moving or stand still) whenever the countdown is unsynced or rolls over to an estimate, immediately extracts the clock lore (including **Treasure Chest Spawned**, displaying `Treasure · Spawned` with `(no data)` when no discovery broadcasts have been seen yet, and re-polling every 2 minutes until the next countdown starts) and closes the container without showing any screen. Opening the server's treasure menu manually also refreshes the **Next Chest Spawn** clock's lore. The synced countdown, discovered chests and recent rewards persist across Complex proxy teleports (`/is`, `/pw`, `/tomb`, `/realm`, `/spawn`, `/back`), clearing only on a real disconnect or server change. A “was discovered” broadcast identifies a chest, not the global spawn time, so it never resets the clock. **Only show last 30 seconds** hides the countdown (including the `Spawned` / `(no data)` status) until the final 30 seconds of each known or estimated cycle (off by default). Discovery details remain independent, and the HUD editor always shows a preview. Draggable HUDs (Treasure, Chef, Earnings, Rune cooldowns, Voice, Booster timers, Bone Leggings, Catch popup, Bank groups) automatically anchor to whichever corner or edge zone they are placed near (left/center/right, top/middle/bottom) so window resizes, GUI scale changes, and dynamic size changes never leave them drifting away from a corner. Tracking continues while the HUD is hidden.

Reward icons use the server's item stack from a chat item link, or an exact-name stack observed in the treasure menu or inventory. Minecraft applies the active resource pack to that stack, including its custom model data. Text-only rewards show a fallback icon until the corresponding stack is seen.

Discovered chests appear in Rare, Epic, Legendary, Mythical order with cyan, green, orange and purple shulker icons. Rare and Epic have three opens each. Legendary and Mythical have two each. Details disappear 120 seconds after each discovery by default (adjustable 30–300 seconds). Reward messages do not extend that deadline. **Reward pool estimates** checks compatible discoveries with space using the inclusive shard ranges (Rare 64–192, Epic 96–256, Legendary 128–320, Mythical 192–384) and any rarity or location in the message. A reward with one compatible chest uses one slot. When several chests fit, the HUD shows the possible remaining counts. Recent rewards appear below the chest rows in broadcast order with smaller inline sources, such as `110 shards (rare/epic)`. The label `(all)` marks an unrestricted pool when multiple eligible rarities remain. Each reward expires independently using the details duration, and the most recent rewards get priority when screen space is limited. The reward rows share a gray border on accented HUD styles. A message that identifies one chest by location and unambiguous rarity confirms the open. The module also has independent discovery details, background, 60–150% size, and draggable HUD placement with an eye control. Offline tests exercise real clock item components, frozen lore, reward matching, persistence, dragging, both themes and compact layouts.

`ToolkitPalette` defines independent light/red and dark/red menu palettes. `ToolkitTheme.palette()` selects the saved preference; the menu header switches it immediately. Detail screens and controls use the same palette. Gameplay HUD colors remain independent of the menu theme.

Blackout supports a tap to toggle and hold + mouse wheel to adjust opacity during gameplay (up darkens, down clears, 5% per notch). Scrolling activates the overlay without toggling it off, consumes the hotbar scroll, and saves opacity when the key is released. Open menus cancel pending taps. Right Shift opens Toolkit during blackout; the dimming returns when you go back to gameplay. Opening chat always shows its messages and input over blackout, including text selection and copying. **Overlay chat** controls whether passive incoming chat remains visible while the chat box is closed.

Rounded cash HUD rates wait for two consecutive displayed balance changes: the first change covers an unknown fraction of a bucket. Estimates average complete measured intervals over at least 60 seconds or three latest bucket durations, rather than treating unchanged hidden digits as zero income. Estimates expire after the longer of 60 seconds or twice the latest interval; gaps restart warmup. Omitted trailing zeroes (`79.19M → 79.2M → 79.21M`) preserve the ledger and average, including below a billion. Switching between unabridged cash and rounded balances establishes a fresh baseline. Booster and test boundaries preserve the actual rounded balance interval rather than compressing it into the latest activation. The Farming cash HUD weights recent observations more heavily and eases toward the resulting pace with a 2.5-second time constant. With boosters included, it projects that base pace using the currently detected money boost, so activation and expiry change the estimate as soon as the rate refreshes. Rounded balances still need complete measured intervals. Gold shard HUD rates use the confirmed shard count from the latest 60 seconds, multiplied by 60 to express shards per hour. The full-minute denominator applies from the first drop. Each confirmed drop changes the rate immediately and expires after 60 seconds. Inventory-only drops appear after the brief chat reconciliation window. Totals and rate-test receipts remain independent. No balance commands are sent.

## Pack menu checks

Run `python3 tests/run_menu_linux.py --pack-menus --profile /path/to/instance` in the isolated Linux test environment after remapping the client and menu smoke jars. This exercises the real title, options, audio and Complexify screens in both themes and sizes. The pause fixture uses native controls with an offline layout because the live menu needs a connected player to query server dialogs. The test also checks that disabling Modern menus persists.

The desktop and compact interfaces use the same icon set. Rebuild the Minecraft menu glyphs with `java scripts/MenuIcons.java` from the repository root. The game applies their theme colors at draw time.

## Build and verify

**Stats** (also `/toolkit stats`) recognizes earning tools automatically. No
registration, profile selection, Start/Stop or setup is required. Potential tools
are matched privately, but a new item is saved and shown only after an observed
positive cash gain, crop harvest, shard drop or confirmed catch. Harvests and drops
count even when their cash value is unknown. The library's Area filter shows only items
with actual results in that area. Named storage, armor and movement equipment do
not qualify just because they have custom names, lore or data. Unused tools never
add empty rows or new saved profiles.

Normal attack/use, active harvesting and casts measure the held tool's session
before its first result, avoiding an artificially short first-rate sample.
Switching tools closes the old session;
30 seconds without activity pauses recording. Returning to an item starts a new
session in its saved history, including after restarting Minecraft. Farming shards
are attributed only to hoe sessions, catches only to rod sessions, and generic
income is never copied to worn gear or off-hand items. The client cannot measure
an individual armor piece's contribution to a tool's income. Earlier empty entries
and broad-scan equipment records stay preserved on disk but are hidden from Stats.

Server item UUIDs/instance IDs are preferred; material and owner IDs are not unique
item IDs. Otherwise saved item data and inventory-location continuity distinguish
physical occurrences, including two matching tools present together. Completely
identical items with no unique server data can be ambiguous if moved/swapped while
unobserved. The UI tooltip describes this fallback; no manual workaround is required.
Tier/enchantment changes automatically receive separate histories. Durability,
repair cost and recognized harvest/catch/kill/XP/cooldown counters do not split a
history. Unknown custom-data or lore changes conservatively separate configurations.
Existing manually created histories are adopted when their item data matches.

Sessions also record **Overworld** or **Pharaoh's Realm** from the received sidebar.
The case-insensitive `Pharaoh's Realm` marker (including formatted text and curly
apostrophes) identifies Realm; a populated sidebar without it identifies Overworld.
A missing/empty sidebar is Unknown area. Entering/leaving Realm automatically
splits sessions without changing item identity. The Stats **Area** filter separates
money/shard averages, totals and history for All, Overworld, Realm and Unknown.
Old sessions retain Unknown because their historical location was not recorded.

History is saved separately in `config/skyblocktoolkit-item-stats.json`, scoped by
server and player UUID. Cash uses the existing reconciled balance ledger and its
known trade exclusions. Base cash removes the observed money booster per receipt.
This measures income while using the selected item, not the item's isolated bonus.
Only cash samples wholly within one session are assigned; ambiguous samples across
session boundaries are excluded. Shards use the existing chat/inventory deduplication
and their observation timestamps, including delayed delivery. Fish counts use
confirmed catches; their separate estimated value uses the prices in effect when
recorded. Session rows show date, duration and income per hour. The detail view
shows cash under the current booster preference and includes enabled gold shard
and Realm crop estimates at current prices. Only harvests recorded in Realm are
eligible for the Realm estimate. The detail view also shows harvest and catch
counts and rates. Session
time includes the 30-second inactivity grace and menus until paused. Average rates divide
combined rewards by combined session time. Restart closes unfinished sessions at
their last checkpoint, without counting offline time. Old booster history cannot
be backfilled to individual items.

Crop income remains visible while the received crop counter increases or the
player holds attack with a hoe during gameplay, even when a K/M/B balance has
not changed. Abbreviated balance gains span the time between displayed changes,
rather than the last sidebar poll. The crop HUD shows `Earning: $…/h`. A tilde marks rounded cash, a rate projected with boosters, or estimated
item value. A small nugget marks enabled gold shard estimates. The tripwire hook
appears while recognized Vote Key rewards contribute value to the displayed rate.
Enable Vote Keys in Farming → Shards & Realm and set their value in **Prices**. The Vote Key estimate uses
personal Cursed Spirits reward messages. Before a measurable rounded balance
gain, the HUD shows `waiting` or displays a crossed wheat icon when crop money is not registered alongside item value. Changing the balance's displayed
precision establishes a fresh baseline. Hidden digits cannot be reconstructed;
short tests and booster-boundary estimates remain limited by the printed balance
resolution. Longer samples covering several balance changes are more useful.
Tracking reads received data only and sends no balance queries or gameplay actions.

Hold the **backtick** key while the crop earnings HUD is visible to reveal its income
breakdown. The total and breakdown share the same rates. Base cash and the
boosted estimate appear when measured. Valued gold shards, Vote Keys and Realm
crops show the hourly quantity and price used. Release the key to collapse the
HUD. **Utilities → Keybinds → Earnings details key** and Minecraft's
Controls screen can both change the binding.

Money tracking also preserves received sidebar components and checks their text
hover for an unabridged balance within the visible balance's rounding bucket.
This can improve precision only when the server actually includes that value.
During farming/rate tests, a bounded local capture records money-related sidebar,
system-chat, action-bar and held-item lore text in
`config/skyblocktoolkit-income-observations.json`. It retains at most 16 distinct
strings per source (64 total), counts repeats, excludes unrelated text and clears
in-memory observations on connection changes. The local file is diagnostic
evidence, never an additional earnings source. It sends no requests, opens no
menus and automates no commands. Automated `/bal` polling is explicitly unwanted.

**Minecraft 1.21.11 / Java 21 is the maintained pack target.** Run
`python build.py` to compile/remap the shared features and run all Java regression
suites through the Gradle wrapper in [`versions/1.21.11`](versions/1.21.11/README.md).
Output: `versions/1.21.11/build/libs/skyblock-toolkit-<patch>+mc1.21.11.jar`.
Use a JDK 21 or newer (`JAVA_HOME`, or the configured `javac` JDK).
`python scripts/install.py --wait` installs that target by default into the
configured profile. Installer checks reject jars for a different known launcher
Minecraft version. Every commit receives a numeric patch version (`2.0.<full Git commit count>`).
`python scripts/build_version.py` prints the exact version. Commit before the final
build/install; the same source commit produces the same version on every machine.
Shallow clones are rejected; CI checks out full history. Keep the major/minor line
in `src/main/resources/fabric.mod.json`; change that line for an intentional larger update.
The patch component in that source template is replaced when building.

The feature sources/assets remain shared in `src/main`. The Gradle target adapts
26.2 API names and remaps the production 1.21.11 jar. Future feature work must
build and exercise the 1.21.11 pack. The updater selects release assets for the
running Minecraft version and checks jar metadata before replacement. The
`Fabric 1.21.11` workflow builds the jar, runs regressions and installer/migration
checks, and publishes a checksummed public GitHub Release on relevant main pushes.
The 26.2 workflow publishes its own compatible patch too. Releases stay drafts
until the jar and checksum are uploaded. Existing installed updaters already
understand these numeric versions and Minecraft-specific asset names. Only the
26.2 patch is marked GitHub Latest, preserving the original 26.2 updater that
used `/releases/latest` without a Minecraft compatibility filter; 1.21.11
clients select their own asset from the release list.
After pushing, wait for both build/publication jobs and verify their public assets;
a green local build alone does not deliver an update to another PC.
The updater checks on startup, every 15 minutes while running, and retries failed
checks after one minute. It notifies in chat after entering a world. `/toolkit update`
refreshes a previously up-to-date result; available updates still require clicking
to download and a restart to activate.

### Overview and search

Run `python3 tests/run_menu_linux.py --overview --profile PATH` with the remapped
smoke jar. The disposable client checks search headings and captures pinned cards
at both scroll limits in full and compact layouts and both themes. Overview uses
one snapshot for card measurements and rendering, refreshed every 200 ms and on
bank changes. The bank meters use the reported capacity and low-balance threshold.
Keep search entries static so their normalized text can be indexed once.
Ctrl or Cmd plus 1–9 opens a category in sidebar order outside text fields.

**Edit grid** opens a draft of the pinned widgets. Drag a card to move it or
drag the bottom-right grip to resize it. The bracket keys select a card, arrows
move it, and Shift plus arrows resize it. Width and height controls cycle through
one or two columns and one to four rows. Click the style button to switch between
Classic, Tinted and Minimal. The banner cycles through Activity, Earnings and Hidden.
Save writes the layout to the profile's `overviewGrid` preference. Cancel or
Escape discards the draft, including a reset. Manage pins still controls visibility.

Activity prioritizes outstanding treasure, ready chefs and low banks. The treasure
card lists observed discoveries for up to two hours, even after HUD details fade.
A range represents uncertain matches. Exhausted chests leave the list. The smoke
test covers resizing, collisions, changed styles, banner modes and saved layouts.

### Overlay editing and pack controls

In **Edit HUD**, click the three dots beside an overlay to reveal its controls.
The picker isolates that preview while open. Use the left and right arrows
to swap designs in place. Changes save immediately.
Click **Edit** for that overlay's appearance controls and preview. Back or Escape
returns to the same grid selection. Click outside the popup or press Escape to
dismiss it.

Each overlay offers two layouts. Earnings has a horizontal bar or a stacked card.
Booster timers have progress bars or countdown dials. Rune cooldowns have a
unified list or icon badges and retain the original server display as a third option.
Bank groups share a style. Previously saved designs still render until changed.

Press F or click Solo to isolate a preview. Prev and Next, or
the bracket keys, cycle through overlays, including hidden ones. Show all restores
the full layout. Solo affects editor visibility and hit testing only. It never
changes which overlays appear in gameplay.

Utilities → Keybinds marks keys shared with another registered action in gold.
Hover to see which actions use it. Changing a Complexify binding leaves other
mods’ bindings alone. Run `tests/run_menu_linux.py --earnings-hud --profile PATH`
to check both features and `--hud-anchors` to check placement after resizing.

### Live menu and HUD appearance

Edit `config/complexify-appearance.json` in the active Minecraft instance to
preview visual changes in the running client. Complexify checks the file about
once per second. It refreshes the open menu in place and applies HUD changes to
both the HUD editor and gameplay. An active settings field, dropdown or key
capture can finish before the menu rebuilds. Java and mixin changes still
activate on the next client launch.

The file is optional and its values are local to the instance. Include only
the values you want to override. Removing a key restores its default. Invalid
edits retain the last valid appearance and report the error in the Minecraft log.

```json
{
  "menu": {
    "width": 550,
    "height": 354,
    "rightInset": 24,
    "radius": 10,
    "title": "COMPLEXIFY LAB",
    "compactTitle": "Complexify Preview",
    "editHudLabel": "HUD Preview",
    "dark": { "panel": "#232930", "accent": "#FF83A0" },
    "light": { "panel": "#EFF3F9", "accent": "#8B1939" }
  },
  "hud": {
    "timerWidth": 146,
    "timerHeight": 8,
    "timerSpacing": 34,
    "timerTextScale": 0.92,
    "moneyLabel": "Cash",
    "xpLabel": "Experience",
    "readoutColor": "#FFE0B6"
  }
}
```

Menu widths of 500–720 and heights of 320–480 are maximums in GUI pixels.
The menu still adapts to smaller windows. `rightInset` accepts 16–28 and
`radius` accepts 0–12. Wording overrides also include `searchPlaceholder`,
`compactSearchPlaceholder` and `closeLabel`. The two palette objects accept the
18 color fields in [ToolkitPalette.java](src/main/java/com/skyblocktoolkit/ToolkitPalette.java)
using `#RRGGBB` or `#AARRGGBB`.

The HUD accepts timer widths of 80–160, heights of 3–10, row spacing of 24–40
and text scale of 0.6–1. Taller timers reserve the spacing they need. The
optional `editorHint` changes the layout editor's footer. The `readoutColor`
applies to the crop, harvest, fishing and XP readouts. Money and XP booster
timers retain their own colors.

Run `python3 tests/run_menu_linux.py --appearance --profile PATH` after building
the remapped menu smoke jar to check live edits and capture both themes and
layouts on a private display.

The additional Java 25 / 26.2 build is explicit: `python build.py --minecraft 26.2`.
It downloads public dependencies into ignored `.local/fabric-26.2`, verifies their
upstream checksums, compiles the shared sources and runs the Java regressions.
Set `JAVA_HOME` or `JAVAC` to JDK 25; configured launcher files are reused only
when their bytes match the pinned upstream dependencies. No installed pack is
needed. Its output remains `build/skyblock-toolkit-<patch>.jar`; never put it into
a 1.21.11 profile. `python scripts/package_26_2.py` creates the clearly named
`skyblock-toolkit-<patch>+mc26.2.jar`, a complete Prism ZIP, a Modrinth `.mrpack`,
installation instructions and SHA-256 checksums under `dist/fabric-26.2`.
The `Fabric 26.2` GitHub workflow runs these steps on every relevant main push
and uploads downloadable artifacts. Successful main builds also publish the compatible jar as an in-game patch release.

The full 26.2 dependency set is pinned in `modpack/fabric-26.2.json`. Pack exports
use fresh defaults and the built-in crop pack, without reading any live player
profile. Run `python tests/test_pack_26_2.py` for pack isolation/integrity checks.
The historical `python tests/run_menu_windows.py --pack` graphical check is
disabled on Windows until a private display backend is available. Linux graphical
checks exercise the full/compact light/dark menus on Xvfb. `python tests/run_smoke_windows.py` verifies
26.2 Fabric mixins and native audio without opening a game window (also used on
Linux CI). The active 1.21.11 profile is unchanged by these 26.2 checks.

The 26.2 jar requires Fabric Loader >=0.19.5. Older loaders bundle MixinExtras
that cannot read the array-form `@Redirect.at` annotations emitted by the newer
Mixin compiler dependency, causing an `ArrayList` / `AnnotationNode` cast failure
in `SoundEngine`. Check the real pre-mixin dependency rejection with
`python tests/run_smoke_windows.py --loader 0.19.3 --expect-loader-rejection`.
The 1.21.11 adaptation retains its own >=0.18.4 loader requirement.

Workstation paths belong in ignored `local-settings.json`: `mods_dir` selects the
live profile, and `minecraft_version` defaults to `1.21.11`. Legacy build paths
(`minecraft_jar`, `fabric_api_jar`, `loader_jar`, `javac`, `libraries_dir`, optional
`library_jars`) can remain configured independently of the live install target.
Never commit launcher tokens, personal settings or private history.

For the maintained Linux runtime, build the offline smoke mod and run:

```bash
(cd versions/1.21.11 && bash gradlew build remapMenuSmoke)
python3 tests/run_menu_linux.py
```

All graphical runners use `scripts/test_display.py` to create a fresh private
Xvfb display. Minecraft renders with software OpenGL there, and captures the
same light/dark, full/compact menu screenshots without opening a window on the
player's desktop or taking keyboard/pointer focus. Sound uses the null backend.
Inspect the PNG files under `artifacts/menu-preview-linux/screenshots` directly;
do not automate the player's window. `DISPLAY` is replaced and inherited Wayland
handles are removed only for the test subprocess. The virtual server is cleaned
up on success, failure and timeout. Each run gets its own display.

Install the Linux `xvfb` package before running, or extract its package under
`.local/xvfb` so `.local/xvfb/usr/bin/Xvfb` exists. If isolation is missing or fails,
the test stops; it never falls back to the active desktop. Windows graphical
entry points now fail closed too; use a Linux test host instead. Windows
`CREATE_NO_WINDOW` hides a console, but does not isolate an OpenGL game window.
Non-graphical Java/Fabric smoke checks remain available on Windows.
Run `python3 tests/test_display_isolation.py` to check display separation,
Wayland exclusion, missing-backend rejection and timeout cleanup.

Pass `--rune-hud` to exercise the rune cooldown settings, placement preview and
synthetic server text displays in both themes and GUI sizes.

`--profile PATH` copies a complete pack's mods, configs and crop packs into a
disposable offline Linux client. The test never joins a server or modifies the
source profile. Screenshots and assertions still come from the real Fabric runtime.

The full Prism and Modrinth packs ship `config/skyblocktoolkit.json` with
`"startupServer": "skyblock.mc-complex.com"` and `"startupServerPacks": true`.
The standalone jar leaves auto-join off by default. **Utilities → Updates**
writes the existing address and resource pack settings. A custom address already
in the config stays active until the player selects a destination in the menu.
Startup waits for the title screen; existing connections and vanilla Quick Play
take priority. Auto-joining the Complex Hub or Skyblock can accept the pack through Minecraft's normal
server pack flow. Auto-join makes one connection and leaves it open so Complex
can finish the Skyblock transfer even if it reports a redirect timeout. The isolated
runtime smoke intercepts the vanilla connection to check the address and pack
policy without network access.

With Complex auto-join and server packs enabled, Minecraft's initial resource
load includes the last verified official Complex pack from the instance's
`downloads` cache. A server request for the same SHA-1 reuses the loaded pack,
including on reconnects, and gets the normal pack acknowledgements. A fresh
profile or a request for a new pack uses Minecraft's usual download and reload.
Other servers and single-player use their own pack selections. The exported
modpacks get the server assets through Minecraft's own download.

Run `python3 tests/run_menu_linux.py --complex-pack` after building the smoke jar
to exercise this flow offline. Add `--profile PATH --complex-pack-downloads
PATH/downloads` to test against a copy of an installed pack and its server cache.

Run `python tests/test_profile_migration.py`, `python tests/test_installer.py`,
`python tests/test_voicechat.py` and `python tests/test_updater.py`. The Gradle build
runs the Java suites; `python tests/run_java.py` remains a legacy 26.2 check. The Java runner excludes the private transaction replay dataset. It covers timer isolation, reminder boundaries, sidebar formats, ledger/history behavior and readable palette contrast.

On a configured Windows workstation, `python tests/run_smoke_windows.py` checks real Fabric mixins and settings migration in a disposable profile. `python3 tests/run_menu_linux.py` exercises widgets and captures menus on a private Xvfb display. It never signs in or joins a server. These checks require the installed launcher dependencies. Graphical Windows runners are disabled to protect the active desktop.

## Install

Run `python scripts/install.py --wait` to wait for clients using the configured profile to close. `--mods PATH` and `--source PATH` override the target and built jar. Check `toolkit-installation-status.txt` before relaunching.

The installer verifies backups and the installed checksum, preserves unrelated mods and settings/history, and rolls back failed replacement. Keep a rollback copy outside `mods` as the in-game updater cleans old `.bak` files. Do not force-close a player's running client to install an update. Never commit launcher tokens, workstation paths, logs, compiled jars, or private game history.

## Voice chat pack dependency

Complex uses Simple Voice Chat, independently of Lunar. `modpack/voicechat.json` pins
the stable Fabric 1.21.11-2.6.22 release (Minecraft 1.21.11, Java 21, Loader
>=0.18.1). The complete pack pins Fabric API, Litematica, MaLiLib, ChatShot, YACL
and voice chat with upstream SHA-512 hashes in `modpack/fabric-1.21.11.json`.
Optional audio mods are not required. The old 26.2 voice dependency is retained
in `modpack/voicechat-26.2.json` for the historical Prism export.

`python scripts/voicechat.py` downloads to `build/dependencies`, verifies the upstream
SHA-512 and Fabric metadata, and changes no live files. `python scripts/voicechat.py
--install --wait` installs into the configured profile after Minecraft exits. It shares
the toolkit install lock, preserves configurations, replaces only jars with mod ID
`voicechat`, verifies backups outside `mods`, and rolls back failed replacement.
Check `voicechat-installation-status.txt` before relaunching. The installer seeds
only missing voice controls in `options.txt`: V menu, Caps Lock push-to-talk,
Right Alt whisper, F8 mute, N disable, H hide icons; groups/recording stay unbound.
Existing voice bindings are preserved and changed options are backed up outside mods.
The toolkit updater does not update this third-party dependency. `scripts/package_prism.py` includes it
as a separate jar, with attribution and without personal microphone settings.

Run `python tests/test_voicechat.py` for checksum, preservation and rollback tests.
The historical Windows `--voicechat` graphical runner is disabled. On Linux,
use `tests/run_menu_linux.py --profile PATH` with the configured pack to include
voice chat initialization on the private display. These offline checks do not
test server UDP connectivity or your microphone.

## Preserving player data during a version migration

Create a separate profile and keep the original as a fallback. Wait for the source
client to exit before the final snapshot so its last options/history saves are
included. `scripts/profile_migration.py` copies and SHA-256 verifies player data,
including options, mod configuration, voice device settings/volumes, server list,
schematics, screenshots and worlds. It rejects overlapping/nonempty destinations
and linked paths. It changes the options data version and future schematic data versions to 4671, the known
Ready Crops pack's format to 75, and absolute configuration paths to the copied
profile (including schematic placements); all keybindings and crop texture/model bytes stay
unchanged. Launcher metadata, runtime caches and old mod binaries are separate.
Copied worlds are backups: do not open newer-version worlds in the older client.
Keep personal migration manifests and snapshots local.

## Voice and music status

HUD & Overlays -> Voice & music contains the opt-in status display. Edit HUD positions
moves it and its eye toggles visibility. It reads Simple Voice Chat's live mute,
connection, push-to-talk, group and microphone selection through an optional bridge.
On Windows it polls the installed Sonar loopback API on a daemon thread (no audio
recording or uploads). OFF / MUSIC / MIC / MUSIC + MIC describes enabled sources,
not proof of audio reception. Spotify idle, other active apps on Media, incorrect
input, missing voice connection and stale/unavailable Sonar are shown explicitly.
The display never changes voice devices, routes, mutes or key bindings. Sonar Stream
must be selected as the voice microphone for the mixed audio; Sonar Microphone
contains the microphone alone. Group membership changes the shown audience from
Proximity to Group. Sonar Media can include any app routed to it.

VoiceMusicStateTest covers source/mute/PTT states, stale data and loopback URL
validation. -Dtoolkit.voicePreviewOnly=true runs the configured-pack private Xvfb
check for the real optional bridge, setting/search/persistence, dragging, all four
source states and input/connection warnings in both themes and compact layouts.

## Chef timer

**HUD & Overlays → Chef** (also `/toolkit chef`) provides independent per-island countdown timers
for Chef minions of any rarity or level, with selectable HUD styles (**Unified card**, **Floating
pills**, **Slim strips**, **Clean text**, **Compact badge**, **Classic card**), 60%–150% scale,
icon toggle, and **All islands** vs **Next chef only** (lowest-time chef with `+N` extra badge)
display modes. Complexify identifies the active island from the Complex
Skyblock sidebar (and teleport confirmations), so feeding Chefs across multiple islands tracks
each island separately (`Eh nah Eh nah · 14:32`, `New Eridu · 14:50`) and preserves all active
timers across teleports to other islands, Spawn, or Pharaoh's Realm. Opening a Chef menu (such as
`[Mythical] [Lvl. 9] Chef`) and depositing ingredients in **Chef Kitchen** (`✔ Deposited <N>
ingredients.`) automatically starts or refreshes that island's timer using the user-configured
duration (6h default; accepts formats like `6h`, `15m`, `1h 30m`, `90s`, `15:00`, or plain minutes from
1 second to 24 hours; defaults to **Next chef only** display mode). When an island's timer finishes, Complexify displays a 5-second on-screen
popup naming that island (over gameplay and open container screens), plays the configurable
**Chef timer ready** sound from the Sound Library, optionally flashes the screen border, and
highlights `<Island> · Ready!` on the draggable countdown HUD. Real disconnects or toggling the
feature off clear active timers. `ChefTimerStateTest` and `VisualAlertTest` cover menu detection,
sidebar/teleport island tracking, multi-island timers, deposit parsing, spoof rejection, duration
formats, staggered completion alerts and reset.

With **Sync shared events** on (default), Complexify checks the Fish Market schedule on joining Complex and every minute thereafter. The Oracle collector reads `/events` every five minutes and publishes server-wide timers including Tomb Boss and Pharaoh’s Champions. Treasure Chests keep their separate tracker. Turn on **HUD & Overlays → Events → Events HUD** to see the countdowns. The mod never sends `/events` automatically. Opening it manually supplies a local reading. The newest usable reading wins and an expired countdown waits for a new observation.
