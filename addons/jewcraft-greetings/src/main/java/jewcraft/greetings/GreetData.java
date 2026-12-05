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
        return tag;
    }

    boolean has(UUID player, String key) { Set<String> s = given.get(player); return s != null && s.contains(key); }

    void add(UUID player, String key) {
        Set<String> s = given.computeIfAbsent(player, k -> new LinkedHashSet<>());
        s.add(key);
        while (s.size() > 300) { s.remove(s.iterator().next()); } // keep the file small
        setDirty();
    }

    int clear(UUID player) { Set<String> s = given.remove(player); setDirty(); return s == null ? 0 : s.size(); }
}
