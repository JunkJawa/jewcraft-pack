# JewCraft Greetings

A small server-only mod written for JewCraft (NeoForge 21.1.265, Minecraft 1.21.1). It greets each player the first
time they join on each night of a holiday (Hanukkah first), with titles, chat, sounds, particles, harmless firework
pictures and a gift (3 Gelt from ShalomCraft 0.4.1). It touches no other mod; the gift just uses the item id
`shalomcraft:gelt`. Players do not need it in their own game.

- Build: `sh addons/jewcraft-greetings/build.sh` (Git Bash on the server PC). It compiles against the live server's
  libraries (read only) and writes `addons/jewcraft-greetings/build/jewcraft-greetings-<version>.jar`.
  Copy that jar to `server-extra-mods\`; the update script adds it to the server.
- Settings: `server-overrides\config\jewcraftgreetings.json` in this repo. The mod re-reads it on every join, so a
  saved change works on the next join with no restart. The server's own `config\jewcraftgreetings.json` points here
  with `"followFile"`, and is a fallback copy (the update script refreshes it from server-overrides).
- What each player already got is saved in `world\data\jewcraftgreetings.dat`.

## Commands (operators)

| Command | What it does |
|---|---|
| `/greeting status` | Which settings file is used, today's sunset, which greetings are on and which night |
| `/greeting preview <id> [night] [player]` | Shows a greeting to you (no gift, no commands); with a player name, as if that player had joined |
| `/greeting check` | Greets you now if you have not had tonight's greeting |
| `/greeting reset <players>` | Forgets what they got, so their next join greets them again (and gives the gift again) |
| `/greeting reload` | Re-reads the settings now and shows the status |

## Settings file

```
location: name, latitude, longitude, timeZone        (Orlando, America/New_York; daylight time is automatic)
greetings: a list. Each one has:
  id                 short name with no spaces (used by the commands)
  name               nice name, for {name}
  enabled            true / false
  date               "2026-12-04"   (first day), or
  (no date at all)   an everyday greeting: use it with once "perDay" (the day starts at "startsAt", default midnight)
  hebrewDate         "25 Kislev", "15 Nisan", "14 Adar", "1 Tishrei" ... repeats every year by itself.
                     When it starts at sunset it begins the evening before, like the holiday.
  repeat             "none", "weekly" or "yearly" (for date only)
  nights             how many nights or days (Hanukkah 8)
  startsAt           "sunset", "sunset-18" (minutes before), "sunset+42", "sunrise", "midnight", "noon", "18:00"
  endsAt             end of the last night (default: same as startsAt). Shabbat example: "sunset+42"
  once               "perNight" or "perDay" (first join each night/day), "perOccurrence" (once per holiday), "everyJoin"
  weekdays           only on these days, e.g. ["saturday", "sunday"] (good with an everyday greeting)
  players            only these players, e.g. ["myers_elliot", "JunkJawa"] (names or UUIDs, any capitals)
  exceptPlayers      everyone but these players
  replacesLaterGreetings   true = when this one shows, greetings further down the list are skipped for that night/day
                     (Hanukkah has it, so a daily welcome does not pile on top of it)
  delaySeconds       wait after joining before the show starts (default 3, so the world has loaded)
  alsoGreetPlayersAlreadyOnline   true = someone already playing at sunset is greeted too (checked every 30 s)
  show               the list of things to do, below
```

Every show item can have: `"delay"` (seconds after the start), `"nights": [1, 8]` (only on those nights),
`"players"` / `"exceptPlayers"` (only for, or not for, these players), `"chance": 0.3` (shows 30% of the time),
`"to"` (`player`, `everyone`, `others`, `nearby` with `"range"`), `"enabled": false`.

| type | options |
|---|---|
| `chat` | `text` |
| `actionbar` | `text`, `seconds` (the line above the hotbar) |
| `title` | `title`, `subtitle`, `fadeIn`, `stay`, `fadeOut` (seconds). Keep it short: titles are 4x size and never wrap, so on a normal screen with Auto GUI scale about 15 characters fit (subtitle about 35). Longer text is cut off at the edges for some players |
| `bossbar` | `text`, `color` (pink blue red green yellow purple white), `style` (progress notched_6 notched_10 notched_12 notched_20), `seconds`, `progress` (full, countdown, fill or 0 to 1), `darkenSky`, `fog`, `bossMusic` |
| `tablist` | `header`, `footer`, `seconds` (0 = until they leave) |
| `sound` | `sound` (any sound id, e.g. `minecraft:ui.toast.challenge_complete`, `minecraft:block.bell.use`, `minecraft:entity.player.levelup`), `volume`, `pitch`, `category` |
| `particles` | `particle` (flame, end_rod, firework, happy_villager, heart, note, enchant, totem_of_undying, glow, electric_spark, or `dust` with `color` and `size`), `shape` (burst, ring, helix, fountain, rain, menorah), `count`, `radius`, `height`, `speed`, `spread`, `seconds`. Menorah: `lit` (`"{night}"`), `distance`, `spacing` |
| `firework` | `colors`, `fadeColors`, `shape` (small_ball large_ball star creeper burst), `trail`, `twinkle`, `rise` (seconds), `count`, `spacing`, `offset`. Only a picture: nothing real is spawned, so it cannot hurt anyone |
| `give` | `item`, `count`, `dropIfFull` (true) |
| `command` | `command`, run by the server, e.g. `"effect give {player} minecraft:glowing 10"` |
| `random` | `choices`: plays ONE of them. A choice can be a text (shown as chat, or as `template` says, e.g. `"template": {"type": "title", "subtitle": "..."}`), a show item, a list of show items, or `{ "weight": 3, "show": [ ... ] }` (weight 3 = three times as likely). `noRepeat` (default true): never the same choice twice in a row for a player |

Numbers can use placeholders and one sign: `"lit": "{night}"`, `"count": "{night}+1"`.

Any text can also be `{ "random": ["text one", "text two", "text three"] }`: one is picked each time, never the same
one twice in a row for that player. Example, a different subtitle every join:
`"subtitle": { "random": ["Shalom, {player}!", "Chag sameach, {player}!", "Light it up, {player}!"] }`

The settings file has a switched-off example (`daily-welcome`): an everyday random welcome plus a line only Elliot sees.
To try it: set `"enabled": true` and save. To test as someone else: `/greeting preview daily-welcome 1 myers_elliot`.

### Text

Placeholders: `{player}` `{night}` `{nightWord}` (first) `{NightWord}` (First) `{nightOrdinal}` (1st) `{nights}`
`{nightsLeft}` `{name}` `{location}` `{sunset}` `{date}` `{year}` `{online}`.

Tags: colour names (`<gold>`, `<aqua>`, `<light_purple>` ...) or `<#FFD54A>`; `<bold>` `<italic>` `<underlined>`
`<strikethrough>` `<obfuscated>`; `<gradient:#FFD54A:#FFFFFF:#4FA3FF>` (any number of colours); `<rainbow>`;
`<font:alt>` (enchanting runes), `<font:illageralt>`, `<font:uniform>`; `<hover:text>`; `<url:https://...>`,
`<command:/spawn>`, `<suggest:/msg >`, `<copy:text>`; `<newline>`; `<reset>`. Close with `</name>` or `</>`.
Write `\<` for a plain `<`. A text can also be a list of lines, or Minecraft's own JSON text format.
Fancier fonts would need a resource pack on every player's game (a Modrinth App change), so they are not included.
