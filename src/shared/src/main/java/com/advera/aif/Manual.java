package com.advera.aif;

import net.minecraft.world.entity.player.Player;
import yesman.epicfight.skill.Skill;
import yesman.epicfight.skill.SkillCategories;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.player.PlayerPatch;

/** Stable skill keys. All clients register the same skills even without optional equipment. */
public enum Manual {
    LISTEN("read_poise", SkillCategories.PASSIVE),
    CLOSE("close_in", SkillCategories.MOVER),
    COIL("coil_step", SkillCategories.DODGE),
    MIRROR("mirror_guard", SkillCategories.GUARD),
    SILVER("silver_riposte", SkillCategories.GUARD),
    WIND("wind_catch", SkillCategories.MOVER),
    ANCHOR("tide_anchor", SkillCategories.IDENTITY),
    CRAB("crystal_cadence", SkillCategories.IDENTITY),
    TAIL("tail_sweep", SkillCategories.IDENTITY),
    WEDGE("bone_wedge", SkillCategories.PASSIVE),
    PRISM("prism_cut", SkillCategories.PASSIVE),
    ARC("arc_screen", SkillCategories.DODGE);

    final String key;
    final SkillCategories category;

    Manual(String key, SkillCategories category) {
        this.key = key;
        this.category = category;
    }

    /** Resource path shared by the skill and its book. */
    public String path() {
        return key;
    }

    /** Read an Epic Fight book without altering its contents. */
    public static Manual inBook(net.minecraft.world.item.ItemStack stack) {
        if (stack.isEmpty()
                || !(stack.getItem() instanceof yesman.epicfight.world.item.SkillBookItem))
            return null;
        return ManualPlatform.contains(stack);
    }

    /** Resolve the active registry after datapack reloads. */
    public Skill skill() {
        return ManualPlatform.skill(this);
    }

    /** EF normally checks the active slot. A previously learned prerequisite also counts. */
    public static boolean knows(Player actor, Skill prerequisite) {
        if (prerequisite == null) return true;
        PlayerPatch<?> patch = EpicFightCapabilities.getEntityPatch(actor, PlayerPatch.class);
        return patch != null
                && (ManualPlatform.learned(patch, prerequisite)
                        || patch.getSkill(prerequisite) != null);
    }

    /** Check the equipped container, not just the learned skills. */
    public boolean worn(Player p) {
        PlayerPatch<?> patch = EpicFightCapabilities.getEntityPatch(p, PlayerPatch.class);
        if (patch == null || !patch.isEpicFightMode() || p.isSpectator()) return false;
        var skill = skill();
        var slot = skill == null ? null : patch.getSkill(skill);
        return slot != null && !slot.isDisabled() && slot.getSkill() == skill;
    }

    /** Preview a known ground combo without changing the player's attack counter. */
    public static int forecast(Player player) {
        if (!LISTEN.worn(player)) return 0;
        var patch = EpicFightCapabilities.getEntityPatch(player, PlayerPatch.class);
        if (patch == null || player.isSprinting() || !player.onGround()) return 0;
        var combos = patch.getPrimaryItemCapability().getAutoAttackMotion(patch);
        if (combos == null || combos.size() < 3) return 0;
        int index = Math.floorMod(PoiseHits.nextAttack(patch), combos.size() - 2);
        var id = combos.get(index).registryName();
        if (id == null
                || !id.getNamespace().equals("epicfight")
                || !id.getPath().startsWith("biped/combat/")) return 0;
        var power = PoiseWeapon.profile(patch, player.getItemInHand(patch.getPrimaryHand()));
        if (power == PoisePower.OTHER) return 0;
        var motion = id.getPath().substring(6);
        return (int) (power.combat(motion, 0, 0) + (motion.endsWith("dagger_dual_auto4") ? 18 : 0));
    }

    static Manual from(Skill skill) {
        if (skill != null) for (Manual type : values()) if (skill == type.skill()) return type;
        return null;
    }
}
