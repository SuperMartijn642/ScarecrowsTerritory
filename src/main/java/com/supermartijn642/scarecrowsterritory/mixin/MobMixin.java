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
        method = "checkDespawn()V",
        at = @At("STORE"),
        ordinal = 0
    )
    private double checkDespawn(double distance){
        //noinspection DataFlowIssue
        Mob mob = (Mob)(Object)this;
        MobCategory category = mob.getType().getCategory();
        int noDespawnDistance = category.getNoDespawnDistance();
        if(distance < noDespawnDistance * noDespawnDistance
            || mob.isPersistenceRequired() || mob.requiresCustomPersistence()
            || !mob.removeWhenFarAway(distance))
            return distance;

        ScarecrowTracker scarecrows = ScarecrowTracker.get(mob.level());
        if(scarecrows.isEmpty())
            return distance;

        // Use the distance to the nearest player or scarecrow, whichever is closer
        // Only the boundary of the no despawn distance can change the outcome when the mob isn't beyond the despawn distance
        int despawnDistance = category.getDespawnDistance();
        int searchDistance = distance > despawnDistance * despawnDistance ? despawnDistance : noDespawnDistance;
        return Math.min(distance, scarecrows.nearestDistanceSqr(mob.getX(), mob.getY(), mob.getZ(), searchDistance));
    }
}
