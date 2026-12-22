package com.example.siege;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

public final class Loadouts {
    private Loadouts() {}

    /** Gives a saved loadout, or a default rifle if none was saved. */
    public static void give(ServerPlayer player, String side, String name) {
        ListTag saved = ArenaData.get(player.server).loadouts.get(side + "/" + name);
        player.getInventory().clearContent();
        if (saved != null) {
            player.getInventory().load(saved.copy());
        } else if (side.equals("attack")) {
            player.getInventory().add(gun("tacz:m4a1", "AUTO", 30));
            ammo(player, "tacz:556x45", 3);
        } else {
            player.getInventory().add(gun("tacz:ak47", "AUTO", 30));
            ammo(player, "tacz:762x39", 3);
        }
    }

    private static ItemStack gun(String gunId, String fireMode, int rounds) {
        CompoundTag tag = new CompoundTag();
        tag.putString("GunId", gunId);
        tag.putString("GunFireMode", fireMode);
        tag.putInt("GunCurrentAmmoCount", rounds);
        tag.putBoolean("HasBulletInBarrel", true);
        return tacz("tacz:modern_kinetic_gun", tag);
    }

    private static void ammo(ServerPlayer player, String ammoId, int stacks) {
        for (int i = 0; i < stacks; i++) {
            CompoundTag tag = new CompoundTag();
            tag.putString("AmmoId", ammoId);
            ItemStack stack = tacz("tacz:ammo", tag);
            stack.setCount(Math.min(30, stack.getMaxStackSize()));
            player.getInventory().add(stack);
        }
    }

    private static ItemStack tacz(String itemId, CompoundTag tag) {
        return BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(itemId)).map(item -> {
            ItemStack stack = new ItemStack(item);
            stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
            return stack;
        }).orElse(ItemStack.EMPTY);
    }
}
