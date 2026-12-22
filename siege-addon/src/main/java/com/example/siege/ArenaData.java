package com.example.siege;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** Spawns, bomb sites and saved loadouts. Stored with the world. */
public class ArenaData extends SavedData {
    /** Keys: "attack", "defend", "a", "b". */
    public final Map<String, BlockPos> points = new HashMap<>();
    /** Keys: "attack/name" or "defend/name". */
    public final Map<String, ListTag> loadouts = new HashMap<>();

    public static ArenaData get(MinecraftServer server) {
        return server.overworld().getDataStorage()
                .computeIfAbsent(new SavedData.Factory<>(ArenaData::new, ArenaData::load), "siege_arena");
    }

    private static ArenaData load(CompoundTag tag, HolderLookup.Provider provider) {
        ArenaData data = new ArenaData();
        CompoundTag points = tag.getCompound("points");
        for (String key : points.getAllKeys()) {
            data.points.put(key, BlockPos.of(points.getLong(key)));
        }
        CompoundTag loadouts = tag.getCompound("loadouts");
        for (String key : loadouts.getAllKeys()) {
            data.loadouts.put(key, loadouts.getList(key, Tag.TAG_COMPOUND));
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        CompoundTag pointTag = new CompoundTag();
        points.forEach((key, pos) -> pointTag.putLong(key, pos.asLong()));
        CompoundTag loadoutTag = new CompoundTag();
        loadouts.forEach((key, list) -> loadoutTag.put(key, list.copy()));
        tag.put("points", pointTag);
        tag.put("loadouts", loadoutTag);
        return tag;
    }
}
