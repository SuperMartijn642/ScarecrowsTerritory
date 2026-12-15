package com.supermartijn642.scarecrowsterritory.mixin;

import com.supermartijn642.scarecrowsterritory.ScarecrowTracker;
import net.minecraft.entity.EntityClassification;
import net.minecraft.entity.MobEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(MobEntity.class)
public class MobEntityMixin {

    @ModifyVariable(
        method = "checkDespawn",
        at = @At("STORE"),
        ordinal = 0
    )
    private double checkDespawn(double distanceSqr){
        //noinspection DataFlowIssue
        MobEntity mob = (MobEntity)(Object)this;
        ScarecrowTracker scarecrows = ScarecrowTracker.get(mob.level);
        if(scarecrows.isEmpty())
            return distanceSqr;

        EntityClassification category = mob.getType().getCategory();
        int noDespawnDistance = category.getNoDespawnDistance();
        if(distanceSqr < noDespawnDistance * noDespawnDistance
            || mob.isPersistenceRequired() || mob.requiresCustomPersistence()
            || !mob.removeWhenFarAway(distanceSqr))
            return distanceSqr;

        // Beyond the despawn distance only a scarecrow within the despawn distance matters, otherwise only the no despawn distance
        int despawnDistance = category.getDespawnDistance();
        double maxDistance = distanceSqr > despawnDistance * despawnDistance ? despawnDistance : noDespawnDistance;
        return Math.min(distanceSqr, scarecrows.nearestDistanceSqr(mob.getX(), mob.getY(), mob.getZ(), maxDistance));
    }
}
