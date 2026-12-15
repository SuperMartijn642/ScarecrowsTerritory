package com.supermartijn642.scarecrowsterritory.mixin;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.MobEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.chunk.IChunk;
import net.minecraft.world.spawner.WorldEntitySpawner;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(WorldEntitySpawner.EntityDensityManager.class)
public interface EntityDensityManagerAccessor {

    @Invoker("canSpawn")
    boolean invokeCanSpawn(EntityType<?> type, BlockPos pos, IChunk chunk);

    @Invoker("afterSpawn")
    void invokeAfterSpawn(MobEntity mob, IChunk chunk);
}
