package com.supermartijn642.scarecrowsterritory;

import com.supermartijn642.scarecrowsterritory.mixin.ServerChunkProviderAccessor;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.entity.*;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.WeightedRandom;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.registry.Registry;
import net.minecraft.world.GameRules;
import net.minecraft.world.WorldType;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.gen.ChunkGenerator;
import net.minecraft.world.gen.Heightmap;
import net.minecraft.world.server.ServerChunkProvider;
import net.minecraft.world.server.ServerWorld;
import net.minecraft.world.spawner.WorldEntitySpawner;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.event.ForgeEventFactory;

import java.util.List;

/**
 * Created 1/14/2021 by SuperMartijn642
 */
public class MobSpawningUtil {

    private static final EntityClassification[] SPAWNING_CATEGORIES = {EntityClassification.MONSTER, EntityClassification.CREATURE, EntityClassification.AMBIENT, EntityClassification.WATER_CREATURE};
    // Vanilla's despawn distance in 1.14
    private static final int DESPAWN_DISTANCE = 128;

    // Only used on the server thread
    private static final BlockPos.MutableBlockPos START_POS = new BlockPos.MutableBlockPos();
    private static final BlockPos.MutableBlockPos SPAWN_POS = new BlockPos.MutableBlockPos();

    public static void spawnMobs(ServerWorld level){
        if(!ScarecrowsTerritoryConfig.passiveMobSpawning.get())
            return;
        ScarecrowTracker scarecrows = ScarecrowTracker.get(level);
        if(scarecrows.isEmpty()
            || level.getGeneratorType() == WorldType.DEBUG_ALL_BLOCK_STATES
            || !level.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING))
            return;

        // Determine which categories may spawn, the same as ServerChunkProvider#tickChunks
        ServerChunkProvider chunkSource = level.getChunkSource();
        boolean spawnEnemies = ((ServerChunkProviderAccessor)chunkSource).getSpawnEnemies();
        boolean spawnFriendlies = ((ServerChunkProviderAccessor)chunkSource).getSpawnFriendlies();
        boolean spawnPersistent = level.getGameTime() % 400L == 0L;
        int categories = 0;
        for(EntityClassification category : SPAWNING_CATEGORIES){
            if((!category.isFriendly() || spawnFriendlies) && (category.isFriendly() || spawnEnemies) && (!category.isPersistent() || spawnPersistent))
                categories |= 1 << category.ordinal();
        }
        if(categories == 0)
            return;

        double range = ScarecrowsTerritoryConfig.passiveMobRange.get();
        LongArrayList chunks = scarecrows.getSpawnChunks(range);
        if(chunks.isEmpty())
            return;
        int start = level.random.nextInt(chunks.size());
        for(int i = 0; i < chunks.size(); i++){
            long chunkPos = chunks.getLong((start + i) % chunks.size());
            int chunkX = ScarecrowTracker.getChunkX(chunkPos), chunkZ = ScarecrowTracker.getChunkZ(chunkPos);
            Chunk chunk = chunkSource.getChunkNow(chunkX, chunkZ);
            if(chunk == null || !canSpawnEntitiesInChunk(level, chunk.getPos()))
                continue;

            for(EntityClassification category : SPAWNING_CATEGORIES){
                if((categories & (1 << category.ordinal())) != 0)
                    spawnCategoryForChunk(category, level, chunk, scarecrows, range);
            }
        }
    }

    /**
     * {@link WorldEntitySpawner#spawnCategoryForChunk(EntityClassification, net.minecraft.world.World, Chunk, BlockPos)}
     */
    private static void spawnCategoryForChunk(EntityClassification category, ServerWorld level, Chunk chunk, ScarecrowTracker scarecrows, double range){
        BlockPos start = getRandomPosWithin(level, chunk);
        if(start.getY() < 1)
            return;

        // Only spawn when the position is inside a scarecrow's area which hasn't reached its mob cap
        ScarecrowBlockEntity scarecrow = scarecrows.findSpawnArea(level, start, range, category);
        if(scarecrow != null)
            spawnCategoryForPosition(category, level, chunk, start, scarecrows, scarecrow, range);
    }

    /**
     * {@link WorldEntitySpawner#spawnCategoryForChunk(EntityClassification, net.minecraft.world.World, Chunk, BlockPos)}
     */
    private static void spawnCategoryForPosition(EntityClassification category, ServerWorld level, Chunk chunk, BlockPos start, ScarecrowTracker scarecrows, ScarecrowBlockEntity scarecrow, double range){
        ChunkGenerator<?> generator = level.getChunkSource().getGenerator();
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
            Biome.SpawnListEntry spawnData = null;
            ILivingEntityData groupData = null;
            int max = MathHelper.ceil(Math.random() * 4.0D);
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
                PlayerEntity nearestPlayer = level.getNearestPlayer(spawnX, y, spawnZ, -1.0, false);
                if(nearestPlayer != null)
                    nearestDistanceSqr = Math.min(nearestDistanceSqr, nearestPlayer.distanceToSqr(spawnX, y, spawnZ));

                if(spawnData == null){
                    spawnData = getSpawnList(generator, category, pos, level);
                    if(spawnData == null)
                        break;

                    max = spawnData.minCount + level.random.nextInt(1 + spawnData.maxCount - spawnData.minCount);
                }

                if(!isValidSpawnPositionForType(level, category, generator, spawnData, pos, nearestDistanceSqr))
                    continue;

                MobEntity mob;
                try{
                    Entity entity = spawnData.type.create(level);
                    if(!(entity instanceof MobEntity))
                        throw new IllegalStateException("Trying to spawn a non-mob: " + Registry.ENTITY_TYPE.getKey(spawnData.type));

                    mob = (MobEntity)entity;
                }catch(Exception e){
                    ScarecrowsTerritory.LOGGER.warn("Failed to create a mob whilst spawning mobs near a scarecrow!", e);
                    return;
                }

                mob.moveTo(spawnX, y, spawnZ, level.random.nextFloat() * 360.0F, 0.0F);
                int canSpawn = ForgeHooks.canEntitySpawn(mob, level, spawnX, y, spawnZ, null, SpawnReason.NATURAL);
                if(canSpawn == -1 || (canSpawn == 0 && !isValidPositionForMob(level, mob, nearestDistanceSqr)))
                    continue;

                if(!ForgeEventFactory.doSpecialSpawn(mob, level, (float)spawnX, (float)y, (float)spawnZ, null, SpawnReason.NATURAL))
                    groupData = mob.finalizeSpawn(level, level.getCurrentDifficultyAt(mob.getCommandSenderBlockPosition()), SpawnReason.NATURAL, groupData, null);
                clusterSize++;
                groupSize++;
                level.addFreshEntity(mob);
                scarecrows.onMobSpawned(scarecrow, mob);
                if(clusterSize >= ForgeEventFactory.getMaxSpawnPackSize(mob))
                    return;

                if(mob.isMaxGroupSizeReached(groupSize))
                    break;
            }
        }
    }

    private static boolean canSpawnEntitiesInChunk(ServerWorld level, ChunkPos chunkPos){
        return level.getChunkSource().isEntityTickingChunk(chunkPos) && level.getWorldBorder().isWithinBounds(chunkPos);
    }

    private static boolean canSpawnInChunk(ServerWorld level, Chunk chunk, int x, int z){
        int chunkX = x >> 4, chunkZ = z >> 4;
        return (chunkX == chunk.getPos().x && chunkZ == chunk.getPos().z) || canSpawnEntitiesInChunk(level, new ChunkPos(chunkX, chunkZ));
    }

    /**
     * Copy of the private getSpawnList in {@link WorldEntitySpawner}
     */
    private static Biome.SpawnListEntry getSpawnList(ChunkGenerator<?> generator, EntityClassification category, BlockPos pos, ServerWorld level){
        List<Biome.SpawnListEntry> list = generator.getMobsAt(category, pos);
        list = ForgeEventFactory.getPotentialSpawns(level, category, pos, list);
        return list.isEmpty() ? null : WeightedRandom.getRandomItem(level.random, list);
    }

    /**
     * Copy of the private getSpawnList in {@link WorldEntitySpawner} which checks whether the entry is allowed
     */
    private static boolean isSpawnListEntry(ChunkGenerator<?> generator, EntityClassification category, Biome.SpawnListEntry spawnData, BlockPos pos, ServerWorld level){
        List<Biome.SpawnListEntry> list = generator.getMobsAt(category, pos);
        list = ForgeEventFactory.getPotentialSpawns(level, category, pos, list);
        return !list.isEmpty() && list.contains(spawnData);
    }

    /**
     * The checks of {@link WorldEntitySpawner#spawnCategoryForChunk(EntityClassification, net.minecraft.world.World, Chunk, BlockPos)} before the mob is created
     */
    private static boolean isValidSpawnPositionForType(ServerWorld level, EntityClassification category, ChunkGenerator<?> generator, Biome.SpawnListEntry spawnData, BlockPos.MutableBlockPos pos, double nearestDistanceSqr){
        EntityType<?> type = spawnData.type;
        if(type.getCategory() == EntityClassification.MISC)
            return false;
        if(!type.canSpawnFarFromPlayer() && nearestDistanceSqr > DESPAWN_DISTANCE * DESPAWN_DISTANCE)
            return false;
        if(!type.canSummon() || !isSpawnListEntry(generator, category, spawnData, pos, level))
            return false;
        EntitySpawnPlacementRegistry.PlacementType placementType = EntitySpawnPlacementRegistry.getPlacementType(type);
        if(!WorldEntitySpawner.isSpawnPositionOk(placementType, level, pos, type))
            return false;
        if(!EntitySpawnPlacementRegistry.checkSpawnRules(type, level, SpawnReason.NATURAL, pos, level.random))
            return false;
        return level.noCollision(type.getAABB(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5));
    }

    private static boolean isValidPositionForMob(ServerWorld level, MobEntity mob, double nearestDistanceSqr){
        if(nearestDistanceSqr > DESPAWN_DISTANCE * DESPAWN_DISTANCE && mob.removeWhenFarAway(nearestDistanceSqr))
            return false;
        return mob.checkSpawnRules(level, SpawnReason.NATURAL) && mob.checkSpawnObstruction(level);
    }

    /**
     * {@link WorldEntitySpawner#getRandomPosWithin(net.minecraft.world.World, Chunk)}
     */
    private static BlockPos getRandomPosWithin(ServerWorld level, Chunk chunk){
        ChunkPos chunkPos = chunk.getPos();
        int x = chunkPos.getMinBlockX() + level.random.nextInt(16);
        int z = chunkPos.getMinBlockZ() + level.random.nextInt(16);
        int topEmptyY = chunk.getHeight(Heightmap.Type.WORLD_SURFACE, x, z) + 1;
        int y = level.random.nextInt(topEmptyY + 1);
        return START_POS.set(x, y, z);
    }
}
