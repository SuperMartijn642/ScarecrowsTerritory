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
    private double checkDespawn(double distance){
        Mob mob = (Mob)(Object)this;
        MobCategory category = mob.getType().getCategory();
        int noDespawnDistance = category.getNoDespawnDistance();
        if(distance <= noDespawnDistance * noDespawnDistance || mob.isPersistenceRequired() || mob.requiresCustomPersistence() || !mob.removeWhenFarAway(distance))
            return distance;

        ScarecrowTracker scarecrows = ScarecrowTracker.get(mob.level);
        if(scarecrows.isEmpty())
            return distance;

        // Only search as far as needed to change the outcome
        int despawnDistance = category.getDespawnDistance();
        int searchDistance = distance <= despawnDistance * despawnDistance ? noDespawnDistance : despawnDistance;
        return Math.min(distance, scarecrows.nearestDistanceSqr(mob.getX(), mob.getY(), mob.getZ(), searchDistance));
    }
}
