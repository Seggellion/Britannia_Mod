"""Original short scored loaf/bowl meshes and stage palettes; existing oven/pitcher sources preserved."""
from pathlib import Path
import copy
import json
import random
from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
A = ROOT / 'src/main/resources/assets/britannia_mod'


def write(relative, data):
    path = A / relative
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2) + '\n', encoding='utf-8', newline='\n')


def box(low, high, texture='#crust', top=None):
    faces = {side: {'uv': [0, 0, 16, 16], 'texture': texture}
             for side in ('north', 'east', 'south', 'west', 'up', 'down')}
    if top:
        faces['up']['texture'] = top
    return {'from': low, 'to': high, 'faces': faces}


DISPLAY = {'gui': {'rotation': [25, 35, 0], 'translation': [0, 3, 0], 'scale': [1.2]*3},
           'ground': {'translation': [0, 3, 0], 'scale': [.75]*3},
           'fixed': {'rotation': [0, 0, 0], 'translation': [0, 0, 0], 'scale': [1]*3},
           'thirdperson_righthand': {'rotation': [70, 0, 0], 'translation': [0, 3, 1], 'scale': [.7]*3},
           'firstperson_righthand': {'rotation': [0, -30, 0], 'translation': [0, 8, 1], 'scale': [.8]*3}}
DISPLAY['thirdperson_lefthand'] = copy.deepcopy(DISPLAY['thirdperson_righthand'])
DISPLAY['firstperson_lefthand'] = copy.deepcopy(DISPLAY['firstperson_righthand'])
DISPLAY['firstperson_lefthand']['rotation'][1] = 30
DISPLAY['head'] = {'rotation': [0, 0, 0], 'translation': [0, 0, 0], 'scale': [1]*3}

PALETTES = [(222, 211, 166), (232, 219, 178), (215, 184, 125), (199, 146, 67),
            (172, 104, 35), (117, 64, 26), (55, 35, 26), (23, 21, 20)]
for stage, base in enumerate(PALETTES):
    rng = random.Random(1906)
    image = Image.new('RGB', (32, 16))
    for y in range(16):
        for x in range(32):
            delta = rng.choice((-9, -4, 0, 0, 4, 7)) + (28 if x >= 16 and stage < 6 else 5 if x >= 16 else 0)
            image.putpixel((x, y), tuple(max(0, min(255, v + delta)) for v in base))
    path = A / f'textures/item/baking/loaf_{stage}.png'
    path.parent.mkdir(parents=True, exist_ok=True)
    image.save(path)
    elements = [box([3, 0, 4], [13, 1.5, 12]), box([3.5, 1.5, 4.5], [12.5, 3, 11.5], top='#cut')]
    # Four raised crust bands leave three recessed, lighter scoring channels in the short crown.
    for low, high in ((4, 5.6), (6.2, 7.8), (8.4, 10), (10.6, 12)):
        elements.append(box([low, 3, 5], [high, 4, 11]))
    for element in elements:
        for face in element['faces'].values():
            face['uv'] = [8, 0, 16, 16] if face['texture'] == '#cut' else [0, 0, 8, 16]
    # A generated/handheld ancestor invokes ItemModelGenerator and discards explicit elements.
    # Keep a block-model root so every display context bakes the same scored 3D mesh.
    write(f'models/item/baking/loaf_{stage}.json', {'parent': 'minecraft:block/block',
          'textures': {'crust': f'britannia_mod:item/baking/loaf_{stage}', 'cut': f'britannia_mod:item/baking/loaf_{stage}',
                       'particle': f'britannia_mod:item/baking/loaf_{stage}'}, 'elements': elements, 'display': DISPLAY})
write('models/item/staged_loaf.json', {'parent': 'britannia_mod:item/baking/loaf_0',
      'overrides': [{'predicate': {'britannia_mod:bread_stage': stage}, 'model': f'britannia_mod:item/baking/loaf_{stage}'} for stage in range(1, 8)]})

# One paid bowl; the same mesh resolves in the cavity, hand and dropped item.
for stage, color in enumerate(((80, 121, 148), (159, 143, 84), (174, 116, 45))):
    image = Image.new('RGB', (16, 16), color)
    for x, y in ((2, 3), (6, 4), (10, 3), (4, 8), (11, 10), (8, 13), (1, 12)):
        for dx in range(2):
            image.putpixel((x + dx, y), (205, 172, 104) if stage < 2 else (121, 78, 31))
    image.save(A / f'textures/item/baking/barley_state_{stage}.png')
    elements = [box([4, 0, 4], [12, .5, 12], '#wood'), box([3, .5, 4], [4, 4, 12], '#wood'),
                box([12, .5, 4], [13, 4, 12], '#wood'), box([4, .5, 4], [12, 4, 5], '#wood'),
                box([4, .5, 11], [12, 4, 12], '#wood'),
                {'from': [4, 2.8, 5], 'to': [12, 2.8, 11], 'faces': {'up': {'uv': [0, 0, 16, 16], 'texture': '#contents'}}}]
    write(f'models/item/baking/barley_state_{stage}.json', {'textures': {'wood': 'minecraft:block/oak_planks',
          'contents': f'britannia_mod:item/baking/barley_state_{stage}', 'particle': 'minecraft:block/oak_planks'}, 'elements': elements, 'display': DISPLAY})
write('models/item/soaking_barley_bowl.json', {'parent': 'britannia_mod:item/baking/barley_state_0', 'overrides': [
    {'predicate': {'britannia_mod:barley_state': stage}, 'model': f'britannia_mod:item/baking/barley_state_{stage}'} for stage in (1, 2)]})

pitcher = json.loads((A / 'models/block/pitcher_empty.json').read_text(encoding='utf-8'))
for units, height in ((1, 3), (2, 5)):
    model = copy.deepcopy(pitcher)
    model['textures']['water'] = 'britannia_mod:block/pitcher_water'
    model['elements'].append({'from': [6.5, height, 6.5], 'to': [9.5, height, 9.5],
        'faces': {'up': {'uv': [0, 0, 3, 3], 'texture': '#water'}}})
    write(f'models/item/baking/pitcher_water_{units}.json', model)
write('models/item/pitcher_empty.json', {'parent': 'britannia_mod:block/pitcher_empty', 'overrides': [
    {'predicate': {'britannia_mod:water_units': units}, 'model': f'britannia_mod:item/baking/pitcher_water_{units}'} for units in (1, 2)]})
write('models/block/oven_baking_content.json', {'textures': {'particle': 'minecraft:block/oak_planks'}, 'elements': []})
write('blockstates/oven_baking_content.json', {'variants': {'': {'model': 'britannia_mod:block/oven_baking_content'}}})
for kind, duration in (('bread', 4200), ('barley', 1200)):
    p = ROOT / f'src/main/resources/data/britannia_mod/recipe/oven_baking/{kind}.json'
    p.parent.mkdir(parents=True, exist_ok=True)
    p.write_text(json.dumps({'type': 'britannia_mod:oven_baking', 'kind': kind, 'duration': duration}, indent=2) + '\n', encoding='utf-8', newline='\n')
print('Generated eight scored loaf stages, three barley appearances, two pitcher levels and two oven recipes')
