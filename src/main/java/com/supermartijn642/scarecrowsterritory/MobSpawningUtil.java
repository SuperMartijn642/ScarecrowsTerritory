package com.supermartijn642.scarecrowsterritory;

import com.supermartijn642.scarecrowsterritory.mixin.NaturalSpawnerAccessor;
import com.supermartijn642.scarecrowsterritory.mixin.ServerChunkCacheAccessor;
import com.supermartijn642.scarecrowsterritory.mixin.SpawnStateAccessor;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

import javax.annotation.Nullable;
import java.util.Optional;

/**
 * Created 1/14/2021 by SuperMartijn642
 */
public class MobSpawningUtil {

    private static final MobCategory[] SPAWNING_CATEGORIES;

    static{
        int count = 0;
        for(MobCategory category : MobCategory.values()){
            if(category != MobCategory.MISC)
                count++;
        }
        SPAWNING_CATEGORIES = new MobCategory[count];
        count = 0;
        for(MobCategory category : MobCategory.values()){
            if(category != MobCategory.MISC)
                SPAWNING_CATEGORIES[count++] = category;
        }
    }

    // Only used on the server thread
    private static final BlockPos.MutableBlockPos START_POS = new BlockPos.MutableBlockPos();
    private static final BlockPos.MutableBlockPos SPAWN_POS = new BlockPos.MutableBlockPos();

    public static void spawnMobs(ServerLevel level){
        if(!ScarecrowsTerritoryConfig.passiveMobSpawning.get())
            return;
        ScarecrowTracker scarecrows = ScarecrowTracker.get(level);
        if(scarecrows.isEmpty()
            || level.isDebug()
            || !level.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING))
            return;

        // Determine which categories may spawn, the same as ServerChunkCache#tickChunks
        ServerChunkCache chunkSource = level.getChunkSource();
        boolean spawnFriendlies = ((ServerChunkCacheAccessor)chunkSource).getSpawnFriendlies();
        boolean spawnEnemies = ((ServerChunkCacheAccessor)chunkSource).getSpawnEnemies();
        boolean spawnPersistent = level.getGameTime() % 400L == 0L;
        int categories = 0;
        for(MobCategory category : SPAWNING_CATEGORIES){
            if((spawnFriendlies || !category.isFriendly()) && (spawnEnemies || category.isFriendly()) && (spawnPersistent || !category.isPersistent()))
                categories |= 1 << category.ordinal();
        }
        if(categories == 0)
            return;

        double range = ScarecrowsTerritoryConfig.passiveMobRange.get();
        LongArrayList chunks = scarecrows.getSpawnChunks(range);
        if(chunks.isEmpty())
            return;
        NaturalSpawner.SpawnState spawnState = chunkSource.getLastSpawnState();
        int start = level.random.nextInt(chunks.size());
        for(int i = 0; i < chunks.size(); i++){
            long chunkPos = chunks.getLong((start + i) % chunks.size());
            LevelChunk chunk = chunkSource.getChunkNow(ChunkPos.getX(chunkPos), ChunkPos.getZ(chunkPos));
            if(chunk == null || !canSpawnEntitiesInChunk(level, chunk.getPos()))
                continue;

            for(MobCategory category : SPAWNING_CATEGORIES){
                if((categories & (1 << category.ordinal())) != 0)
                    spawnCategoryForChunk(category, level, chunk, scarecrows, range, spawnState);
            }
        }
    }

    /**
     * {@link NaturalSpawner#spawnCategoryForChunk(MobCategory, ServerLevel, LevelChunk, NaturalSpawner.SpawnPredicate, NaturalSpawner.AfterSpawnCallback)}
     */
    private static void spawnCategoryForChunk(MobCategory category, ServerLevel level, LevelChunk chunk, ScarecrowTracker scarecrows, double range, @Nullable NaturalSpawner.SpawnState spawnState){
        BlockPos start = getRandomPosWithin(level, chunk);
        if(start.getY() < level.getMinBuildHeight() + 1)
            return;

        // Only spawn when the position is inside a scarecrow's area which hasn't reached its mob cap
        ScarecrowBlockEntity scarecrow = scarecrows.findSpawnArea(level, start, range, category);
        if(scarecrow != null)
            spawnCategoryForPosition(category, level, chunk, start, scarecrows, scarecrow, range, spawnState);
    }

    /**
     * {@link NaturalSpawner#spawnCategoryForPosition(MobCategory, ServerLevel, net.minecraft.world.level.chunk.ChunkAccess, BlockPos, NaturalSpawner.SpawnPredicate, NaturalSpawner.AfterSpawnCallback)}
     */
    private static void spawnCategoryForPosition(MobCategory category, ServerLevel level, LevelChunk chunk, BlockPos start, ScarecrowTracker scarecrows, ScarecrowBlockEntity scarecrow, double range, @Nullable NaturalSpawner.SpawnState spawnState){
        StructureManager structureManager = level.structureManager();
        ChunkGenerator generator = level.getChunkSource().getGenerator();
        if(chunk.getBlockState(start).isRedstoneConductor(chunk, start))
            return;

        BlockPos scarecrowPos = scarecrow.getBlockPos();
        double scarecrowX = scarecrowPos.getX() + 0.5, scarecrowY = scarecrowPos.getY(), scarecrowZ = scarecrowPos.getZ() + 0.5;
        int startX = start.getX(), y = start.getY(), startZ = start.getZ();
        BlockPos.MutableBlockPos pos = SPAWN_POS;
        int clusterSize = 0;

        // Try spawning a group 3 times
        for(int groupCount = 0; groupCount < 3; groupCount++){
            int x = startX;
            int z = startZ;
            MobSpawnSettings.SpawnerData spawnData = null;
            SpawnGroupData groupData = null;
            int max = Mth.ceil(level.random.nextFloat() * 4.0F);
            int groupSize = 0;

            // Try spawning the entities in the group
            for(int i = 0; i < max; i++){
                x += level.random.nextInt(6) - level.random.nextInt(6);
                z += level.random.nextInt(6) - level.random.nextInt(6);
                // Every mob in the group must be inside the scarecrow's area
                if(!ScarecrowTracker.isInArea(scarecrowPos, x, y, z, range) || !canSpawnInChunk(level, chunk, x, z))
                    continue;

                pos.set(x, y, z);
                double spawnX = x + 0.5;
                double spawnZ = z + 0.5;
                // Use the distance to the nearest player or the scarecrow, whichever is closer
                double distanceX = scarecrowX - spawnX, distanceY = scarecrowY - y, distanceZ = scarecrowZ - spawnZ;
                double nearestDistanceSqr = distanceX * distanceX + distanceY * distanceY + distanceZ * distanceZ;
                Player nearestPlayer = level.getNearestPlayer(spawnX, y, spawnZ, -1.0, false);
                if(nearestPlayer != null)
                    nearestDistanceSqr = Math.min(nearestDistanceSqr, nearestPlayer.distanceToSqr(spawnX, y, spawnZ));

                if(spawnData == null){
                    Optional<MobSpawnSettings.SpawnerData> nextSpawnData = NaturalSpawnerAccessor.invokeGetRandomSpawnMobAt(level, structureManager, generator, category, level.random, pos);
                    if(nextSpawnData.isEmpty())
                        break;

                    spawnData = nextSpawnData.get();
                    max = spawnData.minCount + level.random.nextInt(1 + spawnData.maxCount - spawnData.minCount);
                }

                if(isValidSpawnPositionForType(level, category, structureManager, generator, spawnData, pos, nearestDistanceSqr)
                    && (spawnState == null || ((SpawnStateAccessor)spawnState).invokeCanSpawn(spawnData.type, pos, chunk))){
                    Mob mob = NaturalSpawnerAccessor.invokeGetMobForSpawn(level, spawnData.type);
                    if(mob == null)
                        return;

                    mob.moveTo(spawnX, y, spawnZ, level.random.nextFloat() * 360.0F, 0.0F);
                    int canSpawn = net.minecraftforge.common.ForgeHooks.canEntitySpawn(mob, level, spawnX, y, spawnZ, null, MobSpawnType.NATURAL);
                    if(canSpawn != -1 && (canSpawn == 1 || isValidPositionForMob(level, mob, nearestDistanceSqr))){
                        if(!net.minecraftforge.event.ForgeEventFactory.doSpecialSpawn(mob, level, (float)spawnX, (float)y, (float)spawnZ, null, MobSpawnType.NATURAL))
                            groupData = mob.finalizeSpawn(level, level.getCurrentDifficultyAt(mob.blockPosition()), MobSpawnType.NATURAL, groupData, (CompoundTag)null);
                        clusterSize++;
                        groupSize++;
                        level.addFreshEntityWithPassengers(mob);
                        if(spawnState != null)
                            ((SpawnStateAccessor)spawnState).invokeAfterSpawn(mob, chunk);
                        scarecrows.onMobSpawned(scarecrow, mob, spawnState != null);
                        if(clusterSize >= net.minecraftforge.event.ForgeEventFactory.getMaxSpawnPackSize(mob))
                            return;

                        if(mob.isMaxGroupSizeReached(groupSize))
                            break;
                    }
                }
            }
        }
    }

    private static boolean canSpawnEntitiesInChunk(ServerLevel level, ChunkPos pos){
        return level.isNaturalSpawningAllowed(pos) && level.getWorldBorder().isWithinBounds(pos);
    }

    private static boolean canSpawnInChunk(ServerLevel level, LevelChunk chunk, int x, int z){
        int chunkX = x >> 4, chunkZ = z >> 4;
        return (chunkX == chunk.getPos().x && chunkZ == chunk.getPos().z) || canSpawnEntitiesInChunk(level, new ChunkPos(chunkX, chunkZ));
    }

    /**
     * {@link NaturalSpawner#isValidSpawnPostitionForType(ServerLevel, MobCategory, StructureManager, ChunkGenerator, MobSpawnSettings.SpawnerData, BlockPos.MutableBlockPos, double)}
     */
    private static boolean isValidSpawnPositionForType(ServerLevel level, MobCategory category, StructureManager structureManager, ChunkGenerator generator, MobSpawnSettings.SpawnerData spawnData, BlockPos.MutableBlockPos pos, double nearestDistanceSqr){
        EntityType<?> type = spawnData.type;
        if(type.getCategory() == MobCategory.MISC)
            return false;
        if(!type.canSpawnFarFromPlayer() && nearestDistanceSqr > type.getCategory().getDespawnDistance() * type.getCategory().getDespawnDistance())
            return false;
        if(!type.canSummon() || !NaturalSpawnerAccessor.invokeCanSpawnMobAt(level, structureManager, generator, category, spawnData, pos))
            return false;
        if(!NaturalSpawner.isSpawnPositionOk(SpawnPlacements.getPlacementType(type), level, pos, type))
            return false;
        if(!SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL, pos, level.random))
            return false;
        return level.noCollision(type.getAABB(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5));
    }

    /**
     * {@link NaturalSpawner#isValidPositionForMob(ServerLevel, Mob, double)}
     */
    private static boolean isValidPositionForMob(ServerLevel level, Mob mob, double nearestDistanceSqr){
        int despawnDistance = mob.getType().getCategory().getDespawnDistance();
        if(nearestDistanceSqr > despawnDistance * despawnDistance && mob.removeWhenFarAway(nearestDistanceSqr))
            return false;
        return mob.checkSpawnRules(level, MobSpawnType.NATURAL) && mob.checkSpawnObstruction(level);
    }

    /**
     * {@link NaturalSpawner#getRandomPosWithin(net.minecraft.world.level.Level, LevelChunk)}
     */
    private static BlockPos getRandomPosWithin(ServerLevel level, LevelChunk chunk){
        ChunkPos chunkPos = chunk.getPos();
        int x = chunkPos.getMinBlockX() + level.random.nextInt(16);
        int z = chunkPos.getMinBlockZ() + level.random.nextInt(16);
        int topEmptyY = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) + 1;
        int y = Mth.randomBetweenInclusive(level.random, level.getMinBuildHeight(), topEmptyY);
        return START_POS.set(x, y, z);
    }
}
