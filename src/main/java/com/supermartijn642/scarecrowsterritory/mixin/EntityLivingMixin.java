package com.supermartijn642.scarecrowsterritory.mixin;

import com.supermartijn642.scarecrowsterritory.ScarecrowTracker;
import net.minecraft.entity.EntityLiving;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(EntityLiving.class)
public abstract class EntityLivingMixin {

    @Shadow
    protected abstract boolean canDespawn();

    @ModifyVariable(
        method = "despawnEntity",
        at = @At("STORE"),
        ordinal = 3
    )
    private double despawnEntity(double distanceSqr){
        EntityLiving mob = (EntityLiving)(Object)this;
        if(distanceSqr <= 1024.0D || mob.isNoDespawnRequired() || !this.canDespawn())
            return distanceSqr;

        ScarecrowTracker scarecrows = ScarecrowTracker.get(mob.world);
        if(scarecrows.isEmpty())
            return distanceSqr;

        // Use the distance to the nearest player or scarecrow, whichever is closer
        // Only the no-despawn distance can change the outcome while the mob isn't far enough to despawn instantly
        double searchDistance = distanceSqr > 16384.0D ? 128 : 32;
        return Math.min(distanceSqr, scarecrows.nearestDistanceSqr(mob.posX, mob.posY, mob.posZ, searchDistance));
    }
}
