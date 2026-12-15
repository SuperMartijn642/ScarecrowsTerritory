package com.supermartijn642.scarecrowsterritory.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.StructureFeatureManager;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.Optional;
import java.util.Random;

@Mixin(NaturalSpawner.class)
public interface NaturalSpawnerAccessor {

    @Invoker("getRandomSpawnMobAt")
    static Optional<MobSpawnSettings.SpawnerData> invokeGetRandomSpawnMobAt(ServerLevel level, StructureFeatureManager structureManager, ChunkGenerator generator, MobCategory category, Random random, BlockPos pos){
        throw new AssertionError();
    }

    @Invoker("canSpawnMobAt")
    static boolean invokeCanSpawnMobAt(ServerLevel level, StructureFeatureManager structureManager, ChunkGenerator generator, MobCategory category, MobSpawnSettings.SpawnerData spawnData, BlockPos pos){
        throw new AssertionError();
    }

    @Invoker("getMobForSpawn")
    static Mob invokeGetMobForSpawn(ServerLevel level, EntityType<?> type){
        throw new AssertionError();
    }
}
