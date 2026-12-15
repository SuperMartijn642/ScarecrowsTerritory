package com.supermartijn642.scarecrowsterritory.mixin;

import com.supermartijn642.scarecrowsterritory.ScarecrowTracker;
import com.supermartijn642.scarecrowsterritory.ScarecrowsTerritoryConfig;
import net.minecraft.tileentity.MobSpawnerBaseLogic;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MobSpawnerBaseLogic.class)
public abstract class MobSpawnerBaseLogicMixin {

    @Shadow
    private int activatingRangeFromPlayer;

    @Shadow
    public abstract World getSpawnerWorld();

    @Shadow
    public abstract BlockPos getSpawnerPosition();

    @Inject(
        method = "isActivated",
        at = @At("RETURN"),
        cancellable = true
    )
    private void isActivated(CallbackInfoReturnable<Boolean> ci){
        if(ci.getReturnValueZ() || !ScarecrowsTerritoryConfig.loadSpawners.get())
            return;

        ScarecrowTracker scarecrows = ScarecrowTracker.get(this.getSpawnerWorld());
        if(scarecrows.isEmpty())
            return;

        // Treat scarecrows like players
        BlockPos pos = this.getSpawnerPosition();
        if(scarecrows.hasScarecrowWithin(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, this.activatingRangeFromPlayer))
            ci.setReturnValue(true);
    }
}
