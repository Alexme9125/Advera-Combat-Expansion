#!/usr/bin/env python3
"""Compare both battle tables with Cataclysm and Ice and Fire source and optional JARs.

Only class signatures are read from the published JARs. No class is loaded into the game.
"""
import argparse
import json
import math
import re
import subprocess
from pathlib import Path
from motion_schema import attacks
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parent
CAT, ICE = "cataclysm", "iceandfire"
BOSSES = {
    CAT: set("ignis netherite_monstrosity ender_guardian the_harbinger the_leviathan "
             "ancient_remnant maledictus scylla".split()),
    ICE: set("fire_dragon ice_dragon lightning_dragon hydra cyclops gorgon sea_serpent".split()),
}
MINI = set("amethyst_crab aptrgangr clawdian coral_golem coralssus ender_golem "
           "ignited_berserker ignited_revenant kobolediator the_prowler wadjet".split())
PASSIVE = {CAT: {"netherite_ministrosity"}, ICE: {"stone_statue", "pixie", "hippocampus", "dread_horse"}}
VANILLA_BONES = {"head", "body", "left_arm", "right_arm", "left_leg", "right_leg"}
CAT_TRIGGERS = set("deepling deepling_brute deepling_angler deepling_priest deepling_warlock "
                   "koboleton lionfish".split())
DELAYED_STARTS = {"endermaptera", "hippogryph", "stymphalian_bird", "troll", "siren"}


def registry(ns, ver, files, checkout):
    if ns == CAT:
        tag = "forge/tags/entity_types" if ver == 20 else "c/tags/entity_type"
        tag_file = checkout / "src/main/resources/data" / tag / "bosses.json"
        bosses = json.loads(tag_file.read_text())["values"]
        assert set(bosses) == {"cataclysm:" + key for key in BOSSES[CAT]}, tag_file
        text = files["ModEntities"].read_text()
        pairs = re.findall(r'register\("([a-z_]+)".*?\((\w+)::new, MobCategory\.(?!MISC)', text)
    elif ver == 20:
        text = files["IafEntityRegistry"].read_text()
        entries = re.findall(r'\((\w+)::new, MobCategory\.(?!MISC).*?, "([a-z_]+)"', text)
        pairs = [(key, cls) for cls, key in entries]
    else:
        text = files["IafEntities"].read_text()
        pairs = re.findall(r'build\("([a-z_]+)", (\w+)::new, MobCategory\.(?!MISC)', text)
    assert pairs and len(dict(pairs)) == len(pairs), (ver, ns)
    return dict(pairs)


def inheritance(files, name):
    """Follow the registration's class, not a similarly named sibling or a renderer layer."""
    seen = {}
    while name in files:
        assert name not in seen, name
        text = files[name].read_text()
        seen[name] = text
        # Stop at the last extends on the declaration (generic parameters can have bounds).
        base = re.search(r"\bclass " + name + r"[^\n{]* extends (\w+)", text)
        if not base:
            break
        name = base[1]
    return seen


def actor_files(ns, ver, files, key, cls):
    if ns == CAT:
        model = cls.replace("_Entity", "_Model")
    elif key == "myrmex_swarmer":
        model = "ModelMyrmexRoyal"
    else:
        model = cls.replace("Entity", "Model")
    actor = inheritance(files, cls)
    bones = inheritance(files, model)
    assert actor and bones, (ns, ver, key, cls, model)
    return actor, bones


def verify_symbols(row, actors, models):
    key = row["id"]
    actor_source = "\n".join(actors.values())
    model_source = "\n".join(models.values())
    is_zombie = "extends ZombieModel" in model_source
    if row.get("signal") == "getAttackState":
        assert set(row["states"]) == {v for m in row["moves"] for v in m["states"]}, key
    if row.get("signal") == "getAnimationTick":
        assert re.search(r"public (?:final )?Animation getAnimation\(\)", actor_source), key
    if row["mode"] == "native":
        sig = row["signal"]
        if sig not in {"swing", "contact", "projectile"}:
            assert re.search(r"public (?:final )?int " + sig + r"\(\)", actor_source), (key, sig)
    else:
        assert row["mode"] == "melee", key
    for motion in attacks(row):
        for state in motion.get("states", ()):
            assert re.search(r"getAttackState\(\)\s*==\s*" + str(state) + r"\b|\bcase " + str(state) + r"\b",
                             actor_source), (key, state)
        for symbol in motion.get("animation", ()):
            assert re.search(r"static (?:final )?Animation " + symbol + r"\b", actor_source), (key, symbol)
        for bone in motion["bones"]:
            if is_zombie and bone in VANILLA_BONES:
                continue
            assert re.search(r"(?:AdvancedModelBox|HideableModelRenderer|ModelPart|BasicModelPart) "
                             + re.escape(bone) + r"\s*[;=]", model_source), (key, bone)


def verify_data(rows):
    names, poses = set(), set()
    for row in rows:
        key = row["id"]
        assert row["versions"] == ([20] if key.startswith("myrmex_") else [20, 21]), key
        assert row["rig"] in {"biped", "spider", "golem", "hoglin", "ravager", "vex"}, key
        assert row["moves"] and min(row[n] for n in ("impact", "reach", "speed", "cooldown")) > 0, key
        if key in CAT_TRIGGERS | DELAYED_STARTS:
            assert row["mode"] == "native" and row["signal"] == "getAnimationTick", key
            assert row["nativeMelee"] == ("AnimationMeleeAttackGoal" if key in CAT_TRIGGERS
                                          else "doHurtTarget"), key
        else:
            assert "nativeMelee" not in row, key
        used = set()
        for motion in attacks(row):
            name = motion["name"]
            assert re.fullmatch(r"[a-z][a-z_]+", name) and name not in names, (key, name)
            names.add(name)
            timing = [motion[k] for k in ("windup", "active", "recovery")]
            assert all(type(n) == int and n > 0 for n in timing), name
            assert sum(timing) <= row["cooldown"], name
            assert 0 <= motion["lunge"] <= .4 and motion["bones"], name
            assert all(-180 <= motion[k] <= 180 for k in ("yaw", "pitch", "roll")), name
            for points in motion["bones"].values():
                assert len(points) == 6 and all(math.isfinite(n) and abs(n) <= 180 for n in points), name
            pose = json.dumps(motion["bones"], sort_keys=True)
            assert pose not in poses, name
            poses.add(pose)
            if motion.get("projectile"):
                assert key == "dread_lich" and "animation" not in motion and "states" not in motion
            elif row.get("signal") in ("getAttackState", "getAnimationTick"):
                signals = motion.get("states", motion.get("animation"))
                assert signals and not used.intersection(signals), name
                used.update(signals)


def verify_jar(path, ns, groups, src, files):
    with ZipFile(path) as jar:
        entries = set(jar.namelist())
        keys = json.loads(jar.read(f"assets/{ns}/lang/en_us.json"))
        binary = {}
        for key, (actors, models) in groups.items():
            assert f"entity.{ns}.{key}" in keys, (path.name, key)
            for cls in list(actors) + list(models):
                identifier = files[cls].relative_to(src).with_suffix("").as_posix()
                assert identifier + ".class" in entries, (path.name, identifier)
                if key in CAT_TRIGGERS and cls == next(iter(actors)):
                    assert identifier + "$AnimationMeleeAttackGoal.class" in entries, (path.name, key)
                binary[cls] = identifier.replace("/", ".")
    code = subprocess.run(["javap", "-p", "-classpath", str(path), *binary.values()],
                          capture_output=True, text=True, check=True).stdout
    # Strip fully qualified names, leaving only type, method and field declarations.
    declarations = {}
    for item in re.split(r"(?m)^Compiled from ", code):
        name = re.search(r"\bclass [\w.]+\.(\w+)\b", item)
        if name:
            declarations[name[1]] = re.sub(r"\b(?:\w+\.)+([A-Z]\w*)\b", r"\1", item)
    assert set(binary) <= declarations.keys(), set(binary) - declarations.keys()
    return declarations


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--sources", required=True, type=Path)
    for suffix in ("20", "21"):
        parser.add_argument("--cat" + suffix, type=Path)
        parser.add_argument("--ice" + suffix, type=Path)
    opts = parser.parse_args()
    tables = {ns: json.loads((ROOT / (ns + ".json")).read_text()) for ns in (CAT, ICE)}
    verify_data(tables[CAT] + tables[ICE])
    for ver in (20, 21):
        for ns, prefix in ((CAT, "cat"), (ICE, "iaf")):
            checkout = opts.sources / f"{prefix}-1.{ver}.1"
            src = checkout / "src/main/java"
            files = {p.stem: p for p in src.rglob("*.java")}
            roster = registry(ns, ver, files, checkout)
            skip = BOSSES[ns] | PASSIVE[ns]
            if ns == CAT:
                skip |= MINI
            elif ver == 20:
                skip.add("myrmex_queen")
            rows = [r for r in tables[ns] if ver in r["versions"]]
            active = {r["id"] for r in rows}
            assert len(active) == len(rows), (ns, ver, "duplicate actor")
            assert skip <= roster.keys() and not active & skip, (ns, ver, skip - roster.keys(), active & skip)
            assert active == roster.keys() - skip, (ns, ver, active ^ (roster.keys() - skip))
            groups = {key: actor_files(ns, ver, files, key, roster[key]) for key in sorted(active)}
            for row in rows:
                key = row["id"]
                actors, models = groups[key]
                verify_symbols(row, actors, models)
                if key == "dread_lich":
                    assert any(m.get("projectile") for m in row["moves"])
                    assert "DreadLichSkull" in actors[roster[key]]
                    skull = "EntityDreadLichSkull" if ver == 20 else "DreadLichSkullEntity"
                    assert "extends AbstractArrow" in files[skull].read_text()
                if key in CAT_TRIGGERS:
                    source = actors[roster[key]]
                    assert source.count("new AnimationMeleeAttackGoal(") == 1, key
                    goal = source.split("class AnimationMeleeAttackGoal extends MeleeAttackGoal", 1)[1]
                    check = goal.split("void checkAndPerformAttack(", 1)[1].split("\n    }", 1)[0]
                    assert ".setAnimation(" in check and ".hurt(" not in check, key
                    signals = set(re.findall(r"\.setAnimation\((\w+)\)", check))
                    assert signals and signals <= {s for m in row["moves"] for s in m["animation"]}, key
                if key in DELAYED_STARTS:
                    source = actors[roster[key]]
                    assert source.count("new MeleeAttackGoal(") == 1, key
                    check = source.split("boolean doHurtTarget(", 1)[1].split("\n    }", 1)[0]
                    assert ".setAnimation(" in check and ".hurt(" not in check, key
                    assert "super.doHurtTarget" not in check, key
                    calls = " ".join(re.findall(r"\.setAnimation\((.*?)\);", check))
                    observed = set(re.findall(r"\b(?:ANIMATION_[A-Z_]+|[A-Z]+_ATTACK)", calls))
                    assert observed and observed <= {s for m in row["moves"] for s in m["animation"]}, key
                if row["mode"] == "melee":
                    assert re.search(r"new (?:DraugrMelee|Melee|Zombie)AttackGoal\(", "\n".join(actors.values())), key
            jar = getattr(opts, ("cat" if ns == CAT else "ice") + str(ver))
            if jar:
                declared = verify_jar(jar, ns, groups, src, files)
                for row in rows:
                    actors, models = groups[row["id"]]
                    # State constants belong to the source checks, not class signatures.
                    motions = [dict(m, states=[]) for m in row["moves"]]
                    verify_symbols(dict(row, moves=motions, states=[]),
                                   {k: declared[k] for k in actors}, {k: declared[k] for k in models})
            goals = sum(r["mode"] == "melee" or "nativeMelee" in r for r in rows)
            print(f"{ns} 1.{ver}.1: {len(active)}/{len(roster)} profiles, {goals} scheduled attacks, "
                  f"{len(skip)} exclusions, {sum(len(attacks(r)) for r in rows)} moves, "
                  f"{jar.name if jar else 'source only'}")


if __name__ == "__main__":
    main()
