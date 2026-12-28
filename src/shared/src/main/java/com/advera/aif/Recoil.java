package com.advera.aif;

import java.util.HashMap;
import java.util.Map;
import yesman.epicfight.api.animation.AnimationManager.AnimationAccessor;
import yesman.epicfight.api.animation.AnimationManager.AnimationBuilder;
import yesman.epicfight.api.animation.types.HitAnimation;
import yesman.epicfight.api.asset.AssetAccessor;
import yesman.epicfight.api.model.Armature;
import yesman.epicfight.gameasset.Armatures;

/** Epic Fight's large mobs do not all have a short hit animation. */
final class Recoil extends HitAnimation {
    private static final Map<String, AnimationAccessor<Recoil>> HITS = new HashMap<>();

    static void register(AnimationBuilder b) {
        HITS.put(
                "golem", b.nextAccessor("reaction/iron", a -> new Recoil(a, Armatures.IRON_GOLEM)));
        HITS.put("hoglin", b.nextAccessor("reaction/low", a -> new Recoil(a, Armatures.HOGLIN)));
        HITS.put("ravager", b.nextAccessor("reaction/high", a -> new Recoil(a, Armatures.RAVAGER)));
    }

    static AnimationAccessor<Recoil> forRig(String rig) {
        return HITS.get(rig);
    }

    private Recoil(AnimationAccessor<Recoil> a, AssetAccessor<? extends Armature> rig) {
        super(.05f, a, rig);
    }

    @Override
    public void loadAnimation() {
        var m = new Fighters.Move();
        m.style = MobMotion.Style.BASH;
        m.windup = 2;
        m.active = 1;
        m.recovery = 3;
        m.pitch = -13;
        animationClip = BattleClips.bake(m);
    }
}
