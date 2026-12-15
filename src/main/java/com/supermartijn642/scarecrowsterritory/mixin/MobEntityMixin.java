package com.supermartijn642.scarecrowsterritory.mixin;

import com.supermartijn642.scarecrowsterritory.ScarecrowTracker;
import net.minecraft.entity.MobEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(MobEntity.class)
public class MobEntityMixin {

    // Vanilla's distances in 1.15, squared
    private static final double NO_DESPAWN_DISTANCE_SQR = 32 * 32;
    private static final double DESPAWN_DISTANCE_SQR = 128 * 128;

    @ModifyVariable(
        method = "checkDespawn",
        at = @At("STORE"),
        ordinal = 0
    )
    private double checkDespawn(double distance){
        MobEntity mob = (MobEntity)(Object)this;
        if(distance <= NO_DESPAWN_DISTANCE_SQR || mob.isPersistenceRequired() || mob.requiresCustomPersistence() || !mob.removeWhenFarAway(distance))
            return distance;

        ScarecrowTracker scarecrows = ScarecrowTracker.get(mob.level);
        if(scarecrows.isEmpty())
            return distance;

        // Within the despawn distance only the no-despawn distance can change the outcome
        double searchDistance = distance <= DESPAWN_DISTANCE_SQR ? 32 : 128;
        return Math.min(distance, scarecrows.nearestDistanceSqr(mob.getX(), mob.getY(), mob.getZ(), searchDistance));
    }
}
