#!/usr/bin/env python3
"""Verify the catalog for each platform and the release archives without Minecraft."""
import argparse
import collections
import json
import math
from pathlib import Path
import re
import subprocess
import tempfile
import sys
import zipfile

ROOT = Path(__file__).resolve().parents[1]
CAT = ROOT / 'spec' / 'mobs'
sys.path.insert(0, str(CAT))
from motion_schema import attacks

EXPECTED = {20: (85,153,196,198), 21:(80,141,183,185)}
EXCLUDE = {
    'twilightforest': 'naga lich minoshroom hydra knight_phantom ur_ghast alpha_yeti snow_queen plateau_boss',
    'aether': 'slider valkyrie_queen sun_spirit',
    'cataclysm': ('ignis netherite_monstrosity ender_guardian the_harbinger the_leviathan ancient_remnant '
                  'maledictus scylla amethyst_crab aptrgangr clawdian coral_golem coralssus ender_golem '
                  'ignited_berserker ignited_revenant kobolediator the_prowler wadjet'),
    'iceandfire': 'fire_dragon ice_dragon lightning_dragon hydra cyclops gorgon sea_serpent myrmex_queen dread_queen',
}


def require(condition, tag):
    if not condition:
        raise ValueError(tag)


def check_profiles(version):
    expected, count, _, _ = EXPECTED[version]
    fighters, animations, patterns = set(), set(), {}
    modes = collections.Counter()
    for mod, omitted in EXCLUDE.items():
        data = json.loads((CAT / (mod + '.json')).read_text(encoding='utf-8'))
        for row in data:
            require(set(row['versions']) <= {20,21} and row['versions'], row['id'])
            if version not in row['versions']:
                continue
            name = mod + ':' + row['id']
            require(row['id'] not in omitted.split() and name not in fighters, name)
            fighters.add(name)
            require(row['mode'] in {'native','melee','ranged'}, name)
            require(row['rig'] in {'biped','hoglin','spider','vex','golem','ravager'}, name)
            require(row['speed'] >= 0 and row['reach'] > 0 and row['cooldown'] > 0, name)
            require(row['moves'] and row['note'].strip(), name)
            if row['mode'] == 'native':
                require(row['signal'] in {'getAnimationTick','getAttackState','contact','isAwake',
                        'isThrowing','swing','getAttackTimer','getChargeTime','projectile','hasPrey'}, name)
            modes['scheduled' if row.get('nativeMelee') else row['mode']] += 1
            for move in attacks(row):
                key = name + '/' + move['name']
                require(re.fullmatch('[a-z0-9_]+',move['name']) and key not in animations, key)
                animations.add(key)
                require(all(type(move[k]) is int and move[k]>0 for k in ('windup','active','recovery')),key)
                require(0 <= move['lunge'] <= .6 and move['bones'], key)
                require(all(abs(move[k]) <= 180 for k in ('yaw','pitch','roll')),key)
                for bone, frames in move['bones'].items():
                    require(len(frames)==6 and all(math.isfinite(i) and abs(i)<=180 for i in frames), (key,bone))
                pattern = json.dumps([move[k] for k in ('bones','pitch','yaw','roll','lunge')],sort_keys=True)
                require(pattern not in patterns, (key,patterns.get(pattern)))
                patterns[pattern] = key
    require((len(fighters),len(animations)) == (expected,count), (len(fighters),len(animations)))
    require((modes['melee'], modes['ranged'], modes['scheduled']) == (34,6,12),modes)
    print('1.%s.1: %d fighters / %d distinct moves, %s' % (version, expected, count, dict(modes)))


EXECUTIONS = set('dagger dual_dagger sword dual_sword katana longsword spear axe greatsword hammer fist tool energy quantum dual_quantum energy_red glass'.split())
SHARED = ROOT/'src/shared/src/main'
PACKAGE = SHARED/'java/com/advera/aif'
TRAILS = 'assets/aif/animmodels/animations/execution/data'
TRAIL_VARIANTS = {'energy_red_left': 'energy_red',
                  'quantum_left': 'quantum', 'dual_quantum_left': 'dual_quantum',
                  'dual_dagger_left': 'dual_dagger', 'dual_sword_left': 'dual_sword'}
TRAIL_FILES = EXECUTIONS | TRAIL_VARIANTS.keys()


def check_wikiera(skills, labels, archive):
    root = SHARED / 'resources/assets/aif/era_wiki'
    files = {p.relative_to(root).as_posix(): p.read_bytes() for p in root.rglob('*.json')}
    if archive:
        prefix = 'assets/aif/era_wiki/'
        packaged = {p.removeprefix(prefix): archive.read(p) for p in archive.namelist()
                    if p.startswith(prefix) and p.endswith('.json')}
        require(packaged == files, 'Wikiera resources in JAR differ from sources')

    book = json.loads(files['book.json'])
    require(book['id'] == book['required_mod'] == 'aif', 'Wikiera book must belong to aif')
    categories = {json.loads(raw)['id'] for path, raw in files.items() if path.startswith('categories/')}
    catalogs = []
    for lang, translations in zip(('zh_cn', 'en_us'), labels):
        pages = {Path(path).stem: json.loads(raw) for path, raw in files.items()
                 if path.startswith(f'entries/{lang}/')}
        anchors = set()
        catalog = {}
        for key, page in pages.items():
            require(page['id'] == key and page['category'] in categories, (lang, key))
            sections = [s['id'] for s in page['sections']]
            require(sections and sections[0] == 'overview' and len(set(sections)) == len(sections),
                    (lang, key, 'section IDs'))
            anchors.update(f'aif:{key}#{s}' for s in sections)
            catalog[key] = (page['category'], page['order'], page['icon'], page['item_bindings'], sections)
        catalogs.append(catalog)
        require(book['landing_entry'] + '#overview' in anchors, (lang, 'landing entry'))
        for key, page in pages.items():
            raw = files[f'entries/{lang}/{key}.json'].decode('utf-8')
            for target in re.findall(r'§<link;([^;>]+)', raw):
                require(target in anchors, (lang, key, 'unresolved link', target))
            # Epic Fight stores the skill on a shared item. Only the index owns its item binding.
            require(('epicfight:skillbook' in page['item_bindings']) == (key == 'skill_books'),
                    (lang, key, 'skill book binding'))
        index = files[f'entries/{lang}/skill_books.json'].decode('utf-8')
        for key, category in skills:
            name = translations['skill.aif.' + key]
            require(pages[key]['title'] == name and f'§<link;aif:{key}#overview;{name}>' in index,
                    (lang, key, 'skill book index'))
            require(f'aif:{key}#challenge' in anchors and f'aif:{key}#use' in anchors, (lang, key))
            blocks = [block for section in pages[key]['sections'] for block in section['blocks']]
            require(any(block.get('texture') == f'aif:textures/item/{key}.png' for block in blocks),
                    (lang, key, 'skill book cover'))
            if category == 'IDENTITY':
                require('§<key;key.aif.combat_art>' in files[f'entries/{lang}/{key}.json'].decode('utf-8'),
                        (lang, key, 'combat art key'))
    require(catalogs[0] == catalogs[1], 'Wikiera entries or anchors differ by language')
    print(f'Wikiera: {len(catalogs[0])} bilingual entries and all skill books OK')


def check_manuals(archive=None):
    root = SHARED / 'resources'
    skills = re.findall(r'\("([a-z_]+)", SkillCategories\.([A-Z]+)\)', (PACKAGE / 'Manual.java').read_text())
    require(len(skills) == len(dict(skills)) == 12, skills)
    labels = [json.loads((root / f'assets/aif/lang/{locale}.json').read_text()) for locale in ('zh_cn', 'en_us')]
    names = '听劲 追隙 盘鳞步 镜返 银翼还锋 借风 回潮锚 碎晶三叩 龙摆尾 楔骨 折光 留弧'.split()
    covers = set()
    for (key, category), name in zip(skills, names):
        paths = [
            f'assets/aif/textures/gui/skills/{category.lower()}/{key}.png',
            f'assets/aif/textures/item/{key}.png',
            f'assets/aif/models/item/{key}.json',
            f'data/aif/skill_parameters/{key}.json',
        ]
        for path in paths:
            raw = (root / path).read_bytes()
            if archive:
                require(archive.read(path) == raw, path)
            if path.endswith('.png'):
                require(raw[:4] == bytes.fromhex('89504e47') and raw[16:24] == bytes.fromhex('0000002000000020'), path)
            else:
                json.loads(raw)
        covers.add((root / paths[1]).read_bytes())
        require(json.loads((root / paths[2]).read_text())['textures']['layer0'] == 'aif:item/' + key, key)
        for lang in labels:
            require(lang['skill.aif.' + key] and lang['skill.aif.' + key + '.tooltip'], key)
        require(labels[0]['skill.aif.' + key] == name, key)
    require(len(covers) == 12, 'Duplicate book covers')
    check_wikiera(skills, labels, archive)
    if archive:
        for cls in ('Manual', 'ManualPlatform', 'ManualMotions', 'ManualRewards', 'ManualCombat', 'ManualStrike', 'ManualTravel', 'ManualProjectiles', 'client/ManualKeys'):
            require(f'com/advera/aif/{cls}.class' in archive.namelist(), cls)
    print('All 12 manuals, models, icons, parameters and translations OK')


def check_poise():
    targets = (PACKAGE/'PoiseTargets.java').read_text(encoding='utf-8')
    for mod, names in EXCLUDE.items():
        for entity in names.split():
            require(f'"{mod}:{entity}"' in targets, 'Missing boss exclusion: '+entity)
    supported = set(re.findall(r'IDS.put\("([a-z0-9_:]+)"', (PACKAGE/'BossCatalog.java').read_text()))
    required = {mod+':'+name for mod, names in EXCLUDE.items() for name in names.split()}
    require(len(supported)==38 and required-{'twilightforest:plateau_boss','iceandfire:dread_queen'}==supported, 'Boss encounter list')
    audio = SHARED / 'resources/assets/aif'
    manifest = json.loads((audio/'sounds.json').read_text(encoding='utf8'))
    for cue in ('slash','pierce','shatter','slam'):
        event = manifest['execution.'+cue]
        require(event['sounds'] == ['aif:execution/'+cue], cue)
        for lang in ('en_us','zh_cn'):
            require(event['subtitle'] in json.loads((audio/f'lang/{lang}.json').read_text(encoding='utf8')), cue)
        raw = (audio/f'sounds/execution/{cue}.ogg').read_bytes()
        # One mono Vorbis stream for positional playback.
        require(raw.startswith(b'OggS') and b'\x01vorbis\x00\x00\x00\x00\x01' in raw[:80],cue)
    for name in ('hit','guard','fold','thrust','bind','release'):
        event = manifest['saber.'+name]
        require(len(event['sounds']) == (3 if name in {'hit','guard'} else 1),name)
        for lang in ('en_us','zh_cn'):
            require(event['subtitle'] in json.loads((audio/f'lang/{lang}.json').read_text(encoding='utf8')),name)
        for clip in event['sounds']:
            raw = (audio/'sounds'/(clip.split(':')[1]+'.ogg')).read_bytes()
            require(raw.startswith(b'OggS') and b'\x01vorbis\x00\x00\x00\x00\x01' in raw[:80],clip)
    choreography = (PACKAGE/'ExecutionChoreography.java').read_text(encoding='utf8')
    durations = {key:int(ticks)/20 for key,ticks in re.findall(r'move\(\s*"([a-z_]+)",\s*(\d+),',choreography)}
    require(set(durations)==EXECUTIONS, 'missing motion length')
    folder = SHARED / 'resources' / TRAILS
    require({p.stem for p in folder.glob('*.json')} == TRAIL_FILES, 'execution catalog')
    for file in folder.glob('*.json'):
        move = json.loads(file.read_text(encoding='utf-8'))
        require(move['priority']=='HIGHEST', file)
        base = TRAIL_VARIANTS.get(file.stem, file.stem)
        if base in {'quantum', 'dual_quantum', 'energy_red'}:
            # BladeTrail samples each item, including mixed dyes, mirrored hands and early kills.
            require(not move.get('trail_effects'), 'static trail would cover a dyed blade')
        if base in {'dual_dagger', 'dual_sword'}:
            times = (5, 9, 13, 23) if base == 'dual_dagger' else (7, 13, 24)
            strokes = move['trail_effects']
            require(len(strokes) == len(times), 'one trail for each contact')
            for index, (tick, stroke) in enumerate(zip(times, strokes)):
                left = (index == 1) != file.stem.endswith('_left')
                require(stroke['joint'] == ('Tool_L' if left else 'Tool_R')
                        and stroke['item_skin_hand'] == ('off_hand' if left else 'main_hand')
                        and stroke['start_time'] < tick / 20 < stroke['end_time'], file)
        for stroke in move.get('trail_effects', []):
            require(0 <= stroke['start_time'] < stroke['end_time'] <= durations[base], file)
    with tempfile.TemporaryDirectory(prefix='aif-check-') as tmp:
        sources = [PACKAGE/(name+'.java') for name in ('PoiseState','PoisePower','PoiseVolley','ExecutionBeats','ExecutionChoreography','CatPoisePower','BossRound','BossProfile','client/AttackFrame','client/GatlingPath','BossFootwork','MobMotion','ImpactTravel','ExecutionFootwork','client/RecoveryCurve')]
        subprocess.run(['javac','--release','17','-d',tmp,*sources,ROOT/'tools/AttackFrameCheck.java',ROOT/'tools/MobMotionCheck.java',ROOT/'tools/BossRoundCheck.java',ROOT/'tools/CatPoiseCheck.java',*sorted((ROOT/'tools').glob('Poise*Check.java'))],check=True)
        for probe in ['PoiseStateCheck','PoisePowerCheck','PoiseExecutionCheck','CatPoiseCheck','BossRoundCheck','AttackFrameCheck','PoiseTravelCheck','PoiseFootworkCheck','MobMotionCheck']:
            subprocess.run(['java','-cp',tmp,'com.advera.aif.'+probe],check=True)
    print('Poise timings, attacks, ranged limits, boss cues and 17 executions including the red thrust and paired quantum blades OK')


def check_jar(version):
    loader='forge' if version==20 else 'neoforge'
    release=re.search(r'(?m)^mod_version=(.+)$',(ROOT/'gradle.properties').read_text()).group(1).strip()
    jars=list((ROOT/'src'/loader/'build/libs').glob(f'aif-{loader}-1.{version}.1-{release}.jar'))
    require(len(jars)==1,jars)
    _,_,weapons,skins=EXPECTED[version]
    with zipfile.ZipFile(jars[0]) as archive:
        check_manuals(archive)
        names=archive.namelist()
        require(len(names)==len(set(names)) and archive.testzip() is None, 'corrupt zip')
        meta = 'META-INF/' + ('' if version == 20 else 'neoforge.') + 'mods.toml'
        metadata = archive.read(meta).decode('utf-8')
        for field in ('modId="aif"', f'version="{release}"', 'logoFile="logo.png"',
                      'license="GPL-3.0-only AND CC-BY-SA-4.0"',
                      'displayName="冒险纪元：战斗扩展 (Advera Combat Expansion)"'):
            require(field in metadata, (meta, field))
        for file in ('LICENSE', 'LICENSE-ASSETS', 'NOTICE.md'):
            require(archive.read('META-INF/' + file) == (ROOT/file).read_bytes(), file)
        notice = archive.read('META-INF/NOTICE.md').decode('utf-8')
        for tag in re.findall(r'/tree/v([0-9]+\.[0-9]+\.[0-9]+)', notice):
            require(tag == release, f'NOTICE points to stale source tag {tag}')
        logo = archive.read('logo.png')
        require(logo == (ROOT/'assets/brand/logo.png').read_bytes()
                and logo[16:24] == bytes.fromhex('0000008000000080'), 'wrong mod icon')
        require('com/advera/aif/AdveraCombatExpansion.class' in names, 'missing mod entry')
        require(not any(p.startswith(('assets/epicfight/', 'yesman/')) or p.endswith('.jar')
                        for p in names), 'unexpected bundled dependency')
        for file in ('META-INF/coremods.json', 'aif_machinera_lightmap.js'):
            require((file in names) == (version == 20), (file, version))
        for path in names:
            if not path.endswith('.class'): continue
            require(path.startswith('com/advera/aif/') and not re.search(r'Probe|Arena|ModelEvents|Studio|FilmSkin|FilmCamera|WeaponAudit|SkinAudit|\s',path),path)
            require(b'aif.auditWeapons' not in archive.read(path), path)
            require(int.from_bytes(archive.read(path)[6:8],'big')==(61 if version==20 else 65),path)
        for path in ('aif.mixins.json','com/advera/aif/FightMob.class','com/advera/aif/mixin/GhostRendererMixin.class',
                     'META-INF/'+('' if version==20 else 'neoforge.')+'mods.toml'):
            require(path in names,path)
        for cue in (SHARED/'resources/assets/aif/sounds/saber').glob('*.ogg'):
            require('assets/aif/sounds/saber/'+cue.name in names, cue)
        for audio in ('sounds.json' ,'lang/en_us.json','lang/zh_cn.json',*(f'sounds/execution/{n}.ogg' for n in ('slash','pierce','slam','shatter'))):
            path='assets/aif/'+audio
            require(archive.read(path)==(SHARED/'resources'/path).read_bytes(),path)
        for kind in TRAIL_FILES:
            path=f'{TRAILS}/{kind}.json'
            require(archive.read(path)==(SHARED/'resources'/path).read_bytes(),path)
        for clazz in ['BreakFall','ImpactTravel','ExecutionFootwork','ExecutionReach','BossFootwork','MobMotion','NativeWarning','mixin/DragonBreathHoldMixin','mixin/DragonAttackHoldMixin','client/RecoveryCurve','client/ExecutionRecovery','client/BossWeakPoint','client/BossApproach','PoiseCombat','ExecutionBeats','ExecutionSounds','ExecutionEffects','ExecutionMotions','ExecutionRig','CatSkill','CatActions','CatPoise','CatCue','BossBattle','BossAction','ForestMoves','AetherMoves','DragonMoves','HuntMoves','client/BossAttackScene','client/AttackFx','client/AetherAttacks','client/ForestAttacks','client/DragonAttacks','client/HuntAttacks','BossHunt','BossCatalog','BossRealm','BossRound','BossMotion','client/BossHud','client/BossImpact','client/CatPoseState','client/BladeTrail','PoiseSync','client/PoiseOverlay']:
            require(f'com/advera/aif/{clazz}.class' in names,clazz)
        config=json.loads(archive.read('aif.mixins.json'))
        for mixin in config['mixins']+config['client']:
            require(f'com/advera/aif/mixin/{mixin}.class' in names,mixin)
        for mod in EXCLUDE:
            require(archive.read(f'aif_mobs/{mod}.json')==(CAT/(mod+'.json')).read_bytes(),mod)
        for pack,expected in [('aif_weapons',weapons),('aif_skins',skins)]:
            index=json.loads(archive.read(f'{pack}/index.json'))
            require(len(index)==expected,pack)
            require(sum(p.startswith(pack+'/') and p.endswith('.json') for p in names)==expected+1,pack)
        # Every swinging item needs either a complete skin or a switch-aware blade renderer.
        types = json.loads(archive.read('aif_weapons/index.json'))
        expected_trails = {key for key, preset in types.items()
                           if preset not in ('epicfight:bow', 'epicfight:crossbow', 'epicfight:shield')}
        expected_trails.update('avera:radiant_copper_' + kind
                               for kind in ('axe', 'pickaxe', 'shovel', 'hoe'))
        expected_trails -= {'mhera:nano_saber', 'mhera:quantum_saber'}
        found = set()
        for key, style in json.loads(archive.read('aif_skins/index.json')).items():
            mod, item = key.split(':')
            skin = json.loads(archive.read(f'aif_skins/assets/{mod}/item_skins/{item}.json'))
            if style.startswith(('native+', 'throw+')):
                require(skin.get('force_vanilla_first_person') is True, key)
            if style.startswith('throw+'):
                require(skin.get('renderer') == 'minecraft:trident', key)
            if 'trail' not in skin:
                continue
            stroke = skin['trail']
            require(stroke['particle_type'] == 'epicfight:swing_trail'
                    and stroke['texture_path'] == 'epicfight:textures/particle/swing_trail.png'
                    and stroke['end_pos'][2] < stroke['begin_pos'][2] <= 0
                    and len(stroke['color']) == 3 and all(0 <= v <= 255 for v in stroke['color'])
                    and stroke['lifetime'] > 0 and stroke['interpolations'] > 0, key)
            found.add(key)
        require(found == expected_trails, ('swing trail coverage', found ^ expected_trails))
        require('SwingTrailMixin' in config['client']
                and 'com/advera/aif/weapon/SwingTrail.class' in names, 'missing swing timing')
        for path in (ROOT/'src'/loader/'generated/resources').rglob('*'):
            if path.is_file():
                require(archive.read(path.relative_to(ROOT/'src'/loader/'generated/resources').as_posix())==path.read_bytes(),path)
        print(f'{jars[0].name} release OK')


if __name__=='__main__':
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--jars',action='store_true')
    opts=parser.parse_args()
    subprocess.run([sys.executable,str(ROOT/'tools/weapons.py'),'--check'],check=True)
    check_manuals()
    check_poise()
    for v in EXPECTED:
        check_profiles(v)
        if opts.jars: check_jar(v)
