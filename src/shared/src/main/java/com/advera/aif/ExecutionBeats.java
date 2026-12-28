package com.advera.aif;

import java.util.List;
import java.util.Map;

/**
 * One weapon use per execution. The percentages split its pre-mitigation damage across contacts.
 */
record ExecutionBeats(float multiplier, List<Contact> contacts) {
    // Cosmetic contact. The item's only attack (and consumption) belongs to the snap.
    static final int GLASS_THRUST = 8;

    record Contact(int tick, int percent, String cue, float volume, float pitch) {}

    private static Map.Entry<String, ExecutionBeats> move(
            String name, float multiplier, Contact... contacts) {
        return Map.entry(name, new ExecutionBeats(multiplier, List.of(contacts)));
    }

    private static final ExecutionBeats QUANTUM =
            new ExecutionBeats(
                    4f,
                    List.of(
                            new Contact(5, 22, "slash", .84f, 1.24f),
                            new Contact(10, 28, "slash", .98f, 1.08f),
                            new Contact(21, 50, "slash", 1.29f, .72f)));

    static boolean quantum(String name) {
        return "quantum".equals(name) || "dual_quantum".equals(name) || "energy_red".equals(name);
    }

    // Inherit exactly the blue blade's pre-armor budget, including each separate damage event.
    private static Contact red(int index, int tick, String cue, float volume) {
        return new Contact(tick, QUANTUM.contacts.get(index).percent, cue, volume, 1f);
    }

    private static final Map<String, ExecutionBeats> ALL =
            Map.ofEntries(
                    move(
                            "sword",
                            4f,
                            new Contact(8, 36, "pierce", 0.91f, 1f),
                            new Contact(19, 64, "slash", 1.12f, 0.86f)),
                    move(
                            "dagger",
                            5f,
                            new Contact(6, 19, "slash", 0.72f, 1.27f),
                            new Contact(12, 22, "slash", 0.83f, 1.13f),
                            new Contact(20, 59, "pierce", 1.13f, 0.87f)),
                    move(
                            "dual_dagger",
                            5f,
                            new Contact(5, 14, "slash", 0.72f, 1.35f),
                            new Contact(9, 16, "slash", 0.8f, 1.23f),
                            new Contact(13, 19, "slash", 0.88f, 1.12f),
                            new Contact(23, 51, "pierce", 1.19f, 0.78f)),
                    move(
                            "dual_sword",
                            4f,
                            new Contact(7, 22, "slash", 0.85f, 1.14f),
                            new Contact(13, 26, "slash", 0.92f, 1.05f),
                            new Contact(24, 52, "slash", 1.22f, 0.74f)),
                    move("katana", 4f, new Contact(15, 100, "slash", 1.25f, 1.06f)),
                    move(
                            "longsword",
                            3.8f,
                            new Contact(9, 33, "slash", 0.94f, 0.95f),
                            new Contact(22, 67, "slash", 1.14f, .91f)),
                    move(
                            "spear",
                            4f,
                            new Contact(8, 29, "slam", 0.8f, 1.28f),
                            new Contact(20, 71, "pierce", 1.15f, 0.76f)),
                    move(
                            "axe",
                            3.5f,
                            new Contact(9, 31, "slash", 0.96f, 0.86f),
                            new Contact(24, 69, "slam", 1.17f, .94f)),
                    move("greatsword", 3.5f, new Contact(24, 100, "slam", 1.28f, 0.98f)),
                    move("hammer", 3.5f, new Contact(29, 100, "slam", 1.35f, 0.8f)),
                    move(
                            "fist",
                            5f,
                            new Contact(5, 17, "pierce", 0.76f, 0.98f),
                            new Contact(10, 23, "pierce", 0.87f, 0.88f),
                            new Contact(17, 60, "slam", 1f, 1.4f)),
                    move(
                            "tool",
                            3.5f,
                            new Contact(8, 28, "pierce", 0.82f, 0.9f),
                            new Contact(20, 72, "slam", 1f, 1.23f)),
                    move(
                            "energy_red",
                            QUANTUM.multiplier,
                            red(0, 12, "saber.thrust", 1.02f),
                            red(1, 16, "saber.bind", .76f),
                            red(2, 22, "saber.release", 1.12f)),
                    Map.entry("quantum", QUANTUM),
                    Map.entry("dual_quantum", QUANTUM),
                    move("energy", 4f, new Contact(21, 100, "slash", 1.22f, 0.63f)),
                    move("glass", 4f, new Contact(23, 100, "shatter", 1.28f, 1f)));

    static ExecutionBeats forWeapon(String name) {
        return ALL.get(name);
    }
}
