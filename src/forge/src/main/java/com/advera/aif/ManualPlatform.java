package com.advera.aif;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import yesman.epicfight.api.data.reloader.SkillManager;
import yesman.epicfight.api.forgeevent.SkillBuildEvent;
import yesman.epicfight.gameasset.Animations;
import yesman.epicfight.gameasset.EpicFightSkills;
import yesman.epicfight.skill.*;
import yesman.epicfight.skill.dodge.DodgeSkill;
import yesman.epicfight.skill.guard.GuardSkill;
import yesman.epicfight.world.capabilities.entitypatch.player.PlayerPatch;
import yesman.epicfight.world.item.EpicFightItems;
import yesman.epicfight.world.item.SkillBookItem;

final class ManualPlatform {
    private ManualPlatform() {}

    static void init(IEventBus bus) {
        bus.addListener(ManualPlatform::build);
        var events = MinecraftForge.EVENT_BUS;
        events.addListener(EventPriority.LOWEST, ManualPlatform::death);
        events.addListener(ManualPlatform::clonePlayer);
        events.addListener(ManualPlatform::read);
    }

    private static void build(SkillBuildEvent event) {
        var reg = event.createRegistryWorker("aif");
        for (Manual m : Manual.values()) {
            if (m.category == SkillCategories.GUARD)
                reg.build(m.key, ManualGuard::new, GuardSkill.createGuardBuilder());
            else if (m == Manual.ARC)
                reg.build(
                        m.key,
                        ScreenStep::new,
                        DodgeSkill.createDodgeBuilder()
                                .setAnimations(
                                        Animations.BIPED_STEP_FORWARD,
                                        Animations.BIPED_STEP_BACKWARD,
                                        Animations.BIPED_STEP_LEFT,
                                        Animations.BIPED_STEP_RIGHT));
            else reg.build(m.key, ManualSkill::new, Skill.createBuilder().setCategory(m.category));
        }
    }

    static Skill skill(Manual m) {
        return SkillManager.getSkill("aif:" + m.key);
    }

    static boolean learned(PlayerPatch<?> patch, Skill s) {
        return patch.getSkillCapability().hasLearned(s);
    }

    static Skill guard() {
        return EpicFightSkills.GUARD;
    }

    private static final class ScreenStep extends DodgeSkill {
        ScreenStep(DodgeSkill.Builder b) {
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
            return EpicFightSkills.STEP;
        }

        @Override
        public void executeOnServer(SkillContainer c, FriendlyByteBuf args) {
            if (args.readableBytes() < 8) return;
            int dir = args.getInt(args.readerIndex());
            float yaw = args.getFloat(args.readerIndex() + 4);
            if (!Float.isFinite(yaw) || dir < 0 || dir > 1) return;
            super.executeOnServer(c, args);
            ManualCombat.arc(c.getServerExecutor().getOriginal(), yaw + (dir == 1 ? 180 : 0));
        }
    }

    static ItemStack book(Manual m, ServerPlayer owner) {
        ItemStack stack = new ItemStack(EpicFightItems.SKILLBOOK.get());
        stack.setHoverName(
                net.minecraft.network.chat.Component.translatable(
                        "item.aif.skillbook",
                        net.minecraft.network.chat.Component.translatable(
                                m.skill().getTranslationKey())));
        SkillBookItem.setContainingSkill(m.skill(), stack);
        if (owner != null) stack.getOrCreateTag().putUUID("aif_owner", owner.getUUID());
        return stack;
    }

    static Manual contains(ItemStack book) {
        if (!book.is(EpicFightItems.SKILLBOOK.get())) return null;
        return Manual.from(SkillBookItem.getContainSkill(book));
    }

    static boolean owned(ItemStack book, java.util.UUID player) {
        var tag = book.getTag();
        return tag == null || !tag.hasUUID("aif_owner") || tag.getUUID("aif_owner").equals(player);
    }

    private static void read(PlayerInteractEvent.RightClickItem event) {
        var stack = event.getItemStack();
        if (stack.is(EpicFightItems.SKILLBOOK.get())
                && !owned(stack, event.getEntity().getUUID())) {
            event.setCanceled(true);
            event.getEntity()
                    .displayClientMessage(
                            net.minecraft.network.chat.Component.translatable(
                                    "message.aif.bound_book"),
                            true);
        }
    }

    private static void clonePlayer(PlayerEvent.Clone event) {
        if (event.getEntity() instanceof ServerPlayer p)
            ManualRewards.clone(event.getOriginal(), p);
    }

    private static void death(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) ManualRewards.fallen(p);
        else if (event.getEntity() instanceof Mob mob && !mob.level().isClientSide())
            ManualRewards.death(mob, event.getSource());
    }

    static boolean plain(AbstractArrow arrow) {
        if (arrow.getType() != net.minecraft.world.entity.EntityType.ARROW
                || arrow.getPierceLevel() != 0) return false;
        var tag = arrow.saveWithoutId(new net.minecraft.nbt.CompoundTag());
        return !tag.contains("Potion") && !tag.contains("CustomPotionEffects");
    }

    static boolean debit(ItemStack blade) {
        if (!PoiseHits.powered(blade)) return false;
        var tag = blade.getOrCreateTag();
        tag.putLong("mhera_fe", tag.getLong("mhera_fe") - 800);
        return true;
    }
}
