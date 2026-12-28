"""Writes the data of the Sky Sanctuary: world generation, spawner configs, mob equipment and loot.

Its chests are as rich as those of the citadel, so the tables come from citadel_data.py. Only what is special here is written below.
Run from the root of the project: python tools/sky_data.py
"""
from citadel_data import (MOD, chests, enchanted, equipment, item, mob, pool, potion, table, write, write_spawners)

PLACE = "sky"


def worldgen():
    write("worldgen/structure/sky_sanctuary", {
        "type": f"{MOD}:sky_sanctuary",
        "biomes": f"#{MOD}:has_structure/sky_sanctuary",
        "spawn_overrides": {"monster": {"bounding_box": "piece", "spawns": []}},
        # After everything else: springs in the floating rock would run down as a second way up.
        "step": "top_layer_modification",
        "terrain_adaptation": "none",
    })
    write("worldgen/structure_set/sky_sanctuaries", {
        "structures": [{"structure": f"{MOD}:sky_sanctuary", "weight": 1}],
        "placement": {
            "type": "minecraft:random_spread",
            "spacing": 40,
            "separation": 16,
            "salt": 318046297,
            # The islands reach about 100 blocks to every side and must not hang over the roof of a citadel.
            "exclusion_zone": {"other_set": f"{MOD}:citadels", "chunk_count": 10},
        },
    })
    write("tags/worldgen/biome/has_structure/sky_sanctuary", {"values": [
        f"#{MOD}:has_structure/citadel", "minecraft:windswept_hills", "minecraft:windswept_forest", "minecraft:snowy_slopes",
        "minecraft:ice_spikes", "minecraft:mushroom_fields",
    ]})
    # The boss leaps, like any breeze.
    write("tags/entity_type/fall_damage_immune", {"values": [f"{MOD}:storm_lord"]}, "minecraft")


# The same lines as in the citadel, but with more of the air. Player heads, the elytra and the beacon are left out here too.
PARTS = {
    1: [item("breeze_rod", 3, 1, 2), item("crying_obsidian", 3, 1, 3), item("ghast_tear", 2)],
    2: [item("echo_shard", 3, 1, 2), item("breeze_rod", 3, 1, 3), item("wither_skeleton_skull", 2), item("blaze_rod", 1, 1, 2)],
    3: [item("sculk_catalyst", 2), item("sculk_shrieker", 2), item("echo_shard", 2, 2, 3), item("wither_skeleton_skull", 2)],
    4: [item("heart_of_the_sea", 2), item("recovery_compass", 2), item("totem_of_undying", 2), item("breeze_rod", 1, 3, 4)],
    5: [item("enchanted_golden_apple", 3), item("conduit", 2), item("heavy_core", 1), item("totem_of_undying", 2)],
}

EXTRAS = [item("wind_charge", 5, 4, 10), potion("long_slow_falling", 2)]

# See the notes on armor in citadel_data.py. The undead always wear a helmet: there is no roof here, and they would burn by day.
FLOORS = {
    1: dict(chance=0.6, helmet=1, armor={"copper": 5, "chainmail": 3, "golden": 1}, protection=0,
            swords={"stone_sword": 2, "copper_sword": 4}, sharpness=0, power=0, axe=("copper_axe", 0)),
    2: dict(chance=0.7, helmet=1, armor={"copper": 3, "chainmail": 2, "iron": 4}, protection=1,
            swords={"copper_sword": 1, "iron_sword": 4}, sharpness=1, power=1, axe=("iron_axe", 0)),
    3: dict(chance=0.5, helmet=1, armor={"chainmail": 2, "iron": 5}, protection=1,
            swords={"iron_sword": 3, "diamond_sword": 2}, sharpness=1, power=2, axe=("iron_axe", 2)),
    4: dict(chance=0.6, helmet=1, armor={"iron": 6, "diamond": 1}, protection=1,
            swords={"diamond_sword": 3, "diamond_axe": 1}, sharpness=2, power=3, axe=("diamond_axe", 1)),
    5: dict(chance=0.6, helmet=1, armor={"iron": 4, "diamond": 1}, protection=1,
            swords={"diamond_sword": 3, "netherite_sword": 1}, sharpness=3, power=4, axe=("diamond_axe", 3)),
}
BOSS_GUARD = {**FLOORS[5], "chance": 0.97, "armor": {"diamond": 4, "netherite": 1}, "protection": 3}


def sky_mob(*args, **extra):
    return mob(*args, place=PLACE, **extra)


def spawners():
    # No drowned and no spiders: under the open sky they do not attack by day.
    # No pillagers: they never appear where lamps shine, and their spawner would wait forever.
    write_spawners(PLACE, {
        "floor_1_melee": [sky_mob("zombie_villager", 3, 1, 24, 3, "melee"), sky_mob("husk", 1, 1, 24, 3, "melee")],
        "floor_1_ranged": [sky_mob("parched", 1, 1, 22, None, "bow")],
        "floor_2_melee": [sky_mob("zombie_villager", 3, 2, 32, 4, "melee"), sky_mob("vindicator", 1, 2, 26, 4, "axe")],
        "floor_2_ranged": [sky_mob("bogged", 1, 2, 28, None, "bow"), sky_mob("parched", 1, 2, 28, None, "bow")],
        "floor_3_melee": [sky_mob("vindicator", 2, 3, 32, 5, "axe"), sky_mob("husk", 3, 3, 34, 5, "melee", 0.25)],
        "floor_3_ranged": [sky_mob("stray", 3, 3, 30, None, "bow"), sky_mob("breeze", 1, 3, 30)],
        "floor_4_melee": [sky_mob("piglin_brute", 2, 4, 42, 6, "melee", IsImmuneToZombification=True),
                          sky_mob("zombie_villager", 3, 4, 40, 5, "melee", 0.26)],
        # The first one also guards the pavilions. Breezes stay rare: several at once throw everybody off the island.
        "floor_4_ranged": [sky_mob("parched", 5, 4, 34, None, "bow"), sky_mob("breeze", 1, 4, 32)],
        "floor_5_melee": [sky_mob("piglin_brute", 2, 5, 44, 7, "melee", IsImmuneToZombification=True),
                          sky_mob("vindicator", 1, 5, 40, 6, "axe", 0.38), sky_mob("husk", 2, 5, 40, 7, "melee", 0.27)],
        "floor_5_ranged": [sky_mob("parched", 3, 5, 36, None, "bow"), sky_mob("illusioner", 1, 5, 34, None, "shot"),
                           sky_mob("breeze", 1, 5, 34)],
    })


def illusioners():
    """The clothes of an illusioner hide armor, so it would only seem to be unfair."""
    table(f"equipment/{PLACE}/floor_5_shot", pool(1, enchanted("bow", power=FLOORS[5]["power"])), kind="equipment")


def boss_drops():
    table("entities/storm_lord",
          pool(1, item("totem_of_undying")),
          pool(1, item("emerald", low=12, high=24)),
          pool(1, item("breeze_rod", low=3, high=6)),
          kind="entity")


if __name__ == "__main__":
    worldgen()
    chests(PLACE, PARTS, EXTRAS)
    boss_drops()
    equipment(PLACE, FLOORS, BOSS_GUARD)
    illusioners()
    spawners()
