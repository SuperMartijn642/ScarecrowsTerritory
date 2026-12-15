package com.supermartijn642.scarecrowsterritory.mixin;

import com.supermartijn642.scarecrowsterritory.ScarecrowTracker;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LocalMobCapCalculator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LocalMobCapCalculator.class)
public class LocalMobCapCalculatorMixin {

    @Unique
    private ScarecrowTracker scarecrowsterritory$scarecrows;

    @Inject(
        method = "<init>",
        at = @At("TAIL")
    )
    private void init(ChunkMap chunkMap, CallbackInfo ci){
        ScarecrowTracker scarecrows = ScarecrowTracker.get(((ChunkMapAccessor)chunkMap).getLevel());
        if(!scarecrows.isEmpty()){
            this.scarecrowsterritory$scarecrows = scarecrows;
            scarecrows.startMobCounts(((ChunkMapAccessor)chunkMap).getLevel().getGameTime());
        }
    }

    @Inject(
        method = "addMob",
        at = @At("HEAD")
    )
    private void addMob(ChunkPos chunkPos, MobCategory category, CallbackInfo ci){
        if(this.scarecrowsterritory$scarecrows != null)
            this.scarecrowsterritory$scarecrows.addMob(chunkPos.toLong(), category);
    }
}
