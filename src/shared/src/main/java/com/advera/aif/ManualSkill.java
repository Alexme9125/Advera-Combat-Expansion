package com.advera.aif;

import net.minecraft.server.level.ServerPlayer;
import yesman.epicfight.api.animation.AnimationManager.AnimationAccessor;
import yesman.epicfight.api.animation.types.StaticAnimation;
import yesman.epicfight.skill.Skill;
import yesman.epicfight.skill.SkillBuilder;
import yesman.epicfight.skill.SkillContainer;
import yesman.epicfight.skill.guard.GuardSkill;
import yesman.epicfight.world.capabilities.entitypatch.player.PlayerPatch;
import yesman.epicfight.world.capabilities.item.CapabilityItem;

/** The additional input is routed by ManualInput. Never debit stamina for a rejected request. */
class ManualSkill extends Skill {
    ManualSkill(SkillBuilder<?> builder) {
        super(builder);
    }

    @Override
    public boolean canExecute(SkillContainer c) {
        return false;
    }
}

class ManualGuard extends GuardSkill {
    ManualGuard(GuardSkill.Builder b) {
        super(b);
    }

    @Override
    public boolean canEquip(
            yesman.epicfight.world.capabilities.entitypatch.player.PlayerPatch<?> patch) {
        return super.canEquip(patch)
                && (ManualPlatform.learned(patch, this)
                        || Manual.knows(patch.getOriginal(), getPriorSkill()));
    }

    @Override
    public Skill getPriorSkill() {
        return ManualPlatform.guard();
    }

    @Override
    public void startHolding(SkillContainer c) {
        super.startHolding(c);
        if (c.getExecutor().getOriginal() instanceof ServerPlayer p) ManualCombat.raised(p);
    }

    @Override
    public void resetHolding(SkillContainer c) {
        if (c.getExecutor().getOriginal() instanceof ServerPlayer p) ManualCombat.released(p);
        super.resetHolding(c);
    }

    @Override
    protected AnimationAccessor<? extends StaticAnimation> getGuardMotion(
            SkillContainer c, PlayerPatch<?> patch, CapabilityItem cap, BlockType type) {
        var animation = super.getGuardMotion(c, patch, cap, type);
        if (c != null && patch.getOriginal() instanceof ServerPlayer p)
            ManualCombat.guardContact(p, type == BlockType.GUARD);
        return animation;
    }
}
