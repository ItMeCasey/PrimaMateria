"""Writes the shipped sifting data: one recipe file per drop (docs/DESIGN.md section 10), the residue recipes, the five mesh tier
files and the crafting recipes of the sieve and the meshes.

The tables below ARE the balance. Change a number here (or in a datapack), rerun, and the files are rewritten. Datapacks and
scripts change the same files at run time; nothing about drops is in Java.

Usage: python scripts/make_sifting_data.py
"""
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
DATA = ROOT / "common/src/main/resources/data/primamateria"
MC = "minecraft:"
PM = "primamateria:"

# Compact builder for per-tier drop definitions: merges consecutive tiers that share (count, chance).
def merge_drops(table):
    """Given [(result, {tier: (count, chance), ...}), ...], return [(result, count, chance, lo, hi), ...]."""
    out = []
    for result, tiers in gated(table):
        cur = None
        for t in range(1, 6):
            val = tiers.get(t)
            if val is None:
                if cur is not None:
                    out.append((result, cur[0], cur[1], cur[2], cur[3]))
                    cur = None
                continue
            count, chance = val
            chance = round(chance, 4)
            if cur is not None and cur[0] == count and cur[1] == chance and cur[3] == t - 1:
                cur[3] = t
            else:
                if cur is not None:
                    out.append((result, cur[0], cur[1], cur[2], cur[3]))
                cur = [count, chance, t, t]
        if cur is not None:
            out.append((result, cur[0], cur[1], cur[2], 0 if cur[3] == 5 else cur[3]))
    return out


def flat(result, count, chance, lo=1, hi=5):
    return (result, {t: (count, chance) for t in range(lo, hi + 1)})


def by_tier(result, vals):
    """vals is list/tuple of 5 entries (or dict tier->(count, chance)); None skips tier."""
    if isinstance(vals, dict):
        return (result, vals)
    return (result, {t: v for t, v in enumerate(vals, 1) if v is not None})


def raw_tag(metal):
    return f"#c:raw_materials/{metal}"


AE2 = "ae2:"
ENDERIO = "enderio:"
BOP = "biomesoplenty:"
ARS = "ars_nouveau:"

BOP_SAPLINGS = [
    "origin_sapling", "flowering_oak_sapling", "snowblossom_sapling", "rainbow_birch_sapling",
    "yellow_autumn_sapling", "orange_autumn_sapling", "maple_sapling", "fir_sapling",
    "redwood_sapling", "mahogany_sapling", "jacaranda_sapling", "palm_sapling",
    "willow_sapling", "dead_sapling", "magic_sapling", "umbran_sapling", "hellbark_sapling",
]
ARS_SAPLINGS = ["blue_archwood_sapling", "red_archwood_sapling", "purple_archwood_sapling", "green_archwood_sapling"]

# The coarsest mesh each metal and gem comes through, whatever the block: cloth 1, copper 2, iron 3, diamond 4, netherite 5.
# Copper is the only metal cloth finds. The rows below hold the chance per mesh; this cuts off the meshes that are too coarse.
GATES = {
    MC + "iron_nugget": 2, PM + "iron_dust": 2, MC + "redstone": 2, MC + "lapis_lazuli": 2, MC + "quartz": 2,
    MC + "gold_nugget": 3, MC + "raw_gold": 3, PM + "gold_dust": 3, MC + "amethyst_shard": 3, MC + "diamond": 3,
    MC + "emerald": 4, MC + "ancient_debris": 4, AE2 + "certus_quartz_crystal": 2, AE2 + "charged_certus_quartz_crystal": 3,
    **{raw_tag(m): 2 for m in ("tin", "aluminum", "zinc", "lead", "nickel")},
    **{raw_tag(m): 3 for m in ("silver", "osmium", "magnesium", "boron", "thorium", "uranium", "lithium", "cobalt")},
    **{raw_tag(m): 4 for m in ("iridium", "platinum")},
}


def gated(table):
    return [(r, {t: v for t, v in tiers.items() if t >= GATES.get(r, 1)}) for r, tiers in table]


# input item -> list of (result, count (n or (min, max)), chance, mesh_min, mesh_max)  ; mesh_max 0 = no limit
SIFTING = {
    "dirt": (MC + "dirt", merge_drops([
        by_tier(PM + "rock_chip", [((2, 6), 0.84), ((2, 6), 0.84), ((3, 7), 0.87), ((3, 7), 0.89), ((2, 5), 0.65)]),
        flat(PM + "plant_fiber", 1, 0.15, 1, 5),
        flat(PM + "copper_dust", 1, 0.05, 1, 5),
        flat(MC + "coal", 1, 0.05, 1, 5),
        flat(MC + "bone_meal", 1, 0.08, 1, 5),
        by_tier(MC + "flint", [(1, 0.25), (1, 0.30), (1, 0.30), ((1, 2), 0.45), ((1, 2), 0.60)]),
        by_tier(MC + "wheat_seeds", [(1, 0.125), (1, 0.15), (1, 0.20), None, None]),
        by_tier(MC + "melon_seeds", [(1, 0.10), (1, 0.12), (1, 0.165), None, None]),
        by_tier(MC + "pumpkin_seeds", [(1, 0.10), (1, 0.12), (1, 0.165), None, None]),
        by_tier(MC + "beetroot_seeds", [(1, 0.10), None, None, None, None]),
        by_tier(MC + "potato", [(1, 0.10), (1, 0.13), (1, 0.175), (1, 0.25), (1, 0.30)]),
        by_tier(MC + "carrot", [(1, 0.10), (1, 0.13), (1, 0.175), (1, 0.25), (1, 0.30)]),
        by_tier(MC + "sugar_cane", [(1, 0.10), (1, 0.15), (1, 0.15), None, None]),
        by_tier(MC + "poisonous_potato", [(1, 0.05), (1, 0.03), None, None, None]),
        by_tier(MC + "bamboo", [(1, 0.04), (1, 0.04), (1, 0.06), (1, 0.06), (1, 0.06)]),
        by_tier(MC + "pink_petals", [None, (1, 0.03), None, None, None]),
        by_tier(MC + "sweet_berries", [None, (1, 0.05), None, None, None]),
        by_tier(MC + "iron_nugget", [None, None, (1, 0.05), None, None]),
        by_tier(MC + "gold_nugget", [None, None, (1, 0.05), None, None]),
        by_tier(MC + "golden_carrot", [None, None, (1, 0.02), None, (1, 0.01)]),
        by_tier(MC + "golden_apple", [None, None, None, None, (1, 0.0025)]),
        flat(MC + "oak_sapling", 1, 0.03, 1, 5),
        flat(MC + "birch_sapling", 1, 0.03, 1, 5),
        flat(MC + "spruce_sapling", 1, 0.03, 1, 5),
        by_tier(ARS + "sourceberry_bush", [None, (1, 0.03), None, None, None]),
    ])),
    "gravel": (MC + "gravel", merge_drops([
        by_tier(PM + "rock_chip", [((1, 3), 0.80), ((1, 3), 0.90), ((1, 3), 0.90), ((2, 4), 0.92), ((2, 5), 0.94)]),
        by_tier(MC + "flint", [(1, 0.20), (1, 0.25), (1, 0.15), (1, 0.05), None]),
        by_tier(MC + "coal", [(1, 0.10), (1, 0.125), (1, 0.15), (1, 0.06), (1, 0.06)]),
        by_tier(MC + "lapis_lazuli", [(1, 0.03), (1, 0.05), (1, 0.08), (1, 0.11), (1, 0.11)]),
        by_tier(PM + "copper_dust", [(1, 0.08), (1, 0.10), (1, 0.12), (1, 0.07), (1, 0.10)]),
        by_tier(PM + "iron_dust", [(1, 0.10), (1, 0.12), (1, 0.14), (1, 0.15), (1, 0.17)]),
        by_tier(PM + "gold_dust", [(1, 0.03), (1, 0.04), (1, 0.06), (1, 0.08), (1, 0.09)]),
        by_tier(MC + "diamond", [(1, 0.02), (1, 0.03), (1, 0.05), (1, 0.08), (1, 0.10)]),
        by_tier(MC + "emerald", [(1, 0.01), (1, 0.015), (1, 0.04), (1, 0.07), (1, 0.09)]),
        by_tier(MC + "amethyst_shard", [(1, 0.01), (1, 0.015), (1, 0.04), (1, 0.06), (1, 0.08)]),
        by_tier(MC + "pointed_dripstone", [None, (1, 0.15), None, None, None]),
        by_tier(MC + "gold_nugget", [None, None, None, None, (1, 0.04)]),
        by_tier(MC + "raw_gold", [None, None, None, None, (1, 0.01)]),
        by_tier(raw_tag("aluminum"), [(1, 0.04), (1, 0.05), (1, 0.06), (1, 0.08), (1, 0.09)]),
        by_tier(raw_tag("silver"), [(1, 0.04), (1, 0.05), (1, 0.055), (1, 0.08), (1, 0.11)]),
        by_tier(raw_tag("lead"), [(1, 0.04), (1, 0.05), (1, 0.06), (1, 0.09), (1, 0.11)]),
        by_tier(raw_tag("osmium"), [(1, 0.03), (1, 0.04), (1, 0.045), (1, 0.07), (1, 0.09)]),
        by_tier(raw_tag("nickel"), [(1, 0.04), (1, 0.055), (1, 0.07), (1, 0.09), (1, 0.10)]),
        by_tier(raw_tag("tin"), [(1, 0.06), (1, 0.07), (1, 0.09), (1, 0.11), (1, 0.12)]),
        by_tier(raw_tag("zinc"), [(1, 0.035), (1, 0.04), (1, 0.06), (1, 0.08), (1, 0.08)]),
        by_tier(raw_tag("iridium"), [(1, 0.03), (1, 0.03), (1, 0.04), (1, 0.05), (1, 0.055)]),
        by_tier(raw_tag("magnesium"), [(1, 0.07), (1, 0.075), (1, 0.08), (1, 0.105), (1, 0.12)]),
        by_tier(raw_tag("thorium"), [(1, 0.05), (1, 0.055), (1, 0.06), (1, 0.07), (1, 0.075)]),
        by_tier(raw_tag("boron"), [(1, 0.03), (1, 0.0325), (1, 0.04), (1, 0.06), (1, 0.065)]),
    ])),
    "sand": (MC + "sand", merge_drops([
        by_tier(MC + "cactus", [(1, 0.13), None, (1, 0.13), (1, 0.10), (1, 0.15)]),
        by_tier(MC + "flint", [(1, 0.20), ((1, 2), 0.26), (1, 0.23), (1, 0.23), ((1, 2), 0.30)]),
        by_tier(MC + "dead_bush", [(1, 0.08), (1, 0.03), (1, 0.08), (1, 0.06), None]),
        by_tier(MC + "gold_nugget", [(1, 0.13), (1, 0.16), (1, 0.18), (1, 0.22), (1, 0.23)]),
        by_tier(MC + "iron_nugget", [(1, 0.13), (1, 0.16), (1, 0.18), (1, 0.22), (1, 0.23)]),
        by_tier(MC + "kelp", [(1, 0.10), None, (1, 0.07), (1, 0.05), (1, 0.10)]),
        by_tier(MC + "sea_pickle", [(1, 0.05), None, (1, 0.03), (1, 0.03), (1, 0.07)]),
        by_tier(MC + "prismarine_shard", [None, None, (1, 0.06), (1, 0.09), (1, 0.12)]),
        by_tier(MC + "prismarine_crystals", [None, None, (1, 0.06), (1, 0.09), (1, 0.12)]),
        by_tier(MC + "raw_gold", [None, None, None, (1, 0.04), None]),
        flat(PM + "copper_dust", 1, 0.08, 1, 5),
        flat(PM + "salt_dust", 1, 0.12, 2, 5),
        flat(PM + "iron_dust", 1, 0.07, 2, 5),
        flat(PM + "gold_dust", 1, 0.08, 3, 5),
        flat(PM + "quartz_seed", 1, 0.06, 3, 5),
        by_tier(AE2 + "certus_quartz_crystal", [(1, 0.03), (1, 0.04), (1, 0.06), (1, 0.09), (1, 0.095)]),
        by_tier(AE2 + "charged_certus_quartz_crystal", [(1, 0.005), (1, 0.005), (1, 0.0125), (1, 0.02), (1, 0.035)]),
    ])),
    "red_sand": (MC + "red_sand", merge_drops([
        by_tier(MC + "cactus", [(1, 0.12), (1, 0.12), (1, 0.12), (1, 0.10), (1, 0.12)]),
        by_tier(MC + "dead_bush", [(1, 0.07), (1, 0.07), (1, 0.07), (1, 0.03), None]),
        by_tier(MC + "gold_nugget", [(1, 0.09), (1, 0.12), (1, 0.19), (1, 0.14), (1, 0.15)]),
        by_tier(MC + "redstone", [(1, 0.08), (1, 0.09), (1, 0.11), (1, 0.14), (1, 0.17)]),
        by_tier(MC + "raw_gold", [(1, 0.03), (1, 0.04), (1, 0.06), (1, 0.08), (1, 0.10)]),
    ])),
    "stone_meal": (PM + "stone_meal", merge_drops([
        by_tier(MC + "gunpowder", [(1, 0.10), (1, 0.11), (1, 0.13), (1, 0.14), (1, 0.14)]),
        by_tier(MC + "bone_meal", [(1, 0.10), (1, 0.11), (1, 0.12), (1, 0.10), (1, 0.13)]),
        by_tier(MC + "redstone", [(1, 0.06), (1, 0.09), (1, 0.10), (1, 0.12), (1, 0.14)]),
        by_tier(MC + "glowstone_dust", [(1, 0.04), (1, 0.07), (1, 0.09), (1, 0.11), (1, 0.15)]),
        by_tier(MC + "blaze_powder", [(1, 0.03), (1, 0.04), (1, 0.05), (1, 0.06), (1, 0.10)]),
        by_tier(MC + "iron_nugget", [None, None, (1, 0.06), None, (1, 0.08)]),
        by_tier(MC + "gold_nugget", [None, None, ((1, 2), 0.18), (1, 0.08), (1, 0.08)]),
        by_tier(MC + "raw_gold", [None, None, (1, 0.02), None, None]),
        flat(PM + "copper_dust", 1, 0.10, 1, 5),
        flat(PM + "salt_dust", 1, 0.14, 2, 5),
        flat(PM + "iron_dust", 1, 0.09, 2, 5),
        flat(PM + "gold_dust", 1, 0.09, 3, 5),
        flat(PM + "quartz_seed", 1, 0.08, 3, 5),
        flat(PM + "lapis_seed", 1, 0.05, 3, 5),
        flat(PM + "amethyst_seed", 1, 0.05, 3, 5),
        flat(MC + "lapis_lazuli", (1, 2), 0.06, 4, 5),
        by_tier(PM + "diamond_seed", [None, None, (1, 0.02), (1, 0.04), (1, 0.04)]),
        flat(PM + "emerald_seed", 1, 0.02, 4, 5),
        by_tier(ENDERIO + "grains_of_infinity", [(1, 0.06), (1, 0.07), (1, 0.09), (1, 0.12), (1, 0.135)]),
        by_tier(AE2 + "sky_dust", [(1, 0.06), (1, 0.07), (1, 0.075), (1, 0.10), (1, 0.11)]),
        by_tier(AE2 + "certus_quartz_dust", [(1, 0.06), (1, 0.07), (1, 0.075), (1, 0.10), (1, 0.11)]),
    ])),
    "cobbled_deepslate": (MC + "cobbled_deepslate", merge_drops([
        by_tier(PM + "rock_chip", [((1, 4), 0.80), ((1, 4), 0.80), ((1, 4), 0.90), ((1, 4), 0.92), ((2, 4), 0.93)]),
        by_tier(PM + "copper_dust", [(1, 0.12), (1, 0.11), (1, 0.10), (1, 0.09), (1, 0.10)]),
        by_tier(PM + "iron_dust", [(1, 0.12), (1, 0.13), (1, 0.15), (1, 0.18), (1, 0.20)]),
        by_tier(PM + "gold_dust", [(1, 0.08), (1, 0.08), (1, 0.09), (1, 0.13), (1, 0.15)]),
        by_tier(MC + "amethyst_shard", [(1, 0.05), (1, 0.06), (1, 0.06), (1, 0.07), (1, 0.10)]),
        by_tier(MC + "diamond", [(1, 0.04), (1, 0.05), (1, 0.06), (1, 0.08), (1, 0.10)]),
        by_tier(MC + "lapis_lazuli", [(1, 0.04), (1, 0.05), (1, 0.08), (1, 0.12), (1, 0.14)]),
        by_tier(MC + "emerald", [(1, 0.03), (1, 0.04), (1, 0.05), (1, 0.08), (1, 0.10)]),
        by_tier(MC + "raw_gold", [None, None, None, (1, 0.05), None]),
        by_tier(MC + "gold_nugget", [None, None, None, ((1, 3), 0.15), None]),
        by_tier(raw_tag("silver"), [(1, 0.05), (1, 0.08), (1, 0.10), (1, 0.11), (1, 0.12)]),
        by_tier(raw_tag("lead"), [(1, 0.05), (1, 0.08), (1, 0.10), (1, 0.11), (1, 0.12)]),
        by_tier(raw_tag("osmium"), [(1, 0.06), (1, 0.08), (1, 0.10), (1, 0.12), (1, 0.14)]),
        by_tier(raw_tag("nickel"), [(1, 0.04), (1, 0.06), (1, 0.09), (1, 0.11), (1, 0.15)]),
        by_tier(raw_tag("tin"), [(1, 0.05), (1, 0.07), (1, 0.11), (1, 0.13), (1, 0.16)]),
        by_tier(raw_tag("iridium"), [(1, 0.04), (1, 0.05), (1, 0.06), (1, 0.065), (1, 0.065)]),
        by_tier(raw_tag("platinum"), [(1, 0.03), (1, 0.05), (1, 0.065), (1, 0.075), (1, 0.09)]),
        by_tier(raw_tag("uranium"), [(1, 0.04), (1, 0.06), (1, 0.08), (1, 0.10), (1, 0.12)]),
        by_tier(raw_tag("magnesium"), [(1, 0.09), (1, 0.10), (1, 0.11), (1, 0.12), (1, 0.14)]),
        by_tier(raw_tag("thorium"), [(1, 0.06), (1, 0.065), (1, 0.075), (1, 0.095), (1, 0.11)]),
        by_tier(raw_tag("boron"), [(1, 0.05), (1, 0.06), (1, 0.06), (1, 0.08), (1, 0.09)]),
        by_tier(raw_tag("lithium"), [(1, 0.045), (1, 0.05), (1, 0.06), (1, 0.08), (1, 0.085)]),
    ])),
    "blackstone": (MC + "blackstone", merge_drops([
        by_tier(PM + "rock_chip", [((1, 4), 0.85), ((1, 4), 0.90), ((2, 5), 0.93), ((2, 5), 0.94), ((2, 5), 0.95)]),
        by_tier(MC + "ancient_debris", [(1, 0.02), (1, 0.03), (1, 0.04), (1, 0.06), (1, 0.10)]),
        by_tier(MC + "gold_nugget", [((1, 2), 0.50), ((1, 2), 0.55), ((1, 3), 0.50), ((1, 3), 0.55), ((1, 4), 0.55)]),
        by_tier(MC + "magma_cream", [(1, 0.08), (1, 0.09), (1, 0.09), (1, 0.11), (1, 0.12)]),
        by_tier(MC + "gunpowder", [(1, 0.07), (1, 0.09), (1, 0.09), (1, 0.11), (1, 0.11)]),
        by_tier(MC + "black_dye", [(1, 0.07), (1, 0.08), (1, 0.08), None, None]),
    ])),
    "scoria": (PM + "scoria", merge_drops([
        by_tier(PM + "rock_chip", [((1, 3), 0.60), ((1, 4), 0.75), ((1, 4), 0.85), ((1, 4), 0.85), ((2, 5), 0.90)]),
        by_tier(MC + "blaze_powder", [(1, 0.08), (1, 0.09), (1, 0.10), (1, 0.14), (1, 0.15)]),
        by_tier(MC + "quartz", [(1, 0.08), (1, 0.09), (1, 0.11), (1, 0.13), (1, 0.15)]),
        by_tier(MC + "magma_cream", [(1, 0.05), (1, 0.06), (1, 0.07), (1, 0.10), (1, 0.10)]),
        by_tier(MC + "gunpowder", [(1, 0.08), (1, 0.09), (1, 0.10), (1, 0.13), (1, 0.13)]),
        by_tier(MC + "gold_nugget", [(1, 0.07), (1, 0.08), (1, 0.10), (1, 0.12), (1, 0.12)]),
        by_tier(MC + "raw_gold", [None, None, None, (1, 0.03), None]),
        flat(MC + "glowstone_dust", 1, 0.10, 2, 5),
        flat(PM + "gold_dust", 1, 0.10, 3, 5),
        flat(MC + "nether_wart", 1, 0.04, 3, 5),
        by_tier(MC + "netherite_scrap", [None, None, None, (1, 0.01), (1, 0.025)]),
        by_tier(raw_tag("cobalt"), [(1, 0.04), (1, 0.05), (1, 0.065), (1, 0.09), (1, 0.11)]),
    ])),
    "soul_sand": (MC + "soul_sand", merge_drops([
        by_tier(MC + "quartz", [(1, 0.12), (1, 0.14), (1, 0.15), (1, 0.19), (1, 0.21)]),
        by_tier(MC + "gunpowder", [(1, 0.07), (1, 0.08), (1, 0.07), (1, 0.11), (1, 0.14)]),
        by_tier(MC + "bone", [(1, 0.08), (1, 0.10), (1, 0.08), (1, 0.11), None]),
        by_tier(MC + "ghast_tear", [(1, 0.06), (1, 0.07), (1, 0.06), (1, 0.09), (1, 0.11)]),
        by_tier(MC + "glowstone_dust", [(1, 0.06), (1, 0.07), (1, 0.06), (1, 0.11), (1, 0.13)]),
        by_tier(MC + "nether_wart", [(1, 0.06), (1, 0.06), (1, 0.05), (1, 0.10), (1, 0.12)]),
        by_tier(MC + "gold_nugget", [None, None, (1, 0.15), None, None]),
        flat(MC + "rotten_flesh", 1, 0.12, 2, 5),
        flat(MC + "string", 1, 0.12, 2, 5),
        flat(MC + "spider_eye", 1, 0.06, 2, 5),
        flat(MC + "slime_ball", 1, 0.05, 3, 5),
        flat(MC + "wither_skeleton_skull", 1, 0.003, 5, 5),
    ])),
    "pale_sand": (PM + "pale_sand", merge_drops([
        by_tier(MC + "ender_pearl", [(1, 0.07), (1, 0.08), (1, 0.10), (1, 0.15), (1, 0.17)]),
        by_tier(MC + "chorus_fruit", [(1, 0.09), (1, 0.11), (1, 0.13), (1, 0.10), (1, 0.10)]),
        by_tier(MC + "chorus_flower", [(1, 0.04), (1, 0.06), (1, 0.07), (1, 0.04), (1, 0.04)]),
        by_tier(MC + "ender_eye", [(1, 0.02), (1, 0.03), (1, 0.04), (1, 0.09), (1, 0.09)]),
        by_tier(MC + "echo_shard", [None, None, None, None, (1, 0.03)]),
        by_tier(MC + "sculk_shrieker", [None, None, None, None, (1, 0.01)]),
        flat(PM + "emerald_seed", 1, 0.04, 4, 5),
        flat(MC + "shulker_shell", 1, 0.015, 5, 5),
    ])),
    "moss_block": (MC + "moss_block", merge_drops([
        flat(MC + "oak_sapling", 1, 0.13, 1, 5),
        flat(MC + "spruce_sapling", 1, 0.11, 1, 5),
        flat(MC + "birch_sapling", 1, 0.11, 1, 5),
        flat(MC + "acacia_sapling", 1, 0.11, 1, 5),
        flat(MC + "dark_oak_sapling", 1, 0.11, 1, 5),
        flat(MC + "jungle_sapling", 1, 0.11, 1, 5),
        flat(MC + "cherry_sapling", 1, 0.11, 1, 5),
        flat(MC + "mangrove_propagule", 1, 0.11, 1, 5),
        by_tier(MC + "azalea", [(1, 0.08 + j * 0.01) for j in range(5)]),
        by_tier(MC + "glow_berries", [(1, 0.04 + j * 0.075) for j in range(5)]),
        by_tier(MC + "small_dripleaf", [(1, 0.07 + j * 0.025) for j in range(5)]),
        by_tier(MC + "big_dripleaf", [(1, 0.05 + j * 0.02) for j in range(5)]),
        by_tier(MC + "spore_blossom", [(1, 0.03 + j * 0.015) for j in range(5)]),
        by_tier(MC + "sweet_berries", [None, (1, 0.03), None, None, None]),
        by_tier(MC + "flowering_azalea", [None, (1, 0.03), None, None, None]),
        by_tier(MC + "glow_lichen", [None, (1, 0.04), None, None, None]),
        by_tier(MC + "lily_pad", [None, (1, 0.04), None, None, None]),
        *[flat(BOP + s, 1, 0.04, 1, 5) for s in BOP_SAPLINGS],
        *[flat(ARS + s, 1, 0.005, 1, 5) for s in ARS_SAPLINGS],
        flat(ARS + "sourceberry_bush", 1, 0.01, 1, 5),
    ])),
}

# input item -> list of (result, chance)
RESIDUE = {
    "gravel": ("minecraft:gravel", [(MC + "sand", 0.15)]),
    "sand": ("minecraft:sand", [(PM + "stone_meal", 0.15)]),
}

# id: (tier, speed, texture slot)
MESHES = {
    "cloth_mesh": (1, 1.0, 1),
    "copper_mesh": (2, 1.0, 2),
    "iron_mesh": (3, 1.25, 3),
    "diamond_mesh": (4, 1.5, 4),
    "netherite_mesh": (5, 2.0, 5),
}


def write(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8", newline="\n")


def conditions(result):
    """Load conditions, in each loader's form, for a result that belongs to another mod."""
    mod = result.lstrip("#").split(":")[0]
    if result.startswith("#") or mod in ("minecraft", "primamateria"):
        return {}
    return {"neoforge:conditions": [{"type": "neoforge:mod_loaded", "modid": mod}],
            "forge:condition": {"type": "forge:mod_loaded", "modid": mod},
            "fabric:load_conditions": [{"condition": "fabric:all_mods_loaded", "values": [mod]}]}


def count_field(count):
    return count if isinstance(count, int) else list(count)


def main():
    for sub in ("recipe/sifting", "recipe/sifting_residue", "primamateria/mesh"):
        for old in (DATA / sub).rglob("*.json"):
            if not old.name.startswith("compat_"):  # those are made by hand
                old.unlink()
    n = 0
    for name, (item, drops) in SIFTING.items():
        for result, count, chance, lo, hi in drops:
            short = result.split(":")[1]
            # the number is the coarsest mesh, so a datapack's override keeps meaning the same drop
            file = f"{short}_{lo}" if lo > 1 else short
            body = {**conditions(result), "type": PM + "sifting", "input": item, "result": result, "chance": chance}
            if count != 1:
                body["count"] = count_field(count)
            if lo != 1:
                body["mesh_min"] = lo
            if hi:
                body["mesh_max"] = hi
            write(DATA / "recipe/sifting" / name / f"{file}.json", body)
            n += 1
    for name, (item, results) in RESIDUE.items():
        for result, chance in results:
            write(DATA / "recipe/sifting_residue" / name / f"{result.split(':')[1]}.json",
                  {"type": PM + "sifting_residue", "input": item, "result": result, "chance": chance})
            n += 1
    for mesh, (tier, speed, slot) in MESHES.items():
        write(DATA / "primamateria/mesh" / f"{mesh}.json",
              {"item": PM + mesh, "tier": tier, "speed": speed, "texture": PM + "block/mesh_" + mesh.replace("_mesh", ""), "slot": slot})
        n += 1

    def shaped(name, pattern, key, result, category="misc"):
        write(DATA / "recipe" / f"{name}.json", {"type": MC + "crafting_shaped", "category": category, "pattern": pattern, "key": key,
                                                  "result": {"id": result, "count": 1}})

    shaped("sieve", ["P.P", "PSP", "S.S"], {"P": MC + "oak_planks", "S": MC + "stick"}, PM + "sieve")
    # the pattern uses a space for an empty slot
    for name in ("sieve",):
        path = DATA / "recipe" / f"{name}.json"
        text = path.read_text(encoding="utf-8").replace('"P.P"', '"P P"').replace('"S.S"', '"S S"')
        path.write_text(text, encoding="utf-8", newline="\n")
    mesh_ingredients = {"cloth_mesh": PM + "plant_fiber", "copper_mesh": MC + "copper_ingot", "iron_mesh": MC + "iron_ingot",
                        "diamond_mesh": MC + "diamond"}
    for mesh, material in mesh_ingredients.items():
        shaped(mesh, ["SMS", "MMM", "SMS"], {"S": MC + "stick", "M": material}, PM + mesh)
    write(DATA / "recipe/netherite_mesh.json", {"type": MC + "crafting_shapeless", "category": "misc",
                                                "ingredients": [PM + "diamond_mesh", MC + "netherite_ingot"],
                                                "result": {"id": PM + "netherite_mesh", "count": 1}})
    print(f"sifting data: {n} files, plus the sieve and mesh crafting recipes")


if __name__ == "__main__":
    main()
