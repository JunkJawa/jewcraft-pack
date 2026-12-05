package jewcraft.greetings;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** Remembers which greetings each player already got (saved as world/data/jewcraftgreetings.dat). */
final class GreetData extends SavedData {
    private final Map<UUID, Set<String>> given = new HashMap<>();
    private final Map<UUID, Map<String, Integer>> picks = new HashMap<>();   // last random choice, so it is not repeated

    static GreetData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(GreetData::new, GreetData::load, null), "jewcraftgreetings");
    }

    private static GreetData load(CompoundTag tag, HolderLookup.Provider registries) {
        GreetData d = new GreetData();
        CompoundTag players = tag.getCompound("players");
        for (String key : players.getAllKeys()) {
            try {
                ListTag list = players.getList(key, Tag.TAG_STRING);
                Set<String> set = new LinkedHashSet<>();
                for (int i = 0; i < list.size(); i++) set.add(list.getString(i));
                d.given.put(UUID.fromString(key), set);
            } catch (IllegalArgumentException ignored) { }
        }
        CompoundTag pk = tag.getCompound("picks");
        for (String key : pk.getAllKeys()) {
            try {
                CompoundTag one = pk.getCompound(key);
                Map<String, Integer> m = new HashMap<>();
                for (String k : one.getAllKeys()) m.put(k, one.getInt(k));
                d.picks.put(UUID.fromString(key), m);
            } catch (IllegalArgumentException ignored) { }
        }
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag players = new CompoundTag();
        for (Map.Entry<UUID, Set<String>> e : given.entrySet()) {
            ListTag list = new ListTag();
            for (String s : e.getValue()) list.add(StringTag.valueOf(s));
            players.put(e.getKey().toString(), list);
        }
        tag.put("players", players);
        CompoundTag pk = new CompoundTag();
        for (Map.Entry<UUID, Map<String, Integer>> e : picks.entrySet()) {
            CompoundTag one = new CompoundTag();
            for (Map.Entry<String, Integer> x : e.getValue().entrySet()) one.putInt(x.getKey(), x.getValue());
            pk.put(e.getKey().toString(), one);
        }
        tag.put("picks", pk);
        return tag;
    }

    boolean has(UUID player, String key) { Set<String> s = given.get(player); return s != null && s.contains(key); }

    void add(UUID player, String key) {
        Set<String> s = given.computeIfAbsent(player, k -> new LinkedHashSet<>());
        s.add(key);
        while (s.size() > 300) { s.remove(s.iterator().next()); } // keep the file small
        setDirty();
    }

    Integer lastPick(UUID player, String key) { Map<String, Integer> m = picks.get(player); return m == null ? null : m.get(key); }

    void setPick(UUID player, String key, int index) {
        Map<String, Integer> m = picks.computeIfAbsent(player, k -> new HashMap<>());
        m.put(key, index);
        if (m.size() > 300) m.remove(m.keySet().iterator().next());
        setDirty();
    }

    int clear(UUID player) { Set<String> s = given.remove(player); setDirty(); return s == null ? 0 : s.size(); }
}
