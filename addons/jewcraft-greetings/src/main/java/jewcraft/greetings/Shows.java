package jewcraft.greetings;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ClientboundTabListPacket;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Plays the "show" list of a greeting for one player: messages, titles, bars, sounds, particles, fireworks, gifts. */
final class Shows {
    private Shows() {}

    static Map<String, String> placeholders(String playerName, MinecraftServer server, GreetConfig cfg, GreetConfig.Greeting g, TimeMath.Active a) {
        Map<String, String> m = new HashMap<>();
        String word = TimeMath.ordinalWord(a.night());
        m.put("player", playerName);
        m.put("night", String.valueOf(a.night()));
        m.put("day", String.valueOf(a.night()));
        m.put("nightWord", word);
        m.put("NightWord", word.substring(0, 1).toUpperCase(Locale.ROOT) + word.substring(1));
        m.put("nightOrdinal", TimeMath.ordinalNumber(a.night()));
        m.put("nights", String.valueOf(g.nights));
        m.put("nightsLeft", String.valueOf(g.nights - a.night()));
        m.put("name", g.name);
        m.put("location", cfg.place.name());
        ZonedDateTime now = ZonedDateTime.now(cfg.place.zone());
        ZonedDateTime sunset = TimeMath.sun(now.toLocalDate(), cfg.place.lat(), cfg.place.lon(), cfg.place.zone(), false);
        m.put("sunset", sunset == null ? "?" : sunset.format(DateTimeFormatter.ofPattern("h:mm a", Locale.US)));
        m.put("date", now.format(DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.US)));
        m.put("year", String.valueOf(now.getYear()));
        m.put("online", String.valueOf(server.getPlayerCount()));
        return m;
    }

    static String fill(String s, Map<String, String> ph) {
        for (Map.Entry<String, String> e : ph.entrySet()) s = s.replace("{" + e.getKey() + "}", e.getValue());
        return s;
    }

    /** Everything one greeting needs while it plays for one player. */
    static final class Ctx {
        final MinecraftServer server; final UUID id; final String name; final GreetConfig.Greeting g; final boolean preview; final Map<String, String> ph;
        final int night;
        Ctx(MinecraftServer server, UUID id, String name, GreetConfig.Greeting g, int night, boolean preview, Map<String, String> ph) {
            this.server = server; this.id = id; this.name = name; this.g = g; this.night = night; this.preview = preview; this.ph = ph;
        }
    }

    /**
     * Plays every show item, each at its own delay. preview = true skips gifts and commands and does not change saved picks.
     * asName: in a preview, act as if this player joined (for "players" lists and {player}); null = the real player.
     */
    static void run(MinecraftServer server, ServerPlayer player, GreetConfig cfg, GreetConfig.Greeting g, TimeMath.Active a, boolean preview, String asName) {
        String name = asName != null ? asName : player.getGameProfile().getName();
        Ctx c = new Ctx(server, player.getUUID(), name, g, a.night(), preview, placeholders(name, server, cfg, g, a));
        runItems(c, g.show);
    }

    static void runItems(Ctx c, List<JsonObject> items) {
        for (JsonObject item : items) {
            if (!GreetConfig.bool(item, "enabled", true)) continue;
            if (item.has("nights") && item.get("nights").isJsonArray()) {
                boolean ok = false;
                for (JsonElement e : item.getAsJsonArray("nights")) if (e.isJsonPrimitive() && e.getAsInt() == c.night) ok = true;
                if (!ok) continue;
            }
            if (!GreetConfig.allowed(GreetConfig.names(item.get("players")), GreetConfig.names(item.get("exceptPlayers")), c.name, c.preview ? null : c.id)) continue;
            if (item.has("chance") && ThreadLocalRandom.current().nextDouble() >= num(item, "chance", 1, c.ph)) continue;
            int delay = ticks(num(item, "delay", 0, c.ph));
            Scheduler.later(delay, () -> {
                ServerPlayer p = c.server.getPlayerList().getPlayer(c.id);
                if (p == null) return;
                try {
                    one(c, p, item);
                } catch (Exception e) {
                    GreetConfig.LOG.warn("[JewCraft Greetings] {}: a \"{}\" item failed: {}", c.g.id, GreetConfig.str(item, "type", "?"), e.toString());
                }
            });
        }
    }

    /** A stable name for one show item, used to remember the last random pick per player. */
    private static String itemKey(Ctx c, JsonObject item) { return c.g.id + ":" + Integer.toHexString(item.toString().hashCode()); }

    /** Picks an index by weight. With noRepeat, the player's previous pick for this key is left out (when there is another). */
    private static int pick(Ctx c, String key, double[] weights, boolean noRepeat) {
        int n = weights.length;
        if (n == 0) return -1;
        if (n == 1) return 0;
        GreetData data = GreetData.get(c.server);
        Integer last = noRepeat ? data.lastPick(c.id, key) : null;
        double total = 0;
        for (int i = 0; i < n; i++) if (last == null || i != last) total += Math.max(0, weights[i]);
        int chosen = -1;
        if (total <= 0) chosen = ThreadLocalRandom.current().nextInt(n);
        else {
            double r = ThreadLocalRandom.current().nextDouble() * total;
            for (int i = 0; i < n; i++) {
                if (last != null && i == last) continue;
                r -= Math.max(0, weights[i]);
                if (r < 0) { chosen = i; break; }
            }
            if (chosen < 0) for (int i = n - 1; i >= 0; i--) if (last == null || i != last) { chosen = i; break; }
        }
        if (!c.preview) data.setPick(c.id, key, chosen);
        return chosen;
    }

    /** type "random": plays one of its "choices" (a text, a show item, a list of items, or { "weight": 2, "show": [...] }). */
    private static void random(Ctx c, JsonObject o) {
        JsonElement ch = o.get("choices");
        if (ch == null || !ch.isJsonArray()) return;
        JsonObject template = o.has("template") && o.get("template").isJsonObject() ? o.getAsJsonObject("template") : null;
        List<List<JsonObject>> options = new ArrayList<>();
        List<Double> weights = new ArrayList<>();
        for (JsonElement el : ch.getAsJsonArray()) {
            List<JsonObject> items = new ArrayList<>();
            double w = 1;
            if (el.isJsonPrimitive()) {
                JsonObject t = template == null ? new JsonObject() : template.deepCopy();
                if (!t.has("type")) t.addProperty("type", "chat");
                String type = GreetConfig.str(t, "type", "chat").toLowerCase(Locale.ROOT);
                t.addProperty(type.equals("title") ? "title" : type.equals("tablist") ? "header" : "text", el.getAsString());
                items.add(t);
            } else if (el.isJsonArray()) {
                for (JsonElement x : el.getAsJsonArray()) if (x.isJsonObject()) items.add(x.getAsJsonObject());
            } else if (el.isJsonObject()) {
                JsonObject eo = el.getAsJsonObject();
                w = GreetConfig.num(eo, "weight", 1);
                if (eo.has("show") && eo.get("show").isJsonArray()) { for (JsonElement x : eo.getAsJsonArray("show")) if (x.isJsonObject()) items.add(x.getAsJsonObject()); }
                else items.add(eo);
            }
            if (!items.isEmpty()) { options.add(items); weights.add(w); }
        }
        double[] ws = new double[weights.size()];
        for (int i = 0; i < ws.length; i++) ws[i] = weights.get(i);
        int i = pick(c, itemKey(c, o), ws, GreetConfig.bool(o, "noRepeat", true));
        if (i >= 0) runItems(c, options.get(i));
    }

    /** A text field; { "random": [ ... ] } picks one of the texts (not the same as last time for this player). */
    private static Component txt(Ctx c, JsonObject o, String field) {
        JsonElement el = o.get(field);
        if (el != null && el.isJsonObject() && el.getAsJsonObject().has("random") && el.getAsJsonObject().get("random").isJsonArray()) {
            JsonArray arr = el.getAsJsonObject().getAsJsonArray("random");
            if (arr.isEmpty()) return null;
            double[] ws = new double[arr.size()];
            java.util.Arrays.fill(ws, 1);
            int i = pick(c, itemKey(c, o) + "/" + field, ws, GreetConfig.bool(el.getAsJsonObject(), "noRepeat", true));
            el = arr.get(Math.max(0, i));
        }
        return text(el, c.ph, c.server);
    }

    private static void one(Ctx cx, ServerPlayer p, JsonObject o) {
        MinecraftServer server = cx.server;
        Map<String, String> ph = cx.ph;
        boolean preview = cx.preview;
        String type = GreetConfig.str(o, "type", "").toLowerCase(Locale.ROOT);
        switch (type) {
            case "chat", "message" -> {
                Component c = txt(cx, o, "text");
                if (c != null) for (ServerPlayer t : audience(server, p, o, "player")) t.sendSystemMessage(c);
            }
            case "actionbar" -> {
                Component c = txt(cx, o, "text");
                if (c == null) return;
                List<UUID> who = ids(audience(server, p, o, "player"));
                Scheduler.every(0, 40, Math.max(0, ticks(num(o, "seconds", 3, ph)) - 60), k -> send(server, who, new ClientboundSetActionBarTextPacket(c)));
            }
            case "title" -> {
                Component title = txt(cx, o, "title");
                Component sub = txt(cx, o, "subtitle");
                for (ServerPlayer t : audience(server, p, o, "player")) {
                    t.connection.send(new ClientboundSetTitlesAnimationPacket(ticks(num(o, "fadeIn", 1, ph)), ticks(num(o, "stay", 4, ph)), ticks(num(o, "fadeOut", 1, ph))));
                    if (sub != null) t.connection.send(new ClientboundSetSubtitleTextPacket(sub));
                    t.connection.send(new ClientboundSetTitleTextPacket(title == null ? Component.empty() : title));
                }
            }
            case "bossbar" -> {
                Component c = txt(cx, o, "text");
                if (c == null) return;
                BossEvent.BossBarColor color = BossEvent.BossBarColor.byName(GreetConfig.str(o, "color", "yellow").toLowerCase(Locale.ROOT));
                BossEvent.BossBarOverlay style = BossEvent.BossBarOverlay.byName(GreetConfig.str(o, "style", "progress").toLowerCase(Locale.ROOT));
                ServerBossEvent bar = new ServerBossEvent(c, color, style);
                bar.setDarkenScreen(GreetConfig.bool(o, "darkenSky", false));
                bar.setPlayBossMusic(GreetConfig.bool(o, "bossMusic", false));
                bar.setCreateWorldFog(GreetConfig.bool(o, "fog", false));
                String prog = GreetConfig.str(o, "progress", "full").toLowerCase(Locale.ROOT);
                float fixed = 1f;
                try { fixed = Math.max(0f, Math.min(1f, Float.parseFloat(prog))); } catch (NumberFormatException ignored) { }
                bar.setProgress("countdown".equals(prog) ? 1f : "fill".equals(prog) ? 0f : fixed);
                for (ServerPlayer t : audience(server, p, o, "player")) bar.addPlayer(t);
                int total = Math.max(20, ticks(num(o, "seconds", 8, ph)));
                final String mode = prog;
                Scheduler.every(5, 5, total, k -> {
                    float f = Math.min(1f, (k + 1) * 5f / total);
                    if ("countdown".equals(mode)) bar.setProgress(1f - f);
                    else if ("fill".equals(mode)) bar.setProgress(f);
                });
                Scheduler.later(total, bar::removeAllPlayers);
            }
            case "tablist" -> {
                Component h = txt(cx, o, "header");
                Component f = txt(cx, o, "footer");
                List<UUID> who = ids(audience(server, p, o, "player"));
                send(server, who, new ClientboundTabListPacket(h == null ? Component.empty() : h, f == null ? Component.empty() : f));
                int secs = ticks(num(o, "seconds", 0, ph));
                if (secs > 0) Scheduler.later(secs, () -> send(server, who, new ClientboundTabListPacket(Component.empty(), Component.empty())));
            }
            case "sound" -> {
                Holder<SoundEvent> sound = sound(GreetConfig.str(o, "sound", "minecraft:entity.player.levelup"));
                SoundSource src = SoundSource.MASTER;
                String cat = GreetConfig.str(o, "category", "master").toLowerCase(Locale.ROOT);
                for (SoundSource s : SoundSource.values()) if (s.getName().equals(cat)) src = s;
                float vol = (float) num(o, "volume", 1, ph), pitch = (float) num(o, "pitch", 1, ph);
                for (ServerPlayer t : audience(server, p, o, "player"))
                    t.connection.send(new ClientboundSoundPacket(sound, src, t.getX(), t.getY(), t.getZ(), vol, pitch, t.getRandom().nextLong()));
            }
            case "random" -> random(cx, o);
            case "particles" -> particles(server, p, o, ph);
            case "firework" -> fireworks(server, p, o, ph);
            case "give" -> {
                if (preview) { p.sendSystemMessage(Component.literal("(preview: the gift is skipped)").withStyle(s -> s.withColor(0xAAAAAA).withItalic(true))); return; }
                String itemId = GreetConfig.str(o, "item", "");
                ResourceLocation rl = ResourceLocation.tryParse(itemId);
                Item item = rl == null ? null : BuiltInRegistries.ITEM.getOptional(rl).orElse(null);
                if (item == null || item == Items.AIR) { GreetConfig.LOG.warn("[JewCraft Greetings] gift item \"{}\" does not exist on this server", itemId); return; }
                int count = (int) Math.max(1, num(o, "count", 1, ph));
                for (ServerPlayer t : audience(server, p, o, "player")) {
                    int left = count;
                    while (left > 0) {
                        ItemStack st = new ItemStack(item, Math.min(left, item.getDefaultMaxStackSize()));
                        left -= st.getCount();
                        t.getInventory().add(st);
                        if (!st.isEmpty() && GreetConfig.bool(o, "dropIfFull", true)) t.drop(st, false);
                    }
                    t.inventoryMenu.broadcastChanges();
                }
            }
            case "command" -> {
                if (preview) return;
                String cmd = fill(GreetConfig.str(o, "command", ""), ph).trim();
                if (cmd.startsWith("/")) cmd = cmd.substring(1);
                if (!cmd.isEmpty()) server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), cmd);
            }
            default -> { }
        }
    }

    // ------------------------------------------------------------------ particles

    private static void particles(MinecraftServer server, ServerPlayer p, JsonObject o, Map<String, String> ph) {
        String shape = GreetConfig.str(o, "shape", "burst").toLowerCase(Locale.ROOT);
        String defId = shape.equals("menorah") ? "minecraft:flame" : "minecraft:end_rod";
        ParticleOptions opt = particle(GreetConfig.str(o, "particle", defId), o, ph);
        if (opt == null) return;
        int count = (int) Math.max(1, num(o, "count", 20, ph));
        double radius = num(o, "radius", 1.2, ph), height = num(o, "height", 2.0, ph), speed = num(o, "speed", 0.02, ph), spread = num(o, "spread", 0.4, ph);
        int total = ticks(num(o, "seconds", shape.equals("burst") ? 0 : 3, ph));
        UUID id = p.getUUID();
        String to = GreetConfig.str(o, "to", "nearby");

        switch (shape) {
            case "ring" -> Scheduler.every(0, 4, total, k -> {
                ServerPlayer q = server.getPlayerList().getPlayer(id);
                if (q == null) return;
                for (int i = 0; i < count; i++) {
                    double ang = 2 * Math.PI * i / count + k * 0.08;
                    emit(server, q, to, opt, q.getX() + Math.cos(ang) * radius, q.getY() + height, q.getZ() + Math.sin(ang) * radius, 1, 0, 0, 0, 0);
                }
            });
            case "helix" -> Scheduler.every(0, 1, total, k -> {
                ServerPlayer q = server.getPlayerList().getPlayer(id);
                if (q == null) return;
                double y = (k % 40) / 40.0 * height;
                for (int s = 0; s < 2; s++) {
                    double ang = k * 0.35 + s * Math.PI;
                    emit(server, q, to, opt, q.getX() + Math.cos(ang) * radius, q.getY() + y, q.getZ() + Math.sin(ang) * radius, 1, 0, 0, 0, 0);
                }
            });
            case "fountain" -> Scheduler.every(0, 2, total, k -> {
                ServerPlayer q = server.getPlayerList().getPlayer(id);
                if (q == null) return;
                for (int i = 0; i < Math.max(1, count / 5); i++) {
                    double ang = q.getRandom().nextDouble() * Math.PI * 2;
                    emit(server, q, to, opt, q.getX(), q.getY() + 0.2, q.getZ(), 0, Math.cos(ang) * 0.25, 1.0, Math.sin(ang) * 0.25, Math.max(0.1, speed * 10));
                }
            });
            case "rain" -> Scheduler.every(0, 3, total, k -> {
                ServerPlayer q = server.getPlayerList().getPlayer(id);
                if (q == null) return;
                emit(server, q, to, opt, q.getX(), q.getY() + height + 1, q.getZ(), Math.max(1, count / 4), radius, 0.2, radius, speed);
            });
            case "menorah" -> {
                // Nine flames in a row in front of the player, the middle one (shamash) higher. "lit" says how many candles burn.
                int lit = (int) Math.max(0, Math.min(8, num(o, "lit", 8, ph)));
                double dist = num(o, "distance", 2.5, ph), gap = num(o, "spacing", 0.35, ph), up = num(o, "height", 1.6, ph);
                double yaw = Math.toRadians(p.getYRot());
                double fx = -Math.sin(yaw), fz = Math.cos(yaw), rx = -Math.cos(yaw), rz = -Math.sin(yaw);
                double cx = p.getX() + fx * dist, cy = p.getY() + up, cz = p.getZ() + fz * dist;
                ParticleOptions candle = new DustParticleOptions(new Vector3f(1f, 1f, 1f), 0.6f);
                ParticleOptions base = new DustParticleOptions(new Vector3f(1f, 0.78f, 0.2f), 0.8f);
                Scheduler.every(0, 3, Math.max(20, total), k -> {
                    ServerPlayer q = server.getPlayerList().getPlayer(id);
                    if (q == null) return;
                    for (int slot = -4; slot <= 4; slot++) {
                        double x = cx + rx * slot * gap, z = cz + rz * slot * gap;
                        double top = slot == 0 ? cy + 0.3 : cy;
                        boolean burning = slot == 0 || (slot > 0 ? 5 - slot : 4 - slot) <= lit; // candle 1 is far right, 8 is far left
                        if (k % 2 == 0) {
                            for (double y = cy - 0.5; y <= top - 0.15; y += 0.15) emit(server, q, to, candle, x, y, z, 1, 0, 0, 0, 0);
                            emit(server, q, to, base, x, cy - 0.6, z, 1, 0, 0, 0, 0);
                        }
                        if (burning) emit(server, q, to, opt, x, top, z, 1, 0, 0, 0, 0);
                    }
                });
            }
            default -> emit(server, p, to, opt, p.getX(), p.getY() + height / 2, p.getZ(), count, spread, spread, spread, speed);
        }
    }

    private static ParticleOptions particle(String id, JsonObject o, Map<String, String> ph) {
        ResourceLocation rl = ResourceLocation.tryParse(id.contains(":") ? id : "minecraft:" + id);
        if (rl == null) return null;
        if (rl.getPath().equals("dust") && rl.getNamespace().equals("minecraft")) {
            Integer c = Markup.parseColor(GreetConfig.str(o, "color", "#FFD54A"));
            int rgb = c == null ? 0xFFD54A : c;
            return new DustParticleOptions(new Vector3f(((rgb >> 16) & 255) / 255f, ((rgb >> 8) & 255) / 255f, (rgb & 255) / 255f), (float) num(o, "size", 1.0, ph));
        }
        ParticleType<?> t = BuiltInRegistries.PARTICLE_TYPE.get(rl);
        if (t instanceof SimpleParticleType s) return s;
        GreetConfig.LOG.warn("[JewCraft Greetings] particle \"{}\" is not a simple particle (try flame, end_rod, firework, happy_villager, heart, note, enchant, totem_of_undying, glow, wax_on, electric_spark, or dust with a color)", id);
        return null;
    }

    private static void emit(MinecraftServer server, ServerPlayer center, String to, ParticleOptions opt, double x, double y, double z,
                             int count, double dx, double dy, double dz, double speed) {
        ServerLevel level = center.serverLevel();
        for (ServerPlayer v : viewers(server, center, to)) level.sendParticles(v, opt, true, x, y, z, count, dx, dy, dz, speed);
    }

    // ------------------------------------------------------------------ fireworks (only pictures: nothing real is spawned, so they never hurt anyone)

    private static void fireworks(MinecraftServer server, ServerPlayer p, JsonObject o, Map<String, String> ph) {
        int rockets = (int) Math.max(1, Math.min(20, num(o, "count", 1, ph)));
        int gap = ticks(num(o, "spacing", 0.5, ph));
        for (int r = 0; r < rockets; r++) Scheduler.later(r * gap, () -> {
            ServerPlayer q = server.getPlayerList().getPlayer(p.getUUID());
            if (q != null) oneRocket(server, q, o, ph);
        });
    }

    private static void oneRocket(MinecraftServer server, ServerPlayer p, JsonObject o, Map<String, String> ph) {
        FireworkExplosion.Shape shape = FireworkExplosion.Shape.LARGE_BALL;
        try { shape = FireworkExplosion.Shape.valueOf(GreetConfig.str(o, "shape", "large_ball").toUpperCase(Locale.ROOT)); } catch (IllegalArgumentException ignored) { }
        FireworkExplosion boom = new FireworkExplosion(shape, colors(o.get("colors"), 0xFFD54A), colors(o.get("fadeColors"), -1),
                GreetConfig.bool(o, "trail", true), GreetConfig.bool(o, "twinkle", false));
        ItemStack stack = new ItemStack(Items.FIREWORK_ROCKET);
        stack.set(DataComponents.FIREWORKS, new Fireworks(1, List.of(boom)));

        double off = num(o, "offset", 1.5, ph);
        double ang = p.getRandom().nextDouble() * Math.PI * 2;
        double x = p.getX() + Math.cos(ang) * off, y = p.getY() + 0.5, z = p.getZ() + Math.sin(ang) * off;
        FireworkRocketEntity rocket = new FireworkRocketEntity(p.serverLevel(), x, y, z, stack);
        int eid = rocket.getId();
        List<Packet<?>> spawn = new ArrayList<>();
        spawn.add(new ClientboundAddEntityPacket(eid, rocket.getUUID(), x, y, z, 0f, 0f, EntityType.FIREWORK_ROCKET, 0, new Vec3(0, 0.05, 0), 0.0));
        List<SynchedEntityData.DataValue<?>> data = rocket.getEntityData().getNonDefaultValues();
        if (data != null) spawn.add(new ClientboundSetEntityDataPacket(eid, data));
        Holder<SoundEvent> launch = sound("minecraft:entity.firework_rocket.launch");

        List<UUID> who = ids(viewers(server, p, GreetConfig.str(o, "to", "nearby")));
        for (UUID u : who) {
            ServerPlayer v = server.getPlayerList().getPlayer(u);
            if (v == null) continue;
            for (Packet<?> pk : spawn) v.connection.send(pk);
            v.connection.send(new ClientboundSoundPacket(launch, SoundSource.AMBIENT, x, y, z, 3f, 1f, v.getRandom().nextLong()));
        }
        Scheduler.later(Math.max(5, ticks(num(o, "rise", 1.2, ph))), () -> {
            send(server, who, new ClientboundEntityEventPacket(rocket, (byte) 17));
            send(server, who, new ClientboundRemoveEntitiesPacket(eid));
        });
    }

    private static IntArrayList colors(JsonElement el, int def) {
        IntArrayList out = new IntArrayList();
        if (el != null && el.isJsonArray()) for (JsonElement e : el.getAsJsonArray()) { Integer c = Markup.parseColor(e.getAsString()); if (c != null) out.add((int) c); }
        else if (el != null && el.isJsonPrimitive()) { Integer c = Markup.parseColor(el.getAsString()); if (c != null) out.add((int) c); }
        if (out.isEmpty() && def >= 0) out.add(def);
        return out;
    }

    // ------------------------------------------------------------------ helpers

    static Holder<SoundEvent> sound(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id.contains(":") ? id : "minecraft:" + id);
        if (rl == null) rl = ResourceLocation.withDefaultNamespace("entity.player.levelup");
        final ResourceLocation key = rl;
        return BuiltInRegistries.SOUND_EVENT.getHolder(key).<Holder<SoundEvent>>map(h -> h)
                .orElseGet(() -> Holder.direct(SoundEvent.createVariableRangeEvent(key)));
    }

    /** "to": player (just them), everyone (whole server), others (everyone but them), nearby (players within "range" blocks, default 64). */
    private static List<ServerPlayer> audience(MinecraftServer server, ServerPlayer p, JsonObject o, String def) {
        return pick(server, p, GreetConfig.str(o, "to", def), GreetConfig.num(o, "range", 64));
    }

    private static List<ServerPlayer> viewers(MinecraftServer server, ServerPlayer p, String to) { return pick(server, p, to, 64); }

    private static List<ServerPlayer> pick(MinecraftServer server, ServerPlayer p, String to, double range) {
        List<ServerPlayer> all = server.getPlayerList().getPlayers();
        List<ServerPlayer> out = new ArrayList<>();
        switch (to.toLowerCase(Locale.ROOT)) {
            case "everyone", "all" -> out.addAll(all);
            case "others" -> { for (ServerPlayer t : all) if (t != p) out.add(t); }
            case "nearby" -> { for (ServerPlayer t : all) if (t.level() == p.level() && t.distanceToSqr(p) <= range * range) out.add(t); }
            default -> out.add(p);
        }
        return out;
    }

    private static List<UUID> ids(List<ServerPlayer> ps) { List<UUID> l = new ArrayList<>(); for (ServerPlayer t : ps) l.add(t.getUUID()); return l; }

    private static void send(MinecraftServer server, List<UUID> who, Packet<?> pk) {
        for (UUID u : who) { ServerPlayer v = server.getPlayerList().getPlayer(u); if (v != null) v.connection.send(pk); }
    }

    static int ticks(double seconds) { return (int) Math.round(seconds * 20); }

    /** Text: a string with tags (see Markup), or Minecraft's own JSON text format for anything fancier. */
    static Component text(JsonElement el, Map<String, String> ph, MinecraftServer server) {
        if (el == null || el.isJsonNull()) return null;
        if (el.isJsonPrimitive()) return Markup.parse(fill(el.getAsString(), ph));
        if (el.isJsonArray() && allStrings(el.getAsJsonArray())) {   // a list of lines
            StringBuilder sb = new StringBuilder();
            for (JsonElement e : el.getAsJsonArray()) sb.append(sb.length() > 0 ? "<newline>" : "").append(e.getAsString());
            return Markup.parse(fill(sb.toString(), ph));
        }
        return Component.Serializer.fromJson(JsonParser.parseString(fill(el.toString(), ph)), server.registryAccess());
    }

    private static boolean allStrings(JsonArray a) {
        for (JsonElement e : a) if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isString()) return false;
        return a.size() > 0;
    }

    private static final Pattern MATH = Pattern.compile("^\\s*(-?\\d+(?:\\.\\d+)?)\\s*([-+*/])\\s*(-?\\d+(?:\\.\\d+)?)\\s*$");

    /** A number, or text with placeholders and one + - * / like "{night}+1". */
    static double num(JsonObject o, String k, double def, Map<String, String> ph) {
        JsonElement e = o.get(k);
        if (e == null || !e.isJsonPrimitive()) return def;
        if (e.getAsJsonPrimitive().isNumber()) return e.getAsDouble();
        String s = fill(e.getAsString(), ph).trim();
        try { return Double.parseDouble(s); } catch (NumberFormatException ignored) { }
        Matcher m = MATH.matcher(s);
        if (m.matches()) {
            double a = Double.parseDouble(m.group(1)), b = Double.parseDouble(m.group(3));
            return switch (m.group(2)) { case "+" -> a + b; case "-" -> a - b; case "*" -> a * b; default -> b == 0 ? def : a / b; };
        }
        return def;
    }
}
