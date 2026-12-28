package com.advera.aif;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "aif")
public class ProbeEvents {
    static yesman.epicfight.skill.Skill soundGuard(boolean parry) {
        return parry
                ? yesman.epicfight.gameasset.EpicFightSkills.PARRYING
                : yesman.epicfight.gameasset.EpicFightSkills.GUARD;
    }

    @SubscribeEvent
    public static void bladeSound(net.minecraftforge.event.PlayLevelSoundEvent.AtPosition event) {
        if (!event.getLevel().isClientSide() && event.getSound() != null)
            SaberSoundProbe.heard(event.getSound().value().getLocation().toString());
    }

    static net.minecraft.server.level.ServerPlayer player(
            net.minecraft.server.level.ServerLevel world, com.mojang.authlib.GameProfile profile) {
        return net.minecraftforge.common.util.FakePlayerFactory.get(world, profile);
    }

    static void infinite(net.minecraft.world.item.ItemStack sword) {
        sword.getOrCreateTag().putBoolean("Unbreakable", true);
    }

    static ItemStack dye(ServerPlayer player, ItemStack sword, ItemStack dye) {
        var world = player.serverLevel();
        var grid =
                new net.minecraft.world.inventory.TransientCraftingContainer(
                        player.inventoryMenu, 2, 2);
        grid.setItem(0, dye);
        grid.setItem(3, sword);
        var recipe =
                world.getServer()
                        .getRecipeManager()
                        .getRecipeFor(RecipeType.CRAFTING, grid, world)
                        .orElseThrow();
        return recipe.assemble(grid, world.registryAccess());
    }

    static ItemStack prerequisite(boolean guard) {
        var book = new ItemStack(yesman.epicfight.world.item.EpicFightItems.SKILLBOOK.get());
        yesman.epicfight.world.item.SkillBookItem.setContainingSkill(
                guard
                        ? yesman.epicfight.gameasset.EpicFightSkills.GUARD
                        : yesman.epicfight.gameasset.EpicFightSkills.STEP,
                book);
        return book;
    }

    static void step(
            yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch patch) {
        var slot = patch.getSkill(yesman.epicfight.skill.SkillSlots.DODGE);
        net.minecraft.network.FriendlyByteBuf args =
                new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        args.writeInt(0);
        args.writeFloat(-90);
        slot.getSkill().executeOnServer(slot, args);
    }

    static void basic(
            yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch patch) {
        var slot = patch.getSkill(yesman.epicfight.skill.SkillSlots.BASIC_ATTACK);
        slot.getSkill()
                .executeOnServer(
                        slot,
                        new net.minecraft.network.FriendlyByteBuf(
                                io.netty.buffer.Unpooled.EMPTY_BUFFER));
    }

    @SubscribeEvent
    public static void spawned(net.minecraftforge.event.entity.EntityJoinLevelEvent e) {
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
    public static void tick(TickEvent.ServerTickEvent e) {
        if (e.phase == TickEvent.Phase.END) ArenaProbe.tick(e.getServer());
    }
}
