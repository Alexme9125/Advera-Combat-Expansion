package com.advera.aif.mixin;

import com.advera.aif.BossRealm;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Group;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "twilightforest.entity.boss.SnowQueen", remap = false)
abstract class RealmSnowMixin {

    @Group(name = "aif$crystal", min = 1, max = 1)
    @ModifyArg(
            method = "summonMinionAt",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"),
            index = 0,
            require = 0)
    private Entity aif$crystal(Entity minion) {
        BossRealm.summon((Mob) (Object) this, minion);
        return minion;
    }

    @Group(name = "aif$crystal", min = 1, max = 1)
    @ModifyArg(
            method = "summonMinionAt",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/level/Level;m_7967_(Lnet/minecraft/world/entity/Entity;)Z"),
            index = 0,
            require = 0)
    private Entity aif$crystalForge(Entity minion) {
        BossRealm.summon((Mob) (Object) this, minion);
        return minion;
    }

    @Inject(method = "incrementSuccessfulDrops", at = @At("RETURN"))
    private void aif$drop(CallbackInfo ci) {
        BossRealm.drop((Mob) (Object) this);
    }
}
