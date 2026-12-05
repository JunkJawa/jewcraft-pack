package jewcraft.greetings;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * JewCraft Greetings: holiday welcome messages (and gifts) the first time each player joins on each night.
 * Server side only. Settings: config/jewcraftgreetings.json (it can point at a file in the pack repo with "followFile").
 */
@Mod(JewCraftGreetings.MODID)
public final class JewCraftGreetings {
    public static final String MODID = "jewcraftgreetings";
    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("EEE MMM d, h:mm a", Locale.US);
    private static final Set<String> PENDING = new HashSet<>();
    private static int tickCount;

    public JewCraftGreetings() {
        NeoForge.EVENT_BUS.addListener(JewCraftGreetings::onStarted);
        NeoForge.EVENT_BUS.addListener(JewCraftGreetings::onStopping);
        NeoForge.EVENT_BUS.addListener(JewCraftGreetings::onLogin);
        NeoForge.EVENT_BUS.addListener(JewCraftGreetings::onTick);
        NeoForge.EVENT_BUS.addListener(JewCraftGreetings::onCommands);
    }

    private static void onStarted(ServerStartedEvent e) {
        GreetConfig cfg = GreetConfig.get();
        ZonedDateTime now = ZonedDateTime.now(cfg.place.zone());
        for (GreetConfig.Greeting g : cfg.greetings) {
            TimeMath.Active a = g.activeAt(now, cfg.place);
            GreetConfig.LOG.info("[JewCraft Greetings] {}: {}", g.id, a == null ? "not active right now" : "night " + a.night() + " of " + g.nights + " until " + a.end().format(WHEN));
        }
    }

    private static void onStopping(ServerStoppingEvent e) { Scheduler.clear(); PENDING.clear(); }

    private static void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            try { check(p, false); } catch (Exception ex) { GreetConfig.LOG.warn("[JewCraft Greetings] could not check greetings for {}", p.getGameProfile().getName(), ex); }
        }
    }

    private static void onTick(ServerTickEvent.Post e) {
        Scheduler.tick();
        if (++tickCount % 600 != 0) return; // every 30 seconds: players who were already online when a greeting started
        try {
            GreetConfig cfg = GreetConfig.get();
            boolean any = false;
            for (GreetConfig.Greeting g : cfg.greetings) any |= g.enabled && g.greetOnline;
            if (any) for (ServerPlayer p : new ArrayList<>(e.getServer().getPlayerList().getPlayers())) check(p, true);
        } catch (Exception ex) {
            GreetConfig.LOG.warn("[JewCraft Greetings] timer check failed", ex);
        }
    }

    /** Greets the player for every greeting that is on right now and that they have not had yet this night. */
    static int check(ServerPlayer p, boolean fromTimer) {
        MinecraftServer server = p.getServer();
        if (server == null) return 0;
        GreetConfig cfg = GreetConfig.get();
        ZonedDateTime now = ZonedDateTime.now(cfg.place.zone());
        GreetData data = GreetData.get(server);
        UUID id = p.getUUID();
        int started = 0;
        boolean replaced = false;   // an earlier greeting with "replacesLaterGreetings" fired on this join
        String name = p.getGameProfile().getName();
        for (GreetConfig.Greeting g : cfg.greetings) {
            if (!g.enabled || (fromTimer && !g.greetOnline) || !g.isFor(name, id)) continue;
            TimeMath.Active a = g.activeAt(now, cfg.place);
            if (a == null) continue;
            String key = g.key(a);
            if (key == null && fromTimer) continue;
            if (key != null && data.has(id, key)) continue;
            if (replaced) {             // replaced by a greeting higher up the list: count it as had for this period
                if (key != null) data.add(id, key);
                continue;
            }
            if (g.replacesLater) replaced = true;
            String pend = id + "|" + (key == null ? g.id + "|join" + System.nanoTime() : key);
            if (!PENDING.add(pend)) continue;
            started++;
            Scheduler.later(Shows.ticks(g.delaySeconds), () -> {
                PENDING.remove(pend);
                ServerPlayer q = server.getPlayerList().getPlayer(id);
                if (q == null) return;
                if (key != null) {
                    if (data.has(id, key)) return;
                    data.add(id, key);
                }
                GreetConfig.LOG.info("[JewCraft Greetings] greeting {}: {} night {}", q.getGameProfile().getName(), g.id, a.night());
                Shows.run(server, q, cfg, g, a, false, null);
            });
        }
        return started;
    }

    // ------------------------------------------------------------------ /greeting command (operators)

    private static void onCommands(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("greeting")
                .requires(s -> s.hasPermission(2))
                .then(Commands.literal("status").executes(c -> status(c.getSource())))
                .then(Commands.literal("reload").executes(c -> { GreetConfig.forceReload(); return status(c.getSource()); }))
                .then(Commands.literal("check").executes(c -> {
                    int n = check(c.getSource().getPlayerOrException(), false);
                    c.getSource().sendSuccess(() -> Component.literal(n == 0 ? "Nothing new for you right now (already greeted, or no greeting is on)." : "Greeting you now."), false);
                    return n;
                }))
                .then(Commands.literal("preview")
                        .then(Commands.argument("id", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(ids(), b))
                                .executes(c -> preview(c, -1, null))
                                .then(Commands.argument("night", IntegerArgumentType.integer(1, 400))
                                        .executes(c -> preview(c, IntegerArgumentType.getInteger(c, "night"), null))
                                        .then(Commands.argument("asPlayer", StringArgumentType.word())
                                                .executes(c -> preview(c, IntegerArgumentType.getInteger(c, "night"), StringArgumentType.getString(c, "asPlayer")))))))
                .then(Commands.literal("reset")
                        .then(Commands.argument("players", EntityArgument.players()).executes(c -> {
                            Collection<ServerPlayer> ps = EntityArgument.getPlayers(c, "players");
                            GreetData data = GreetData.get(c.getSource().getServer());
                            for (ServerPlayer p : ps) data.clear(p.getUUID());
                            c.getSource().sendSuccess(() -> Component.literal("Forgot the greetings of " + ps.size() + " player(s). They will be greeted again on their next join."), true);
                            return ps.size();
                        }))));
    }

    private static List<String> ids() {
        List<String> l = new ArrayList<>();
        for (GreetConfig.Greeting g : GreetConfig.get().greetings) l.add(g.id);
        return l;
    }

    private static int preview(CommandContext<CommandSourceStack> c, int night, String asName) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        String id = StringArgumentType.getString(c, "id");
        GreetConfig cfg = GreetConfig.get();
        for (GreetConfig.Greeting g : cfg.greetings) {
            if (!g.id.equalsIgnoreCase(id)) continue;
            ZonedDateTime now = ZonedDateTime.now(cfg.place.zone());
            TimeMath.Active real = g.activeAt(now, cfg.place);
            int n = night > 0 ? night : real != null ? real.night() : 1;
            TimeMath.Active a = new TimeMath.Active(now.toLocalDate(), n, now, now);
            c.getSource().sendSuccess(() -> Component.literal("Preview of " + g.id + ", night " + n + (asName == null ? "" : " as " + asName) + " (gifts and commands skipped):"), false);
            Shows.run(c.getSource().getServer(), p, cfg, g, a, true, asName);
            return 1;
        }
        c.getSource().sendFailure(Component.literal("No greeting called \"" + id + "\". Try /greeting status."));
        return 0;
    }

    private static int status(CommandSourceStack src) {
        GreetConfig cfg = GreetConfig.get();
        ZonedDateTime now = ZonedDateTime.now(cfg.place.zone());
        ZonedDateTime sunset = TimeMath.sun(now.toLocalDate(), cfg.place.lat(), cfg.place.lon(), cfg.place.zone(), false);
        List<String> lines = new ArrayList<>();
        lines.add("JewCraft Greetings - settings from " + cfg.source);
        lines.add("Place: " + cfg.place.name() + ", now " + now.format(WHEN) + ", sunset today " + (sunset == null ? "none" : sunset.format(DateTimeFormatter.ofPattern("h:mm a", Locale.US))));
        for (GreetConfig.Greeting g : cfg.greetings) {
            TimeMath.Active a = g.activeAt(now, cfg.place);
            lines.add(" - " + g.id + (g.enabled ? "" : " (off)") + (g.everyDay ? " (every day)" : "") + (g.players.isEmpty() ? "" : " (only " + String.join(", ", g.players) + ")") + ": " + (a == null ? "not on right now" : "night " + a.night() + " of " + g.nights + ", until " + a.end().format(WHEN)));
        }
        for (String w : cfg.warnings) lines.add("Warning: " + w);
        if (GreetConfig.lastError != null) lines.add("Problem: " + GreetConfig.lastError);
        for (String l : lines) src.sendSuccess(() -> Component.literal(l), false);
        return 1;
    }
}
