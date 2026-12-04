from math import cos, sin, tau
from random import Random

from mcbuild import Build, get_project, nature, shapes

P = get_project()
B = Build(P.site(), P.name)
F = B.frame((0, 65, 0))
rng = Random(931)
stone = ("cobblestone", "mossy_cobblestone", "andesite", "cobbled_deepslate")
path_mix = ("gravel", "coarse_dirt", "andesite", "cobblestone")


def paving(cells, blocks, y=-1):
    for x, z in cells:
        F.put(x, y, z, rng.choice(blocks))


B.cur = "conseil"
paving(shapes.disc_cells(19), stone)
for x, z in shapes.ring_cells(18, 1):
    F.put(x, -1, z, "stone_bricks")

seats = set()
for index in range(24):
    angle = index * tau / 24
    x, z = round(14 * cos(angle)), round(14 * sin(angle))
    assert (x, z) not in seats
    seats.add((x, z))
    direction = ("east" if x > 0 else "west") if abs(x) > abs(z) else (
        "south" if z > 0 else "north"
    )
    F.put(x, 0, z, f"dark_oak_stairs[facing={direction}]")

for x in range(-15, 16, 6):
    for z in range(-15, 16, 6):
        if x*x + z*z <= 18*18:
            F.put(x, -1, z, "ochre_froglight")
F.fill((-2, -1, -2), (2, -1, 2), "stone_bricks")
for x in range(-2, 3):
    for z in range(-2, 3):
        if abs(x) == 2 or abs(z) == 2:
            F.put(x, 0, z, "stone_brick_slab[type=bottom]")
for x in [-2, 2]:
    F.fill((x, 0, -2), (x, 2, -2), "spruce_fence")
F.fill((-2, 3, -2), (2, 3, -2), "stripped_spruce_log[axis=x]")
F.hanging_lantern(0, 2, -2, chain=0)


def house(center, turns, size, upper, roof, interior, part):
    B.cur = part
    H = B.frame((center[0], 65, center[1]), turns)
    w, depth = size
    left, right = -w // 2, w // 2
    back, front = -depth // 2, depth // 2
    H.fill((left, -1, back), (right, -1, front), "spruce_planks")
    shapes.walls(H, (left, 0, back), (right, 0, front), "stone_bricks")
    shapes.walls(H, (left, 1, back), (right, upper, front), interior)
    for x in (left, right):
        for z in (back, front):
            H.fill((x, 0, z), (x, upper, z), "stripped_dark_oak_log")
        for z in range(back + 3, front - 1, 4):
            H.fill((x, 2, z), (x, 3, z), "yellow_stained_glass_pane")
    for x in (left + 2, right - 2):
        H.fill((x, 2, front), (x, 3, front), "yellow_stained_glass_pane")
        H.put(x, 4, front+1, "stripped_spruce_log[axis=z]")
        H.hanging_lantern(x, 3, front+1, chain=0)
    H.clear((-1, 0, front), (0, 2, front))
    H.fill((left, upper, back), (right, upper, front), "stripped_dark_oak_log[axis=x]", hollow=True)
    shapes.gable_roof(H, left, back, right, front, upper+1, roof, ridge="z",
                      overhang=1, gable=interior, cap="spruce_slab", under="spruce_planks")
    for z in (back+2, front-3):
        for x in (left+1, right-1):
            H.put(x, 0, z, "lantern")
    return H


B.cur = "sentiers"
for x in range(-28, 30):
    if abs(x) >= 19:
        for z in range(-2, 3):
            F.put(x, -1, z, rng.choice(path_mix))
for z in range(-30, 27):
    if abs(z) >= 19:
        for x in range(-2, 3):
            F.put(x, -1, z, rng.choice(path_mix))
for x,z in [(-23,-3),(-23,3),(23,-3),(23,3),(-3,-23),(3,-23),(-3,22),(3,22)]:
    F.fill((x,0,z),(x,1,z),"spruce_fence")
    F.put(x,2,z,"lantern")

tavern = house((-32, 0), 3, (13, 15), 5, "dark_oak_stairs", "spruce_planks", "auberge")
for z in (-5, -1, 3):
    for x in (-4, 4):
        tavern.put(x, 0, z, "barrel")
        tavern.put(x, 1, z, "candle[candles=2,lit=true]")
tavern.fill((2,0,-6),(3,11,-5),"bricks")
tavern.put(2,12,-5,"campfire")

chapel = house((0,-34), 0, (11, 15), 7, "deepslate_tile_stairs", "stone_bricks", "chapelle")
chapel.fill((4,0,-7),(8,11,-3),"tuff_bricks",hollow=True)
for x,z in ((4,-7),(4,-3),(8,-7),(8,-3)):
    chapel.fill((x,11,z),(x,14,z),"stone_bricks")
for x in (5,6,7):
    chapel.clear((x,12,-7),(x,13,-7))
shapes.pyramid_roof(chapel, 4, -7, 8, -3, 15, "deepslate_tile_stairs")
chapel.put(6,13,-5,"bell[attachment=ceiling]")
chapel.fill((5,14,-5),(7,14,-5),"stripped_spruce_log[axis=x]")
for z in (-5,-2,1):
    for x in (-2,2):
        chapel.put(x,0,z,"spruce_stairs[facing=south]")

forge = house((31, 1), 1, (11, 13), 4, "spruce_stairs", "tuff_bricks", "forge")
forge.fill((1,0,-6),(3,7,-5),"cobbled_deepslate")
forge.put(2,8,-5,"campfire")
for x in (-3,-1):
    forge.put(x,0,-4,"blast_furnace[facing=south,lit=true]")
forge.put(3,0,1,"anvil")
forge.put(3,0,-1,"smithing_table")

B.cur = "galerie"
for x in (-12,-4,4,12):
    for z in (27,32):
        F.fill((x,0,z),(x,4,z),"stripped_spruce_log")
F.fill((-12,4,27),(12,4,32),"spruce_planks")
F.fill((-12,5,27),(12,5,27),"spruce_fence")
F.fill((-12,5,32),(12,5,32),"spruce_fence")
F.fill((12,5,28),(12,5,31),"spruce_fence")
for rise in range(5):
    F.fill((-17+rise,0,29),(-17+rise,rise,30),"spruce_planks")
    F.fill((-17+rise,rise,29),(-17+rise,rise,30),"spruce_stairs[facing=east]")
for x in (-12,-4,4,12):
    F.put(x,6,27,"lantern")
    F.put(x,6,32,"lantern")

B.cur = "lisiere"
sites = [(x,z) for x in range(-49,50,6) for z in range(-48,48,6)
         if (abs(x) >= 40 or abs(z) >= 40) and rng.random() < .69]
for x,z in sites:
    if (abs(x) < 9 and z < -39) or (abs(z) < 6 and x > 39):
        continue
    nature.conifer(F, x, z, height=rng.randrange(8,15))

B.notes.extend(["Prototype artistique original : 24 sièges, auberge, forge, chapelle, galerie.",
                "Éclairage extérieur et intérieur à évaluer dans le client, mode paisible pour la maquette."])
