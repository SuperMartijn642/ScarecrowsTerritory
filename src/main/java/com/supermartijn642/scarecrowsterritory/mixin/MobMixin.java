package com.supermartijn642.scarecrowsterritory.mixin;

import com.supermartijn642.scarecrowsterritory.ScarecrowTracker;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Created 25/03/2023 by SuperMartijn642
 */
@Mixin(Mob.class)
public class MobMixin {

    @ModifyVariable(
        method = "checkDespawn",
        at = @At("STORE"),
        ordinal = 0
    )
    private double checkDespawn(double distanceSqr){
        //noinspection DataFlowIssue
        Mob mob = (Mob)(Object)this;
        MobCategory category = mob.getType().getCategory();
        int noDespawnDistance = category.getNoDespawnDistance();
        if(distanceSqr <= noDespawnDistance * noDespawnDistance)
            return distanceSqr;

        ScarecrowTracker scarecrows = ScarecrowTracker.get(mob.level());
        if(scarecrows.isEmpty() || mob.isPersistenceRequired() || mob.requiresCustomPersistence() || !mob.removeWhenFarAway(distanceSqr))
            return distanceSqr;

        // Only the instant despawn distance matters when the nearest player is beyond it, otherwise only the no despawn distance
        int despawnDistance = category.getDespawnDistance();
        int searchDistance = distanceSqr > despawnDistance * despawnDistance ? despawnDistance : noDespawnDistance;
        return Math.min(distanceSqr, scarecrows.nearestDistanceSqr(mob.getX(), mob.getY(), mob.getZ(), searchDistance));
    }
}
