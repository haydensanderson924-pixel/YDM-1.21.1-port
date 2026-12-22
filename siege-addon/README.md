# Siege Addon for TaCZ (NeoForge 1.21.1), version 0.1

This source has not been compiled or tested yet. If the build fails, send back the error text.

**Use a new test world. The match clears the inventory of everyone who joins.**

## Build it
On your computer (needs Java 21 and Gradle 8.14): open this folder in a terminal and run `gradle build`.
The mod appears in `build/libs/`.

Or with GitHub: put the contents of this folder (including `.github`) in a new repository,
open the Actions tab, wait for "Build mod", and download the `siege-addon` file (a zip holding the jar).

## Install
Put the jar and TaCZ 1.21.1 in the `mods` folder of a NeoForge 1.21.1 install (all players and the server).

## Set up a map (needs cheats or operator)
Stand on each spot in the Overworld and run:

    /siege set attack
    /siege set defend
    /siege set a
    /siege set b        (optional)

## Play (at least 2 players)
    /siege join 1       (attacks first)
    /siege join 2
    /siege start
    /siege stop

## Loadouts
Fill your inventory how you want it, then:

    /siege save attack default
    /siege save defend rook

Players choose with `/siege pick rook` (defenders: before the round starts; attackers: also during prep).
With nothing saved, attackers get an M4A1 and defenders an AK-47.

## Rules
- Prep 45 s, action 180 s, fuse 45 s. First to 4 rounds; sides swap after round 3.
- Plant: hold right click with the defuser within 4 blocks of a site for 5 s.
- Disable: sneak within 2 blocks of the planted spot for 7 s.
- One life per round.
- Barricades break by hand. Reinforced walls can't be broken by hand.
- Placed and broken barricades reset each round. Glass shot out by TaCZ does not reset yet.
