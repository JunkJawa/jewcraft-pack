package jewcraft.greetings;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import net.neoforged.fml.loading.FMLPaths;
import org.slf4j.Logger;

/** The settings file: where we are, and the list of greetings. Re-read whenever the file changes. */
final class GreetConfig {
    static final Logger LOG = LogUtils.getLogger();
    static final String FILE_NAME = "jewcraftgreetings.json";
    static final Set<String> TYPES = Set.of("chat", "message", "actionbar", "title", "bossbar", "tablist", "sound",
            "particles", "firework", "give", "command", "random");

    final TimeMath.Place place;
    final List<Greeting> greetings;
    final String source;
    final List<String> warnings;

    private GreetConfig(TimeMath.Place place, List<Greeting> greetings, String source, List<String> warnings) {
        this.place = place; this.greetings = greetings; this.source = source; this.warnings = warnings;
    }

    static final class Greeting {
        String id, name, repeat, once;
        boolean enabled, eve, greetOnline, everyDay, replacesLater;
        Set<String> players = Set.of(), exceptPlayers = Set.of();
        Set<DayOfWeek> weekdays = Set.of();
        LocalDate date;
        int[] hebrew;
        int nights;
        double delaySeconds;
        TimeMath.TimeRule startsAt, endsAt;
        List<JsonObject> show = new ArrayList<>();

        TimeMath.Active activeAt(ZonedDateTime now, TimeMath.Place place) {
            TimeMath.Active a = everyDay ? TimeMath.findDaily(now, place, startsAt)
                    : TimeMath.findActive(now, place, date, repeat, hebrew, nights, startsAt, endsAt, eve);
            if (a != null && !weekdays.isEmpty() && !weekdays.contains(a.occurrence().getDayOfWeek())) return null;
            return a;
        }

        boolean isFor(String playerName, UUID id) { return allowed(players, exceptPlayers, playerName, id); }

        /** The "already got it" key for the player, or null when it should show on every join. */
        String key(TimeMath.Active a) {
            switch (once) {
                case "everyjoin": return null;
                case "perday": return id + "|" + a.occurrence() + "|night" + a.night();
                case "peroccurrence": case "once": case "perholiday": return id + "|" + a.occurrence();
                default: return id + "|" + a.occurrence() + "|night" + a.night();
            }
        }
    }

    // ------------------------------------------------------------------ loading

    private static GreetConfig current;
    private static String currentStamp = "";
    static String lastError;

    static Path liveFile() { return FMLPaths.CONFIGDIR.get().resolve(FILE_NAME); }

    /** Writes the starting settings file if the server has none yet. */
    static void ensureLiveFile() {
        Path p = liveFile();
        if (Files.exists(p)) return;
        try {
            Files.createDirectories(p.getParent());
            Files.writeString(p, Defaults.JSON, StandardCharsets.UTF_8);
            LOG.info("[JewCraft Greetings] wrote the starting settings file {}", p);
        } catch (Exception e) {
            LOG.warn("[JewCraft Greetings] could not write {}", p, e);
        }
    }

    static synchronized void forceReload() { currentStamp = ""; }

    /** The settings to use right now. Never null: falls back to the last good settings, then to the built-in ones. */
    static synchronized GreetConfig get() {
        ensureLiveFile();
        Path live = liveFile();
        Path follow = null;
        JsonObject liveJson = null;
        String liveError = null;
        try {
            liveJson = read(live);
            String f = str(liveJson, "followFile", "");
            if (!f.isBlank()) follow = Paths.get(f.trim());
        } catch (Exception e) {
            liveError = live + ": " + e.getMessage();
        }
        boolean useFollow = follow != null && Files.isRegularFile(follow);
        String stamp = stamp(live) + "|" + (useFollow ? stamp(follow) : "-");
        if (current != null && stamp.equals(currentStamp)) return current;

        GreetConfig cfg = null;
        String err = null;
        if (useFollow) {
            try { cfg = parse(read(follow), follow.toString()); }
            catch (Exception e) { err = follow + ": " + e.getMessage(); }
        }
        if (cfg == null && liveJson != null) {
            try { cfg = parse(liveJson, live.toString()); }
            catch (Exception e) { err = (err == null ? "" : err + " / ") + live + ": " + e.getMessage(); }
        }
        if (cfg == null && liveError != null) err = (err == null ? "" : err + " / ") + liveError;
        if (cfg == null) {
            if (current == null) {
                try { cfg = parse(JsonParser.parseString(Defaults.JSON).getAsJsonObject(), "built-in settings"); }
                catch (Exception e) { throw new IllegalStateException(e); }
            } else {
                cfg = current;
            }
        }
        if (err != null && !err.equals(lastError)) LOG.error("[JewCraft Greetings] problem in the settings file, using {}: {}", cfg.source, err);
        lastError = err;
        if (current == null || !cfg.source.equals(current.source) || cfg != current) {
            LOG.info("[JewCraft Greetings] settings loaded from {} ({} greetings)", cfg.source, cfg.greetings.size());
            for (String w : cfg.warnings) LOG.warn("[JewCraft Greetings] {}", w);
        }
        current = cfg;
        currentStamp = stamp;
        return cfg;
    }

    private static String stamp(Path p) {
        try { return p + "@" + Files.getLastModifiedTime(p).toMillis() + "/" + Files.size(p); }
        catch (Exception e) { return p + "@missing"; }
    }

    private static JsonObject read(Path p) throws Exception {
        String text = Files.readString(p, StandardCharsets.UTF_8);
        if (text.startsWith("﻿")) text = text.substring(1);
        JsonElement el = JsonParser.parseReader(new StringReader(text)); // lenient: // comments are fine
        if (!el.isJsonObject()) throw new IllegalArgumentException("the file must start with {");
        return el.getAsJsonObject();
    }

    // ------------------------------------------------------------------ parsing

    static GreetConfig parse(JsonObject root, String source) {
        List<String> warnings = new ArrayList<>();
        JsonObject loc = root.has("location") && root.get("location").isJsonObject() ? root.getAsJsonObject("location") : new JsonObject();
        TimeMath.Place place = new TimeMath.Place(
                str(loc, "name", "Orlando"),
                num(loc, "latitude", 28.5384),
                num(loc, "longitude", -81.3789),
                ZoneId.of(str(loc, "timeZone", "America/New_York")));

        List<Greeting> list = new ArrayList<>();
        JsonArray arr = root.has("greetings") && root.get("greetings").isJsonArray() ? root.getAsJsonArray("greetings") : new JsonArray();
        int n = 0;
        for (JsonElement el : arr) {
            n++;
            if (!el.isJsonObject()) { warnings.add("greeting #" + n + " is not a { } block, skipped"); continue; }
            JsonObject o = el.getAsJsonObject();
            Greeting g = new Greeting();
            g.id = str(o, "id", "greeting" + n).trim();
            try {
                g.name = str(o, "name", g.id);
                g.enabled = bool(o, "enabled", true);
                g.repeat = str(o, "repeat", "none").toLowerCase(Locale.ROOT);
                g.once = str(o, "once", "perNight").toLowerCase(Locale.ROOT).replace("_", "").replace("-", "");
                g.nights = (int) Math.max(1, num(o, "nights", num(o, "days", 1)));
                g.delaySeconds = num(o, "delaySeconds", 3);
                g.greetOnline = bool(o, "alsoGreetPlayersAlreadyOnline", false);
                g.everyDay = !o.has("hebrewDate") && !o.has("date");
                g.startsAt = TimeMath.TimeRule.parse(str(o, "startsAt", g.everyDay ? "midnight" : "sunset"));
                g.replacesLater = bool(o, "replacesLaterGreetings", false);
                g.players = names(o.get("players"));
                g.exceptPlayers = names(o.get("exceptPlayers"));
                for (String d : names(o.get("weekdays"))) g.weekdays = addDay(g.weekdays, d);
                g.endsAt = o.has("endsAt") ? TimeMath.TimeRule.parse(str(o, "endsAt", "sunset")) : g.startsAt;
                g.eve = bool(o, "startEveningBefore", g.startsAt.isEvening());
                if (o.has("hebrewDate")) {
                    int[] md = TimeMath.parseHebrewDate(str(o, "hebrewDate", ""));
                    if (md[0] == 0 || md[1] < 1 || md[1] > 30) throw new IllegalArgumentException("hebrewDate \"" + str(o, "hebrewDate", "") + "\" not understood (example: \"25 Kislev\")");
                    g.hebrew = md;
                } else if (o.has("date")) {
                    g.date = LocalDate.parse(str(o, "date", "").trim());
                }
                if (o.has("show") && o.get("show").isJsonArray()) {
                    int k = 0;
                    for (JsonElement s : o.getAsJsonArray("show")) {
                        k++;
                        if (!s.isJsonObject()) { warnings.add(g.id + ": show item #" + k + " is not a { } block, skipped"); continue; }
                        String type = str(s.getAsJsonObject(), "type", "").toLowerCase(Locale.ROOT);
                        if (!TYPES.contains(type)) { warnings.add(g.id + ": show item #" + k + " has unknown type \"" + type + "\", skipped"); continue; }
                        g.show.add(s.getAsJsonObject());
                    }
                }
                list.add(g);
            } catch (Exception e) {
                warnings.add("greeting \"" + g.id + "\" skipped: " + e.getMessage());
            }
        }
        return new GreetConfig(place, list, source, warnings);
    }

    static String str(JsonObject o, String k, String def) {
        JsonElement e = o.get(k);
        return e != null && e.isJsonPrimitive() ? e.getAsString() : def;
    }

    static double num(JsonObject o, String k, double def) {
        JsonElement e = o.get(k);
        if (e == null || !e.isJsonPrimitive()) return def;
        try { return e.getAsDouble(); } catch (NumberFormatException ex) { return def; }
    }

    static boolean bool(JsonObject o, String k, boolean def) {
        JsonElement e = o.get(k);
        return e != null && e.isJsonPrimitive() ? e.getAsBoolean() : def;
    }

    /** A name or a list of names (or UUIDs), lower case. */
    static Set<String> names(JsonElement e) {
        Set<String> out = new HashSet<>();
        if (e == null || e.isJsonNull()) return out;
        if (e.isJsonArray()) { for (JsonElement x : e.getAsJsonArray()) if (x.isJsonPrimitive()) out.add(x.getAsString().trim().toLowerCase(Locale.ROOT)); }
        else if (e.isJsonPrimitive()) out.add(e.getAsString().trim().toLowerCase(Locale.ROOT));
        out.remove("");
        return out;
    }

    /** True if the player may get it: on the "players" list (when there is one) and not on "exceptPlayers". */
    static boolean allowed(Set<String> only, Set<String> except, String name, UUID id) {
        String n = name.toLowerCase(Locale.ROOT), u = id == null ? "" : id.toString().toLowerCase(Locale.ROOT);
        if (!only.isEmpty() && !only.contains(n) && !only.contains(u)) return false;
        return !except.contains(n) && !except.contains(u);
    }

    private static Set<DayOfWeek> addDay(Set<DayOfWeek> set, String d) {
        Set<DayOfWeek> s = new HashSet<>(set);
        for (DayOfWeek w : DayOfWeek.values()) if (w.name().toLowerCase(Locale.ROOT).startsWith(d.length() >= 3 ? d.substring(0, 3) : d)) s.add(w);
        return s;
    }
}
