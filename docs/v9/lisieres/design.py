from math import atan2, cos, exp, hypot, sin, tau
from random import Random

from mcbuild import AIR, Build, get_project, shapes

project = get_project()
B = Build(project.site(), project.name)
F = B.frame(tuple(project.cfg["design"]["origin"]))
palette = {
    "rock": ("tuff", "andesite", "stone", "cobblestone", "mossy_cobblestone"),
    "paving": ("cobblestone", "andesite", "stone_bricks", "stone_bricks", "tuff_bricks", "mossy_cobblestone"),
    "cliff": ("cobblestone", "tuff", "tuff", "andesite", "mossy_cobblestone", "mossy_stone_bricks"),
    "timber": "dark_oak_log",
    "wall": "stripped_spruce_wood",
    "slate": "deepslate_tile_stairs",
    "leaf": "spruce_leaves[persistent=true]",
}
terrain_rng = Random(9001)
detail_rng = Random(4124)
surface = {}


def stone():
    return detail_rng.choice(palette["paving"])


def outdoor_lamp(frame, x, y, z, post="spruce_fence", height=1):
    frame.fill((x, y, z), (x, y + height - 1, z), post)
    frame.put(x, y + height, z, "lantern")


def hidden_light(frame, x, y, z, level):
    neighbours = ((x,y-1,z),(x,y+1,z),(x+1,y,z),(x-1,y,z),(x,y,z+1),(x,y,z-1))
    if frame.at(x, y, z) == AIR and any(frame.at(*pos) != AIR for pos in neighbours):
        frame.put(x, y, z, f"light[level={level}]")


def south_approach(z):
    return -1 - max(0, min(8, (z - 24) // 2))


def north_approach(z):
    return -1 + max(0, min(4, (-z - 24) // 2))


def landscape(x, z):
    radius = hypot(x, z)
    angle = atan2(z, x)
    edge = 32 + 2.8 * sin(3 * angle) + 2 * cos(5 * angle)
    noise = 1.7 * sin(x / 8 + z / 16) + 1.3 * cos(z / 8 - x / 20)
    north = 13 * exp(-((z + 53) / 20) ** 2) * (min(abs(x), 45) / 55 + .45)
    hills = 13 * exp(-((x - 52) / 21) ** 2 - ((z + 12) / 34) ** 2)
    hills += 12 * exp(-((x + 55) / 22) ** 2 - ((z + 20) / 34) ** 2)
    dip = 7.5 if z > 18 else 4.0
    slope = min(1, max(0, (radius - edge) / 17))
    ridge = 18 * exp(-((x+78)/25)**2 - ((z+53)/38)**2)
    ridge += 22 * exp(-((x-69)/26)**2 - ((z+65)/30)**2)
    ridge += 16 * exp(-((x+15)/28)**2 - ((z+87)/13)**2)
    return round((1 - slope) * (-1 + noise * .55) + slope * (-1 - dip + noise + north + hills + ridge))


B.cur = "terrasses_et_rochers"
for x in range(-104, 105):
    for z in range(-106, 104):
        radius = hypot(x, z)
        angle = atan2(z,x)
        limit = 98 + 4 * sin(5 * angle) + 3 * cos(3 * angle)
        if radius > limit:
            continue
        y = landscape(x, z)
        if abs(x) <= 5 and 22 <= z <= 49:
            y = south_approach(z)
        if abs(x) <= 4 and -37 <= z <= -22:
            y = north_approach(z)
        if abs(x) <= 10 and -47 <= z <= -33:
            y = max(y, 3)
        if radius <= 25 or (-48 <= x <= -20 and -13 <= z <= 13) or (20 <= x <= 42 and -10 <= z <= 10):
            y = -1
        if -24 <= x <= -4 and 27 <= z <= 35:
            y = min(y, -5)
        surface[x, z] = y

for (x, z), y in surface.items():
    adjacent_min = min(surface.get((x+dx, z+dz), -20) for dx, dz in ((0, 1), (0, -1), (-1, 0), (1, 0)))
    rock_face = y - adjacent_min >= 3
    patch = sin(.27*x + .13*z) + cos(.33*z - .11*x) + terrain_rng.uniform(-.36,.36)
    ground = terrain_rng.choice(palette["cliff"]) if rock_face else (
        "podzol" if patch > 1.25 else "coarse_dirt" if patch < -1.5 else
        "moss_block" if patch < -.65 else "grass_block"
    )
    F.fill((x, -20, z), (x, y-3, z), "stone")
    for depth in range(1, 3):
        F.put(x, y-depth, z, terrain_rng.choice(palette["rock"]) if rock_face else "dirt")
    F.put(x, y, z, ground)


B.cur = "place_du_conseil"
for x, z in shapes.disc_cells(25):
    radius = hypot(x, z)
    stone_band = 23.0 <= radius < 24.1 or 19.5 <= radius < 20.3 or 5.0 <= radius < 5.8
    weathered = sin(x/4+z/9)+cos(z/5-x/7)
    fill = detail_rng.choice(("cobblestone","andesite","tuff_bricks")) if weathered > .8 else (
        "mossy_cobblestone" if weathered < -1.3 and detail_rng.random() < .35 else
        detail_rng.choice(("stone_bricks","stone_bricks","andesite"))
    )
    F.put(x, -1, z, "stone_bricks" if stone_band else fill)

seats = []
for index in range(24):
    angle = (index + .5) * tau / 24
    x, z = round(19 * sin(angle)), round(19 * cos(angle))
    facing = ("east" if x > 0 else "west") if abs(x) > abs(z) else ("south" if z > 0 else "north")
    F.put(x, 0, z, f"stone_brick_stairs[facing={facing}]")
    seats.append((x, z))
assert len(set(seats)) == 24

for x,z in ((-16, -16), (-22, -5), (-23, 4), (-15, 17), (-8, 22), (7, 22), (16, 17),
            (22, 4), (22, -4), (16, -16), (7, -22), (-7, -22)):
    outdoor_lamp(F, x, 0, z, "stone_brick_wall")

for x,z in shapes.ring_cells(25, 1):
    if min(abs(x), abs(z)) >= 5:
        F.put(x, 0, z, "spruce_fence" if (x + z) % 4 else "mossy_stone_brick_wall")
for x,z in ((0, -14), (0, 14), (14, 0), (-14, 0)):
    hidden_light(F, x, 0, z, 10)

B.cur = "puits"
for x, z in shapes.disc_cells(3):
    F.put(x, -1, z, "mossy_stone_bricks")
    if x*x + z*z <= 2:
        F.put(x, 0, z, "water[level=0]")
    elif hypot(x, z) <= 2.4:
        F.put(x, 0, z, "mossy_stone_bricks" if (x-z)%2 else "stone_bricks")
for x in (-2, 2):
    F.fill((x, 1, 0), (x, 3, 0), "stripped_dark_oak_log")
    F.put(x, 1, 1, "dark_oak_trapdoor[half=bottom,open=true,facing=south]")
F.fill((-2, 4, 0), (2, 4, 0), "stripped_dark_oak_log[axis=x]")
shapes.gable_roof(F, -2, -1, 2, 1, 4, "dark_oak_stairs", ridge="x", overhang=1, cap="dark_oak_slab")
F.put(0, 3, 0, "iron_chain[axis=y]")
F.hanging_lantern(-2, 3, 0, chain=0)


B.cur = "chemins_et_murets"
for z in range(24, 51):
    y = south_approach(z)
    for x in range(-3, 4):
        F.put(x, y, z, stone())
        if south_approach(z - 1) > y:
            F.put(x, y+1, z, "stone_brick_stairs[facing=north]")
    if z in (26, 34, 43, 49):
        for x in (-4, 4):
            outdoor_lamp(F, x, surface[x,z] + 1, z, "stone_brick_wall")

for z in range(-34, -23):
    y = north_approach(z)
    for x in range(-3, 4):
        F.put(x, y, z, stone())
        if north_approach(z - 1) > y:
            F.put(x, y+1, z, "stone_brick_stairs[facing=north]")
    if z in (-33, -27):
        for x in (-4, 4):
            outdoor_lamp(F, x, surface[x,z] + 1, z, "mossy_stone_brick_wall")

for x in list(range(-28, -21)) + list(range(22, 32)):
    for z in range(-3, 4):
        F.put(x, -1, z, stone())


def posts(frame, positions, height, wood="dark_oak_log"):
    for x, z in positions:
        frame.fill((x, 0, z), (x, height, z), wood)


def proper_window(frame, x, y, z, width=1):
    frame.fill((x, y, z), (x + width - 1, y + 2, z), "orange_stained_glass_pane")
    frame.fill((x - 1, y - 1, z), (x + width, y - 1, z), "dark_oak_slab[type=top]")
    frame.fill((x, y + 3, z), (x + width - 1, y + 3, z), "dark_oak_stairs[facing=north,half=top]")


def lantern_beams(frame, width, z, y):
    for x in (-width, width):
        frame.fill((x, y, z), (x, y, z+1), "dark_oak_log[axis=z]")
        frame.hanging_lantern(x, y-1, z+1, chain=0)


B.cur = "auberge"
T = B.frame(F.w(-37, 0, 0), 3)
T.fill((-10,-1,-9),(10,-1,7),"spruce_planks")
shapes.walls(T,(-10,0,-9),(10,0,7),"stone_bricks")
shapes.walls(T,(-10,1,-9),(10,8,7),palette["wall"])
posts(T, [(x,z) for x in (-10,-5,0,5,10) for z in (-9,7)] +
         [(x,z) for x in (-10,10) for z in (-5,0,4)], 8)
for y in (4,8):
    T.fill((-10,y,7),(10,y,7),"dark_oak_log[axis=x]")
    for x in (-10,10):
        T.fill((x,y,-9),(x,y,7),"dark_oak_log[axis=z]")
for x in (-8,-4,3,7):
    proper_window(T,x,1,7,2)
    proper_window(T,x,5,7,2)
for x in (-10,10):
    for z in (-5,-1,3):
        T.fill((x,2,z),(x,3,z),"yellow_stained_glass_pane")
        T.fill((x,6,z),(x,7,z),"yellow_stained_glass_pane")
T.fill((-13,-1,-6),(-11,-1,6),"spruce_planks")
for z in (-6,0,6):
    T.fill((-13,0,z),(-13,3,z),"stripped_dark_oak_log")
    T.fill((-13,4,z),(-10,4,z),"dark_oak_log[axis=x]")
    T.hanging_lantern(-12,3,z,chain=0)
T.fill((-13,4,-6),(-11,4,6),"dark_oak_slab[type=top]",only_empty=True)
T.clear((-10,0,-2),(-10,2,1))
for x in (-7,-3,2,6):
    T.fill((x,1,-9),(x+1,3,-9),"orange_stained_glass_pane")
for x in (-3,3):
    for y in range(1,4):
        T.put(x + (y-1 if x < 0 else 1-y), y, 7, "stripped_dark_oak_log")
T.clear((-1,0,7),(1,3,7))
shapes.gable_roof(T, -10,-9,10,7,9,palette["slate"],ridge="x",overhang=2,
                  gable="stripped_spruce_wood", under="spruce_planks", cap="deepslate_tile_slab")
shapes.gable_roof(T, -4,4,4,9,10,"dark_oak_stairs",ridge="z",overhang=1,
                  gable="stripped_spruce_wood", under="spruce_planks", cap="dark_oak_slab")
T.fill((0,10,9),(0,12,9),"orange_stained_glass_pane")
for x in (-10,10):
    T.fill((x,4,7),(x,4,10),"dark_oak_log[axis=z]")
T.fill((-10,-1,8),(10,-1,11),"spruce_planks")
posts(T,[(-10,10),(-5,10),(5,10),(10,10)],3,"stripped_dark_oak_log")
for z in range(8,11):
    T.fill((-10,4,z),(10,4,z),"dark_oak_slab[type=top]" if z < 10 else "dark_oak_slab")
lantern_beams(T, 8, 9, 4)
for x in (-8,-5,5,8):
    T.put(x,0,9,"dark_oak_stairs[facing=south]")
    T.put(x,0,8,"barrel")
T.fill((5,0,-7),(7,18,-5),"cobblestone")
T.fill((5,17,-7),(7,17,-5),"stone_bricks")
T.put(6,19,-6,"campfire")
T.fill((-10,4,-9),(10,4,7),"spruce_planks", only_empty=True)
T.clear((-9,4,-7),(-7,5,1))
shapes.stair_flight(T,(-8,0,0),"north",5,"spruce_stairs",support="spruce_planks")
T.fill((-9,4,-7),(-7,4,-5),"spruce_planks")
for x in (-4,3):
    for z in (-4,1):
        T.fill((x,0,z),(x+2,0,z),"spruce_slab[type=top]")
        T.put(x+1,1,z,"candle[candles=3,lit=true]")
        for zz in (z-1,z+1):
            T.put(x+1,0,zz,f"spruce_stairs[facing={'south' if zz < z else 'north'}]")
T.fill((-2,0,-7),(3,0,-7),"barrel")
T.fill((-2,1,-7),(3,1,-7),"spruce_slab[type=top]")
T.put(5,0,-4,"smoker[facing=south]")
T.put(7,0,-4,"campfire")
T.put(7,0,-3,"iron_bars")
for x in (-4,2):
    for z in (-4,4):
        T.bed((x,5,z),"north","brown")
        T.put(x+1,5,z,"barrel")
        outdoor_lamp(T,x+2,5,z)
        T.hanging_lantern(x,3,z,chain=0)
for x in (-9,-6,0,5,9):
    hidden_light(T,x,8,-6,11)
    hidden_light(T,x,9,0,12)
    hidden_light(T,x,8,5,11)


B.cur = "chapelle_et_cloche"
C = B.frame(F.w(0,4,-41))
C.fill((-6,-1,-7),(6,-1,7),"stone_bricks")
shapes.walls(C,(-6,0,-7),(6,8,7),"stone_bricks")
for x in (-6,6):
    for z in (-6,-2,2,6):
        C.fill((x,0,z),(x,6,z),"tuff_bricks")
        off = 1 if x > 0 else -1
        C.fill((x+off,0,z),(x+off,4,z),"mossy_stone_bricks")
        if z in (-2,2):
            C.fill((x,3,z+1),(x,6,z+1),"yellow_stained_glass_pane")
for x in range(-6,7):
    C.put(x,5,7,"mossy_stone_bricks" if x%2 else "tuff_bricks")
C.clear((-1,0,7),(1,3,7))
for x in (-2,2):
    C.fill((x,0,7),(x,4,7),"polished_andesite")
    C.put(x,4,7,f"stone_brick_stairs[half=top,facing={'east' if x < 0 else 'west'}]")
C.put(0,5,7,"chiseled_stone_bricks")
C.fill((-1,6,7),(1,8,7),"orange_stained_glass_pane")
C.put(0,9,7,"orange_stained_glass_pane")
shapes.gable_roof(C,-6,-7,6,7,9,palette["slate"],ridge="z",overhang=1,
                  gable="mossy_stone_bricks",under="stone_bricks",cap="deepslate_tile_slab")
C.fill((0,15,6),(0,19,6),"stone_brick_wall")
C.fill((-1,18,6),(1,18,6),"stone_brick_wall")
for z in (-4,2):
    C.fill((-5,6,z),(5,6,z),"dark_oak_log[axis=x]")
for x in (-4,4):
    C.fill((x,2,7),(x,2,8),"stone_bricks")
    C.put(x,3,8,"lantern")
    for z in (-5,-2,1,4):
        C.fill((x-1,0,z),(x+1,0,z),"spruce_stairs[facing=south]")
    for z in (-4,2):
        C.put(x,6,z,"stone_brick_wall")
        C.hanging_lantern(x,5,z,chain=0)
C.fill((-2,0,-6),(2,0,-5),"chiseled_stone_bricks")
for x in (-2,0,2):
    C.put(x,1,-6,"candle[candles=3,lit=true]")
for x in (-5,0,5):
    for z in (-5,0,5):
        hidden_light(C,x,8,z,12)
for x in (10,16):
    C.fill((x,-5,3),(x,0,5),"mossy_stone_bricks")
    C.fill((x,0,4),(x,6,4),"stone_bricks")
    C.fill((x,5,3),(x,5,5),"tuff_bricks")
C.fill((10,7,4),(16,7,4),"stone_bricks")
C.fill((11,8,4),(15,8,4),"mossy_stone_bricks")
C.fill((12,9,4),(14,9,4),"tuff_bricks")
C.put(13,10,4,"stone_brick_wall")
C.put(13,6,4,"bell[attachment=ceiling,facing=south]")
C.fill((10,-5,3),(16,-1,6),"cobblestone")
outdoor_lamp(C,10,0,6,"stone_brick_wall")
outdoor_lamp(C,16,0,6,"stone_brick_wall")


B.cur = "forge"
G = B.frame(F.w(34,0,1),1)
G.fill((-7,-1,-6),(7,-1,6),"tuff_bricks")
shapes.walls(G,(-7,0,-6),(7,4,6),"tuff_bricks")
G.clear((-5,0,6),(1,3,6))
posts(G,[(x,z) for x in (-7,7) for z in (-6,0,6)],5,"stripped_dark_oak_log")
G.fill((-7,4,6),(7,4,6),"dark_oak_log[axis=x]")
G.clear((7,0,0),(7,3,4))
G.fill((8,-1,-1),(10,-1,5),"tuff_bricks")
for z in (-1,5):
    G.fill((10,0,z),(10,3,z),"stripped_dark_oak_log")
    G.fill((8,4,z),(10,4,z),"dark_oak_log[axis=x]")
    G.hanging_lantern(9,3,z,chain=0)
G.fill((8,4,-1),(10,4,5),"dark_oak_slab[type=top]",only_empty=True)
G.fill((-6,3,6),(-4,3,6),"dark_oak_fence")
G.fill((-6,2,6),(-5,2,6),"dark_oak_log[axis=x]")
shapes.gable_roof(G,-7,-6,7,6,5,"dark_oak_stairs",ridge="z",overhang=1,
                  gable="stripped_spruce_wood",under="spruce_planks",cap="dark_oak_slab")
G.fill((1,0,-3),(5,13,1),"cobbled_deepslate")
G.fill((2,1,1),(4,3,1),"air")
G.fill((2,0,1),(4,0,1),"campfire")
G.fill((2,1,2),(4,1,2),"iron_bars")
G.fill((1,4,1),(5,4,1),"stone_bricks")
G.fill((1,12,-3),(5,12,1),"tuff_bricks")
G.put(3,14,-1,"campfire")
G.put(-4,0,1,"anvil[facing=north]")
G.put(-4,0,-1,"smithing_table")
G.put(-5,0,-4,"blast_furnace[facing=south,lit=true]")
G.fill((-6,0,-5),(-3,0,-5),"barrel")
G.fill((-6,1,-5),(-3,1,-5),"spruce_slab[type=top]")
lantern_beams(G,6,5,4)
for x in (-5,0,6):
    hidden_light(G,x,5,0,12)
    hidden_light(G,x,3,-4,11)


B.cur = "galerie_spectateurs"
for x in (-24,-18,-12,-6):
    for z in (28,34):
        bottom = surface[x,z] + 1
        F.fill((x,bottom,z),(x,4,z),"stripped_dark_oak_log")
        inner = 1 if z == 28 else -1
        for step in range(1,4):
            F.put(x,-4+step,z+step*inner,"dark_oak_log[axis=z]")
F.fill((-24,-1,28),(-6,-1,34),"spruce_planks")
F.fill((-24,0,34),(-6,0,34),"dark_oak_fence")
F.fill((-24,0,28),(-24,0,33),"dark_oak_fence")
F.fill((-24,0,28),(-6,0,28),"spruce_slab[type=bottom]")
for z in (31,33):
    F.fill((-23,0,z),(-7,0,z),"spruce_stairs[facing=south]")
for x in range(-24,-5):
    F.put(x,5,28,"dark_oak_slab")
    F.put(x,5,34,"dark_oak_slab")
    if x in (-24,-18,-12,-6) or x%3==0:
        F.fill((x,5,29),(x,5,33),"spruce_slab[type=top]")
    if x%2==0:
        F.put(x,5,30,"spruce_slab[type=top]")
        F.put(x,5,32,"spruce_slab[type=top]")
for x in (-23,-18,-12,-7):
    F.put(x,5,33,"spruce_planks")
    F.hanging_lantern(x,4,33,chain=0)
for x in (-8,-7):
    for z in range(23,29):
        F.fill((x,-5,z),(x,-2,z),"cobblestone",only_empty=True)
        F.put(x,-1,z,"spruce_planks")
        F.clear((x,0,z),(x,1,z))
for x in (-23,-7):
    F.put(x,1,34,"brown_banner[rotation=0]")


B.cur = "foret_et_sous_bois"
woods = Random(9906)
trunks = []


def spruce(x, z, y, height, spread):
    for level in range(height):
        F.put(x,y+level,z,"spruce_log[axis=y]")
    for level in range(max(3, height // 3), height+2):
        distance = height + 1 - level
        width = min(spread, (distance + 1) // 3 + (1 if level%3 == 0 else 0))
        for dx in range(-width,width+1):
            for dz in range(-width,width+1):
                if (dx or dz or level >= height) and abs(dx) + abs(dz) <= width + (width//2):
                    if F.at(x+dx,y+level,z+dz) == AIR:
                        F.put(x+dx,y+level,z+dz,palette["leaf"])
    for dx,dz in ((1,0),(-1,0),(0,1),(0,-1)):
        if surface.get((x+dx,z+dz)) == y-1:
            F.put(x+dx,y,z+dz,"spruce_log[axis=x]" if dx else "spruce_log[axis=z]")


for base_x in range(-101, 102, 5):
    for base_z in range(-103, 102, 5):
        x, z = base_x + woods.randint(-2,2), base_z + woods.randint(-2,2)
        if (x,z) not in surface or hypot(x,z) < 31 or (abs(x)<8 and z>22):
            continue
        if (-52 <= x <= -23 and abs(z)<=16) or (23<=x<=47 and abs(z)<=15):
            continue
        if 17 <= z <= 36 and 12 <= abs(x) <= 34:
            continue
        if (-11 <= x <= 19 and -53<=z<=-27) or (-28<=x<=-3 and 23<=z<=39):
            continue
        if any((x-tx)**2+(z-tz)**2 < 16 for tx,tz in trunks) or woods.random()<.16:
            continue
        spruce(x,z,surface[x,z]+1,woods.randrange(9,21),woods.choice((3,4,4,5)))
        trunks.append((x,z))

for (x,z), y in surface.items():
    if hypot(x,z) < 26 or F.at(x,y+1,z) != AIR or abs(x)<=4:
        continue
    ground = F.at(x,y,z).short
    if ground in {"grass_block","podzol","coarse_dirt","moss_block"} and woods.random() < .17:
        plant = woods.choice(("fern","fern","short_grass","short_grass","brown_mushroom","sweet_berry_bush[age=0]"))
        F.put(x,y+1,z,plant)
    elif ground in {"tuff","andesite","cobblestone","mossy_cobblestone"} and woods.random() < .11:
        F.put(x,y+1,z,"moss_carpet")

# Low light scattered beneath the canopy keeps the paths and relief legible at night.
for x,z in surface:
    y = surface[x,z]
    if (x + z//5) % 5 == 0 and z%5 == 0 and hypot(x,z)>26:
        hidden_light(F,x,y+1,z,12)
for x,z in ((-29,19),(-27,-21),(26,19),(23,-24),(-12,-37),(16,-30),(-28,38),(-29,44),(15,43)):
    outdoor_lamp(F,x,surface[x,z]+1,z)

for x,y,z in ((7,0,-7),(7,0,7),(-9,0,9),(-9,0,-9),(9,0,10),(-50,12,-38),
              (45,13,-38),(-43,14,-53),(-47,10,-37),(-52,12,-35),(-41,13,-56),
              (-7,-8,64),(49,12,-38),(51,-5,36),(47,6,-12),(49,8,-14),
              (40,1,-87),(41,1,-88),(42,2,-88),(42,2,-87)):
    hidden_light(F,x,y,z,10)

B.notes.extend([
    "Construction originale d’après la photographie de référence approuvée pour Nocturne V9.",
    f"Place de 51 blocs, 24 sièges, trois intérieurs accessibles, galerie et {len(trunks)} épicéas.",
])
