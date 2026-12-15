package com.supermartijn642.scarecrowsterritory.mixin;

import com.supermartijn642.scarecrowsterritory.ScarecrowTracker;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LocalMobCapCalculator;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LocalMobCapCalculator.class)
public class LocalMobCapCalculatorMixin {

    @Unique
    private @Nullable ScarecrowTracker scarecrowsterritory$scarecrows;

    @Inject(
        method = "<init>",
        at = @At("TAIL")
    )
    private void init(ChunkMap chunkMap, CallbackInfo ci){
        // Reuse vanilla's pass over all mobs for the scarecrows' mob caps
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
    private void addMob(ChunkPos pos, MobCategory category, CallbackInfo ci){
        if(this.scarecrowsterritory$scarecrows != null)
            this.scarecrowsterritory$scarecrows.addMob(pos.pack(), category);
    }
}
