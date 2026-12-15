package com.supermartijn642.scarecrowsterritory.mixin;

import com.supermartijn642.scarecrowsterritory.ScarecrowTracker;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Mob.class)
public class MobMixin {

    @ModifyVariable(
        method = "checkDespawn",
        at = @At("STORE"),
        ordinal = 0
    )
    private double checkDespawn(double distanceSqr){
        Mob mob = (Mob)(Object)this;
        ScarecrowTracker scarecrows = ScarecrowTracker.get(mob.level());
        if(scarecrows.isEmpty())
            return distanceSqr;

        MobCategory category = mob.getType().getCategory();
        int noDespawnDistance = category.getNoDespawnDistance();
        if(distanceSqr <= noDespawnDistance * noDespawnDistance
            || mob.isPersistenceRequired() || mob.requiresCustomPersistence()
            || !mob.removeWhenFarAway(distanceSqr))
            return distanceSqr;

        // Only the no despawn distance matters when the mob can't despawn instantly
        int despawnDistance = category.getDespawnDistance();
        double searchDistance = distanceSqr > despawnDistance * despawnDistance ? despawnDistance : noDespawnDistance;
        return Math.min(distanceSqr, scarecrows.nearestDistanceSqr(mob.getX(), mob.getY(), mob.getZ(), searchDistance));
    }
}
