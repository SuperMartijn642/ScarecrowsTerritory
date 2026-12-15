package com.supermartijn642.scarecrowsterritory.mixin;

import com.supermartijn642.scarecrowsterritory.ScarecrowTracker;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LocalMobCapCalculator;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LocalMobCapCalculator.class)
public class LocalMobCapCalculatorMixin {

    @Unique
    @Nullable
    private ScarecrowTracker scarecrowsterritory$scarecrows;

    @Inject(
        method = "<init>",
        at = @At("TAIL")
    )
    private void init(ChunkMap chunkMap, CallbackInfo ci){
        // Reuse vanilla's pass over all entities to count the mobs for the scarecrows
        ServerLevel level = chunkMap.level;
        ScarecrowTracker scarecrows = ScarecrowTracker.get(level);
        if(!scarecrows.isEmpty()){
            scarecrows.startMobCounts(level.getGameTime());
            this.scarecrowsterritory$scarecrows = scarecrows;
        }
    }

    @Inject(
        method = "addMob",
        at = @At("HEAD")
    )
    private void addMob(ChunkPos chunkPos, MobCategory category, CallbackInfo ci){
        if(this.scarecrowsterritory$scarecrows != null)
            this.scarecrowsterritory$scarecrows.countMob(chunkPos.toLong(), category);
    }
}
