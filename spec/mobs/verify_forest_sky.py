#!/usr/bin/env python3
"""Cross-check forest/sky attack profiles against both source trees and optional installed jars."""
import argparse
import collections
import json
import math
import re
import subprocess
from pathlib import Path
from motion_schema import attacks
from zipfile import ZipFile

PROFILES = Path(__file__).resolve().parent
TF, SKY = "twilightforest", "aether"
SKIP = {
    TF: {"naga", "lich", "minoshroom", "hydra", "knight_phantom", "ur_ghast", "alpha_yeti",
         "snow_queen", "plateau_boss", "harbinger_cube", "roving_cube", "rising_zombie"},
    SKY: {"slider", "valkyrie_queen", "sun_spirit", "whirlwind", "evil_whirlwind"},
}
VANILLA = {
    "SpiderModel": set("head body0 body1 right_front_leg left_front_leg right_middle_front_leg "
                       "left_middle_front_leg right_hind_leg left_hind_leg".split()),
    "SlimeModel": {"cube", "mouth", "left_eye", "right_eye"},
    "SilverfishModel": {f"segment{i}" for i in range(7)},
    "PlayerModel": set("head hat body right_arm left_arm right_leg left_leg".split()),
}
SHARED = {
    "MazeSlime": "SlimeModel", "Swet": "SlimeModel", "Sentry": "SlimeModel",
    "TowerwoodBorer": "SilverfishModel", "GiantMiner": "PlayerModel", "ArmoredGiant": "PlayerModel",
    "CarminiteGhastguard": "TFGhastModel", "CarminiteGhastling": "TFGhastModel",
    "RedcapSapper": "RedcapModel", "MistWolf": "HostileWolfModel", "WinterWolf": "HostileWolfModel",
    "SnowGuardian": "NoopModel", "SwarmSpider": "SpiderModel", "HedgeSpider": "SpiderModel",
    "KingSpider": "SpiderModel", "TowerBroodling": "SpiderModel",
}

def registry(src, namespace):
    if namespace == TF:
        aliases = dict(re.findall(r'(\w+) = prefix\("([a-z_]+)"\)', (src/"entity/TFEntityNames.java").read_text()))
        fields = (src/"init/TFEntities.java").read_text()
        pairs = re.findall(r"^\s*public static final .*?EntityType<(\w+)>> \w+ = .+?TFEntityNames\.(\w+),.*MobCategory\.MONSTER", fields, re.M)
        return {aliases[alias]: cls for cls, alias in pairs}
    fields = (src/"entity/AetherEntityTypes.java").read_text()
    groups = re.findall(r'ENTITY_TYPES\.register\("(\w+)",\s*\(\) -> EntityType\.Builder\.of\((\w+)::new, ([\w.]+)\)', fields)
    return {name: cls for name, cls, group in groups if group.endswith("MONSTER")}

def lineage(cls, files):
    seen = set()
    while cls in files:
        assert cls not in seen, cls
        seen.add(cls)
        text = files[cls].read_text()
        yield cls, text
        match = re.search(r"class " + cls + r"\b[^\n{]* extends (\w+)", text)
        if not match:
            break
        cls = match[1]

def signal_methods(row):
    if row["mode"] != "native":
        assert all("secondary" not in move for move in row["moves"]), row["id"]
        return []
    assert "secondary" not in row["moves"][0]
    signals = [row["signal"]] + [m["secondary"] for m in row["moves"][1:]]
    assert len(signals) == len(set(signals)), row["id"]
    if "hasPrey" in signals:
        signals.append("isFriendly")
    return [name for name in signals if name not in ("swing", "contact", "projectile")]

def verify_actor(row, cls, files):
    # Vanilla spiders and zombies define their attack in superclass code.
    sources = "\n".join(t for _, t in lineage(cls, files))
    if row["mode"] == "melee":
        if row.get("goals"):
            for goal in row["goals"]:
                assert "new " + goal + "(" in sources, cls
        else:
            assert re.search(r"new (?:ContinuousMelee|Melee|Zombie)AttackGoal\(|extends (?:Spider|Zombie)\b", sources), cls
    elif row["mode"] == "ranged":
        assert "new RangedAttackGoal(" in sources and "void performRangedAttack(" in sources, cls
    else:
        assert row["mode"] == "native", cls
        if cls == "SkeletonDruid":
            assert "Items.STICK" in sources and "super.reassessWeaponGoal()" in sources
        if cls in ("SkeletonDruid", "BlockChainGoblin"):
            assert len(row["moves"]) == 2
    for sig in signal_methods(row):
        assert re.search(r"public (?:boolean|int|float) " + re.escape(sig) + r"\(\)", sources), (cls, sig)

def model_parts(cls, models):
    if cls == "Sentry":
        return {"cube"}  # Only the outer SlimeModel is baked by SentryRenderer.
    name = SHARED.get(cls, cls+"Model")
    if name in VANILLA:
        return VANILLA[name]
    assert name in models, name
    sources = "\n".join(text for _, text in lineage(name, models))
    parts = set(re.findall(r'(?:getChild|addOrReplaceChild)\("([a-z_0-9]+)"', sources))
    # Also accept the concrete renderer's fields (e.g. the 1.21.1 jaw is a field over "mouth").
    parts.update(re.findall(r"\bModelPart (\w+);", sources))
    if re.search(r"extends (?:Humanoid|Skeleton|Zombie)Model", sources):
        parts.update(VANILLA["PlayerModel"])
    for prefix, length in (("spike_",16), ("cube_",16), ("tentacle_",9)):
        if prefix in parts:
            parts.update(prefix+str(i) for i in range(length))
    return parts

def verify_jar(jar_folder, namespace, entities, files, src, rows):
    choices = [p for p in jar_folder.glob(namespace+"-*.jar")
               if not p.name.endswith(("-sources.jar", "-api.jar", "-dev.jar"))]
    assert len(choices) == 1, choices
    with ZipFile(choices[0]) as jar:
        lang = json.loads(jar.read("assets/"+namespace+"/lang/en_us.json"))
        names = set(jar.namelist())
        signatures = {}
        for key, cls in entities.items():
            assert "entity."+namespace+"."+key in lang, (choices[0], key)
            path = files[cls].relative_to(src).with_suffix(".class")
            assert path.as_posix() in names, (choices[0], path)
            for method in signal_methods(rows[key]):
                owner = next(owner for owner, code in lineage(cls, files) if " "+method+"()" in code)
                classname = ".".join(files[owner].relative_to(src).with_suffix("").parts)
                signatures.setdefault(classname, set()).add(method)
    for classname, methods in signatures.items():
        result = subprocess.run(["javap", "-public", "-classpath", str(choices[0]), classname],
                                capture_output=True, text=True, check=True)
        for method in methods:
            assert re.search(r"public (?:boolean|float|int) "+method+r"\(\);", result.stdout), (classname, method)
    return choices[0].name

def verify_profiles(rows):
    names = set()
    poses = set()
    for row in rows:
        assert row["rig"] in {"biped", "spider", "golem", "hoglin", "ravager", "vex"}, row["id"]
        assert row["moves"] and row["reach"] > 0 and row["impact"] > 0 and row["speed"] >= 0, row["id"]
        for move in attacks(row):
            assert re.fullmatch("[a-z][a-z_]*", move["name"]) and move["name"] not in names, move["name"]
            names.add(move["name"])
            times = [move[k] for k in ("windup", "active", "recovery")]
            assert all(type(t) == int and t > 0 for t in times) and sum(times) <= row["cooldown"], move["name"]
            assert all(-180 <= move[k] <= 180 for k in ("yaw", "pitch", "roll")), move["name"]
            assert 0 <= move["lunge"] <= 0.4 and move["bones"], move["name"]
            for bone, angles in move["bones"].items():
                assert len(angles) == 6 and all(math.isfinite(v) and -180 <= v <= 180 for v in angles), bone
            pose = json.dumps(move["bones"], sort_keys=True)
            assert pose not in poses, move["name"]
            poses.add(pose)

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--sources", type=Path, required=True)
    parser.add_argument("--mods20", type=Path)
    parser.add_argument("--mods21", type=Path)
    args = parser.parse_args()
    tables = {ns: json.loads((PROFILES/(ns+".json")).read_text()) for ns in (TF, SKY)}
    for rows in tables.values():
        for row in rows:
            assert row["versions"] in ([20], [21], [20, 21]), row["id"]
        def ordering(version):
            return [(r["id"], [m["name"] for m in attacks(r)]) for r in rows if version in r["versions"]]
        assert ordering(20) == ordering(21), "Keep both supported attack lists in the same order."
    for minor, mods in ((20, args.mods20), (21, args.mods21)):
        verify_profiles([r for table in tables.values() for r in table if minor in r["versions"]])
        for ns, prefix, subdir in ((TF, "tf", "twilightforest"), (SKY, "aether", "com/aetherteam/aether")):
            src = args.sources/f"{prefix}-1.{minor}.1"/"src/main/java"
            base = src/subdir
            files = {path.stem: path for path in (base/"entity/monster").rglob("*.java")}
            models = {path.stem: path for path in (base/"client").rglob("*Model.java")}
            entities = registry(base, ns)
            assert SKIP[ns] <= set(entities), (ns, SKIP[ns] - set(entities))
            active = {name: cls for name, cls in entities.items() if name not in SKIP[ns]}
            rows = [r for r in tables[ns] if minor in r["versions"]]
            observed = {row["id"] for row in rows}
            assert len(observed) == len(rows) and observed == active.keys(), (ns, observed ^ active.keys())
            for row in rows:
                cls = active[row["id"]]
                verify_actor(row, cls, files)
                parts = model_parts(cls, models)
                for move in attacks(row):
                    unknown = set(move["bones"]) - parts
                    assert not unknown, (minor, cls, move["name"], unknown)
            keyed = {r["id"]: r for r in rows}
            source = verify_jar(mods, ns, active, files, src, keyed) if mods else f"{ns} 1.{minor}.1 (sources)"
            stats = collections.Counter(row["mode"] for row in rows)
            print(source, len(rows), "actors,", sum(len(attacks(r)) for r in rows), "clips,", dict(stats))

if __name__ == "__main__":
    main()
