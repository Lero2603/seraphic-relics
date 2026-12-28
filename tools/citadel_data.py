"""Writes the data of the Evoker Citadel: world generation, spawner configs, mob equipment and loot.

Run from the root of the project: python tools/citadel_data.py
"""
import json
from pathlib import Path

DATA = Path(__file__).resolve().parent.parent / "src/main/resources/data"
MOD = "seraphic_relics"


def write(path, value, namespace=MOD):
    file = DATA / namespace / (path + ".json")
    file.parent.mkdir(parents=True, exist_ok=True)
    file.write_text(json.dumps(value, indent=2) + "\n", encoding="utf-8")


# ---- World generation ----

def worldgen():
    write("worldgen/structure/citadel", {
        "type": f"{MOD}:citadel",
        "biomes": f"#{MOD}:has_structure/citadel",
        # Only the mobs of the citadel itself: no creepers next to the chests.
        "spawn_overrides": {"monster": {"bounding_box": "piece", "spawns": []}},
        "step": "surface_structures",
        "terrain_adaptation": "beard_thin",
    })
    write("worldgen/structure_set/citadels", {
        "structures": [{"structure": f"{MOD}:citadel", "weight": 1}],
        "placement": {
            "type": "minecraft:random_spread",
            "spacing": 40,
            "separation": 16,
            "salt": 726104853,
            "exclusion_zone": {"other_set": "minecraft:villages", "chunk_count": 6},
        },
    })
    write("tags/worldgen/biome/has_structure/citadel", {"values": [
        "#minecraft:is_forest", "#minecraft:is_taiga", "#minecraft:is_savanna", "#minecraft:is_badlands",
        "minecraft:plains", "minecraft:sunflower_plains", "minecraft:snowy_plains", "minecraft:desert",
        "minecraft:meadow", "minecraft:cherry_grove", "minecraft:swamp",
    ]})
    write("tags/entity_type/illager", {"values": [f"{MOD}:high_evoker"]}, "minecraft")


# ---- Loot helpers ----

def count(low, high):
    return {"function": "minecraft:set_count", "add": False, "count": {"type": "minecraft:uniform", "min": low, "max": high}}


def item(name, weight=1, low=1, high=1, functions=()):
    entry = {"type": "minecraft:item", "name": name if ":" in name else "minecraft:" + name, "weight": weight}
    functions = list(functions)
    if high > 1:
        functions.insert(0, count(low, high))
    if functions:
        entry["functions"] = functions
    return entry


def gear(name, weight, low, high):
    return item(name, weight, functions=[{
        "function": "minecraft:enchant_with_levels",
        "levels": {"type": "minecraft:uniform", "min": low, "max": high},
        "options": "#minecraft:on_random_loot",
    }])


def book(weight, low, high):
    return gear("book", weight, low, high)


def potion(name, weight):
    return item("potion", weight, functions=[{"function": "minecraft:set_potion", "id": "minecraft:" + name}])


def pool(rolls, *entries, chance=None):
    value = {"rolls": rolls if not isinstance(rolls, tuple) else {"type": "minecraft:uniform", "min": rolls[0], "max": rolls[1]},
             "entries": list(entries)}
    if chance is not None:
        value["conditions"] = [{"condition": "minecraft:random_chance", "chance": chance}]
    return value


def table(path, *pools, kind="chest"):
    write("loot_table/" + path, {"type": "minecraft:" + kind, "pools": list(pools), "random_sequence": f"{MOD}:{path}"})


# ---- Good enchantments ----

def enchanted(name, weight=1, **levels):
    levels = {"minecraft:" + key: value for key, value in levels.items() if value > 0}
    return item(name, weight, functions=[{"function": "minecraft:set_enchantments", "enchantments": levels}] if levels else [])


def tome(weight=1, **levels):
    """A book with exactly these enchantments, not random ones."""
    return enchanted("book", weight, **levels)


GOOD_BOOKS = [tome(sharpness=4), tome(protection=3), tome(efficiency=4), tome(power=4), tome(unbreaking=3), tome(feather_falling=4),
              tome(looting=2), tome(fortune=2), tome(depth_strider=3), tome(respiration=3, aqua_affinity=1)]
GREAT_BOOKS = [tome(3, mending=1), tome(3, sharpness=5), tome(3, protection=4), tome(2, efficiency=5), tome(2, unbreaking=3),
               tome(2, fortune=3), tome(2, looting=3), tome(2, power=5), tome(1, silk_touch=1), tome(1, swift_sneak=3),
               tome(1, soul_speed=3), tome(1, wind_burst=2), tome(1, density=5), tome(1, thorns=3)]
BEST_BOOKS = [tome(2, mending=1, unbreaking=3), tome(2, sharpness=5, looting=3), tome(2, protection=4, unbreaking=3),
              tome(1, efficiency=5, fortune=3), tome(1, power=5, unbreaking=3), tome(1, swift_sneak=3, mending=1),
              tome(1, wind_burst=3), tome(1, feather_falling=4, depth_strider=3)]


def master_gear(material, extra=0):
    """Weapons, tools and armor as a player would enchant them; extra=1 adds the best of the best."""
    top = dict(unbreaking=3, mending=extra)
    return [
        enchanted(material + "_sword", 2, sharpness=4 + extra, looting=2 + extra, sweeping_edge=3, **top),
        enchanted(material + "_axe", 1, sharpness=4 + extra, efficiency=4 + extra, **top),
        enchanted(material + "_pickaxe", 2, efficiency=4 + extra, fortune=2 + extra, **top),
        enchanted(material + "_helmet", 1, protection=3 + extra, respiration=3, aqua_affinity=1, **top),
        enchanted(material + "_chestplate", 1, protection=3 + extra, **top),
        enchanted(material + "_leggings", 1, protection=3 + extra, swift_sneak=2 + extra, **top),
        enchanted(material + "_boots", 1, protection=3 + extra, feather_falling=4, depth_strider=3, **top),
    ]


# ---- Chests ----
# The kinds of chests on a floor:
#   floor_N           ordinary, in most rooms
#   floor_N_supplies  food, potions and materials: storerooms, kitchens, laboratories
#   floor_N_armory    one good piece of equipment: armories and smelters
#   floor_N_library   books: studies and map rooms
#   floor_N_vault     two in every vault, with a spawner in front of them
#   floor_N_treasure and floor_N_relics   the halves of the main chest

# Things that relics are made of, from common to rare. The main chest of a floor always holds one of its line.
# Left out on purpose: player heads, the elytra and the beacon. So no relic can be made from the citadel alone.
PARTS = {
    1: [item("crying_obsidian", 3, 1, 3), item("blaze_rod", 3, 1, 2), item("ghast_tear", 2)],
    2: [item("echo_shard", 3, 1, 2), item("breeze_rod", 3, 1, 2), item("wither_skeleton_skull", 2), item("ghast_tear", 1)],
    3: [item("sculk_catalyst", 2), item("sculk_shrieker", 2), item("echo_shard", 2, 2, 3), item("wither_skeleton_skull", 2)],
    4: [item("heart_of_the_sea", 2), item("recovery_compass", 2), item("totem_of_undying", 2), item("breeze_rod", 1, 2, 3)],
    5: [item("enchanted_golden_apple", 3), item("conduit", 2), item("heavy_core", 1), item("totem_of_undying", 2)],
}


def chests(place="citadel", parts=PARTS, extras=()):
    """All chests of a building; extras are a few more things to find among the supplies."""
    food = [item("bread", 8, 2, 5), item("cooked_beef", 8, 2, 5), item("arrow", 8, 6, 16), item("torch", 5, 4, 12)]
    junk = [item("bone", 5, 2, 5), item("string", 5, 2, 5), item("gunpowder", 5, 2, 5)]
    supplies = [item("golden_carrot", 8, 3, 7), item("cooked_beef", 6, 3, 7), item("arrow", 6, 12, 24), item("golden_apple", 5, 1, 2),
                item("experience_bottle", 6, 3, 8), potion("strong_healing", 4), potion("long_regeneration", 2), potion("strong_strength", 2),
                potion("long_fire_resistance", 2), *extras]

    iron1 = [gear(n, 2, 8, 18) for n in ("iron_sword", "iron_helmet", "iron_chestplate", "iron_leggings", "iron_boots", "bow")]
    iron2 = [gear(n, 2, 15, 25) for n in ("iron_sword", "iron_axe", "iron_pickaxe", "iron_chestplate", "iron_leggings", "bow", "crossbow")]
    pieces = ("diamond_sword", "diamond_axe", "diamond_pickaxe", "diamond_helmet", "diamond_chestplate", "diamond_leggings", "diamond_boots")

    def diamond(low, high):
        return [gear(n, 1, low, high) for n in pieces]

    materials = {
        1: [item("iron_ingot", 12, 2, 6), item("gold_ingot", 8, 2, 5), item("coal", 7, 3, 8), item("redstone", 6, 3, 8),
            item("lapis_lazuli", 5, 3, 7), item("emerald", 4, 1, 3), item("diamond", 2)],
        2: [item("iron_ingot", 11, 3, 8), item("gold_ingot", 10, 3, 7), item("lapis_lazuli", 6, 4, 9), item("emerald", 6, 2, 4),
            item("diamond", 5, 1, 2), item("ender_pearl", 4, 1, 2)],
        3: [item("gold_ingot", 9, 4, 9), item("emerald", 8, 2, 6), item("diamond", 9, 1, 3), item("iron_block", 5, 1, 2),
            item("ender_pearl", 5, 1, 3), item("experience_bottle", 4, 3, 6)],
        4: [item("diamond", 9, 1, 3), item("gold_block", 3), item("gold_ingot", 6, 5, 10), item("emerald", 8, 4, 8), item("ancient_debris", 1), item("obsidian", 4, 3, 8), item("ender_pearl", 4, 2, 4)],
        5: [item("diamond", 10, 2, 4), item("emerald_block", 5, 1, 2), item("gold_block", 5, 1, 2), item("experience_bottle", 5, 4, 8),
            item("netherite_scrap", 2), item("diamond_block", 1)],
    }
    equipment_of = {1: iron1, 2: iron2, 3: diamond(12, 22), 4: diamond(20, 30), 5: diamond(28, 38)}
    # One good thing for the armory, and one for each vault.
    best_of = {1: iron2, 2: diamond(10, 20), 3: diamond(22, 32), 4: master_gear("diamond"), 5: master_gear("diamond", 1)}
    books = {1: [book(1, 10, 18)], 2: [book(1, 15, 25)], 3: GOOD_BOOKS, 4: GREAT_BOOKS, 5: GREAT_BOOKS}
    odds = {1: 0.25, 2: 0.3, 3: 0.35, 4: 0.4, 5: 0.45}

    for floor in range(1, 6):
        path = f"chests/{place}/floor_{floor}"
        eat = supplies if floor > 2 else [*food, item("golden_apple", 2)]
        table(path,
              pool((2, 4), *materials[floor]),
              pool((1, 3), *eat, *(junk if floor < 3 else [])),
              pool(1, *equipment_of[floor], chance=odds[floor] / 2),
              pool(1, *books[floor], chance=odds[floor] / 2))
        table(path + "_supplies",
              pool((3, 5), *supplies, *(food if floor < 3 else [])),
              pool((1, 2), *materials[floor]))
        table(path + "_armory",
              pool(1, *best_of[floor]),
              pool(1, *equipment_of[floor], chance=0.4),
              pool((1, 3), *materials[floor]),
              pool(1, item("arrow", 1, 16, 32)))
        table(path + "_library",
              pool((1, 2), *books[floor]),
              pool((2, 3), item("experience_bottle", 5, 3, 8), item("lapis_lazuli", 5, 5, 12), item("book", 5, 2, 5), item("paper", 3, 3, 9)))

    # Vaults: blocks instead of ingots, and a chance for something that relics are made of.
    vault = {
        1: [item("iron_block", 5, 1, 2), item("gold_block", 3), item("diamond", 6, 1, 3), item("emerald", 5, 3, 6)],
        2: [item("iron_block", 4, 1, 3), item("gold_block", 5, 1, 2), item("diamond", 7, 2, 4), item("emerald_block", 2)],
        3: [item("diamond", 8, 3, 6), item("gold_block", 5, 2, 3), item("emerald_block", 4, 1, 2), item("diamond_block", 2)],
        4: [item("diamond", 7, 4, 8), item("diamond_block", 4), item("ancient_debris", 2), item("emerald_block", 4, 1, 3)],
        5: [item("diamond_block", 5), item("diamond", 5, 4, 8), item("netherite_scrap", 4, 1, 2), item("netherite_ingot", 2), item("emerald_block", 4, 2, 4)],
    }
    for floor, blocks in vault.items():
        table(f"chests/{place}/floor_{floor}_vault",
              pool((2, 4), *blocks),
              pool(1, *best_of[floor], chance=0.35),
              pool(1, *books[floor], chance=0.5),
              pool(1, *supplies),
              pool(1, *parts[floor], chance=0.2))

    # The main chests.
    treasure = {
        1: [pool((3, 5), item("iron_block", 6, 1, 3), item("gold_ingot", 9, 4, 8), item("emerald", 6, 3, 6), item("lapis_lazuli", 4, 8, 16)),
            pool(1, item("diamond", 1, 2, 4))],
        2: [pool((3, 5), item("iron_block", 6, 2, 4), item("gold_block", 6, 1, 2), item("emerald", 8, 4, 8), item("ender_pearl", 5, 2, 4)),
            pool(1, item("diamond", 1, 4, 7))],
        3: [pool((3, 5), item("diamond", 8, 2, 5), item("gold_block", 6, 2, 4), item("emerald_block", 6, 1, 3), item("ender_pearl", 4, 3, 6)),
            pool(1, item("diamond_block"))],
        4: [pool((3, 5), item("diamond", 8, 4, 8), item("ancient_debris", 3), item("emerald_block", 5, 2, 4), item("gold_block", 5, 2, 5)),
            pool(1, item("diamond_block", 1, 1, 2)),
            pool(1, item("netherite_ingot"), chance=0.5)],
        5: [pool((3, 5), item("diamond", 7, 5, 9), item("netherite_scrap", 4, 1, 3), item("emerald_block", 5, 3, 5), item("gold_block", 5, 3, 6)),
            pool(1, item("diamond_block", 1, 2, 4)),
            pool(1, item("netherite_ingot", 2, 1, 2), item("netherite_block", 1))],
    }
    top_gear = {**best_of, 5: master_gear("netherite")}
    top_books = {**books, 3: GREAT_BOOKS, 5: BEST_BOOKS}
    for floor in range(1, 6):
        path = f"chests/{place}/floor_{floor}"
        table(path + "_treasure",
              *treasure[floor],
              pool(1, *top_gear[floor]),
              pool((1, 2), *(supplies if floor > 1 else [*food, item("golden_apple", 4)])))
        table(path + "_relics",
              pool(1, *parts[floor]),
              pool(1 if floor < 3 else 2, *top_books[floor]),
              *([pool(1, item("netherite_upgrade_smithing_template"), chance=0.5)] if floor >= 4 else []),
              pool((2, 3), *materials[floor]),
              pool((1, 2), *supplies))

    # The two halves of the chest of the boss.
    table(f"chests/{place}/boss_relics",
          pool(1, item("nether_star")),
          pool(1, item("netherite_block")),
          pool(1, item("enchanted_golden_apple")),
          pool(1, item("netherite_upgrade_smithing_template")),
          pool(1, item("dragon_head", 3), item("heavy_core", 2), item("conduit", 2), item("heart_of_the_sea", 2), item("recovery_compass", 1)),
          pool(2, *BEST_BOOKS),
          pool(1, item("golden_apple", 1, 3, 6)))
    table(f"chests/{place}/boss",
          pool(1, item("diamond_block", 1, 4, 6)),
          pool((3, 4), item("netherite_scrap", 5, 2, 3), item("netherite_ingot", 3), item("emerald_block", 5, 4, 8), item("gold_block", 5, 4, 8)),
          pool(1, *master_gear("netherite", 1)),
          pool(2, *master_gear("diamond", 1)),
          pool(1, *GREAT_BOOKS),
          pool(1, item("experience_bottle", 1, 32, 48)))


def boss_drops():
    table("entities/high_evoker",
          pool(1, item("totem_of_undying")),
          pool(1, item("emerald", low=12, high=24)),
          kind="entity")


# ---- Mobs ----

ARMOR = {"head": "helmet", "chest": "chestplate", "legs": "leggings", "feet": "boots"}

# For every floor: the chance of each piece of armor, its materials with weights, and the level of Protection.
# Armor counts for more than health here: a full set of diamond with Protection III takes about five sixths of a hit.
# So the upper floors are hard because of their weapons and numbers; the hits that a mob takes grow slowly: about 5, 9, 10, 11 and 13.
FLOORS = {
    1: dict(chance=0.65, armor={"leather": 3, "chainmail": 4, "golden": 2, "iron": 1}, protection=0,
            swords={"stone_sword": 3, "iron_sword": 2}, sharpness=0, power=0, axe=("iron_axe", 0)),
    2: dict(chance=0.75, armor={"chainmail": 3, "iron": 5}, protection=1,
            swords={"iron_sword": 4, "iron_axe": 1}, sharpness=1, power=1, axe=("iron_axe", 0)),
    3: dict(chance=0.7, armor={"iron": 6, "diamond": 1}, protection=1,
            swords={"iron_sword": 3, "diamond_sword": 2}, sharpness=1, power=2, axe=("iron_axe", 2)),
    4: dict(chance=0.7, armor={"iron": 4, "diamond": 1}, protection=1,
            swords={"diamond_sword": 3, "diamond_axe": 1}, sharpness=2, power=3, axe=("diamond_axe", 1)),
    5: dict(chance=0.75, armor={"iron": 3, "diamond": 2}, protection=1,
            swords={"diamond_sword": 3, "netherite_sword": 1}, sharpness=3, power=4, axe=("diamond_axe", 3)),
}


# The wither skeletons that the boss calls: they are few, so they keep the heavy armor.
BOSS_GUARD = {**FLOORS[5], "chance": 0.97, "armor": {"diamond": 4, "netherite": 1}, "protection": 3}


def armor_of(f):
    return [pool(1, *[enchanted(f"{material}_{piece}", weight, protection=f["protection"]) for material, weight in f["armor"].items()],
                 chance=f.get("helmet", f["chance"]) if piece == "helmet" else f["chance"]) for piece in ARMOR.values()]


def melee_of(f):
    return pool(1, *[enchanted(n, w, sharpness=f["sharpness"]) for n, w in f["swords"].items()])


def equipment(place="citadel", floors=FLOORS, boss_guard=BOSS_GUARD):
    table(f"equipment/{place}/boss_guard_melee", *armor_of(boss_guard), melee_of(boss_guard), kind="equipment")
    for floor, f in floors.items():
        armor = armor_of(f)
        path = f"equipment/{place}/floor_{floor}"
        table(path + "_melee", *armor, melee_of(f), kind="equipment")
        table(path + "_bow", *armor, pool(1, enchanted("bow", power=f["power"])), kind="equipment")
        table(path + "_axe", pool(1, enchanted(f["axe"][0], sharpness=f["axe"][1])), kind="equipment")
        table(path + "_crossbow", pool(1, enchanted("crossbow", quick_charge=max(0, floor - 2))), kind="equipment")


def mob(kind, weight, floor, health, damage=None, equip=None, speed=None, place="citadel", **extra):
    attributes = {"max_health": health, "follow_range": 32}
    if damage is not None:
        attributes["attack_damage"] = damage
    if speed is not None:
        attributes["movement_speed"] = speed
    data = {"entity": {"id": "minecraft:" + kind,
                       "attributes": [{"id": "minecraft:" + key, "base": float(value)} for key, value in attributes.items()], **extra}}
    if equip:
        data["equipment"] = {"loot_table": f"{MOD}:equipment/{place}/floor_{floor}_{equip}", "slot_drop_chances": 0.03}
    return {"data": data, "weight": weight}


def spawners():
    write_spawners("citadel", {
        "floor_1_melee": [mob("zombie", 4, 1, 24, 3, "melee"), mob("spider", 1, 1, 22, 3)],
        "floor_1_ranged": [mob("skeleton", 1, 1, 22, None, "bow")],
        "floor_2_melee": [mob("husk", 4, 2, 32, 4, "melee"), mob("cave_spider", 1, 2, 22, 3)],
        "floor_2_ranged": [mob("stray", 1, 2, 28, None, "bow"), mob("bogged", 1, 2, 28, None, "bow")],
        "floor_3_melee": [mob("vindicator", 2, 3, 32, 5, "axe"), mob("zombie", 3, 3, 36, 5, "melee", 0.25)],
        "floor_3_ranged": [mob("pillager", 3, 3, 30, None, "crossbow"), mob("witch", 1, 3, 34)],
        "floor_4_melee": [mob("wither_skeleton", 3, 4, 40, 5, "melee"),
                          mob("piglin_brute", 1, 4, 46, 6, "melee", IsImmuneToZombification=True)],
        "floor_4_ranged": [mob("blaze", 2, 4, 30, 7), mob("skeleton", 2, 4, 34, None, "bow")],
        "floor_5_melee": [mob("wither_skeleton", 3, 5, 44, 7, "melee", 0.28), mob("vindicator", 1, 5, 40, 6, "axe", 0.38),
                          mob("husk", 2, 5, 44, 7, "melee", 0.27)],
        "floor_5_ranged": [mob("stray", 3, 5, 36, None, "bow"), mob("evoker", 1, 5, 32)],
    })


def write_spawners(place, mobs):
    # Smaller waves for the side rooms and the terrace: cramped rooms, and there are several of them.
    for floor in range(1, 6):
        ranged = mobs[f"floor_{floor}_ranged"]
        mobs[f"floor_{floor}_guard"] = [*mobs[f"floor_{floor}_melee"], {**ranged[0], "weight": 1}]
    waves = {1: (4, 2), 2: (5, 2), 3: (5, 3), 4: (6, 3), 5: (7, 3)}
    for name, potentials in mobs.items():
        floor = int(name.split("_")[1])
        total, at_once = waves[floor] if not name.endswith("guard") else (3 if floor < 4 else 4, 2)
        config = {
            "spawn_range": 3,
            "total_mobs": float(total),
            "simultaneous_mobs": float(at_once),
            "total_mobs_added_per_player": 1.0 if name.endswith("guard") else 2.0,
            "simultaneous_mobs_added_per_player": 1.0,
            "ticks_between_spawn": 40 if floor < 4 else 30,
            "spawn_potentials": potentials,
            # Without the keys of trial chambers: there are no vaults here.
            "loot_tables_to_eject": [{"data": "minecraft:spawners/trial_chamber/consumables", "weight": 1}],
        }
        write(f"trial_spawner/{place}/{name}", config)
        # Bad Omen makes it worse, but also pays more.
        write(f"trial_spawner/{place}/{name}_ominous", {
            **config, "total_mobs": total * 1.5, "simultaneous_mobs": at_once + 1.0, "ticks_between_spawn": 20,
            "loot_tables_to_eject": [{"data": "minecraft:spawners/ominous/trial_chamber/consumables", "weight": 1}]})


if __name__ == "__main__":
    worldgen()
    chests()
    boss_drops()
    equipment()
    spawners()
