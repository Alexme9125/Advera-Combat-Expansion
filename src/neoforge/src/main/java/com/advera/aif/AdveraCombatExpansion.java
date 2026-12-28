package com.advera.aif;

import java.util.List;
import net.minecraft.world.entity.Mob;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityAttributeModificationEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import yesman.epicfight.api.event.EpicFightEventHooks;
import yesman.epicfight.api.event.types.registry.EntityPatchRegistryEvent;
import yesman.epicfight.gameasset.Armatures;
import yesman.epicfight.registry.entries.EpicFightAttributes;
import yesman.epicfight.world.capabilities.entitypatch.MobPatch;

@Mod("aif")
public final class AdveraCombatExpansion {
    public AdveraCombatExpansion(IEventBus bus) {
        Fighters.load(21);
        bus.addListener(Fighters::animations);
        PoisePlatform.init(bus);
        bus.addListener(this::attributes);
        EpicFightEventHooks.Registry.ENTITY_PATCH.registerEvent(this::patches);
        NeoForge.EVENT_BUS.addListener(this::projectile);
        NeoForge.EVENT_BUS.addListener(this::interrupted);
    }

    private void interrupted(
            net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent event) {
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
                            List.of(
                                    EpicFightAttributes.WEIGHT,
                                    EpicFightAttributes.STUN_ARMOR,
                                    EpicFightAttributes.MAX_STRIKES,
                                    EpicFightAttributes.ARMOR_NEGATION))
                        if (!event.has(type, attribute)) event.add(type, attribute);
                    if (!event.has(type, EpicFightAttributes.IMPACT))
                        event.add(type, EpicFightAttributes.IMPACT, spec.impact);
                });
    }
}

abstract class PlatformMob extends MobPatch<Mob> {
    PlatformMob(Mob mob) {
        super(mob);
    }

    abstract void observe();

    @Override
    public void postTickServer() {
        super.postTickServer();
        observe();
    }
}
