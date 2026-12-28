"""Shared structural checks for the two source-tree audits."""
MELEE = {"THRUST", "SWEEP", "CRUSH", "HOOK", "SNAP", "POUNCE", "RAKE", "BASH"}
STYLES = MELEE | {"CAST", "FLURRY", "FLAP", "COIL", "BEAM"}
WARNINGS = {"targe_riposte", "masonry_bounce", "thorn_release", "skull_recoil"}
REPEATS = {
    "grave_flurry": [19], "quill_volley": [14], "gust_downstroke": [11, 16, 21],
    "twin_venom": [16], "sickle_flurry": [10, 15, 20],
    "measured_counter": [42, 48], "snap_counter": [17, 24],
}


def attacks(row):
    """Match the runtime choices, excluding the four non-damaging preparation clips."""
    choices = list(row["moves"])
    if "variant" in row:
        alt = row["variant"]
        assert row["mode"] == "melee" and len(choices) == 1, row["id"]
        assert set(alt["bones"]) <= set(choices[0]["bones"]), alt["name"]
        choices.append(alt)
    if row["mode"] == "melee":
        assert len(choices) == 2 and choices[0]["style"] != choices[1]["style"], row["id"]
    for move in choices:
        name = move["name"]
        assert move["style"] in (MELEE if row["mode"] == "melee" else STYLES), name
        assert move.get("warning", False) == (name in WARNINGS), name
        assert move.get("repeats", []) == REPEATS.get(name, []), name
        marks = [move["windup"], *move.get("repeats", [])]
        assert marks == sorted(set(marks)), name
        assert marks[-1] < sum(move[k] for k in ("windup", "active", "recovery")), name
    return choices
