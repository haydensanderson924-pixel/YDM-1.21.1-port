package com.example.siege;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

public class GameEvents {
    private final Match match = Match.INSTANCE;

    @SubscribeEvent
    public void tick(ServerTickEvent.Post event) {
        match.tick();
    }

    @SubscribeEvent
    public void death(LivingDeathEvent event) {
        if (match.running() && event.getEntity() instanceof ServerPlayer p && match.alive(p)) {
            event.setCanceled(true);
            match.eliminate(p);
        }
    }

    @SubscribeEvent
    public void damage(LivingIncomingDamageEvent event) {
        if (match.phase == Match.Phase.PREP && event.getEntity() instanceof ServerPlayer p && match.alive(p)) {
            event.setCanceled(true);
        }
    }

    /** During a match, players may only break barricades. */
    @SubscribeEvent
    public void breakBlock(BlockEvent.BreakEvent event) {
        if (!match.running() || !(event.getPlayer() instanceof ServerPlayer p) || !match.alive(p)) return;
        if (event.getState().is(SiegeMod.BARRICADE.get())) {
            match.remember(event.getPos(), event.getState());
        } else {
            event.setCanceled(true);
        }
    }

    /** Only defenders may place, and only in the prep phase. */
    @SubscribeEvent
    public void placeBlock(BlockEvent.EntityPlaceEvent event) {
        if (!match.running() || !(event.getEntity() instanceof ServerPlayer p) || !match.alive(p)) return;
        boolean allowed = match.phase == Match.Phase.PREP && !match.attacker(p)
                && (event.getPlacedBlock().is(SiegeMod.BARRICADE.get())
                || event.getPlacedBlock().is(SiegeMod.REINFORCED_WALL.get()));
        if (allowed) {
            match.remember(event.getPos(), event.getBlockSnapshot().getState());
        } else {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (match.running() && event.getEntity() instanceof ServerPlayer p && match.alive(p)) {
            match.eliminate(p);
        }
    }

    @SubscribeEvent
    public void stopping(ServerStoppingEvent event) {
        match.stop();
        match.teams.clear();
    }

    @SubscribeEvent
    public void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("siege")
                .then(Commands.literal("set").requires(s -> s.hasPermission(2))
                        .then(point("attack")).then(point("defend")).then(point("a")).then(point("b")))
                .then(Commands.literal("join")
                        .then(Commands.literal("1").executes(c -> join(c.getSource(), 1)))
                        .then(Commands.literal("2").executes(c -> join(c.getSource(), 2))))
                .then(Commands.literal("start").requires(s -> s.hasPermission(2)).executes(c -> {
                    String error = match.start(c.getSource().getServer());
                    if (error != null) c.getSource().sendFailure(Component.literal(error));
                    return error == null ? 1 : 0;
                }))
                .then(Commands.literal("stop").requires(s -> s.hasPermission(2)).executes(c -> {
                    match.stop();
                    return 1;
                }))
                .then(Commands.literal("save").requires(s -> s.hasPermission(2))
                        .then(save("attack")).then(save("defend")))
                .then(Commands.literal("pick")
                        .then(Commands.argument("name", StringArgumentType.word()).executes(c -> {
                            ServerPlayer p = c.getSource().getPlayerOrException();
                            String name = StringArgumentType.getString(c, "name");
                            match.picks.put(p.getUUID(), name);
                            if (match.phase == Match.Phase.PREP && match.alive(p) && match.attacker(p)) {
                                Loadouts.give(p, "attack", name);
                            }
                            return reply(c.getSource(), "Loadout chosen: " + name);
                        }))));
    }

    private com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> point(String key) {
        return Commands.literal(key).executes(c -> {
            ServerPlayer p = c.getSource().getPlayerOrException();
            ArenaData data = ArenaData.get(p.server);
            data.points.put(key, p.blockPosition());
            data.setDirty();
            return reply(c.getSource(), "Saved point: " + key);
        });
    }

    private com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> save(String side) {
        return Commands.literal(side).then(Commands.argument("name", StringArgumentType.word()).executes(c -> {
            ServerPlayer p = c.getSource().getPlayerOrException();
            String name = StringArgumentType.getString(c, "name");
            ArenaData data = ArenaData.get(p.server);
            data.loadouts.put(side + "/" + name, p.getInventory().save(new ListTag()));
            data.setDirty();
            return reply(c.getSource(), "Saved " + side + " loadout: " + name);
        }));
    }

    private int join(CommandSourceStack source, int team)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        if (match.running()) {
            source.sendFailure(Component.literal("Wait until the match ends."));
            return 0;
        }
        match.teams.put(source.getPlayerOrException().getUUID(), team);
        return reply(source, "Joined team " + team);
    }

    private int reply(CommandSourceStack source, String text) {
        source.sendSuccess(() -> Component.literal(text), false);
        return 1;
    }
}
