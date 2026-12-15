package com.supermartijn642.scarecrowsterritory.mixin;

import net.minecraft.entity.EntityClassification;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.MobEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.biome.MobSpawnInfo;
import net.minecraft.world.gen.ChunkGenerator;
import net.minecraft.world.gen.feature.structure.StructureManager;
import net.minecraft.world.server.ServerWorld;
import net.minecraft.world.spawner.WorldEntitySpawner;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.Random;

@Mixin(WorldEntitySpawner.class)
public interface WorldEntitySpawnerAccessor {

    @Invoker("getRandomSpawnMobAt")
    static MobSpawnInfo.Spawners invokeGetRandomSpawnMobAt(ServerWorld level, StructureManager structureManager, ChunkGenerator generator, EntityClassification category, Random random, BlockPos pos){
        throw new AssertionError();
    }

    @Invoker("canSpawnMobAt")
    static boolean invokeCanSpawnMobAt(ServerWorld level, StructureManager structureManager, ChunkGenerator generator, EntityClassification category, MobSpawnInfo.Spawners spawnData, BlockPos pos){
        throw new AssertionError();
    }

    @Invoker("getMobForSpawn")
    static MobEntity invokeGetMobForSpawn(ServerWorld level, EntityType<?> type){
        throw new AssertionError();
    }
}
