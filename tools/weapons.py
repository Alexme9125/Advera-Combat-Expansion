#!/usr/bin/env python3
"""Build the two optional Epic Fight packs and validate the hand-maintained inventory."""
from __future__ import annotations

import argparse
import csv
import json
import re
from collections import Counter
from pathlib import Path
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1]
MAPPING = ROOT / 'spec' / 'weapons' / 'mapping.csv'
PACKS = {'forge': (15, 15), 'neoforge': (48, 34)}
MODS = {'twilightforest', 'aether', 'cataclysm', 'iceandfire', 'mhera', 'avera'}
# Epic Fight modifiers are added to a combatant's base stats. Do not assign vanilla
# damage, speed, reach or cooldown here: these are already defined by the source items.
# Each profile gives (impact, armor penetration %, additional strikes).
VALUES = {
    'sword':    {'light': (.55, 0, 1), 'steel': (.9, 0, 1), 'gem': (1.15, 5, 1),
                 'heavy': (1.3, 10, 1), 'energy': (.95, 0, 1), 'fragile': (.3, 0, 0),
                 'sweep': (0, 0, 1)},
    'axe':      {'light': (.9, 8, 0), 'steel': (1.25, 18, 0), 'gem': (1.6, 26, 0),
                 'heavy': (1.9, 32, 0), 'hammer': (2.65, 26, 0), 'powered': (1.6, 20, 0)},
    'pickaxe':  {'light': (.45, 5, 0), 'steel': (.6, 12, 0), 'gem': (.7, 18, 0),
                 'heavy': (.8, 22, 0), 'giant': (1.7, 22, 0), 'powered': (.85, 20, 0)},
    'shovel':   {'light': (.9, 0, 0), 'steel': (1.5, 0, 0), 'gem': (1.9, 0, 0),
                 'heavy': (2.25, 5, 0)},
    'hoe':      {'light': (-.35, 0, 0), 'steel': (-.2, 0, 0), 'gem': (-.1, 0, 0),
                 'heavy': (0, 0, 0)},
    'greatsword': {'heavy': (3.6, 16, 3), 'giant': (3.9, 14, 3)},
    'longsword': {'heavy': (2.45, 9, 2)},
    'fist':     {'light': (.6, 0, 0), 'heavy': (1.25, 5, 0)},
    'trident':  {'steel': (1.1, 0, 1), 'gem': (1.3, 0, 2), 'heavy': (1.5, 5, 2)},
    'crossbow': {'ranged': (.45, 0, 0)},
    'bow':      {'ranged': (.5, 0, 0), 'native': None},
    'shield':   {'native': None},
}
# Support both of Epic Fight's weapon styles. A lance thrust pierces, the
# two-handed sweep trades penetration for area. Daggers favor paired attacks.
STYLES = {
    'spear': {'light': ((.65, 5, 0), (.65, 0, 1)),
              'gem': ((1.95, 18, 1), (1.7, 6, 2)),
              'heavy': ((2.5, 20, 1), (2.2, 8, 3))},
    'dagger': {'light': ((.25, 0, 0), (.25, 0, 0)),
               'steel': ((.55, 4, 0), (.55, 4, 1)),
               'gem': ((.7, 8, 0), (.7, 8, 1))},
}
COLORS = {
    'wood': 'b99670', 'bronze': 'e9a46d', 'forest': '9abe75', 'steel': 'a7b5c8',
    'gold': 'ffdb80', 'flame': 'ff914e', 'ice': '86d9fa', 'storm': 'd1a8ff',
    'rose': 'ffabce', 'violet': '9984de', 'blood': 'd65c78', 'bone': 'f2d9b8',
    'glass': 'd9f4f5', 'radiant': 'ffbb67',
}
EDGES = {'dagger': .56, 'sword': .97, 'longsword': 1.23, 'greatsword': 1.52,
         'axe': .88, 'pickaxe': .88, 'spear': 1.55, 'trident': 1.25,
         'hoe': .84, 'shovel': .87, 'fist': .42}
# Tools only need skins. The sword also needs a capability for its second melee target.
# The radiant trident inherits both its renderer and its trail from TridentItem.
RADIANT_TOOLS = ('axe', 'pickaxe', 'shovel', 'hoe')
INHERITED = {'avera:radiant_copper_' + kind
             for kind in (*RADIANT_TOOLS, 'bow', 'crossbow', 'trident')}
SABERS = {'mhera:nano_saber', 'mhera:quantum_saber'}
KEY = re.compile('[a-z0-9_]+')
SKINS = {'native', 'switch', 'shield', 'beam', 'gun', 'bow'} | set(COLORS)
SKINS.update(f'{base}+{color}' for base in ('native', 'throw') for color in COLORS)


def check(test, message):
    if not test:
        raise ValueError(message)


def modifiers(values):
    impact, penetration, strikes = values
    check(-.5 <= impact <= 4 and 0 <= penetration <= 35 and 0 <= strikes <= 3, values)
    return {'impact': impact, 'armor_negation': penetration, 'max_strikes': strikes}


def weapon(kind, profile):
    cap = {'type': 'epicfight:' + kind}
    if kind in STYLES:
        one, two = STYLES[kind][profile]
        cap['attributes'] = {'one_hand': modifiers(one), 'two_hand': modifiers(two)}
    else:
        stats = VALUES[kind][profile]
        if stats is not None:
            cap['attributes'] = {'common': modifiers(stats)}
    return cap


def skin(kind, style):
    # Do not leave a fixed glowing trail when a powered saber is switched off.
    if style == 'switch':
        return None
    if style == 'native':
        return {'force_vanilla_first_person': True}
    if style == 'shield':
        return {'renderer': 'minecraft:shield'}
    if style in ('gun', 'beam', 'bow'):
        # Keep the original item's model and first-person renderer on launchers.
        hold = ({'rotation': [-90, -7.5, 0], 'translation': [.055, 0, -.14]}
                if style == 'bow' else {'rotation': [0, 0, 0]})
        return {'renderer': 'minecraft:ranged', 'force_vanilla_first_person': style != 'bow',
                'transforms': {'offhand': {'Tool_L': hold, 'Tool_R': hold}}}
    # Only refer to Epic Fight's installed particle by ID. No third-party art is bundled.
    base, _, color = style.rpartition('+')
    length = EDGES[kind]
    tip_only = kind in ('axe', 'pickaxe', 'hoe', 'shovel', 'spear', 'trident')
    trail = {'color': list(bytes.fromhex(COLORS[color])),
             'begin_pos': [0, 0, -round(length * (.62 if tip_only else .2), 3)],
             'end_pos': [0, -.06, -length],
             'lifetime': 2 if kind == 'fist' else 3 if length < 1.05 else 4,
             'interpolations': 5 if length < 1.05 else 7,
             'texture_path': 'epicfight:textures/particle/swing_trail.png',
             'particle_type': 'epicfight:swing_trail'}
    display = {'trail': trail}
    if base in ('native', 'throw'):
        display['force_vanilla_first_person'] = True
    if base == 'throw':
        display['renderer'] = 'minecraft:trident'
    return display


def inventory(platform):
    entries = {}
    with MAPPING.open(encoding='utf-8', newline='') as stream:
        for line, row in enumerate(csv.DictReader(stream), 2):
            mod, target, kind, profile, style, items = row.values()
            check(target in {'both', *PACKS} and mod in MODS and style in SKINS, f'Row {line}')
            if target not in ('both', platform):
                continue
            for item in items.split():
                key = f'{mod}:{item}'
                check(KEY.fullmatch(item) and key not in entries, f'Invalid or duplicate: {key}')
                check('types' not in item and 'item_keyword' not in item, f'EF ignores: {key}')
                check((style in ('gun', 'beam')) == (kind == 'crossbow'), key)
                check((style == 'switch') == (key in SABERS), key)
                check(style.startswith('throw+') == (kind == 'trident'), key)
                display = skin(kind, style)
                melee = kind not in ('bow', 'crossbow', 'shield')
                check(('trail' in (display or {})) == (melee and key not in SABERS),
                      f'Missing or unexpected swing trail: {key}')
                if key == 'aether:valkyrie_lance':
                    # Its native third-person transform already points down the tool's -Z axis.
                    # Leave out the usual -90° pitch and centre the shaft on either palm.
                    hold = {'translation': [0, -.0625, -.13], 'rotation': [0, 0, 0]}
                    display['transforms'] = {hand: {'Tool_R': hold, 'Tool_L': hold}
                                             for hand in ('mainhand', 'offhand')}
                entries[key] = (weapon(kind, profile), display, style)
    swords = SABERS | {'avera:radiant_copper_sword'}
    if platform == 'neoforge':
        swords.add('twilightforest:stale_bread')
    for key in swords:
        check(entries[key][0]['type'] == 'epicfight:sword', key)
    # Epic Fight starts at one target. Only the fragile glass sword is single-target.
    for key, (cap, _, _) in entries.items():
        if cap['type'] == 'epicfight:sword':
            extra = 0 if key == 'twilightforest:glass_sword' else 1
            check(cap['attributes']['common']['max_strikes'] == extra, f'Wrong strike count: {key}')
    # Treat the knife like the ice bomb. Its owning mod handles the instant throw.
    check(entries['aether:lightning_knife'] == entries['twilightforest:ice_bomb'],
          'The lightning knife must not gain dagger attacks or a melee trail')
    # Keep the BOW-pose bridge in sync. The mining laser is instantaneous.
    bridge = ROOT / 'src/shared/src/main/java/com/advera/aif/weapon/LauncherMotions.java'
    launchers = set(re.findall(r'ResourceLocation\.parse\("([^"]+)"\)', bridge.read_text().split('private static final Map', 1)[0]))
    check(launchers == {key for key, entry in entries.items() if entry[2] == 'gun'}, bridge)
    check({key.split(':')[0] for key in entries} == MODS, platform)
    check(any('myrmex' in key for key in entries) == (platform == 'forge'), platform)
    return entries


def files(platform, entries):
    root = ROOT / 'src' / platform / 'generated/resources'
    data, assets = root / 'aif_weapons', root / 'aif_skins'
    for pack, fmt in zip((data, assets), PACKS[platform]):
        yield pack / 'pack.mcmeta', {'pack': {'pack_format': fmt, 'description': 'Advera Combat Expansion'}}
    yield data / 'index.json', {key: cap['type'] for key, (cap, _, _) in entries.items()}
    skins = {key: (display, style) for key, (_, display, style) in entries.items() if display}
    for kind in RADIANT_TOOLS:
        key = 'avera:radiant_copper_' + kind
        check(key not in entries, key)
        skins[key] = (skin(kind, 'radiant'), 'radiant')
    yield assets / 'index.json', {key: style for key, (_, style) in skins.items()}
    for key, (cap, display, _) in entries.items():
        mod, item = key.split(':')
        yield data / 'data' / mod / 'capabilities/weapons' / (item + '.json'), cap
    for key, (display, _) in skins.items():
        mod, item = key.split(':')
        yield assets / 'assets' / mod / 'item_skins' / (item + '.json'), display


def build(platform, verify):
    entries = inventory(platform)
    expected = dict(files(platform, entries))
    for path, payload in expected.items():
        content = json.dumps(payload, indent=2, ensure_ascii=False) + '\n'
        if path.is_file() and path.read_text(encoding='utf-8') == content:
            continue
        check(not verify, f'Missing or outdated: {path}')
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(content, encoding='utf-8')
    # Do not silently delete or reuse stale definitions.
    root = ROOT / 'src' / platform / 'generated/resources'
    for pack in ('aif_weapons', 'aif_skins'):
        for path in (root / pack).rglob('*.json'):
            check(path in expected, f'Unexpected generated file: {path}')
    count = Counter(key.split(':')[0] for key in entries)
    skins = expected[root / 'aif_skins/index.json']
    trails = sum('trail' in data for path, data in expected.items() if path.parent.name == 'item_skins')
    print(f'{platform}: {len(entries)} capabilities, {len(skins)} skins, {trails} swing trails,'
          f' {len(SABERS)} switchable sabers. {dict(count)}')
    return entries



def audit_sources(source, platform, entries):
    """Confirm exact registry names, including the enum-generated troll equipment."""
    forge = platform == 'forge'
    version = '1.20.1' if forge else '1.21.1'
    registers = {
        'twilightforest': ('tf', 'TFItems'),
        'aether': ('aether', 'AetherItems'),
        'cataclysm': ('cat', 'ModItems'),
        'iceandfire': ('iaf', 'IafItemRegistry' if forge else 'IafItems'),
    }
    for mod, (prefix, cls) in registers.items():
        root = source / f'{prefix}-{version}/src/main/java'
        text = next(root.rglob(cls + '.java')).read_text(encoding='utf-8')
        names = set(re.findall(r'\b(?:register|registerItem|registerToolOrWeapon)\("([a-z0-9_]+)"', text))
        if mod == 'iceandfire':
            path = next(root.rglob('EnumTroll.java' if forge else 'TrollType.java'))
            troll = path.read_text(encoding='utf-8')
            check('"troll_weapon_"' in troll, path)
            block = re.search(r'enum (?:Builtin)?Weapon[^{]*\{([^;]+);', troll).group(1)
            names.update('troll_weapon_' + s.strip().lower() for s in block.split(','))
        expected = {key.split(':')[1] for key in entries if key.startswith(mod + ':')}
        check(expected <= names, f'{version} {mod} not registered: {sorted(expected - names)}')
    epic = source / f'ef-{version}/src/main/java'
    types = next(epic.rglob('WeaponTypeReloadListener.java' if forge
                            else 'EpicFightItemCapabilityPresets.java')).read_text(encoding='utf-8')
    allowed = set(re.findall(r'(?:identifier|registerWeapon)\("([a-z_]+)"', types))
    actual = {cap['type'].split(':')[1] for cap, _, _ in entries.values()}
    check(actual <= allowed, f'{version} unknown Epic Fight types: {sorted(actual - allowed)}')
    print(f'  {version} checked four source registries and {len(actual)} Epic Fight presets')


def audit(jar, mod, entries):
    # Resource evidence complements the live registry filter; it is not a registry dump.
    with ZipFile(jar) as lib:
        models = {name for name in lib.namelist() if name.startswith(f'assets/{mod}/models/item/')}
        mapped = [key.split(':')[1] for key in entries if key.startswith(mod + ':')]
        check(models and mapped, f'No models or unknown namespace: {jar} {mod}')
        absent = [item for item in mapped if f'assets/{mod}/models/item/{item}.json' not in models]
        print(f'  {jar.name}: {len(mapped) - len(absent)}/{len(mapped)} model IDs, absent={absent}')
        check(not absent or (mod == 'mhera' and absent == ['quantum_saber']), absent)
        tags = re.compile(r'data/[^/]+/tags/items?/(?:tools/|enchantable/)?'
                          r'(?:swords?|axes?|pickaxes?|shovels?|hoes?|bows?|crossbows?|shields?|'
                          r'tridents?|hammers?|lances?|melee_weapon|ranged_weapon)\.json')
        for file in filter(tags.fullmatch, lib.namelist()):
            for value in json.loads(lib.read(file))['values']:
                key = value if isinstance(value, str) else value['id']
                if key.startswith(mod + ':'):
                    check(key in entries or key in INHERITED, f'{jar.name} {file} unmapped: {key}')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--check', action='store_true', help='Fail if a generated file differs')
    parser.add_argument('--upstream', type=Path, help='Directory of versioned upstream checkouts')
    parser.add_argument('--jar', action='append', nargs=3, default=[], metavar=('PLATFORM', 'MOD', 'JAR'),
                        help='Compare mapped IDs with item model paths in an installed JAR')
    args = parser.parse_args()
    inventories = {platform: build(platform, args.check) for platform in PACKS}
    if args.upstream:
        for platform, entries in inventories.items():
            audit_sources(args.upstream, platform, entries)
    for platform, mod, jar in args.jar:
        audit(Path(jar), mod, inventories[platform])


if __name__ == '__main__':
    main()
