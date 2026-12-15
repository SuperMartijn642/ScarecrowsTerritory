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

    // Use the distance to the nearest player or scarecrow, whichever is closer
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
        if(distanceSqr < noDespawnDistance * noDespawnDistance)
            return distanceSqr;

        ScarecrowTracker scarecrows = ScarecrowTracker.get(mob.level());
        if(scarecrows.isEmpty() || !mob.removeWhenFarAway(distanceSqr))
            return distanceSqr;

        // Only the no despawn distance can change the outcome when the mob can't despawn instantly
        int despawnDistance = category.getDespawnDistance();
        int searchDistance = distanceSqr <= despawnDistance * despawnDistance ? noDespawnDistance : despawnDistance;
        return Math.min(distanceSqr, scarecrows.nearestDistanceSqr(mob.getX(), mob.getY(), mob.getZ(), searchDistance));
    }
}
