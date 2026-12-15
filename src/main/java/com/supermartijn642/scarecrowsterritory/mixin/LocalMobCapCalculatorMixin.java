package com.supermartijn642.scarecrowsterritory.mixin;

import com.supermartijn642.scarecrowsterritory.ScarecrowTracker;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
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
        ServerLevel level = ((ChunkMapAccessor)chunkMap).getLevel();
        ScarecrowTracker scarecrows = ScarecrowTracker.get(level);
        if(!scarecrows.isEmpty()){
            // Vanilla counts the mobs through this calculator, so reuse that pass for the scarecrows' mob caps
            this.scarecrowsterritory$scarecrows = scarecrows;
            scarecrows.startMobCounts(level.getGameTime());
        }
    }

    @Inject(
        method = "addMob",
        at = @At("HEAD")
    )
    private void addMob(ChunkPos pos, MobCategory category, CallbackInfo ci){
        if(this.scarecrowsterritory$scarecrows != null)
            this.scarecrowsterritory$scarecrows.addMob(pos.toLong(), category);
    }
}
