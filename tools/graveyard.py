from pathlib import Path
import json, random
from nbtlib import File, Compound, List, Int, Byte, String

root = Path('src/main/resources')
data = root / 'data/lastrites'

def write(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2, ensure_ascii=False) + '\n', encoding='utf8')

def save(name, obj):
    write(data / (name + '.json'), obj)

# ---------------------------------------------------------------------------
# 1. Worldgen: Eerie Graveyard + Mourning Hall (灵堂) + natural Jiangshi spawns
# ---------------------------------------------------------------------------
graveyard_spawns = {
    'monster': {
        'bounding_box': 'full',
        'spawns': [
            {'type': 'lastrites:jiangshi', 'weight': 85, 'minCount': 1, 'maxCount': 3}
        ]
    }
}
hall_spawns = {
    'monster': {
        'bounding_box': 'full',
        'spawns': [
            {'type': 'lastrites:jiangshi', 'weight': 55, 'minCount': 1, 'maxCount': 2}
        ]
    }
}

save('worldgen/structure/graveyard', dict(
    type='lastrites:ritual_site',
    biomes='#lastrites:graveyard',
    step='surface_structures',
    spawn_overrides=graveyard_spawns,
    terrain_adaptation='beard_thin',
    start_pool='lastrites:graveyard',
    sink_depth=4,
    max_slope=5,
))
save('tags/worldgen/biome/graveyard', dict(values=['minecraft:' + s for s in [
    'plains', 'sunflower_plains', 'meadow', 'savanna', 'snowy_plains',
    'forest', 'dark_forest', 'taiga', 'old_growth_spruce_taiga', 'swamp'
]]))
# One weighted choice per region, plus automatic exclusion of villages & all other surface structures.
save('worldgen/structure_set/ritual_sites', dict(
    structures=[dict(structure='lastrites:' + name, weight=weight) for name, weight in
                [('graveyard', 5), ('mourning_hall', 3), ('mortuary', 2)]],
    placement=dict(type='lastrites:ritual_spread', spacing=16, separation=9, salt=7846259,
                   other_surface_buffer=4,
                   exclusion_zone=dict(other_set='minecraft:villages', chunk_count=10),
                   extra_exclusions=[
                       dict(other_set='minecraft:woodland_mansions', chunk_count=8),
                       dict(other_set='minecraft:pillager_outposts', chunk_count=4),
                       dict(other_set='minecraft:ruined_portals', chunk_count=4),
                       dict(other_set='minecraft:swamp_huts', chunk_count=4),
                       dict(other_set='minecraft:igloos', chunk_count=4),
                       dict(other_set='minecraft:trail_ruins', chunk_count=4),
                       dict(other_set='minecraft:desert_pyramids', chunk_count=4),
                       dict(other_set='minecraft:jungle_temples', chunk_count=4),
                   ]),
))
save('worldgen/template_pool/graveyard', dict(
    name='lastrites:graveyard',
    fallback='minecraft:empty',
    elements=[dict(weight=1, element=dict(
        element_type='minecraft:single_pool_element',
        location='lastrites:graveyard',
        processors='minecraft:empty',
        projection='rigid',
    ))],
))

save('worldgen/structure/mourning_hall', dict(
    type='lastrites:ritual_site',
    biomes='#lastrites:mourning_hall',
    step='surface_structures',
    spawn_overrides=hall_spawns,
    terrain_adaptation='beard_thin',
    start_pool='lastrites:mourning_hall',
    sink_depth=4,
    max_slope=5,
))
save('tags/worldgen/biome/mourning_hall', dict(values=['minecraft:' + s for s in [
    'plains', 'sunflower_plains', 'meadow', 'forest', 'birch_forest',
    'dark_forest', 'taiga', 'savanna', 'snowy_plains'
]]))
save('worldgen/template_pool/mourning_hall', dict(
    name='lastrites:mourning_hall',
    fallback='minecraft:empty',
    elements=[dict(weight=1, element=dict(
        element_type='minecraft:single_pool_element',
        location='lastrites:mourning_hall',
        processors='minecraft:empty',
        projection='rigid',
    ))],
))

# Wild natural Jiangshi spawns across normal Overworld & cave biomes (excluding mushroom_fields & deep_dark)
save('tags/worldgen/biome/jiangshi_wild', dict(values=['minecraft:' + s for s in [
    'plains', 'sunflower_plains', 'snowy_plains', 'meadow',
    'forest', 'flower_forest', 'birch_forest', 'old_growth_birch_forest', 'dark_forest', 'cherry_grove',
    'taiga', 'old_growth_pine_taiga', 'old_growth_spruce_taiga', 'snowy_taiga',
    'savanna', 'savanna_plateau', 'windswept_savanna',
    'swamp', 'mangrove_swamp', 'jungle', 'sparse_jungle', 'bamboo_jungle',
    'desert', 'badlands', 'eroded_badlands', 'wooded_badlands',
    'windswept_hills', 'windswept_gravelly_hills', 'windswept_forest',
    'grove', 'snowy_slopes', 'jagged_peaks', 'frozen_peaks', 'stony_peaks',
    'river', 'frozen_river', 'beach', 'snowy_beach', 'stony_shore',
    'dripstone_caves', 'lush_caves',
]]))
save('neoforge/biome_modifier/jiangshi_spawns', dict(
    type='neoforge:add_spawns',
    biomes='#lastrites:jiangshi_wild',
    spawners=dict(type='lastrites:jiangshi', weight=12, minCount=1, maxCount=2),
))

# Optional Curios API & Accessories slot tags + Curios player slots for all 5 ceremonial outfits
outfits = ['official', 'taoist', 'mourning', 'hemp', 'burial']
helmets = [f'lastrites:{o}_helmet' for o in outfits]
chests = [f'lastrites:{o}_chestplate' for o in outfits]
legs = [f'lastrites:{o}_leggings' for o in outfits]
boots = [f'lastrites:{o}_boots' for o in outfits]

for slot_name, values in [('head', helmets), ('body', chests), ('belt', legs), ('feet', boots)]:
    write(root / f'data/curios/tags/item/{slot_name}.json', dict(replace=False, values=values))
save('curios/slots/feet', dict(size=1, order=220))
save('curios/entities/lastrites', dict(entities=['minecraft:player'], slots=['head', 'body', 'belt', 'feet']))

for slot_name, values in [('hat', helmets), ('cape', chests), ('belt', legs), ('shoes', boots)]:
    write(root / f'data/accessories/tags/item/{slot_name}.json', dict(replace=False, values=values))

# ---------------------------------------------------------------------------
# 2. Loot tables: graveyard (entrance), graveyard_crypt (under-coffin), mourning_hall (under-coffin)
# ---------------------------------------------------------------------------
def single_pool(name, mod='lastrites'):
    return dict(rolls=1, entries=[dict(type='minecraft:item', name=f'{mod}:{name}')])

def count_fn(lo, hi):
    return [dict(function='minecraft:set_count', count=dict(type='minecraft:uniform', min=lo, max=hi))]

def entry(name, weight=1, lo=1, hi=1, mod='lastrites'):
    e = dict(type='minecraft:item', name=f'{mod}:{name}', weight=weight)
    if lo != 1 or hi != 1:
        e['functions'] = count_fn(lo, hi)
    return e

save('loot_table/chests/graveyard', dict(
    type='minecraft:chest',
    pools=[
        single_pool('sword'),
        single_pool('talisman'),
        single_pool('joss'),
        single_pool('paper'),
        dict(rolls=dict(type='minecraft:uniform', min=2, max=4), entries=[
            entry('incense', 4, 1, 3),
            entry('rice', 4, 2, 5),
            entry('cinnabar', 3, 1, 3),
            entry('nail', 3, 1, 3),
            entry('banknote', 3, 2, 4),
            entry('blood', 2, 1, 2),
            entry('compass', 2, 1, 1),
            entry('candle', 3, 2, 4),
        ]),
    ],
))

disc_pool = lambda chance=None: dict(
    rolls=1,
    **({'conditions': [dict(condition='minecraft:random_chance', chance=chance)]} if chance else {}),
    entries=[entry(f'music_disc_{k}', 1) for k in ('dirge_first', 'dirge_second', 'funeral_march', 'great_compassion')],
)

save('loot_table/chests/graveyard_crypt', dict(
    type='minecraft:chest',
    pools=[
        dict(rolls=dict(type='minecraft:uniform', min=1, max=2), entries=[
            entry('ingot', 4, 1, 2),
            entry('blood', 3, 1, 2),
            entry('nail', 3, 2, 4),
            entry('cinnabar', 3, 2, 4),
            entry('talisman', 3, 2, 3),
        ]),
        dict(rolls=dict(type='minecraft:uniform', min=1, max=2), entries=[
            entry('bell', 3),
            entry('mirror', 2),
            entry('ink_box', 2),
            entry('banner', 2),
            entry('compass', 3),
            entry('wooden_fish', 3),
            entry('official_helmet', 2),
            entry('official_chestplate', 2),
            entry('burial_chestplate', 2),
        ]),
        dict(rolls=dict(type='minecraft:uniform', min=2, max=4), entries=[
            entry('emerald', 4, 2, 6, mod='minecraft'),
            entry('gold_ingot', 4, 2, 5, mod='minecraft'),
            entry('bone', 3, 3, 8, mod='minecraft'),
            entry('joss', 3, 3, 6),
        ]),
        disc_pool(0.65),
    ],
))

save('loot_table/chests/mourning_hall', dict(
    type='minecraft:chest',
    pools=[
        dict(rolls=dict(type='minecraft:uniform', min=2, max=3), entries=[
            entry('talisman', 4, 2, 4),
            entry('incense', 4, 2, 5),
            entry('joss', 4, 3, 6),
            entry('banknote', 4, 3, 6),
            entry('ingot', 3, 1, 2),
            entry('cinnabar', 3, 2, 4),
            entry('rice', 3, 2, 5),
            entry('nail', 3, 2, 4),
        ]),
        dict(rolls=dict(type='minecraft:uniform', min=1, max=2), entries=[
            entry('suona', 3),
            entry('bell', 3),
            entry('gong', 3),
            entry('cymbals', 3),
            entry('drum', 3),
            entry('wooden_fish', 3),
            entry('staff', 3),
            entry('mirror', 2),
            entry('ink_box', 2),
            entry('banner', 2),
            entry('compass', 3),
            entry('sword', 2),
        ]),
        dict(rolls=dict(type='minecraft:uniform', min=1, max=2), entries=[
            entry('taoist_helmet', 2),
            entry('taoist_chestplate', 2),
            entry('taoist_leggings', 2),
            entry('taoist_boots', 2),
            entry('mourning_helmet', 2),
            entry('mourning_chestplate', 2),
            entry('hemp_chestplate', 2),
            entry('emerald', 4, 3, 7, mod='minecraft'),
            entry('gold_ingot', 4, 2, 6, mod='minecraft'),
        ]),
        disc_pool(0.65),
    ],
))

save('loot_table/entities/jiangshi', dict(
    type='minecraft:entity',
    pools=[dict(single_pool('ingot'), conditions=[dict(condition='minecraft:killed_by_player')])],
))

# ---------------------------------------------------------------------------
# 3. Survival recipes (core props, instruments, and essential funeral blocks)
# ---------------------------------------------------------------------------
def shapeless(out_id, ingredients, count=1):
    res = dict(id='lastrites:' + out_id)
    if count > 1:
        res['count'] = count
    save('recipe/' + out_id, dict(
        type='minecraft:crafting_shapeless',
        ingredients=[dict(item=x if ':' in x else 'minecraft:' + x) for x in ingredients],
        result=res,
    ))

def shaped(out_id, pattern, key, count=1):
    res = dict(id='lastrites:' + out_id)
    if count > 1:
        res['count'] = count
    k = {}
    for ch, val in key.items():
        if val.startswith('#'):
            k[ch] = dict(tag=val[1:])
        else:
            k[ch] = dict(item=val if ':' in val else 'minecraft:' + val)
    save('recipe/' + out_id, dict(
        type='minecraft:crafting_shaped',
        pattern=pattern,
        key=k,
        result=res,
    ))

shapeless('sword', ['wooden_sword', 'redstone'])
shapeless('talisman', ['paper', 'redstone', 'yellow_dye'])
shapeless('paper', ['paper', 'yellow_dye'], count=4)
shapeless('joss', ['paper', 'gold_nugget'], count=4)
shapeless('banknote', ['paper', 'emerald'], count=4)
shapeless('cinnabar', ['redstone', 'red_dye', 'blaze_powder'], count=3)
shapeless('rice', ['wheat', 'sugar'], count=4)
shapeless('blood', ['glass_bottle', 'redstone', 'rotten_flesh'])
shapeless('incense', ['stick', 'charcoal', 'paper'], count=4)
shapeless('nail', ['iron_ingot', 'iron_nugget'], count=4)
shaped('compass', [' G ', 'GCG', ' G '], {'G': 'gold_ingot', 'C': 'compass'})
shaped('mirror', [' G ', 'GMG', ' G '], {'G': 'gold_ingot', 'M': 'glass_pane'})
shaped('ink_box', [' W ', 'RSR', ' W '], {'W': '#minecraft:planks', 'R': 'lastrites:cinnabar', 'S': 'string'})
shaped('bell', [' G ', 'GIG', ' S '], {'G': 'gold_ingot', 'I': 'iron_nugget', 'S': 'stick'})
shaped('wooden_fish', [' W ', 'WSW', ' W '], {'W': '#minecraft:planks', 'S': 'stick'})
shaped('suona', ['  G', ' W ', 'C  '], {'G': 'gold_ingot', 'W': 'stick', 'C': 'copper_ingot'})
shaped('gong', ['GGG', 'G G', ' S '], {'G': 'gold_ingot', 'S': 'stick'})
shaped('cymbals', [' G ', 'G G', ' G '], {'G': 'gold_nugget'})
shaped('drum', ['LLL', 'W W', 'WWW'], {'L': 'leather', 'W': '#minecraft:planks'})
shaped('banner', [' P ', 'PSP', ' S '], {'P': 'white_wool', 'S': 'stick'})
shaped('staff', [' P', 'S ', 'S '], {'P': 'paper', 'S': 'stick'})
shaped('incense_burner', ['C C', 'CCC', ' C '], {'C': 'copper_ingot'})
shaped('brazier', ['I I', 'IFI', 'III'], {'I': 'iron_ingot', 'F': 'charcoal'})
shaped('altar', ['WWW', 'W W'], {'W': '#minecraft:planks'})
shaped('stone', [' S ', 'SSS', 'SSS'], {'S': 'stone_bricks'})
shaped('coffin_pine', ['WWW', 'W W', 'WWW'], {'W': 'spruce_planks'})
shaped('coffin_black', ['WWW', 'WBW', 'WWW'], {'W': 'dark_oak_planks', 'B': 'black_dye'})
shaped('coffin_red', ['WWW', 'WRW', 'WWW'], {'W': 'spruce_planks', 'R': 'red_dye'})
shaped('coffin_carved', ['GGG', 'GCG', 'GGG'], {'G': 'gold_nugget', 'C': 'lastrites:coffin_red'})
shaped('coffin_nanmu', ['GGG', 'GCG', 'GGG'], {'G': 'gold_ingot', 'C': 'lastrites:coffin_carved'})

# Additional handhelds
shaped('ingot', ['GGG', 'G G', 'PPP'], {'G': 'gold_nugget', 'P': 'lastrites:joss'}, count=2)
shaped('cash_sword', ['GCG', 'CSC', ' R '], {'G': 'gold_nugget', 'C': 'copper_ingot', 'S': 'lastrites:sword', 'R': 'string'})

# Funeral & ritual decor blocks
shaped('wreath_white', [' W ', 'WPW', ' W '], {'W': 'white_wool', 'P': 'paper'})
shapeless('wreath_color', ['lastrites:wreath_white', 'red_dye', 'yellow_dye', 'blue_dye'])
shaped('tablet', [' W ', 'WPW', 'WWW'], {'W': 'dark_oak_planks', 'P': 'lastrites:paper'})
shapeless('photo', ['painting', 'black_dye', 'white_dye'])
shaped('memorial', [' W ', 'WPW', ' S '], {'W': 'dark_oak_planks', 'P': 'white_wool', 'S': 'stick'})
shaped('lantern', [' P ', 'PTP', ' P '], {'P': 'paper', 'T': 'torch'}, count=2)
shaped('soul_lamp', [' P ', 'PTP', ' P '], {'P': 'paper', 'T': 'soul_torch'}, count=2)
shaped('candle', ['S', 'W', 'T'], {'S': 'string', 'W': 'white_dye', 'T': 'torch'}, count=2)
shaped('votive', [' G ', 'GCG', 'GGG'], {'G': 'glass_pane', 'C': 'lastrites:candle'}, count=2)
shaped('fruit', [' A ', 'A A', 'WWW'], {'A': 'apple', 'W': '#minecraft:planks'})
shaped('cup', ['CGC', ' C '], {'C': 'copper_ingot', 'G': 'gold_nugget'})
shaped('paper_boy', [' P ', 'SBP', ' S '], {'P': 'paper', 'S': 'stick', 'B': 'blue_dye'})
shaped('paper_girl', [' P ', 'SRP', ' S '], {'P': 'paper', 'S': 'stick', 'R': 'red_dye'})
shaped('paper_horse', ['  P', 'PPP', 'S S'], {'P': 'paper', 'S': 'stick'})
shaped('paper_house', [' P ', 'PBP', 'SSS'], {'P': 'paper', 'B': 'lastrites:banknote', 'S': 'stick'})
shaped('paper_chair', ['PPP', 'SFS', 'S S'], {'P': 'paper', 'S': 'stick', 'F': 'red_wool'})
shaped('paper_furniture', ['PPP', 'S S'], {'P': 'paper', 'S': 'stick'})
shaped('deceased', [' W ', 'PAP', ' W '], {'W': 'white_wool', 'P': 'lastrites:paper', 'A': 'armor_stand'})
shaped('jiangshi', [' T ', 'RAR', ' B '], {'T': 'lastrites:talisman', 'R': 'rotten_flesh', 'A': 'armor_stand', 'B': 'blue_wool'})
shaped('lion', [' S ', 'SSS', 'SBS'], {'S': 'stone', 'B': 'stone_bricks'})
shaped('grave', [' D ', 'DDD', 'SSS'], {'D': 'dirt', 'S': 'cobblestone'})
shaped('gate', ['BBB', 'B B', 'B B'], {'B': 'deepslate_bricks'})
shaped('stone_table', ['SSS', 'S S'], {'S': 'polished_deepslate'})
shaped('elegy', ['PWP', 'P P', 'P P'], {'P': 'paper', 'W': 'black_dye'})
shaped('drape', ['WWW', 'W W', 'W W'], {'W': 'white_wool'})
shaped('bier', ['S S', 'WWW', 'S S'], {'S': 'stick', 'W': '#minecraft:planks'})

# Five ceremonial costume armor sets (20 pieces)
shaped('taoist_helmet', ['BBB', 'BGB'], {'B': 'blue_wool', 'G': 'gold_nugget'})
shaped('taoist_chestplate', ['Y Y', 'YTY', 'YYY'], {'Y': 'yellow_wool', 'T': 'lastrites:talisman'})
shaped('taoist_leggings', ['YYY', 'YBY', 'Y Y'], {'Y': 'yellow_wool', 'B': 'blue_wool'})
shaped('taoist_boots', ['B B', 'W W'], {'B': 'black_wool', 'W': 'white_wool'})

shaped('official_helmet', [' R ', 'BBB', 'BGB'], {'R': 'red_wool', 'B': 'black_wool', 'G': 'gold_nugget'})
shaped('official_chestplate', ['B B', 'BGB', 'BBB'], {'B': 'blue_wool', 'G': 'gold_ingot'})
shaped('official_leggings', ['BBB', 'BGB', 'B B'], {'B': 'blue_wool', 'G': 'gold_nugget'})
shaped('official_boots', ['B B', 'B B', 'W W'], {'B': 'black_wool', 'W': 'white_carpet'})

shaped('mourning_helmet', ['WWW', 'WPW'], {'W': 'white_wool', 'P': 'paper'})
shaped('mourning_chestplate', ['W W', 'WPW', 'WWW'], {'W': 'white_wool', 'P': 'paper'})
shaped('mourning_leggings', ['WWW', 'WPW', 'W W'], {'W': 'white_wool', 'P': 'paper'})
shaped('mourning_boots', ['W W', 'P P'], {'W': 'white_wool', 'P': 'paper'})

shaped('hemp_helmet', ['HHH', 'HSH'], {'H': 'wheat', 'S': 'string'})
shaped('hemp_chestplate', ['H H', 'HSH', 'HHH'], {'H': 'wheat', 'S': 'string'})
shaped('hemp_leggings', ['HHH', 'HSH', 'H H'], {'H': 'wheat', 'S': 'string'})
shaped('hemp_boots', ['H H', 'S S'], {'H': 'wheat', 'S': 'string'})

shaped('burial_helmet', ['CCC', 'CJC'], {'C': 'cyan_wool', 'J': 'lastrites:joss'})
shaped('burial_chestplate', ['C C', 'CJC', 'CCC'], {'C': 'cyan_wool', 'J': 'lastrites:joss'})
shaped('burial_leggings', ['CCC', 'CJC', 'C C'], {'C': 'cyan_wool', 'J': 'lastrites:joss'})
shaped('burial_boots', ['C C', 'J J'], {'C': 'cyan_wool', 'J': 'lastrites:joss'})

# ---------------------------------------------------------------------------
# 4. Structure builder helper
# ---------------------------------------------------------------------------
DIR_CW = {'north': (1, 0), 'east': (0, 1), 'south': (-1, 0), 'west': (0, -1)}
DIR_OPP = {'north': (0, 1), 'east': (-1, 0), 'south': (0, -1), 'west': (1, 0)}

class StructureBuilder:
    def __init__(self, sx, sy, sz):
        self.sx, self.sy, self.sz = sx, sy, sz
        self.palette = []
        self.blocks = {}

    def put(self, x, y, z, name, nbt=None, **props):
        if not (0 <= x < self.sx and 0 <= y < self.sy and 0 <= z < self.sz):
            return
        state = Compound(Name=String(name if ':' in name else 'minecraft:' + name))
        if props:
            state['Properties'] = Compound({k: String(str(v)) for k, v in props.items()})
        if state not in self.palette:
            self.palette.append(state)
        b = Compound(pos=List[Int]([x, y, z]), state=Int(self.palette.index(state)))
        if nbt:
            b['nbt'] = nbt
        self.blocks[(x, y, z)] = b

    def fill(self, x0, y0, z0, x1, y1, z1, name, **props):
        for x in range(x0, x1 + 1):
            for y in range(y0, y1 + 1):
                for z in range(z0, z1 + 1):
                    self.put(x, y, z, name, **props)

    def decor(self, x, y, z, name, w=1, h=1, d=1, facing='north', anchor_nbt=None, **extra):
        cx, cz = DIR_CW[facing]
        ox, oz = DIR_OPP[facing]
        count = w * h * d
        for i in range(count):
            px = x + cx * (i % w) + ox * ((i // w) % d)
            py = y + (i // (w * d))
            pz = z + cz * (i % w) + oz * ((i // w) % d)
            props = dict(facing=facing, **extra)
            if count > 1:
                props['part'] = i
            nbt = anchor_nbt if i == 0 else None
            self.put(px, py, pz, 'lastrites:' + name, nbt=nbt, **props)

    def save(self, path):
        path.parent.mkdir(parents=True, exist_ok=True)
        File(dict(
            DataVersion=Int(3955),
            size=List[Int]([self.sx, self.sy, self.sz]),
            palette=List[Compound](self.palette),
            blocks=List[Compound](self.blocks.values()),
            entities=List[Compound]([]),
        )).save(path, gzipped=True)

# ---------------------------------------------------------------------------
# 5. Eerie Graveyard (15 x 11 x 15) — STRICT central-axis symmetry around x = 7
#    2 chests: entrance (6,4,2) + crypt under centered horizontal coffin (7,3,12)
#    Preserves GameTest invariants:
#      (7,4,7) grave_shrine, (2,4,4) stone facing=north, (6,4,2) entrance chest,
#      clear summoning spots at (4,4,7), (10,4,7), (7,4,4), (7,4,10)
# ---------------------------------------------------------------------------
def build_graveyard():
    rng = random.Random(48)
    s = StructureBuilder(15, 11, 15)

    # Pre-roll symmetric wall heights & cobweb flags by mirrored key (min(x, 14-x), z)
    wall_h = {}
    wall_web = {}
    for x in range(8):
        for z in range(15):
            wall_h[(x, z)] = rng.choice([1, 2, 2, 3])
            wall_web[(x, z)] = rng.random() < 0.35

    for x in range(15):
        for z in range(15):
            edge = min(x, z, 14 - x, 14 - z)
            if edge == 0 and max(abs(x - 7), abs(z - 7)) == min(abs(x - 7), abs(z - 7)):
                continue
            for y in range(3):
                s.put(x, y, z, 'deepslate' if edge == 0 else rng.choice(['dirt', 'coarse_dirt', 'mossy_cobblestone']))
            if abs(x - 7) <= 1 or z == 7:
                s.put(x, 3, z, rng.choice(['cracked_deepslate_bricks', 'cobbled_deepslate', 'gravel', 'soul_soil']))
            else:
                s.put(x, 3, z, rng.choice(['podzol', 'coarse_dirt', 'soul_soil', 'soul_sand', 'mossy_cobblestone']))
            for y in range(4, 11):
                s.put(x, y, z, 'air')
            # Strictly symmetric broken perimeter walls
            if edge == 0 and not (z == 0 and 5 <= x <= 9) and not (z == 14 and 6 <= x <= 8):
                mx = min(x, 14 - x)
                h_wall = wall_h[(mx, z)]
                for wy in range(4, 4 + h_wall):
                    s.put(x, wy, z, rng.choice(['mossy_stone_bricks', 'cracked_stone_bricks', 'cracked_deepslate_bricks', 'deepslate_bricks']))
                if h_wall == 1 and wall_web[(mx, z)]:
                    s.put(x, 5, z, 'cobweb')
            if edge == 1 and not (z == 1 and 5 <= x <= 9) and x <= 7 and rng.random() < 0.25:
                flora = rng.choice(['dead_bush', 'fern', 'wither_rose'])
                s.put(x, 4, z, flora)
                s.put(14 - x, 4, z, flora)

    # Grand Tomb Gate at north entrance (x=6..8, y=4..6, z=0) + symmetric cobwebs
    s.decor(6, 4, 0, 'gate', 3, 3, 1, facing='north')
    s.put(5, 6, 0, 'cobweb')
    s.put(9, 6, 0, 'cobweb')

    # Guardian Lions at entrance & Soul Lamps deeper in (x=5 <-> x=9)
    for x in [5, 9]:
        s.decor(x, 4, 1, 'lion', 1, 2, 1, facing='north')
        s.decor(x, 4, 10, 'soul_lamp', 1, 2, 1, facing='north')

    # Four graves + gravestones — STRICTLY MIRRORED around x=7!
    # Left (x=2..3): stone on outer x=2 (GameTest checks (2,4,4)!), candle on inner x=3
    # Right (x=11..12): stone on outer x=12, candle on inner x=11
    for z in [4, 9]:
        s.decor(2, 4, z, 'stone', 1, 2, 1, facing='north',
                anchor_nbt=Compound(id=String('lastrites:gravestone')))
        s.decor(2, 4, z + 1, 'grave', 2, 1, 2, facing='north')
        s.put(3, 4, z, 'lastrites:candle', facing='north')

        s.decor(12, 4, z, 'stone', 1, 2, 1, facing='north',
                anchor_nbt=Compound(id=String('lastrites:gravestone')))
        s.decor(11, 4, z + 1, 'grave', 2, 1, 2, facing='north')
        s.put(11, 4, z, 'lastrites:candle', facing='north')

    # Paper boy (x=2) & paper girl (x=12) symmetrically flanking the front corners
    s.decor(2, 4, 2, 'paper_boy', 1, 2, 1, facing='north')
    s.decor(12, 4, 2, 'paper_girl', 1, 2, 1, facing='north')
    s.put(1, 5, 2, 'cobweb')
    s.put(13, 5, 2, 'cobweb')

    # Two symmetric dead dark oak trees in the back corners with hanging soul lanterns & cobwebs
    for tx, tz, bx in [(1, 13, 2), (13, 13, 12)]:
        for ty in range(4, 9):
            s.put(tx, ty, tz, 'dark_oak_log', axis='y')
        s.put(bx, 8, tz, 'dark_oak_log', axis='x')
        s.put(bx, 7, tz, 'soul_lantern', hanging='true')
        s.put(tx, 8, tz - 1, 'cobweb')
        s.put(bx, 9, tz, 'cobweb')

    # Central Haunted Shrine dais at (7,4,7) — keeps (4,4,7), (10,4,7), (7,4,4), (7,4,10) clear!
    for dx in range(-1, 2):
        for dz in range(-1, 2):
            s.put(7 + dx, 3, 7 + dz, 'chiseled_deepslate' if dx * dz else 'polished_deepslate')
            if dx * dz:
                s.put(7 + dx, 4, 7 + dz, 'lastrites:candle', facing='north')
    s.put(7, 4, 7, 'lastrites:grave_shrine', Compound(id=String('lastrites:grave_shrine')))

    # Back burial coffin rotated horizontally (facing='west': 3 blocks wide x=6..8, z=11..12) — DEAD CENTER on x=7!
    s.fill(5, 3, 11, 9, 3, 13, 'polished_deepslate')
    s.fill(6, 4, 14, 8, 4, 14, 'deepslate_bricks')
    s.put(7, 5, 14, 'lastrites:memorial', facing='north')
    s.put(6, 5, 14, 'lastrites:candle', facing='north')
    s.put(8, 5, 14, 'lastrites:candle', facing='north')
    s.decor(6, 4, 12, 'coffin_black', 2, 1, 3, facing='west',
            anchor_nbt=Compound(id=String('lastrites:coffin'), Haunted=Byte(1)), lid='closed')
    # Crypt Chest #2 buried directly beneath the centered black coffin at (7, 3, 12)
    s.put(7, 3, 12, 'chest', Compound(id=String('minecraft:chest'), LootTable=String('lastrites:chests/graveyard_crypt')), facing='north')
    s.put(7, 3, 11, 'dark_oak_trapdoor', facing='north', half='top', open='false')

    # Symmetric entrance ritual pieces: incense burners at x=4 & x=10; Chest #1 (6,4,2) & brazier (8,4,2) flanking x=7
    s.put(4, 4, 2, 'lastrites:incense_burner', facing='north')
    s.put(10, 4, 2, 'lastrites:incense_burner', facing='north')
    s.put(8, 4, 2, 'lastrites:brazier', facing='north')
    s.put(6, 4, 2, 'chest', Compound(id=String('minecraft:chest'), LootTable=String('lastrites:chests/graveyard')), facing='north')

    s.save(data / 'structure/graveyard.nbt')

# ---------------------------------------------------------------------------
# 6. Traditional Chinese Mourning Hall / 灵堂 (16 x 12 x 15)
#    EVEN width 16 (x=0..15, exact center pair x=7..8) so EVERY 2-wide centerpiece
#    (drape, altar, red coffin, double chest underneath, elegy) is 100% SYMMETRIC!
# ---------------------------------------------------------------------------
def build_mourning_hall():
    s = StructureBuilder(16, 12, 15)

    # Foundation (y=0..2), floor (y=3), clear air (y=4..11)
    s.fill(0, 0, 0, 15, 2, 14, 'deepslate_bricks')
    s.fill(0, 3, 0, 15, 3, 14, 'polished_deepslate')
    s.fill(0, 4, 0, 15, 11, 14, 'air')

    # Outer courtyard border (z=0..1) and symmetric front entrance (x=6..9)
    for x in range(16):
        s.put(x, 3, 0, 'cobbled_deepslate')
        s.put(x, 3, 1, 'deepslate_brick_slab', type='top')
    for x in range(6, 10):
        s.put(x, 3, 0, 'polished_deepslate')
        s.put(x, 3, 1, 'polished_deepslate')

    # Hall interior floor & central runner (x=7..8 dead center!)
    s.fill(2, 3, 2, 13, 3, 13, 'deepslate_tiles')
    s.fill(6, 3, 2, 9, 3, 12, 'polished_deepslate')
    s.fill(7, 3, 2, 8, 3, 8, 'gray_wool')

    # Perimeter walls: x=1 & x=14 (z=2..13), front z=2 (doorway x=6..9, y=4..6), back z=13
    for y in range(4, 9):
        for z in range(2, 14):
            for x in [1, 14]:
                if z in (2, 6, 10, 13):
                    s.put(x, y, z, 'dark_oak_log', axis='y')
                elif y == 4:
                    s.put(x, y, z, 'deepslate_bricks')
                else:
                    s.put(x, y, z, 'white_terracotta')
        for x in range(2, 14):
            # Back wall (z=13)
            if x in (5, 10):
                s.put(x, y, 13, 'dark_oak_log', axis='y')
            elif y == 4:
                s.put(x, y, 13, 'deepslate_bricks')
            else:
                s.put(x, y, 13, 'white_terracotta')
            # Front wall (z=2) with symmetric 4-wide doorway x=6..9, y=4..6
            if 6 <= x <= 9 and y <= 6:
                continue
            if x in (5, 10):
                s.put(x, y, 2, 'dark_oak_log', axis='y')
            elif y == 4:
                s.put(x, y, 2, 'deepslate_bricks')
            else:
                s.put(x, y, 2, 'white_terracotta')

    # Symmetric side lattice windows (z=4, 8 on x=1, 14)
    for x in [1, 14]:
        for z in [4, 8]:
            s.put(x, 5, z, 'dark_oak_fence')
            s.put(x, 6, z, 'dark_oak_fence')

    # Dark oak crossbeams
    for z in [2, 6, 10, 13]:
        s.fill(1, 8, z, 14, 8, z, 'dark_oak_log', axis='x')

    # Strictly symmetric 16-wide pitched dark slate Chinese roof (ridge on x=7..8)
    for z in range(1, 15):
        s.put(0, 8, z, 'deepslate_tile_stairs', facing='east', half='bottom')
        s.put(15, 8, z, 'deepslate_tile_stairs', facing='west', half='bottom')
        s.put(1, 9, z, 'deepslate_tile_stairs', facing='east', half='bottom')
        s.put(14, 9, z, 'deepslate_tile_stairs', facing='west', half='bottom')
        s.put(2, 9, z, 'deepslate_tile_slab', type='top')
        s.put(13, 9, z, 'deepslate_tile_slab', type='top')
        s.put(3, 10, z, 'deepslate_tile_stairs', facing='east', half='bottom')
        s.put(12, 10, z, 'deepslate_tile_stairs', facing='west', half='bottom')
        s.put(4, 10, z, 'deepslate_tile_slab', type='top')
        s.put(11, 10, z, 'deepslate_tile_slab', type='top')
        s.put(5, 11, z, 'deepslate_tile_slab', type='bottom')
        s.put(10, 11, z, 'deepslate_tile_slab', type='bottom')
        s.put(6, 11, z, 'deepslate_tile_slab', type='bottom')
        s.put(9, 11, z, 'deepslate_tile_slab', type='bottom')
        s.put(7, 11, z, 'chiseled_deepslate')
        s.put(8, 11, z, 'chiseled_deepslate')

    # Symmetric gable triangles on front (z=2) and back (z=13)
    for z in [2, 13]:
        s.fill(2, 9, z, 13, 9, z, 'white_terracotta')
        s.fill(4, 10, z, 11, 10, z, 'white_terracotta')

    # Front porch — 100% MIRRORED around x=7.5!
    s.decor(4, 4, 1, 'lion', 1, 2, 1, facing='north')
    s.decor(11, 4, 1, 'lion', 1, 2, 1, facing='north')
    s.decor(1, 4, 1, 'wreath_white', 2, 2, 1, facing='north')
    s.decor(13, 4, 1, 'wreath_color', 2, 2, 1, facing='north')
    s.put(5, 7, 1, 'soul_lantern', hanging='true')
    s.put(10, 7, 1, 'soul_lantern', hanging='true')
    # Centered doorway drape (2x2x1 at x=7..8, y=6..7) — open space above drape is symmetric!
    s.put(7, 7, 2, 'air')
    s.put(8, 7, 2, 'air')
    s.decor(7, 6, 2, 'drape', 2, 2, 1, facing='north')

    # Front hall — symmetric twin braziers (x=6, 9) & twin candles (x=5, 10)
    s.put(6, 4, 4, 'lastrites:brazier', facing='north')
    s.put(9, 4, 4, 'lastrites:brazier', facing='north')
    s.put(5, 4, 4, 'lastrites:candle', facing='north')
    s.put(10, 4, 4, 'lastrites:candle', facing='north')

    # Offering Altar — DEAD CENTER at x=7..8, y=4, z=6 with portrait & spirit tablet in plain sight!
    s.decor(7, 4, 6, 'altar', 2, 1, 1, facing='north')
    s.put(7, 5, 6, 'lastrites:tablet', facing='north')
    s.put(8, 5, 6, 'lastrites:photo', facing='north')
    s.put(6, 4, 6, 'dark_oak_planks')
    s.put(6, 5, 6, 'lastrites:fruit', facing='north')
    s.put(9, 4, 6, 'dark_oak_planks')
    s.put(9, 5, 6, 'lastrites:cup', facing='north')
    s.put(5, 4, 6, 'lastrites:incense_burner', facing='north')
    s.put(10, 4, 6, 'lastrites:incense_burner', facing='north')
    s.put(5, 4, 7, 'lastrites:votive', facing='north')
    s.put(10, 4, 7, 'lastrites:votive', facing='north')

    # Raised Coffin Bier Platform (x=5..10, y=4, z=9..12) — 6 wide, dead center on x=7..8!
    s.fill(5, 4, 9, 10, 4, 12, 'polished_deepslate')
    s.put(5, 4, 8, 'deepslate_brick_stairs', facing='south', half='bottom')
    s.put(6, 4, 8, 'deepslate_brick_stairs', facing='south', half='bottom')
    s.put(9, 4, 8, 'deepslate_brick_stairs', facing='south', half='bottom')
    s.put(10, 4, 8, 'deepslate_brick_stairs', facing='south', half='bottom')

    # UNDER-COFFIN DOUBLE CHEST directly beneath the red coffin at x=7..8, y=4, z=10!
    s.put(7, 4, 10, 'chest', Compound(id=String('minecraft:chest'), LootTable=String('lastrites:chests/mourning_hall')), facing='north', type='right')
    s.put(8, 4, 10, 'chest', Compound(id=String('minecraft:chest'), LootTable=String('lastrites:chests/mourning_hall')), facing='north', type='left')
    s.put(7, 4, 9, 'dark_oak_trapdoor', facing='north', half='top', open='false')
    s.put(8, 4, 9, 'dark_oak_trapdoor', facing='north', half='top', open='false')

    # Red Lacquered Coffin (2x1x3) DEAD CENTER on top of the platform at x=7..8, y=5, z=9..11!
    s.decor(7, 5, 9, 'coffin_red', 2, 1, 3, facing='north',
            anchor_nbt=Compound(id=String('lastrites:coffin'), Haunted=Byte(1)), lid='closed')

    # Behind the coffin (z=12) — 100% SYMMETRIC backdrop plinth & elegiac couplets!
    s.decor(5, 5, 12, 'soul_lamp', 1, 2, 1, facing='north')
    s.decor(10, 5, 12, 'soul_lamp', 1, 2, 1, facing='north')
    s.put(6, 5, 12, 'lastrites:candle', facing='north')
    s.put(9, 5, 12, 'lastrites:candle', facing='north')
    s.put(7, 5, 12, 'deepslate_bricks')
    s.put(8, 5, 12, 'deepslate_bricks')
    s.decor(7, 6, 12, 'elegy', 2, 2, 1, facing='north')

    # Left & Right Mourning Hall Wings — 100% MIRRORED around x=7.5!
    s.decor(3, 4, 7, 'paper_boy', 1, 2, 1, facing='east')
    s.decor(12, 4, 7, 'paper_girl', 1, 2, 1, facing='west')
    s.decor(2, 4, 9, 'paper_horse', 1, 2, 2, facing='north')
    s.put(2, 4, 12, 'lastrites:paper_house', facing='north')
    s.decor(13, 4, 9, 'paper_chair', 1, 1, 2, facing='north')
    s.put(13, 4, 12, 'lastrites:paper_furniture', facing='north')
    s.decor(2, 4, 3, 'lantern', 1, 2, 1, facing='north')
    s.decor(13, 4, 3, 'lantern', 1, 2, 1, facing='north')

    # Symmetric cobwebs in all 4 ceiling corners
    for cx, cz in [(2, 3), (13, 3), (2, 12), (13, 12)]:
        s.put(cx, 8, cz, 'cobweb')

    s.save(data / 'structure/mourning_hall.nbt')

build_graveyard()
build_mourning_hall()
print('Generated graveyard.nbt, mourning_hall.nbt, worldgen, loot tables, and survival recipes.')

# Mortuary: twin coffin aisles and a recessed shrine beneath a tiled gable.
def build_mortuary():
    for folder in ('worldgen/structure','worldgen/template_pool','tags/worldgen/biome'):
        obj = json.loads((data / folder / 'mourning_hall.json').read_text().replace('mourning_hall','mortuary'))
        if folder == 'worldgen/structure':
            obj['spawn_overrides'] = {}
        save(folder+'/mortuary',obj)
    save('loot_table/chests/mortuary',dict(type='minecraft:chest', pools=[
        single_pool('bell'),single_pool('suona'),single_pool('paper_girl'),
        dict(rolls=1,entries=[entry('bier',1,2,2)]),
        *[dict(rolls=1,entries=[entry(k,1,2,5)]) for k in ('cinnabar','incense','talisman')],
        disc_pool()]))
    s = StructureBuilder(18,15,21)
    s.fill(0,0,0,17,3,20,'stone_bricks')
    s.fill(0,4,0,17,14,20,'air')
    s.fill(1,3,4,16,3,19,'dark_oak_planks')
    for x in (1,16):
        s.fill(x,4,4,x,8,19,'white_terracotta')
        for z in (4,9,14,19):
            s.fill(x,4,z,x,9,z,'stripped_dark_oak_log',axis='y')
        for z in (6,11,16):
            s.fill(x,5,z,x,6,z+1,'dark_oak_trapdoor',half='bottom',open='true',facing='east' if x==1 else 'west')
    s.fill(2,4,19,15,8,19,'white_terracotta')
    for x in (2,11):
        s.fill(x,4,4,x+4,8,4,'white_terracotta')
        s.fill(x+1,5,4,x+3,6,4,'dark_oak_fence')
    for x in (6,11):
        s.fill(x,4,4,x,8,4,'stripped_mangrove_log',axis='y')
        s.decor(x,4,1,'lion',1,2,1)
        s.decor(x,4,17,'soul_lamp',1,2,1)
        s.put(x,7,3,'soul_lantern',hanging='true')
    for z in (4,9,14,19):
        s.fill(1,8,z,16,8,z,'dark_oak_log',axis='x')
        for x in (5,12):
            s.put(x,7,z,'lantern',hanging='true')
    s.fill(1,8,3,16,8,3,'dark_oak_log',axis='x')
    # A shallow entrance canopy, dark posts and gilded, glowing wooden plaque.
    s.fill(5,8,2,12,8,2,'deepslate_tile_slab',type='bottom')
    for x in (5,12):
        s.put(x,8,2,'polished_blackstone')
        s.put(x,9,2,'polished_blackstone_wall')
    for x in (6,11):
        s.fill(x,4,3,x,7,3,'stripped_mangrove_log',axis='y')
        s.put(x,7,2,'soul_lantern',hanging='true')
    s.fill(7,7,4,10,7,4,'dark_oak_planks')
    for x,char in ((8,'義'),(9,'莊')):
        lines=List[String]([String(json.dumps({'text':v,'bold':True},ensure_ascii=False)) for v in ('',char,'','')])
        face=Compound(messages=lines,color=String('yellow'),has_glowing_text=Byte(1))
        s.put(x,7,3,'dark_oak_wall_sign',Compound(id=String('minecraft:sign'),front_text=face,is_waxed=Byte(1)),facing='north')
    for x in (1,16):
        for z in (5,10,15):
            s.put(x,5,z,'polished_blackstone_bricks')
    for x in (2,15):
        s.fill(x,4,18,x,7,18,'dark_oak_log',axis='y')
    for x in (6,11):
        s.fill(x,4,18,x,7,18,'stripped_mangrove_log',axis='y')
    s.fill(7,4,18,10,5,18,'dark_oak_planks')
    s.fill(7,7,19,10,7,19,'dark_oak_log',axis='x')

    for x in range(9):
        y = 9+x//2
        for side in (x,17-x):
            for z in (4,19):
                if y>9: s.fill(side,9,z,side,y-1,z,'dark_oak_planks')
            s.fill(side,y,2,side,y,20,'deepslate_tiles')
            if x%2==0: s.fill(side,y+1,2,side,y+1,20,'deepslate_tile_slab',type='bottom')
            if x<2:
                for z in (2,20): s.put(side,y+1,z,'deepslate_tile_wall')
    for x in (3,13):
        for i,z in enumerate((6,10,14)):
            s.decor(x,4,z,('coffin_pine','coffin_black','coffin_red')[i],2,1,3,
                anchor_nbt=Compound(id=String('lastrites:coffin'),Haunted=Byte(i==1)),lid='closed')
    s.decor(8,4,17,'altar',2)
    s.decor(8,5,17,'incense_burner')
    s.decor(9,5,17,'tablet')
    s.decor(8,6,18,'drape',2,2)
    s.decor(7,4,17,'paper_boy',1,2)
    s.decor(10,4,17,'paper_girl',1,2)
    s.put(12,4,6,'chest',Compound(id=String('minecraft:chest'),LootTable=String('lastrites:chests/mortuary')),facing='west')
    s.save(data/'structure/mortuary.nbt')

build_mortuary()
