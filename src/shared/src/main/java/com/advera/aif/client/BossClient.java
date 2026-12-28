package com.advera.aif.client;

import com.advera.aif.PoiseSnapshot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;

/** Server-confirmed pose and anchor for a world-space boss reaction. */
public final class BossClient {
    private BossClient() {}

    public static PoiseSnapshot view(Mob m) {
        var v = PoiseClient.view(m);
        return v != null && v.state.boss() > 0 ? v.state : null;
    }

    public static float elapsed(Mob m, float partial) {
        var v = PoiseClient.view(m);
        return v == null ? 0 : Math.max(0, m.level().getGameTime() - v.since + partial);
    }

    public static Mob target(Player p) {
        return PoiseClient.executionTarget(p) instanceof Mob m && view(m) != null ? m : null;
    }
}
