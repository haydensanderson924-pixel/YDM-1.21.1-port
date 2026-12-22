package com.example.siege;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;

public class Match {
    public static final Match INSTANCE = new Match();

    public enum Phase { IDLE, PREP, ACTION, PLANTED, END }

    private static final int PREP = 45 * 20, ACTION = 180 * 20, FUSE = 45 * 20, END = 7 * 20;
    private static final int DEFUSE = 7 * 20, ROUNDS_TO_WIN = 4, SWAP_AFTER = 3;

    public Phase phase = Phase.IDLE;
    /** Player to team number (1 or 2). Team 1 attacks first. */
    public final Map<UUID, Integer> teams = new LinkedHashMap<>();
    public final Map<UUID, String> picks = new HashMap<>();
    private final Set<UUID> dead = new HashSet<>();
    private final Map<BlockPos, BlockState> changed = new LinkedHashMap<>();
    private final int[] score = new int[3];
    private final ServerBossEvent bar = new ServerBossEvent(Component.literal("Siege"),
            BossEvent.BossBarColor.YELLOW, BossEvent.BossBarOverlay.PROGRESS);
    private MinecraftServer server;
    private int attackingTeam = 1, round, ticks, phaseLength, defuseTicks;
    private BlockPos planted;

    public boolean running() { return phase != Phase.IDLE; }

    public boolean alive(ServerPlayer p) {
        return teams.containsKey(p.getUUID()) && !dead.contains(p.getUUID());
    }

    public boolean attacker(ServerPlayer p) {
        return Integer.valueOf(attackingTeam).equals(teams.get(p.getUUID()));
    }

    public String side(ServerPlayer p) { return attacker(p) ? "attack" : "defend"; }

    private List<ServerPlayer> players() {
        List<ServerPlayer> list = new ArrayList<>();
        for (UUID id : teams.keySet()) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p != null) list.add(p);
        }
        return list;
    }

    private long living(boolean attackers) {
        return players().stream().filter(p -> alive(p) && attacker(p) == attackers).count();
    }

    private void say(String text) {
        players().forEach(p -> p.sendSystemMessage(Component.literal("[Siege] " + text)));
    }

    /** Returns an error message, or null if the match started. */
    public String start(MinecraftServer s) {
        if (running()) return "A match is already running.";
        ArenaData data = ArenaData.get(s);
        for (String key : new String[] {"attack", "defend", "a"}) {
            if (!data.points.containsKey(key)) return "Missing setup point: " + key;
        }
        server = s;
        if (players().stream().noneMatch(p -> teams.get(p.getUUID()) == 1)
                || players().stream().noneMatch(p -> teams.get(p.getUUID()) == 2)) {
            return "Both teams need at least one player.";
        }
        attackingTeam = 1;
        round = 0;
        score[1] = score[2] = 0;
        startRound();
        return null;
    }

    private void startRound() {
        restoreBlocks();
        round++;
        dead.clear();
        planted = null;
        defuseTicks = 0;
        setPhase(Phase.PREP, PREP);
        ArenaData data = ArenaData.get(server);
        ServerLevel level = server.overworld();
        for (ServerPlayer p : players()) {
            BlockPos spawn = data.points.get(side(p));
            p.stopUsingItem();
            p.setGameMode(GameType.SURVIVAL);
            p.setHealth(p.getMaxHealth());
            p.removeAllEffects();
            p.teleportTo(level, spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, p.getYRot(), 0);
            Loadouts.give(p, side(p), picks.getOrDefault(p.getUUID(), "default"));
            if (!attacker(p)) {
                p.getInventory().add(new ItemStack(SiegeMod.BARRICADE.get(), 8));
                p.getInventory().add(new ItemStack(SiegeMod.REINFORCED_WALL.get(), 4));
            }
            bar.addPlayer(p);
        }
        say("Round " + round + ". Prep phase: defenders fortify, attackers wait.");
    }

    private void setPhase(Phase next, int length) {
        phase = next;
        ticks = length;
        phaseLength = length;
    }

    public void tick() {
        if (!running()) return;
        ticks--;
        bar.setName(Component.literal(phase + "  " + Math.max(0, ticks / 20) + "s   Team 1: "
                + score[1] + "  Team 2: " + score[2]));
        bar.setProgress(Math.max(0F, Math.min(1F, ticks / (float) phaseLength)));
        for (ServerPlayer p : players()) p.getFoodData().setFoodLevel(20);

        switch (phase) {
            case PREP -> {
                holdAttackers();
                if (ticks <= 0) {
                    setPhase(Phase.ACTION, ACTION);
                    say("Action phase!");
                }
            }
            case ACTION -> {
                keepDefuserInPlay();
                if (living(true) == 0) endRound(false, "All attackers are down.");
                else if (living(false) == 0) endRound(true, "All defenders are down.");
                else if (ticks <= 0) endRound(false, "Time ran out.");
            }
            case PLANTED -> {
                tickDefuse();
                if (phase != Phase.PLANTED) return;
                if (living(false) == 0) endRound(true, "All defenders are down.");
                else if (ticks <= 0) endRound(true, "The bomb went off.");
            }
            case END -> {
                if (ticks <= 0) nextRound();
            }
            default -> { }
        }
    }

    private void holdAttackers() {
        BlockPos spawn = ArenaData.get(server).points.get("attack");
        for (ServerPlayer p : players()) {
            if (alive(p) && attacker(p) && p.blockPosition().distSqr(spawn) > 16) {
                p.teleportTo(server.overworld(), spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5,
                        p.getYRot(), p.getXRot());
            }
        }
    }

    /** If no living attacker has the defuser (death or dropped), give it to one. */
    private void keepDefuserInPlay() {
        ItemStack defuser = new ItemStack(SiegeMod.DEFUSER.get());
        List<ServerPlayer> attackers = players().stream().filter(p -> alive(p) && attacker(p)).toList();
        if (attackers.isEmpty()) return;
        for (ServerPlayer p : attackers) {
            if (p.getInventory().contains(defuser) || p.containerMenu.getCarried().is(SiegeMod.DEFUSER.get())) return;
        }
        ServerPlayer carrier = attackers.get(server.overworld().random.nextInt(attackers.size()));
        if (carrier.getInventory().add(defuser)) {
            carrier.sendSystemMessage(Component.literal("[Siege] You have the defuser."));
        }
    }

    public boolean canPlant(ServerPlayer p) {
        if (phase != Phase.ACTION || !alive(p) || !attacker(p)) return false;
        Map<String, BlockPos> points = ArenaData.get(server).points;
        for (String site : new String[] {"a", "b"}) {
            BlockPos pos = points.get(site);
            if (pos != null && p.blockPosition().distSqr(pos) <= 16) return true;
        }
        return false;
    }

    public void plant(ServerPlayer p) {
        planted = p.blockPosition();
        setPhase(Phase.PLANTED, FUSE);
        say("Defuser planted! Defenders: stand on it and sneak to disable.");
    }

    private void tickDefuse() {
        server.overworld().sendParticles(ParticleTypes.FLAME, planted.getX() + 0.5, planted.getY() + 0.2,
                planted.getZ() + 0.5, 2, 0.1, 0.1, 0.1, 0.0);
        boolean defusing = players().stream().anyMatch(p -> alive(p) && !attacker(p)
                && p.isShiftKeyDown() && p.blockPosition().distSqr(planted) <= 4);
        defuseTicks = defusing ? defuseTicks + 1 : 0;
        if (defuseTicks >= DEFUSE) endRound(false, "The defuser was disabled.");
    }

    private void endRound(boolean attackersWon, String reason) {
        int winner = attackersWon ? attackingTeam : 3 - attackingTeam;
        score[winner]++;
        setPhase(Phase.END, END);
        say(reason + " Team " + winner + " wins the round.");
    }

    private void nextRound() {
        if (score[1] >= ROUNDS_TO_WIN || score[2] >= ROUNDS_TO_WIN) {
            say("Team " + (score[1] > score[2] ? 1 : 2) + " wins the match!");
            stop();
            return;
        }
        if (round == SWAP_AFTER) {
            attackingTeam = 3 - attackingTeam;
            picks.clear();
            say("Swapping sides.");
        }
        startRound();
    }

    public void eliminate(ServerPlayer p) {
        dead.add(p.getUUID());
        p.stopUsingItem();
        p.getInventory().clearContent();
        p.setHealth(p.getMaxHealth());
        p.clearFire();
        p.setGameMode(GameType.SPECTATOR);
        say(p.getScoreboardName() + " was eliminated.");
    }

    public void stop() {
        if (!running()) return;
        phase = Phase.IDLE;
        restoreBlocks();
        for (ServerPlayer p : players()) {
            p.getInventory().clearContent();
            p.setGameMode(GameType.SURVIVAL);
        }
        dead.clear();
        bar.removeAllPlayers();
    }

    public void remember(BlockPos pos, BlockState original) {
        changed.putIfAbsent(pos.immutable(), original);
    }

    private void restoreBlocks() {
        changed.forEach((pos, state) -> server.overworld().setBlock(pos, state, 3));
        changed.clear();
    }
}
