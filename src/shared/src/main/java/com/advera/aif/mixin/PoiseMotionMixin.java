package com.advera.aif.mixin;

import com.advera.aif.PoiseCombat;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Suspend navigation drift and knockback without changing NoAI, gravity or the saved pose. */
@Mixin(value = Entity.class, remap = false)
abstract class PoiseMotionMixin {
    @Inject(
            method = {
                "move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V",
                "m_6478_(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V"
            },
            at = @At("HEAD"),
            cancellable = true)
    private void aif$hold(MoverType type, Vec3 movement, CallbackInfo ci) {
        if (type == MoverType.SELF && (Object) this instanceof Mob mob && PoiseCombat.held(mob))
            ci.cancel();
    }
}
