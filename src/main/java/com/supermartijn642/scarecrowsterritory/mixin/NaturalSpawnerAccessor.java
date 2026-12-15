package com.supermartijn642.scarecrowsterritory.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import javax.annotation.Nullable;
import java.util.Optional;

@Mixin(NaturalSpawner.class)
public interface NaturalSpawnerAccessor {

    @Invoker("getRandomSpawnMobAt")
    static Optional<MobSpawnSettings.SpawnerData> invokeGetRandomSpawnMobAt(ServerLevel level, StructureManager structureManager, ChunkGenerator generator, MobCategory category, RandomSource random, BlockPos pos){
        throw new AssertionError();
    }

    @Invoker("canSpawnMobAt")
    static boolean invokeCanSpawnMobAt(ServerLevel level, StructureManager structureManager, ChunkGenerator generator, MobCategory category, MobSpawnSettings.SpawnerData spawnData, BlockPos pos){
        throw new AssertionError();
    }

    @Nullable
    @Invoker("getMobForSpawn")
    static Mob invokeGetMobForSpawn(ServerLevel level, EntityType<?> type){
        throw new AssertionError();
    }
}
