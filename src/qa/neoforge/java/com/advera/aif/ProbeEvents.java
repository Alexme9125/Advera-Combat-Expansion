package com.advera.aif;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@EventBusSubscriber(modid = "aif")
public class ProbeEvents {
    static yesman.epicfight.skill.Skill soundGuard(boolean parry) {
        return parry
                ? yesman.epicfight.registry.entries.EpicFightSkills.PARRYING.get()
                : yesman.epicfight.registry.entries.EpicFightSkills.GUARD.get();
    }

    @SubscribeEvent
    public static void bladeSound(
            net.neoforged.neoforge.event.PlayLevelSoundEvent.AtPosition event) {
        if (!event.getLevel().isClientSide() && event.getSound() != null)
            SaberSoundProbe.heard(event.getSound().value().getLocation().toString());
    }

    static net.minecraft.server.level.ServerPlayer player(
            net.minecraft.server.level.ServerLevel world, com.mojang.authlib.GameProfile profile) {
        return net.neoforged.neoforge.common.util.FakePlayerFactory.get(world, profile);
    }

    static void infinite(net.minecraft.world.item.ItemStack sword) {
        sword.set(
                net.minecraft.core.component.DataComponents.UNBREAKABLE,
                new net.minecraft.world.item.component.Unbreakable(true));
        var key =
                net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_TYPE.get(
                        net.minecraft.resources.ResourceLocation.parse(
                                "twilightforest:infinite_glass_sword"));
        if (key != null)
            sword.set(
                    (net.minecraft.core.component.DataComponentType<net.minecraft.util.Unit>) key,
                    net.minecraft.util.Unit.INSTANCE);
    }

    static ItemStack dye(ServerPlayer player, ItemStack sword, ItemStack dye) {
        var world = player.serverLevel();
        var grid =
                net.minecraft.world.item.crafting.CraftingInput.of(
                        2, 2, java.util.List.of(dye, ItemStack.EMPTY, ItemStack.EMPTY, sword));
        var recipe =
                world.getServer()
                        .getRecipeManager()
                        .getRecipeFor(RecipeType.CRAFTING, grid, world)
                        .orElseThrow()
                        .value();
        return recipe.assemble(grid, world.registryAccess());
    }

    static ItemStack prerequisite(boolean guard) {
        var book = new ItemStack(yesman.epicfight.registry.entries.EpicFightItems.SKILLBOOK.get());
        yesman.epicfight.world.item.SkillBookItem.setContainingSkill(
                guard
                        ? yesman.epicfight.registry.entries.EpicFightSkills.GUARD
                        : yesman.epicfight.registry.entries.EpicFightSkills.STEP,
                book);
        return book;
    }

    static void step(
            yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch patch) {
        var slot = patch.getSkill(yesman.epicfight.skill.SkillSlots.DODGE);
        net.minecraft.nbt.CompoundTag args = new net.minecraft.nbt.CompoundTag();
        args.putInt("direction", 0);
        args.putFloat("yRot", -90);
        slot.getSkill().executeOnServer(slot, args);
    }

    static void basic(
            yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch patch) {
        var slot = patch.getSkill(yesman.epicfight.skill.SkillSlots.COMBO_ATTACKS);
        slot.getSkill().executeOnServer(slot, new net.minecraft.nbt.CompoundTag());
    }

    @SubscribeEvent
    public static void spawned(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent e) {
        if (!e.getLevel().isClientSide()) {
            NativeWeaponProbe.spawned(e.getEntity());
            CatStudioProbe.spawned(e.getEntity());
        }
    }

    @SubscribeEvent
    public static void commands(RegisterCommandsEvent event) {
        ArenaProbe.register(event.getDispatcher());
    }

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post e) {
        ArenaProbe.tick(e.getServer());
    }
}
