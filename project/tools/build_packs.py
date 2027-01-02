"""Generates every built-in texture pack into src/main/resources/resourcepacks/<pack>/.

Run:  python3 tools/build_packs.py     (needs Pillow + numpy; the PNGs are committed, so the Gradle build does not need Python)
"""
import json
import math
import os
import shutil
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(HERE, 'tex'))

from PIL import Image, ImageDraw  # noqa: E402
import blocks, food, melee, totems  # noqa: E402
from common import Canvas, rgb, mix  # noqa: E402

ROOT = os.path.abspath(os.path.join(HERE, '..', 'src', 'main', 'resources', 'resourcepacks'))
# resource pack format of 1.21.11 is 75; the range is wide on purpose so a pack never shows up as "incompatible"
MCMETA = {"pack": {"description": "", "min_format": 69, "max_format": 99}}
ICON_COLORS = {'melee': '#6FD3FF', 'food': '#FFB84D', 'crystal': '#FF6B9A', 'anchor': '#8B5CF6',
               'totem': '#FFD23A', 'fire': '#FF7A1A', 'glint': '#E3263A'}
PACK_NAMES = {}


def pack_dir(name, desc):
    d = os.path.join(ROOT, name)
    if os.path.isdir(d):
        shutil.rmtree(d)
    os.makedirs(d)
    meta = json.loads(json.dumps(MCMETA))
    meta['pack']['description'] = desc
    with open(os.path.join(d, 'pack.mcmeta'), 'w') as f:
        json.dump(meta, f, indent=2)
    # little pack icon: dark tile with a coloured glyph block
    cat = name.split('_')[1]
    im = Image.new('RGBA', (64, 64), (18, 18, 26, 255))
    dr = ImageDraw.Draw(im)
    c = rgb(ICON_COLORS.get(cat, '#FFFFFF'))
    dr.rounded_rectangle([6, 6, 57, 57], radius=12, outline=c + (255,), width=3)
    dr.ellipse([22, 22, 41, 41], fill=c + (255,))
    im.save(os.path.join(d, 'pack.png'))
    return d


def tex(pack_root, rel, canvas_or_img):
    path = os.path.join(pack_root, 'assets', 'minecraft', 'textures', rel)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img = canvas_or_img.image() if hasattr(canvas_or_img, 'image') else canvas_or_img
    img.save(path)


count = 0


def put(root, rel, obj):
    global count
    tex(root, rel, obj)
    count += 1


# ---------------------------------------------------------------- melee
for style, label in (('anime', 'Anime Edge'), ('crystal', 'Crystal Forge'), ('classic', 'Pixel Classic')):
    r = pack_dir(f'tw_melee_{style}', f'TEMPEST CLIENT - melee weapons: {label}')
    for m in melee.MATS:
        for kind, fn in melee.MAKERS.items():
            put(r, f'item/{m}_{kind}.png', fn(m, style))
    put(r, 'item/mace.png', melee.mace('netherite', style))
    put(r, 'item/trident.png', melee.trident('diamond', style))

# ---------------------------------------------------------------- food
for style, label in (('juicy', 'Juicy Shine'), ('pastel', 'Pastel Cute'), ('retro', 'Retro Bite')):
    r = pack_dir(f'tw_food_{style}', f'TEMPEST CLIENT - foods: {label}')
    for name, cv in food.make(style).items():
        put(r, f'item/{name}.png', cv)

# ---------------------------------------------------------------- end crystal
for kind, label in (('amethyst', 'Amethyst'), ('ruby', 'Ruby'), ('aqua', 'Aqua Prism')):
    r = pack_dir(f'tw_crystal_{kind}', f'TEMPEST CLIENT - end crystal: {label}')
    put(r, 'entity/end_crystal/end_crystal.png', blocks.crystal(kind))

# ---------------------------------------------------------------- respawn anchor
for kind, label in (('void', 'Void Rune'), ('ember', 'Ember Rune'), ('frost', 'Frost Rune')):
    r = pack_dir(f'tw_anchor_{kind}', f'TEMPEST CLIENT - respawn anchor: {label}')
    for name, cv in blocks.anchor(kind).items():
        put(r, f'block/respawn_anchor_{name}.png', cv)

# ---------------------------------------------------------------- totems
for key, fn in totems.TOTEMS.items():
    r = pack_dir(f'tw_totem_{key}', f'TEMPEST CLIENT - totem: {key}')
    put(r, 'item/totem_of_undying.png', fn())

# ---------------------------------------------------------------- fire (animated 16-frame strips)
for name, (h, _c, _s) in blocks.FIRES.items():
    label = f'low fire, {h} px' if name.startswith('low') else name
    r = pack_dir(f'tw_fire_{name}', f'TEMPEST CLIENT - fire: {label}')
    for variant in (0, 1):
        put(r, f'block/fire_{variant}.png', blocks.fire_strip(name, variant))
        with open(os.path.join(r, 'assets', 'minecraft', 'textures', 'block', f'fire_{variant}.png.mcmeta'), 'w') as f:
            json.dump({"animation": {"frametime": 2}}, f)

# ---------------------------------------------------------------- enchantment glint (added on top of items, black = none)
for key, color in (('crimson', (227, 38, 58)), ('cyan', (60, 200, 255)), ('gold', (255, 196, 60))):
    r = pack_dir(f'tw_glint_{key}', f'TEMPEST CLIENT - enchantment glint: {key}')
    im = Image.new('RGBA', (64, 64))
    for x in range(64):
        for y in range(64):
            band = max(0.0, math.sin((x + y) * math.pi / 16) * 0.8 + math.sin((x - 2 * y) * math.pi / 32) * 0.35)
            im.putpixel((x, y), tuple(min(255, int(v * band * 0.75)) for v in color) + (255,))
    os.makedirs(os.path.join(r, 'assets', 'minecraft', 'textures', 'misc'), exist_ok=True)
    for name in ('enchanted_glint_item', 'enchanted_glint_armor'):
        path = os.path.join(r, 'assets', 'minecraft', 'textures', 'misc', name + '.png')
        im.save(path)
        with open(path + '.mcmeta', 'w') as f:
            json.dump({"texture": {"blur": True}}, f)

print('packs:', len([d for d in os.listdir(ROOT)]), ' textures:', count)
