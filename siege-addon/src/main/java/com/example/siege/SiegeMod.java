package com.example.siege;

import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(SiegeMod.ID)
public class SiegeMod {
    public static final String ID = "siege";

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ID);

    public static final DeferredBlock<Block> BARRICADE = BLOCKS.registerSimpleBlock("barricade",
            BlockBehaviour.Properties.of().strength(1.0F).sound(SoundType.WOOD).noLootTable());
    public static final DeferredBlock<Block> REINFORCED_WALL = BLOCKS.registerSimpleBlock("reinforced_wall",
            BlockBehaviour.Properties.of().strength(-1.0F, 3600000.0F).sound(SoundType.METAL).noLootTable());

    public static final DeferredItem<Item> DEFUSER =
            ITEMS.registerItem("defuser", DefuserItem::new, new Item.Properties().stacksTo(1));

    static {
        ITEMS.registerSimpleBlockItem(BARRICADE);
        ITEMS.registerSimpleBlockItem(REINFORCED_WALL);
    }

    public SiegeMod(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        NeoForge.EVENT_BUS.register(new GameEvents());
    }
}
