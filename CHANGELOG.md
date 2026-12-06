# JewCraft changelog

Newest first. One entry per pack version. Paste the entry into the Modrinth version notes.

## 1.3.2: Create Crafts & Additions and its Sable add-ons

Uploaded to GitHub on 28 Nov 2026. Same world; players update their existing instance. Everything else is identical to 1.3.0.

Added (all four are required on both client and server)
- Create Crafts & Additions 1.7.2
- Crafts-Aero-Bridge 1.0.0
- Sable Create Addition Compat 0.1.13
- Create: Crafts & Construct 2.0.0

Config
- New config files for the added mods: createaddition-common.toml, aeroadditionbridge-common.toml, crafts_construct-common.toml.
- Small client setting changes from the Mac instance: iris.properties, packetfixer.properties, rsls.properties, fabric/indigo-renderer.properties, sound_physics_remastered/sound_rates.properties, xaero minimap and world-map client.cfg.

Tested on the Mac in the "JewCraft 1.2.0" instance. The game closed by itself on the first few launches while loading the world,
then ran 20 minutes without problems and with no changes made in between. The cause of the early closes was not found: the log
simply ends with no crash report, which points to a native crash, and the mods that were added all loaded normally. If it happens
again, send the newest latest.log and the java-*.ips file from ~/Library/Logs/DiagnosticReports/. The server has not run these
mods yet.

Known
- Sodium Extras 1.0.8 is still in the pack although the 1.3.0 notes say it was removed. It only logs warnings (its Sodium menu hooks find
  nothing to attach to). Remove it in the Modrinth App at the next export.

## 1.3.0: Create Aeronautics and Sophisticated Storage

Tested on the Mac in the "JewCraft 1.2.0" instance (loads, joins a world, flies). Released as 1.3.0 because the
server already runs a pack tagged 1.2.0 (installed 25 Oct 2026, NeoForge 21.1.213), and the updater ignores a
release whose tag matches what is installed. Same world; players update their existing instance.

Added
- Create Aeronautics 1.3.2 (bundled jar, includes Sable 2.0.6)
- Sophisticated Storage 1.6.13, Sophisticated Storage and Backpacks Create Integrations
- JewCraft Names resource pack (addons/JewCraft Names.zip): gives Smokeleaf's Unfinished Hemp Core its missing name.
  Players switch it on once under Options, Resource Packs.

Updated
- NeoForge 21.1.213 to 21.1.265
- Create 6.0.8 to 6.0.10 or newer
- Sodium 0.6.13 to 0.8.13; Iris to 1.8.14-beta.1
- Sophisticated Core 1.3.89 to 1.5.23, Sophisticated Backpacks 3.25.14 to 3.26.12
- Armourer's Workshop 3.2.7-beta to 3.4.0-beta.3 (the older one crashes with Backpacks 3.26)
- Supplementaries and Moonlight Lib to latest (older ones crash with Sodium 0.8)
- Accessories, owo-lib, Accessories Compatibility Layer
- Sinytra Connector to 2.0.0-beta.14, Forgified Fabric API to 0.116.15
- Xaero's maps
- More Culling to 1.0.11 (1.0.6 freezes on Sodium 0.8)

Removed (client only, all broke on Sodium 0.8)
- Sodium Leaf Culling, Sodium Extras, Sodium Options API, Sodium Options Mod Compat, Sodium Shadowy Path Blocks

Config
- config/mekanismcovers.json: disableAdvancedCoverRendering = true (otherwise it crashes with Sodium 0.8)
- spark is off on the Mac client (its background profiler crashes the game on Apple Silicon through the native
  libasyncProfiler). The server keeps it: spark-1.10.124-neoforge.jar copied from the live server into
  server-extra-mods (jars there are gitignored, so it lives only on the PC).

Server scripts
- Version free start command. Crafty now starts the server with `java @user_jvm_args.txt @neoforge_args.txt nogui`.
  update-server.ps1 loads settings.local.ps1, copies the new NeoForge's win_args.txt to neoforge_args.txt on every
  update (and stops before swapping anything if it is missing), writes one into the kept old folder too so a rollback
  uses the same command, shows Crafty's current start command in preflight (also in a dry run), and sets it through
  the Crafty API after the swap. If it cannot, it prints the line to paste into Crafty and exits with code 3;
  updater.ps1 then marks the version installed, leaves the server off, and sends a high priority push with the line.

Before releasing
- Load a copy of the real world from a server backup on the Mac and open several backpacks (Core jumps 1.3 to 1.5).
- Tick the config and resourcepacks folders in the export.
- Known open question: one native Java crash (StringTable) about 4 seconds after Sable's macOS physics library loaded.
  Not repeated yet. If it does, report it to Sable with the hs_err_pid file (remove the accessToken part first).

## 1.1.0 (planned)

New world. Players need to import the new pack and delete the old instance.

Removed
- Stellaris: picking up its items (space suit helmet) threw an item-saving error with Bonded data and dropped players with "Connection reset"
- Vampirism, Vampirism Integrations, Vampire's Delight: removed for performance and to simplify the pack
- C2ME (Concurrent Chunk Management Engine): caused a 60 second main thread freeze that restarted the server

Config changes (set these in the Mac instance's config/DistantHorizons.toml so they ship in the pack)
- maxGenerationRequestDistance = 64 (was 4096)
- generationRequestRateLimit = 2 (was 20)
- real time updates = false
- adaptive transfer speed = true
- global upload cap = 1000 KB/s (home upload is about 23 Mbps)

Server only (server-config/server.properties.overrides)
- view-distance=8, simulation-distance=6

## 1.0.0

First release, built from CatTech 2 (Minecraft 1.21.1, NeoForge 21.1.213, 222 mods).

## Unreleased
- Update script fix (5 Dec 2026, Gil approved): scripts\update-server.ps1 now sets a default Crafty address (https://localhost:8443,
  the same default watch-server.ps1 uses). It never had one, so the check of Crafty's start command was skipped every time ("No Crafty
  key in settings.local.ps1" although the key was set), and each update ended with "ONE MANUAL STEP" and told the watcher not to
  start the server. From the next update the script finds the start command already correct and the watcher starts the server itself.
  Seen on the updates of 28 Nov and 5 Dec 2026. Not tested against Crafty yet; the first real proof is the next update.
- Next pack version (1.4.0), plan approved by Gil 5 Dec 2026. Nothing below is live until the pack is re-exported:
  - Falling Tree "R. Kelly Mode" (5 Dec 2026, Gil asked): the JewCraft Falling Tree build now has a settings screen. A button
    "R. Kelly Mode..." sits beside the Done button of the Options screen (moved from the top left on 5 Dec 2026: it overlapped the FOV slider and the Distant Horizons button) and opens a screen with two switches:
    (1) tree felling on or off for that player, and (2) whether felling works while standing or while sneaking. The buttons
    run the same per-player /fallingtree toggle and /fallingtree sneak commands, and the server tells the game the current state
    when a player joins and after every change (a small optional network message "fallingtree:jewcraft-state"). Source is the
    patch in addons\fallingtree-sneak, built by GitHub (Build FallingTree (JewCraft)). Because it has a client part, every
    player needs this jar: it goes into the Modrinth instance in place of the stock Falling Tree 1.21.1.11 and ships in the pack.
    The commands still work for anyone without it.
  - Distant Horizons server limits (5 Dec 2026, Gil asked for faster far terrain): server-overrides\config\DistantHorizons.toml now has
    maxGenerationRequestDistance = 128 (was 64) and generationRequestRateLimit = 4 (was 2). These were lowered on 1.1.0 for lag and the
    home upload speed, so watch the server and the watcher's hot-CPU check after the update. Server only. Players can also pre-build far
    terrain with /dh pregen start minecraft:overworld <x> <z> <radius in chunks> (ops only; /dh pregen status, /dh pregen stop).
  - FIX (6 Dec 2026): the Distant Horizons limits above never took effect on 1.4.0. The live server's config/DistantHorizons.toml was in
    default form (_version = 6, Distant Horizons 3.4.0 rewrote the old _version = 5 file at the 3:01 PM start): real-time updates ON,
    playerBandwidthLimit 500 KB/s, adaptive speed OFF, maxGenerationRequestDistance 4096, generationRequestRateLimit 20. Effect: one connected
    player was sent far terrain nonstop at about 3.7 Mbit/s (the PC's whole upload; it fell to 0 when they left), pings reached 2.2 seconds
    and chests took seconds to open while the server itself was healthy (spark: 20 TPS, 8 ms ticks, 6% CPU). Fix: server-overrides\config\
    DistantHorizons.toml is now the live _version 6 file with six values changed: enableRealTimeUpdates = false, playerBandwidthLimit = 150,
    globalBandwidthLimit = 300, enableAdaptiveTransferSpeed = true, maxGenerationRequestDistance = 128, generationRequestRateLimit = 4.
    Server only. Written for Distant Horizons 3.4.0. Chunksmith's lodIndexBudgetMb is also 256 (set live on 6 Dec; the default 2048 let one
    player pull 304 regions through the game connection). Chunksmith's fast download port (25566 through playit) cannot work on a free
    playit account: a Minecraft Java tunnel hides its public port and Chunksmith has one port setting for both listening and telling clients.
  - Pregen guard (6 Dec 2026, Gil asked): scripts\pregen-guard.ps1 lets the Chunksmith run work only while the server is empty, because
    running it with players on caused 2 to 4.5 second stalls. It counts players every 15 seconds (status ping, like the watcher), sends
    "cs pause" when anyone is online and "cs continue" after 5 minutes empty, through Crafty like the watcher's chat notices. It never
    starts a run or changes settings. Installed with scripts\install-pregen-guard-task.ps1 (Task Scheduler, restarts it every 5 minutes
    if it stopped). Off switch: C:\MinecraftServers\pregen-guard.off. Log: C:\MinecraftServers\pregen-guard.log. Written for Chunksmith
    4.9.0. Note: the watcher's hot-CPU restart (30 min of 40%+ CPU with nobody on) can fire while the run works unless maintenance.flag
    is present; after such a restart the run stays paused (continueOnRestart is now false) and the guard continues it 5 minutes later.
    The saved run (radius 6000, horizon 2000) was at 386,416 of about 562,500 chunks (about 69%) when paused on 6 Dec.
  - Chunksmith instead of Chunky (5 Dec 2026, Gil asked): to test in place of Chunky 1.4.23, never both (Chunksmith is a Chunky fork).
    It pre-generates real chunks and builds the Distant Horizons far-terrain data in the same pass, slows itself when the server
    is struggling, and `/cs horizon <radius>` keeps far terrain without keeping the chunks. Version 4.9.0 for NeoForge 1.21.1, same
    version needed on the server and in players' games (the player copy is optional). Its jar name does not match the chunky*.jar
    block. Test plan: single-player first, then the server with maintenance.flag, `/cs world minecraft:overworld`, `/cs spawn`,
    `/cs radius 500`, `/cs start`, `/cs progress`. If the server crashes at start, remove only Chunksmith.
  - TO TEST LATER: Distant Horizons off the server (5 Dec 2026). A commented-out line `#DistantHorizons*.jar` is waiting in
    scripts\blocked-server-mods.txt. Why: Chunksmith's author advises Distant Horizons on clients only (it warns in red when the
    server has it), the server's 1.2 GB Distant Horizons database caused the November CPU spin, and no other server mod needs it
    (checked every jar). Risk: without it the server no longer builds or sends far terrain, so players only see it where
    Chunksmith pre-generated AND they have Chunksmith in their game. Do this only after Chunksmith works with Distant Horizons
    still on the server. To undo, put the # back and update; the world and the database are not touched either way.
  - WAITING ON UPDATES (5 Dec 2026, Gil asked for a reminder): the mod create_mekanism_compat is switched off in the test instance.
    It refuses to load with Mekanism and Mekanism Generators 10.7.17.83 (it needs both at 10.7.19 or above). Re-enable it when both
    Mekanism mods are updated to 10.7.19 or newer (10.7.19.85 already exists on Modrinth; Applied Mekanistics 1.6.3 accepts it).
    Update both Mekanism mods together, on the server too.
  - Planned for the same version: Distant Horizons 3.4.0 (its Chunky handling now catches a missing Chunky API instead of
    crashing, which may remove the old Chunky startup crash; unproven until tried), Open Parties and Claims 0.34.1, Chunky 1.4.23
    for background chunk generation. If the server crashes at start with Chunky, remove only Chunky.
- JewCraft Greetings 1.1.0, holiday welcome messages (4 Dec 2026, Gil asked): a small server-only mod written for JewCraft
  (source and full options guide in addons\jewcraft-greetings, built with its build.sh against the server's NeoForge 21.1.265 /
  Minecraft 1.21.1 libraries; jar in server-extra-mods, gitignored). The first time each player joins on each night of Hanukkah,
  from sunset in Orlando (sunset worked out per day, Eastern time), they get a "Happy Hanukkah JewCraft!" title with
  "Happy first/second/... night of Hanukkah!", a chat line, a sound, a menorah of flame particles with that night's candles lit,
  two firework pictures (nothing real is spawned, so they cannot hurt anyone) and 3 Gelt (shalomcraft:gelt, ShalomCraft 0.4.1).
  Hanukkah is set by Hebrew date (25 Kislev), so it comes back by itself every year; 2026 runs from sunset 4 Dec to sunset 12 Dec.
  Settings live in server-overrides\config\jewcraftgreetings.json; the mod re-reads that file on every join, so new messages and
  styles need no restart and no new jar. Operators get /greeting status, preview, check, reset and reload.
  What each player already got is kept in world\data\jewcraftgreetings.dat. Players need nothing installed.
  1.1.0 (before anything was installed, Gil asked): messages for specific players ("players" / "exceptPlayers"), random messages
  ("random" choices or { "random": [...] } texts, never the same one twice in a row for a player, optional weights and "chance"),
  everyday greetings with no date ("once": "perDay", optional "weekdays"), and "replacesLaterGreetings" so Hanukkah is not doubled
  by an everyday welcome. A switched-off example (daily-welcome) is in the settings file. /greeting preview can act as another player.
  Nightly gifts (settings only, 4 Dec 2026, Gil asked): night 1 Gelt x3, 2 Latke x3, 3 Dreidel, then Gelt and Latkes alternate
  (4, 6, 8 Gelt; 5, 7 Latkes). Gelt is the repeat because the pack has no Sufganiyot. Each night's chat line names its gift.
  Title shortened (4 Dec 2026, after the first joins): "Happy Hanukkah JewCraft!" in bold was too wide for screens with a big GUI
  scale and was cut off at both edges for some players (titles are drawn at 4x size and never wrap). Title is now "Happy Hanukkah!",
  subtitle "Happy <night> night, JewCraft!". Chat text unchanged.
- Smart App Control turned off on the server PC (1 Dec 2026, Gil did it): Windows had started blocking mrpack-install-windows.exe (not signed; Code Integrity log, Policy ID 0283ac0f, 3 blocks at 18:25 on 1 Dec), so update-server.ps1 failed at "Building server files from the pack" right after the backup, before anything was swapped. It ran fine on 28 Nov. With it off the tool starts again. Without this the watcher's automatic updates would have failed the same way. Windows Defender stays on.
- Falling Tree, per-player Shift setting (1 Dec 2026, Gil asked): the server now runs a small patched build of Falling Tree 1.21.1.11
  (jewcraft build, LGPL-3.0, source patch and build notes in addons\fallingtree-sneak, built by .github\workflows\build-fallingtree.yml).
  It adds two commands next to the existing /fallingtree toggle: /fallingtree sneak swaps what Shift does for that player (with the pack's
  setting, Shift = one log and a normal chop = whole tree; after the swap it is the other way round), and /fallingtree status tells the player
  their current setting. Each choice is stored as a player tag (fallingtree-sneak-flip, fallingtree-disabled), so it survives relogs and
  restarts. The server's own config is unchanged (sneakMode SNEAK_DISABLE). Server only, no new pack and players need nothing installed;
  the stock jar is blocked in scripts\blocked-server-mods.txt and the patched jar lives in server-extra-mods (jar is gitignored, PC only).
  Tested on the Mac in the "JewCraft 1.2.0" instance: status, sneak, toggle, both chop styles, and the choice kept after rejoining.
  Installed by hand on 1 Dec 2026 (stock jar moved out of the live mods folder, the jewcraft jar copied in); the server log shows "FallingTree 1.21.1.11" loading and the next update does the same swap by itself. If Falling Tree itself is updated, the
  patch has to be redone (see addons\fallingtree-sneak\README.txt). Settings-screen toggles for players are planned for the next big pack update.
- Added the watcher (scripts\watch-server.ps1, install-watcher-task.ps1, agent-diagnose-prompt.txt) for phone alerts and read only crash diagnosis. No change to the pack or the live server.
- Crash notices: after a crash and restart the watcher posts one line in game chat through Crafty, chosen from scripts\known-crashes.json. Watcher now checks every 5 minutes (alerts for offline or stuck still wait 15 minutes).
- ImmediatelyFast: hud_batching = false (config/immediatelyfast.json). With it on, Iris's Shader Packs screen opened blank, so nobody could pick a shader. Tested on Iris 1.8.12, Sodium 0.6.13, ImmediatelyFast 1.6.7. Players need the new pack for this, the server is not affected.
- Watcher, one night only (13-14 Oct 2026, Gil asked): once the server is empty it sends "difficulty easy" through Crafty, because a player had set it to Peaceful. Runs once, stops by itself at noon on 14 Oct, and leaves C:\MinecraftServers\easy-tonight.done. The block in watch-server.ps1 can be deleted afterwards.
- Watcher, one time only (15 Oct 2026, Gil asked): same Easy reset as above, because the difficulty was set to Peaceful again on 14 Oct. Runs once when the server is empty, stops by itself at the end of 15 Oct, leaves C:\MinecraftServers\easy-2026-10-15.done.
- More ore (server only): new datapack server-overrides\config\openloader\packs\jewcraft-ores. Doubles every vanilla overworld ore and adds iron (y -64 to -24), coal (y -64 to 0) and copper (y -64 to -16) to the deep caves, so the basics are easier to get and players can explore the modded content. Only newly generated land gets the extra ore; the world is not changed. Needs the server-only mod Open Loader (NeoForge 1.21.1) in server-extra-mods. Written for Minecraft 1.21.1, NeoForge 21.1.213, Terralith 2.5.8. Players do not need a new pack.
- Ores: addons\boosted-ores_3.zip replaces boosted-ores_2.zip in world\datapacks (Gil swaps it by hand with the server stopped). Adds iron x2 and redstone x2 to the existing diamonds x2, ancient debris x2, emeralds x1.5. Only new land is affected. Written for Minecraft 1.21.1 / NeoForge 21.1.213. Note: the Open Loader pack (server-overrides\config\openloader\jewcraft-ores) stays unused because Open Loader is not installed; do not install Open Loader while boosted-ores is in use or the two will clash.

- Added addons/JewCraft Names.zip, a tiny client resource pack that gives Smokeleaf Industries 0.5.1's
  unfinished_hemp_core its missing English name ("Unfinished Hemp Core"). The mod's own en_us.json leaves it out,
  so the raw ID showed in recipe viewers. Name only; the recipe already works. Ships via the Mac instance's
  resourcepacks folder and a re-export.
- Gold gear vs Aether golden ring: Industrial Foregoing 3.6.36's gold_gear and Aether 1.5.10's golden_ring use the
  same 4-gold-ingot diamond pattern. No change made: Polymorph (already in the pack, client + server) adds a button
  next to the crafting output to pick which result you get.
- Cleanup (1 Nov 2026): removed the expired one-time Easy block from watch-server.ps1 (it stopped on 16 Oct; the
  Send-ServerCommand helper stays). Removed the unused Open Loader ore pack from server-overrides\config\openloader,
  since boosted-ores_3 in world\datapacks does the job and the two would clash if Open Loader were ever added.
- Watcher, hot server check (15 Nov 2026, Gil asked): from 12 to 15 Nov the server sat at about 85% CPU with nobody
  online. A thread dump showed all 7 "DH-IO Thread" workers of Distant Horizons 3.3.3 spinning in
  FullDataSourceV2DTO.readBlobToDataSourceDataArrayV2 for about 55 hours each (likely a damaged entry in
  world\data\DistantHorizons.sqlite), and the daily restart had not run since the PC rebooted on 12 Nov.
  watch-server.ps1 now samples the server's CPU for 10 seconds each run. If it is 40% or more of the whole PC with
  0 players for 6 checks in a row (30 minutes, ignoring the first 20 minutes after a start), it pushes a message
  and restarts the server through Crafty (restart_server). At most one automatic restart every 6 hours; if it is
  still hot after that it pushes "still running hot" instead of restarting again. Never acts when anyone is online,
  the player count cannot be read, maintenance.flag exists, an update is running, or the game port is not answering.
  Also pushes once per server run if the server has gone 26 hours without a restart. Remembers its counts in
  C:\MinecraftServers\hot-state.json. Thresholds can be changed in settings.local.ps1 (HotCpuPercent, HotChecks,
  HotGraceMinutes, HotRestartGapHours, UptimeAlertHours). Test with .\watch-server.ps1 -Simulate hot (test push only).
- Bleeding (16 Nov 2026, Gil asked): server-overrides\config\mahoutsukai-server.toml sets BLEEDING_FROM_DAGGER_ONLY
  = true (was false). With false, Mahou Tsukai 1.36.8 gave players its Bleeding effect from any damage; now only its
  own dagger causes it. The rest of the file is the server's current config, unchanged. Server only, takes effect at
  the next update; players do not need a new pack.
- Bonded save fix (26 Nov 2026, Gil asked): since 25 Nov players lost Aether loot from chests and inventories on
  teleport or relog. The log showed "Error saving [4 aether:lightning_knife] ... Value must be positive: 0" (about
  27,000 times, also aether:enchanted_dart_shooter). Bonded 1.2.2 copies an item's durability onto it, and these items
  have none, so it writes a durability of 0 that Minecraft cannot save. The same bug hit mekanism:mekasuit_boots in
  October. New addons\bonded-save-fix.zip (world datapack, copied in by hand with the server stopped) takes the Aether
  lightning knife and dart shooters, the Mekanism electric bow and the four Mekasuit pieces out of the tags Bonded
  uses (c:tools/ranged_weapon and the four minecraft armor slot tags), so Bonded skips them. Those items no longer
  level up; everything else in Bonded is unchanged. Items already lost are not restored. Server only, no new pack.
  Installed by Gil on 28 Nov 2026 in world\datapacks (server log: "Found new data pack file/bonded-save-fix.zip, loading it automatically"). It stays
  in the world folder, so updates carry it along. First start had no "Error saving [" lines, but nobody had handled the affected items yet, so
  still check the log after players have played.
