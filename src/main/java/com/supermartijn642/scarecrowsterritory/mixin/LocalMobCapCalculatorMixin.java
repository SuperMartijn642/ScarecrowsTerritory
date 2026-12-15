package com.supermartijn642.scarecrowsterritory.mixin;

import com.supermartijn642.scarecrowsterritory.ScarecrowTracker;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LocalMobCapCalculator;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LocalMobCapCalculator.class)
public class LocalMobCapCalculatorMixin {

    @Shadow
    @Final
    private ChunkMap chunkMap;

    @Inject(
        method = "<init>",
        at = @At("TAIL")
    )
    private void init(ChunkMap chunkMap, CallbackInfo ci){
        // Reuse the pass over all mobs which vanilla makes every tick
        ServerLevel level = ((ChunkMapAccessor)chunkMap).getLevel();
        ScarecrowTracker scarecrows = ScarecrowTracker.get(level);
        if(!scarecrows.isEmpty())
            scarecrows.startMobCounts(level.getGameTime());
    }

    @Inject(
        method = "addMob",
        at = @At("HEAD")
    )
    private void addMob(ChunkPos pos, MobCategory category, CallbackInfo ci){
        ScarecrowTracker scarecrows = ScarecrowTracker.get(((ChunkMapAccessor)this.chunkMap).getLevel());
        if(!scarecrows.isEmpty())
            scarecrows.addMobCount(category, pos.pack());
    }
}
