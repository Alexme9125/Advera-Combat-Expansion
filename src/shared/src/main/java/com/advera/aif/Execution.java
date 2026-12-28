package com.advera.aif;

import net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import yesman.epicfight.api.utils.math.ValueModifier;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch;
import yesman.epicfight.world.damagesource.StunType;

/** The server owns one reservation, weapon use and immunity interval for the entire sequence. */
final class Execution {
    final ServerPlayer player;
    final Mob target;
    final String kind;
    final String motion;
    final long started, ends;
    final ExecutionBeats beats;
    final Vec3 start;
    final InteractionHand hand;
    final ItemStack weapon;
    private final InteractionHand otherHand;
    private final ItemStack second;
    private final boolean red, otherRed, leftLead;
    final boolean bare;
    final int slot;
    boolean striking, killed, connected;
    final boolean boss;
    private int next;
    private int recoveryEnd = Integer.MAX_VALUE;
    private boolean planted;
    private float baseDamage;
    private DamageSource followUp;

    boolean paidSaberContact(DamageSource source) {
        return followUp == source;
    }

    Execution(ServerPlayer player, Mob target, String kind, long now) {
        this.player = player;
        this.target = target;
        boss = BossCatalog.enabled(target);
        this.kind = kind;
        started = now;
        beats = ExecutionBeats.forWeapon(kind);
        ends = now + ExecutionMotions.duration(kind);
        start = player.position();
        hand = PoiseWeapon.hand(player);
        weapon = player.getItemInHand(hand);
        // Snapshot the committed hand and both dyes before the attack can discharge a blade.
        boolean dual = kind.startsWith("dual_");
        boolean quantum = ExecutionBeats.quantum(kind);
        otherHand =
                hand == InteractionHand.MAIN_HAND
                        ? InteractionHand.OFF_HAND
                        : InteractionHand.MAIN_HAND;
        second = dual ? player.getItemInHand(otherHand) : null;
        red = quantum && SaberLight.of(weapon) == SaberLight.RED;
        otherRed = quantum && dual && SaberLight.of(second) == SaberLight.RED;
        leftLead = (quantum || dual) && hand != PoiseWeapon.patch(player).getPrimaryHand();
        motion = kind + (leftLead ? "_left" : "");
        bare = weapon.isEmpty();
        slot = player.getInventory().selected;
    }

    void captureBase(float amount) {
        if (next == 0 && baseDamage == 0 && amount > 0 && Float.isFinite(amount))
            baseDamage = amount;
    }

    boolean tick(long now) {
        if (now >= ends
                || now - started >= recoveryEnd
                || !player.isAlive()
                || player.isRemoved()
                || player.isSpectator()
                || player.level() != target.level()
                || player.isPassenger()
                || player.position().distanceToSqr(start) > 2.25) return false;
        var patch = EpicFightCapabilities.getEntityPatch(player, ServerPlayerPatch.class);
        if (patch == null || !patch.isEpicFightMode()) return false;
        if (!killed
                && (!PoiseTargets.eligible(target, player)
                        || !PoiseTargets.safe(target)
                        || boss && !BossBattle.valid(this)
                        || !boss
                                && !target.getBoundingBox()
                                        .inflate(3.25)
                                        .contains(player.getEyePosition()))) return false;
        if (player.getInventory().selected != slot) {
            player.getInventory().selected = slot;
            player.connection.send(new ClientboundSetCarriedItemPacket(slot));
        }
        player.stopUsingItem();
        player.setDeltaMovement(Vec3.ZERO);
        if (player.position().distanceToSqr(start) > .04) {
            player.connection.teleport(
                    start.x, start.y, start.z, player.getYRot(), player.getXRot());
        }
        if (!killed && next < beats.contacts().size()) {
            if (player.getItemInHand(hand) != weapon
                    || weapon.isEmpty() != bare
                    || second != null
                            && (second.isEmpty() || second != player.getItemInHand(otherHand))
                    || !ExecutionMotions.playing(player)) return false;
            if (kind.equals("energy_red") && now - started == 2)
                ExecutionSounds.play(player, target, "saber.fold", .69f, 1f);
            var contact = beats.contacts().get(next);
            if (!planted
                    && kind.equals("glass")
                    && now - started >= ExecutionBeats.GLASS_THRUST
                    && now - started < contact.tick()) {
                if (!boss && !player.hasLineOfSight(target)) return false;
                planted = true;
                ExecutionSounds.play(player, target, "pierce", .78f, 1.07f);
                ExecutionEffects.hit(player, target, kind, 0, false);
            }
            if (now - started >= contact.tick()) {
                if (!boss && !player.hasLineOfSight(target)) return false;
                strike(patch, contact);
                next++;
            }
        }
        return true;
    }

    private void strike(ServerPlayerPatch patch, ExecutionBeats.Contact contact) {
        // Only the first contact invokes the item attack. Follow-ups reuse its base damage.
        boolean reverse = second != null && next == 1;
        var used = PoisePlatform.animationHand(patch, reverse ? otherHand : hand);
        float factor = beats.multiplier() * contact.percent() / 100f;
        var source =
                patch.getDamageSource(ExecutionMotions.clip(motion), used)
                        .setInitialPosition(player.position())
                        .setBaseImpact(0)
                        .setStunType(StunType.NONE)
                        .attachDamageModifier(ValueModifier.multiplier(factor));
        boolean glass = kind.equals("glass");
        boolean consume = glass && !PoisePlatform.unlimited(weapon);
        int count = weapon.getCount();
        var before = weapon.getItem();
        float initial = target.getHealth() + target.getAbsorptionAmount();
        int oldTimer = target.invulnerableTime;
        var impact = boss ? BossBattle.hitTarget(target) : target;
        striking = true;
        try {
            target.invulnerableTime = 0;
            if (glass)
                ExecutionSounds.glassStrike(player, () -> patch.attack(source, impact, used));
            else if (next == 0) patch.attack(source, impact, used);
            else if (baseDamage > 0) {
                // Each follow-up gets armor, absorption and combat events, but must not call
                // Player.attack again. That would spend durability/energy once per contact.
                if (ExecutionBeats.quantum(kind)) followUp = source;
                impact.hurt(source, baseDamage);
            }
        } finally {
            followUp = null;
            striking = false;
            target.invulnerableTime = Math.max(oldTimer, target.invulnerableTime);
        }
        killed = !target.isAlive();
        if (killed) {
            // An early lethal cut goes straight to a short recovery. The original end remains
            // the upper bound so PoiseCombat also ends the animation on tracking clients.
            recoveryEnd =
                    ExecutionFootwork.releaseAfterKill(
                            contact.tick(),
                            ExecutionMotions.hitTick(kind),
                            ExecutionMotions.duration(kind));
        }
        float spent = initial - target.getHealth() - target.getAbsorptionAmount();
        if (Boolean.getBoolean("aif.audit"))
            Fighters.LOG.info(
                    "[AIF_POISE] strike={} kind={} hpSpent={} killed={} contact={} tick={} factor={} base={}",
                    player.getId(),
                    kind,
                    spent,
                    killed,
                    next + 1,
                    player.level().getGameTime() - started,
                    factor,
                    baseDamage);
        if (spent <= 0 && !killed) return;
        if (!connected) ManualCombat.executed(player, target, kind);
        connected = true;
        if (consume && weapon.getCount() == count && weapon.is(before)) {
            // Unbreaking can spare the native stack. The ordinary sword must still shatter.
            weapon.shrink(1);
            player.awardStat(Stats.ITEM_BROKEN.get(before));
        }
        boolean bash = next == 0 && kind.equals("spear") && ExecutionReach.shield(player);
        boolean cut = kind.equals("quantum") || kind.equals("dual_quantum");
        ExecutionSounds.play(
                player,
                target,
                bash ? "slam" : cut ? "saber.hit" : contact.cue(),
                contact.volume(),
                bash ? 1.22f : cut ? 1.12f - next * .1f : contact.pitch());
        ExecutionEffects.hit(
                player,
                target,
                kind,
                next,
                killed || next + 1 == beats.contacts().size(),
                reverse ? otherRed : red,
                reverse ? red : otherRed,
                leftLead);
    }
}
