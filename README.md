<p align="center"><img src="src/main/resources/assets/seraphic_relics/icon.png" alt="Seraphic Relics" width="128"></p>

# Seraphic Relics

A Fabric mod for Minecraft 1.21.11 that adds powerful weapons and armor, and a fortress with a boss, for survival servers. Almost every relic can be crafted **only once per world**: the first craft is announced to everyone, and then the recipe stops working for good.

## Installation

1. Install [Fabric Loader](https://fabricmc.net/use/) 0.17.3 or newer for Minecraft 1.21.11.
2. Put [Fabric API](https://modrinth.com/mod/fabric-api) and the Seraphic Relics jar into the `mods` folder.

The mod is needed on the server and on every client.

**Updating from Lifestealer 1.x:** this is the same mod under a new name. Remove the old `lifestealer` jar, as the game does not start with both. Items and stolen hearts in existing worlds are kept, but back up your world first.

## Weapons

### Lifestealer

A sword with 9 attack damage. Killing a player with it steals one of their hearts for good. A player can have up to 20 hearts and always keeps at least 1. Once per world.

<details><summary>Recipe</summary>

<img src="docs/recipes/lifestealer.png" alt="Lifestealer recipe, row by row: Netherite ingot, Nether star, Netherite ingot; Totem of undying, Netherite sword, Totem of undying; Player head, Heart of the sea, Player head" width="460">

</details>

### Golden Reaper

A sword with 8 attack damage. Every player killed with it, and every totem it makes a player use up, adds a level of Sharpness, up to Sharpness X. It loses all enchantments when it changes hands. Once per world.

<details><summary>Recipe</summary>

<img src="docs/recipes/golden_reaper.png" alt="Golden Reaper recipe, row by row: Enchanted golden apple, Nether star, Enchanted golden apple; Netherite block, Netherite sword, Netherite block; Player head, Dragon head, Player head" width="460">

</details>

### Staff of the Sun

- **Right click:** calls down a sunbeam up to 48 blocks away. It explodes, hurts everything within 12 blocks and leaves a crater. Cooldown: 20 seconds.
- **Sneak + right click:** takes a villager into the staff, or lets it out.

Once per world.

<details><summary>Recipe</summary>

<img src="docs/recipes/sun_staff.png" alt="Staff of the Sun recipe, row by row: Enchanted golden apple, Nether star, Enchanted golden apple; Netherite ingot, Beacon, Netherite ingot; Player head, Blaze rod, Player head" width="460">

</details>

### Staff of the Warden

- **Right click:** the sonic boom of a warden, 20 blocks long. It goes through walls, ignores armor and deals 5 hearts (on Normal difficulty) to everyone in its way. Cooldown: 15 seconds.
- **Sneak + right click:** a shriek that gives everyone within 15 blocks Darkness and Slowness III for 12 seconds. Teammates and your own pets are spared. Cooldown: 30 seconds.

Once per world.

<details><summary>Recipe</summary>

<img src="docs/recipes/warden_staff.png" alt="Staff of the Warden recipe, row by row: Echo shard, Nether star, Echo shard; Netherite block, Sculk catalyst, Netherite block; Player head, Sculk shrieker, Player head" width="460">

</details>

### Wither Blade

A sword with 9 attack damage that withers its target for 10 seconds. It can be crafted any number of times.

<details><summary>Recipe</summary>

<img src="docs/recipes/wither_blade.png" alt="Wither Blade recipe, row by row: Wither skeleton skull, Netherite ingot, Wither skeleton skull; Crying obsidian, Netherite sword, Crying obsidian; Crying obsidian, Ghast tear, Crying obsidian" width="460">

</details>

## Seraph armor

Each piece has one more point of armor, toughness and knockback resistance than netherite, and its own power while it is worn. Each piece can be crafted once per world.

| Piece | Power |
|---|---|
| Helmet | Strength II |
| Chestplate | +4 hearts, up to 24 together with stolen ones |
| Leggings | Resistance I |
| Boots | Speed I |

<details><summary>Helmet recipe</summary>

<img src="docs/recipes/seraph_helmet.png" alt="Seraph helmet recipe, row by row: Nether star, Dragon head, Nether star; Netherite block, Netherite helmet, Netherite block; Player head, Heavy core, Player head" width="460">

</details>

<details><summary>Chestplate recipe</summary>

<img src="docs/recipes/seraph_chestplate.png" alt="Seraph chestplate recipe, row by row: Enchanted golden apple, Beacon, Enchanted golden apple; Netherite block, Netherite chestplate, Netherite block; Totem of undying, Heart of the sea, Totem of undying" width="460">

</details>

<details><summary>Leggings recipe</summary>

<img src="docs/recipes/seraph_leggings.png" alt="Seraph leggings recipe, row by row: Netherite block, Conduit, Netherite block; Enchanted golden apple, Netherite leggings, Enchanted golden apple; Echo shard, Nether star, Echo shard" width="460">

</details>

<details><summary>Boots recipe</summary>

<img src="docs/recipes/seraph_boots.png" alt="Seraph boots recipe, row by row: Netherite block, Elytra, Netherite block; Nether star, Netherite boots, Nether star; Breeze rod, Recovery compass, Breeze rod" width="460">

</details>

## Evoker Citadel

A massive fortress, over 60 blocks wide and 80 high, that generates on land in most Overworld biomes. To find one, explore or use `/locate structure seraphic_relics:citadel`.

- **Five floors:** garrison, crypt, library, forge and sanctum. On every floor a great chamber is surrounded by a maze of rooms: armories, laboratories, prisons, studies, vaults and more. The rooms and doors are different in every citadel, but the way up always leads through the chamber.
- **Mobs:** trial spawners send waves of mobs, many of them in armor. The higher the floor, the better their weapons and the bigger the waves. With Bad Omen the waves are bigger still. A spawner that you have defeated never starts again.
- **Chests:** more than a hundred chests and barrels. What is inside depends on the room: equipment in armories, enchanted books in studies, food and potions in storerooms, blocks of gold and diamond in vaults behind a spawner. The main chest of the floor is a double one on a golden dais with candles.
- **Parts of relics:** every main chest holds something that relics are made of, from crying obsidian on the first floor to an enchanted golden apple, a conduit or a heavy core on the fifth. You will leave with several parts, but not with all: player heads, the elytra and the beacon are never in the citadel.
- **The boss:** the High Evoker waits in the hall on the roof, behind a guarded terrace. It is almost twice the size of an evoker, has 250 hearts and fights in three phases, with fangs, vexes, armored guards and teleports. Its boss bar appears with the first hit. If everyone leaves, it heals.
- **The treasure:** the best chest of the citadel appears on the dais of the hall when the boss dies. It always holds a nether star, a block of netherite, an enchanted golden apple, blocks of diamond and netherite equipment with the best enchantments. The boss itself drops a totem of undying.

Citadels only generate in chunks that have not been explored yet.

## Sky Sanctuary

A chain of floating islands under the open sky, as hard and as rich as the citadel. It generates above land in most Overworld biomes. To find one, explore or use `/locate structure seraphic_relics:sky_sanctuary`.

- **One way up:** a spiral staircase around a stone pillar leads from the ground to the first island. From there bridges and stairways go from island to island, always higher.
- **Five islands:** garden, baths, foundry, observatory and altar, each in its own blocks. Around every island are four small ones with pavilions: camps, storerooms, armories, libraries, laboratories, shrines and vaults.
- **Mobs:** trial spawners again, but mostly with other mobs, from zombie villagers and parched in the garden to piglin brutes, illusioners and breezes at the altar. They get stronger with every island, and a spawner that you have defeated never starts again.
- **Chests:** a hundred chests and barrels, better on every island. The main chest of an island is a double one on a copper dais in the middle. The loot is worth about as much as that of the citadel, parts of relics included; player heads, the elytra and the beacon are not there either.
- **Falling:** whoever falls off an island gets Slow Falling and lands unharmed, but has to climb up again.
- **The boss:** the Storm Lord, a huge breeze with 250 hearts, waits in the arena above the guarded gate. It fights in three phases, with volleys of wind charges, lightning, leaps, gusts and summoned guards. Whoever is blown out of the arena is thrown back into it. If everyone leaves, it heals.
- **The treasure:** the best chest appears in the arena when the boss dies.

Sanctuaries, too, only generate in chunks that have not been explored yet.

## Changes to vanilla

- **Mace:** it has its usual recipe but can be crafted only once per world. Combining two damaged maces still works.

  <details><summary>Recipe</summary>

  <img src="docs/recipes/mace.png" alt="Mace recipe: a heavy core above a breeze rod" width="460">

  </details>

- **Player heads:** players drop their head whenever they die, even with `keepInventory`. Several recipes need player heads.

## Commands

These need operator permissions.

| Command | What it does |
|---|---|
| `/seraphic_relics reset_craft <item>` | Lets a unique item be crafted again: `lifestealer`, `golden_reaper`, `sun_staff`, `warden_staff`, `seraph_helmet`, `seraph_chestplate`, `seraph_leggings`, `seraph_boots` or `mace` |
| `/seraphic_relics hearts <player> <bonus>` | Sets how many hearts a player has above or below the normal 10, from -9 to 10 |

## Building

Run `./gradlew build` (`gradlew.bat build` on Windows) with JDK 25. The jar appears in `build/libs`.

The scripts in `tools` generate the models, the textures and the data of the structures; they need Python with NumPy and Pillow.

## License

[MIT](LICENSE). Not an official Minecraft product; not approved by or associated with Mojang or Microsoft.
