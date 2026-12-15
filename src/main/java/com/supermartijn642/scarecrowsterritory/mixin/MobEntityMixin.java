package com.supermartijn642.scarecrowsterritory.mixin;

import com.supermartijn642.scarecrowsterritory.ScarecrowTracker;
import net.minecraft.entity.MobEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(MobEntity.class)
public class MobEntityMixin {

    // Vanilla's despawn distances in 1.14
    private static final int NO_DESPAWN_DISTANCE = 32;
    private static final int DESPAWN_DISTANCE = 128;

    @ModifyVariable(
        method = "checkDespawn",
        at = @At("STORE"),
        ordinal = 0
    )
    private double checkDespawn(double distanceSqr){
        //noinspection DataFlowIssue
        MobEntity mob = (MobEntity)(Object)this;
        if(distanceSqr <= NO_DESPAWN_DISTANCE * NO_DESPAWN_DISTANCE || mob.isPersistenceRequired() || mob.requiresCustomPersistence() || !mob.removeWhenFarAway(distanceSqr))
            return distanceSqr;

        ScarecrowTracker scarecrows = ScarecrowTracker.get(mob.level);
        if(scarecrows.isEmpty())
            return distanceSqr;

        // Up to the despawn distance only the no-despawn distance can change the outcome
        int searchDistance = distanceSqr <= DESPAWN_DISTANCE * DESPAWN_DISTANCE ? NO_DESPAWN_DISTANCE : DESPAWN_DISTANCE;
        return Math.min(distanceSqr, scarecrows.nearestDistanceSqr(mob.x, mob.y, mob.z, searchDistance));
    }
}
