package com.supermartijn642.scarecrowsterritory.mixin;

import com.supermartijn642.scarecrowsterritory.ScarecrowTracker;
import com.supermartijn642.scarecrowsterritory.ScarecrowsTerritoryConfig;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.spawner.AbstractSpawner;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractSpawner.class)
public abstract class AbstractSpawnerMixin {

    @Shadow
    private int requiredPlayerRange;

    @Shadow
    public abstract World getLevel();

    @Shadow
    public abstract BlockPos getPos();

    @Inject(
        method = "isNearPlayer",
        at = @At("RETURN"),
        cancellable = true
    )
    private void isNearPlayer(CallbackInfoReturnable<Boolean> ci){
        if(ci.getReturnValue() || !ScarecrowsTerritoryConfig.loadSpawners.get())
            return;

        ScarecrowTracker scarecrows = ScarecrowTracker.get(this.getLevel());
        BlockPos pos = this.getPos();
        if(!scarecrows.isEmpty() && scarecrows.hasScarecrowWithin(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, this.requiredPlayerRange))
            ci.setReturnValue(true);
    }
}
