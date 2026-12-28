package com.advera.aif;

import net.minecraft.world.entity.Mob;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityAttributeModificationEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import yesman.epicfight.api.forgeevent.EntityPatchRegistryEvent;
import yesman.epicfight.gameasset.Armatures;
import yesman.epicfight.world.capabilities.entitypatch.MobPatch;
import yesman.epicfight.world.entity.ai.attribute.EpicFightAttributes;

@Mod("aif")
public final class AdveraCombatExpansion {
    public AdveraCombatExpansion() {
        Fighters.load(20);
        var bus = FMLJavaModLoadingContext.get().getModEventBus();
        bus.addListener(Fighters::animations);
        PoisePlatform.init(bus);
        bus.addListener(this::attributes);
        bus.addListener(this::patches);
        MinecraftForge.EVENT_BUS.addListener(this::projectile);
        MinecraftForge.EVENT_BUS.addListener(this::interrupted);
    }

    private void interrupted(net.minecraftforge.event.entity.living.LivingAttackEvent event) {
        if (FightMob.interrupt(event.getSource())) event.setCanceled(true);
    }

    private void projectile(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide()) FightMob.projectile(event.getEntity());
    }

    private void patches(EntityPatchRegistryEvent event) {
        Fighters.bind(
                (type, spec) -> {
                    // Multipart children may share their parent's registered EntityType.
                    if (event.getTypeEntry()
                                    .putIfAbsent(
                                            type,
                                            e ->
                                                    () ->
                                                            e instanceof Mob mob
                                                                    ? new FightMob(mob, spec)
                                                                    : null)
                            == null) Armatures.registerEntityTypeArmature(type, spec.armature());
                    else Fighters.LOG.warn("[aif] Preserving previous patch for {}", spec.key());
                });
    }

    private void attributes(EntityAttributeModificationEvent event) {
        Fighters.installed(
                (type, spec) -> {
                    for (var attribute :
                            new net.minecraft.world.entity.ai.attributes.Attribute[] {
                                EpicFightAttributes.WEIGHT.get(),
                                        EpicFightAttributes.STUN_ARMOR.get(),
                                EpicFightAttributes.MAX_STRIKES.get(),
                                        EpicFightAttributes.ARMOR_NEGATION.get()
                            }) if (!event.has(type, attribute)) event.add(type, attribute);
                    var impact = EpicFightAttributes.IMPACT.get();
                    if (!event.has(type, impact)) event.add(type, impact, spec.impact);
                });
    }
}

abstract class PlatformMob extends MobPatch<Mob> {
    PlatformMob(Mob mob) {
        super();
    }

    abstract void observe();

    @Override
    protected void serverTick(LivingEvent.LivingTickEvent event) {
        super.serverTick(event);
        observe();
    }
}
