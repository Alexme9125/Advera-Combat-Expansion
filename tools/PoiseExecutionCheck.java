package com.advera.aif;

import com.advera.aif.client.RecoveryCurve;
import java.util.List;
import java.util.Set;

/** Pure-Java checks for the contact budget, the visual keys and the sound palette. */
public final class PoiseExecutionCheck {
    private PoiseExecutionCheck() {}

    private static void check(boolean ok, String why) {
        if (!ok) throw new AssertionError(why);
    }

    private static void checkTiming(ExecutionChoreography.Move move) {
        var name = move.name();
        var seq = ExecutionBeats.forWeapon(name);
        check(seq != null && !seq.contacts().isEmpty(), name);
        int previous = -1;
        for (var pose : move.beats()) {
            check(pose.tick() > previous, name + " out-of-order pose");
            previous = pose.tick();
        }
        check(previous == move.duration(), name + " missing recovery");
        if (name.equals("glass")) {
            var pause =
                    move.beats().stream()
                            .filter(key -> key.tick() == 10 || key.tick() == 16)
                            .toList();
            check(
                    pause.size() == 2
                            && pause.get(0).main().equals(pause.get(1).main())
                            && pause.get(0).turn() == pause.get(1).turn(),
                    "planted glass hold");
            check(
                    ExecutionBeats.GLASS_THRUST == 8
                            && move.hitTick() == 23
                            && move.beats().stream()
                                    .anyMatch(key -> key.tick() == ExecutionBeats.GLASS_THRUST),
                    "separate glass thrust and shatter");
        }
        int last = 0, total = 0;
        for (var beat : seq.contacts()) {
            check(beat.tick() > last && beat.tick() < move.duration(), name + " contact time");
            check(
                    move.beats().stream().anyMatch(key -> key.tick() == beat.tick()),
                    name + " lacks pose at " + beat.tick());
            check(beat.percent() > 0 && beat.volume() > 0 && beat.pitch() > 0, name);
            check(
                    Set.of(
                                    "pierce",
                                    "slash",
                                    "slam",
                                    "shatter",
                                    "saber.thrust",
                                    "saber.bind",
                                    "saber.release")
                            .contains(beat.cue()),
                    name);
            check(beat.cue().equals("shatter") == name.equals("glass"), name + " crystal sound");
            total += beat.percent();
            last = beat.tick();
        }
        check(last == move.hitTick() && total == 100, name + " contact budget");
        if (name.startsWith("dual_") || name.equals("quantum")) {
            // The lead hand chambers for at least two ticks, then travels alone.
            var hold =
                    move.beats().stream()
                            .filter(
                                    k ->
                                            k.tick() >= move.hitTick() - 5
                                                    && k.tick() <= move.hitTick() - 2)
                            .toList();
            check(
                    hold.size() >= 2 && hold.get(hold.size() - 1).tick() - hold.get(0).tick() >= 2,
                    name + " windup");
            var contact =
                    move.beats().stream()
                            .filter(k -> k.tick() == move.hitTick())
                            .findFirst()
                            .orElseThrow();
            var lead = move.leftLead() ? contact.other() : contact.main();
            var support = move.leftLead() ? contact.main() : contact.other();
            check(
                    lead.forward() > 60 && support.forward() < 0,
                    name + " must finish with just the leading hand");
            for (var key : hold) {
                var grip = move.leftLead() ? key.other() : key.main();
                check(
                        grip.forward() < 20 && key.advance() <= 0,
                        name + " premature windup extension");
            }
        }
        int first = ExecutionFootwork.first(name);
        check(
                ExecutionFootwork.approach(0, first, last, move.duration()) == 0
                        && ExecutionFootwork.approach(move.duration(), first, last, move.duration())
                                == 0,
                name + " approach returns to origin");
        for (var beat : seq.contacts()) {
            check(
                    ExecutionFootwork.approach(beat.tick(), first, last, move.duration()) == 1,
                    name + " planted on every contact");
            int recovery = ExecutionFootwork.releaseAfterKill(beat.tick(), last, move.duration());
            check(
                    recovery == (beat.tick() == last ? move.duration() : beat.tick() + 6),
                    name + " release on early kill");
        }
    }

    private static void cadence(String kind, int duration, Integer... contacts) {
        var move = ExecutionChoreography.find(kind);
        var sequence = ExecutionBeats.forWeapon(kind);
        check(
                move.duration() == duration
                        && sequence.contacts().stream()
                                .map(ExecutionBeats.Contact::tick)
                                .toList()
                                .equals(List.of(contacts)),
                kind + " changed strike cadence");
    }

    private static void choreography() {
        cadence("sword", 30, 8, 19);
        cadence("dagger", 29, 6, 12, 20);
        cadence("dual_dagger", 32, 5, 9, 13, 23);
        cadence("dual_sword", 34, 7, 13, 24);
        cadence("katana", 25, 15);
        cadence("longsword", 33, 9, 22);
        cadence("spear", 30, 8, 20);
        cadence("axe", 35, 9, 24);
        cadence("greatsword", 37, 24);
        cadence("hammer", 42, 29);
        cadence("fist", 25, 5, 10, 17);
        cadence("tool", 30, 8, 20);
        cadence("energy", 32, 21);
        cadence("quantum", 30, 5, 10, 21);
        cadence("energy_red", 34, 12, 16, 22);
        check(
                ExecutionBeats.forWeapon("energy_red").multiplier()
                        == ExecutionBeats.forWeapon("quantum").multiplier(),
                "red damage budget");
        check(
                ExecutionChoreography.extension(0) == 1
                        && ExecutionChoreography.extension(7) == 0
                        && ExecutionChoreography.extension(10) == 0
                        && ExecutionChoreography.extension(11) > .1f
                        && ExecutionChoreography.extension(12) == 1,
                "blade length around ignition");
        cadence("dual_quantum", 30, 5, 10, 21);
        cadence("glass", 36, 23);
        var thrust =
                ExecutionChoreography.VARIANTS.get("spear").beats().stream()
                        .filter(b -> b.tick() == 8)
                        .findFirst()
                        .orElseThrow();
        check(
                thrust.other().forward() - thrust.main().forward() >= 60,
                "shield arm leads the first contact");
        var lift =
                ExecutionChoreography.find("longsword").beats().stream()
                        .filter(b -> b.tick() == 20 || b.tick() == 24)
                        .toList();
        check(lift.get(1).main().up() - lift.get(0).main().up() > 50, "longsword rising cut");
        check(
                ExecutionFootwork.glassBrace(16) == 0
                        && ExecutionFootwork.glassBrace(20) == 1
                        && ExecutionFootwork.glassBrace(22) == 1
                        && ExecutionFootwork.glassBrace(24) == 0,
                "both hands meet before snap");
        check(ExecutionFootwork.spin(6) == 0 && ExecutionFootwork.spin(22) == 1, "full revolution");
        for (int t = 7; t <= 22; t++)
            check(
                    ExecutionFootwork.spin(t) > ExecutionFootwork.spin(t - 1),
                    "no dead interval before saber hit");
    }

    private static void quantum(ExecutionChoreography.Move move) {
        boolean dual = move.name().equals("dual_quantum");
        var seq = ExecutionBeats.forWeapon(move.name());
        check(
                seq.contacts().stream()
                        .map(ExecutionBeats.Contact::percent)
                        .toList()
                        .equals(List.of(22, 28, 50)),
                "quantum damage split");
        for (int i = 0; i < 3; i++) {
            int tick = seq.contacts().get(i).tick();
            boolean left = move.leftLead() ^ (dual && i == 1);
            check(
                    move.saberCut(tick, left, -1)
                            == (move.name().equals("energy_red") && i < 2 ? -1 : i + 1),
                    "wrong saber hand");
            check(move.saberCut(tick, !left, -1) == -1, "idle hand trail");
            if (i > 0) check(move.saberCut(tick, left, 5) < 0, "trail after lethal cut");
        }
        for (boolean left : List.of(true, false)) {
            check(
                    move.saberCut(1, left, -1) < 0
                            && move.saberCut(18, left, -1) < 0
                            && move.saberCut(25, left, -1) < 0,
                    "trailing outside the cuts");
            if (left != move.leftLead() || move.name().equals("energy_red")) continue;
            var hands =
                    move.beats().stream()
                            .filter(k -> k.tick() == 19 || k.tick() == 23)
                            .map(k -> left ? k.other() : k.main())
                            .toList();
            check(
                    hands.size() == 2
                            && hands.get(1).up() - hands.get(0).up() >= 75
                            && hands.get(1).elevation() - hands.get(0).elevation() >= 105,
                    "short or flat rising cut");
        }
    }

    private static void step() {
        check(
                ExecutionFootwork.reach("fist", false) + ExecutionFootwork.advance(false) < 2,
                "no three-block punch");
        check(
                ExecutionFootwork.reach("spear", true) < ExecutionFootwork.reach("spear", false),
                "a shield must reach on the first beat");
        for (float step : new float[] {-.36f, .82f}) {
            int front = step > 0 ? -1 : 1;
            check(
                    ExecutionFootwork.phase(-front, step, .3f) == 0
                            && ExecutionFootwork.phase(front, step, .75f) == 1,
                    "plant alternate feet");
            for (int side : new int[] {-1, 1}) {
                float old = 0;
                for (int tick = 0; tick <= 100; tick++) {
                    float phase = ExecutionFootwork.phase(side, step, tick / 100f);
                    check(phase >= old && phase <= 1, "no reverse slide");
                    float lift = ExecutionFootwork.lift(step, phase);
                    check(
                            lift >= 0 && lift < .16f && (phase > 0 && phase < 1 || lift == 0),
                            "feet down at both ends");
                    old = phase;
                }
            }
        }
    }

    private static void release() {
        for (int rise : new int[] {7, 8}) {
            var curve = new RecoveryCurve();
            float stagger = curve.sample(1, 1, false, 4, 8, 2.2f, 5, .49f);
            float broken = curve.sample(2, 2, false, 0, 80, 5, rise, 1);
            check(stagger > .48f && broken == stagger, "carry stagger into collapse");
            float before = curve.sample(80, 2, false, 79, 1, 5, rise, 1);
            float start = curve.sample(80.1, 2, true, 79.1f, 1, 5, rise, 1);
            check(before > .03f && before < .07f && start == before, "no late claim pop");
            float held = curve.sample(84, 2, true, 83, 0, 5, rise, 1);
            check(held == 1, "timeout cannot release a claimed target");
            for (int i = 0; i <= rise; i++) {
                float value = curve.sample(85 + i, 0, false, 84 + i, 0, 5, rise, 1);
                check(value <= held && held - value < .23f && value >= 0, "smooth rise");
                check(
                        value == curve.sample(85 + i, 0, false, 84 + i, 0, 5, rise, 1),
                        "extra model pass changes rise");
                held = value;
            }
            check(held == 0, "finite release");
        }
    }

    /** Validate every clip including alternate grips. */
    public static void main(String[] args) {
        check(ExecutionChoreography.ALL.size() == 17, "execution count");
        for (var move : ExecutionChoreography.ALL) {
            checkTiming(move);
            var name = move.name();
            var seq = ExecutionBeats.forWeapon(name);
            int count =
                    switch (name) {
                        case "dual_dagger" -> 4;
                        case "dagger",
                                "dual_sword",
                                "fist",
                                "quantum",
                                "dual_quantum",
                                "energy_red" ->
                                3;
                        case "sword", "longsword", "spear", "axe", "tool" -> 2;
                        default -> 1;
                    };
            float power =
                    switch (name) {
                        case "dagger", "dual_dagger", "fist" -> 5;
                        case "greatsword", "hammer", "tool", "axe" -> 3.5f;
                        case "longsword" -> 3.8f;
                        default -> 4;
                    };
            check(seq.contacts().size() == count && seq.multiplier() == power, name);
        }
        ExecutionChoreography.VARIANTS.values().forEach(PoiseExecutionCheck::checkTiming);
        ExecutionChoreography.HAND_VARIANTS.values().forEach(PoiseExecutionCheck::checkTiming);
        ExecutionChoreography.HAND_VARIANTS.values().stream()
                .filter(ExecutionChoreography.Move::quantum)
                .forEach(PoiseExecutionCheck::quantum);
        quantum(ExecutionChoreography.find("energy_red"));
        quantum(ExecutionChoreography.find("quantum"));
        quantum(ExecutionChoreography.find("dual_quantum"));
        choreography();
        step();
        release();
    }
}
