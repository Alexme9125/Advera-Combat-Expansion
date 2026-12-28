package com.advera.aif;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import yesman.epicfight.gameasset.Animations;
import yesman.epicfight.registry.EpicFightRegistries;
import yesman.epicfight.registry.entries.EpicFightItems;
import yesman.epicfight.registry.entries.EpicFightSkills;
import yesman.epicfight.skill.*;
import yesman.epicfight.skill.dodge.DodgeSkill;
import yesman.epicfight.skill.guard.GuardSkill;
import yesman.epicfight.world.capabilities.entitypatch.player.PlayerPatch;
import yesman.epicfight.world.item.SkillBookItem;

final class ManualPlatform {
    private ManualPlatform() {}

    static void init(IEventBus bus) {
        var skills = DeferredRegister.<Skill>create(EpicFightRegistries.Keys.SKILL, "aif");
        for (Manual m : Manual.values()) skills.register(m.key, k -> build(m, k));
        skills.register(bus);
        var events = NeoForge.EVENT_BUS;
        events.addListener(EventPriority.LOWEST, ManualPlatform::death);
        events.addListener(ManualPlatform::clonePlayer);
        events.addListener(ManualPlatform::read);
    }

    private static Skill build(Manual m, ResourceLocation k) {
        if (m.category == SkillCategories.GUARD)
            return GuardSkill.createGuardBuilder(ManualGuard::new).build(k);
        if (m == Manual.ARC)
            return DodgeSkill.createDodgeBuilder(ScreenStep::new)
                    .setAnimations(
                            Animations.BIPED_STEP_FORWARD,
                            Animations.BIPED_STEP_BACKWARD,
                            Animations.BIPED_STEP_LEFT,
                            Animations.BIPED_STEP_RIGHT)
                    .build(k);
        return new SkillBuilder<>(ManualSkill::new).setCategory(m.category).build(k);
    }

    static Skill skill(Manual m) {
        return EpicFightRegistries.SKILL.get(ResourceLocation.fromNamespaceAndPath("aif", m.key));
    }

    static boolean learned(PlayerPatch<?> patch, Skill s) {
        return patch.getPlayerSkills().hasLearned(s);
    }

    static Skill guard() {
        return EpicFightSkills.GUARD.get();
    }

    private static final class ScreenStep extends DodgeSkill {
        ScreenStep(DodgeSkill.Builder<?> b) {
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
            return EpicFightSkills.STEP.get();
        }

        @Override
        public void executeOnServer(SkillContainer c, CompoundTag args) {
            int dir = args.getInt("direction");
            float yaw = args.getFloat("yRot");
            if (!Float.isFinite(yaw) || dir < 0 || dir > 1) return;
            super.executeOnServer(c, args);
            ManualCombat.arc(c.getServerExecutor().getOriginal(), yaw + (dir == 1 ? 180 : 0));
        }
    }

    static ItemStack book(Manual m, ServerPlayer owner) {
        ItemStack stack = new ItemStack(EpicFightItems.SKILLBOOK.get());
        stack.set(
                DataComponents.CUSTOM_NAME,
                net.minecraft.network.chat.Component.translatable(
                        "item.aif.skillbook",
                        net.minecraft.network.chat.Component.translatable(
                                m.skill().getTranslationKey())));
        SkillBookItem.setContainingSkill(Skill.holderOrNull(m.skill()), stack);
        if (owner != null)
            CustomData.update(
                    DataComponents.CUSTOM_DATA,
                    stack,
                    tag -> tag.putUUID("aif_owner", owner.getUUID()));
        return stack;
    }

    static Manual contains(ItemStack book) {
        if (!book.is(EpicFightItems.SKILLBOOK.get())) return null;
        return Manual.from(SkillBookItem.getContainSkill(book).map(h -> h.value()).orElse(null));
    }

    static boolean owned(ItemStack book, java.util.UUID player) {
        var tag = book.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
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
        return !arrow.getPickupItemStackOrigin().has(DataComponents.POTION_CONTENTS);
    }

    static boolean debit(ItemStack blade) {
        if (!PoiseHits.powered(blade)) return false;
        var type =
                net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_TYPE.get(
                        ResourceLocation.parse("mhera:fe"));
        return spend(blade, type);
    }

    private static <T> boolean spend(
            ItemStack blade, net.minecraft.core.component.DataComponentType<T> type) {
        Object value = blade.get(type);
        if (!(value instanceof Number n) || n.longValue() < 800) return false;
        Object left;
        if (value instanceof Long) left = n.longValue() - 800;
        else if (value instanceof Integer) left = n.intValue() - 800;
        else if (value instanceof Double) left = n.doubleValue() - 800;
        else return false;
        @SuppressWarnings("unchecked")
        T amount = (T) left;
        blade.set(type, amount);
        return true;
    }
}
