package com.advera.aif;

import java.util.EnumSet;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;

/**
 * A grounded opening before vanilla melee reach. The Aether pursuit goals keep control whenever no
 * sword action is committed, including on stairs, over gaps and while chasing distant players.
 */
public final class AetherQueenGoal extends Goal {
    private final Mob queen;

    public AetherQueenGoal(Mob queen) {
        this.queen = queen;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    private boolean planted(BossRealmAether sky) {
        if (!BossBattle.canAnimate(queen)) return false;
        int key = BossAction.key(queen);
        return sky.holding(queen)
                || sky.moves.restingClose(queen)
                || key == AetherMoves.CUT
                || key == AetherMoves.THRUST
                || key == AetherMoves.RIPOSTE;
    }

    @Override
    public boolean canUse() {
        var r = BossRealm.of(queen);
        return r != null
                && (planted(r.sky)
                        || r.sky.moves.choice(queen, queen.getTarget(), r.sky, true) != 0);
    }

    @Override
    public boolean canContinueToUse() {
        var r = BossRealm.of(queen);
        return r != null && planted(r.sky);
    }

    @Override
    public void start() {
        var r = BossRealm.of(queen);
        if (r == null) return;
        queen.getNavigation().stop();
        if (planted(r.sky)) return;
        var target = queen.getTarget();
        int key = r.sky.moves.choice(queen, target, r.sky, true);
        if (key != 0) r.sky.moves.start(queen, target, key);
    }

    @Override
    public void tick() {
        var r = BossRealm.of(queen);
        if (r != null) r.sky.moves.brace(queen);
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }
}
