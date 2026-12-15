package com.supermartijn642.scarecrowsterritory;

import com.supermartijn642.scarecrowsterritory.mixin.EntityLivingAccessor;
import com.supermartijn642.scarecrowsterritory.mixin.WorldAccessor;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntitySpawnPlacementRegistry;
import net.minecraft.entity.EnumCreatureType;
import net.minecraft.entity.IEntityLivingData;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.WorldEntitySpawner;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldType;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.border.WorldBorder;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.fml.common.eventhandler.Event;

/**
 * Created 1/14/2021 by SuperMartijn642
 */
public class MobSpawningUtil {

    public static final EnumCreatureType[] SPAWNING_CATEGORIES = EnumCreatureType.values();

    // Only used on the server thread
    private static final BlockPos.MutableBlockPos START_POS = new BlockPos.MutableBlockPos();
    private static final BlockPos.MutableBlockPos SPAWN_POS = new BlockPos.MutableBlockPos();
    private static final BlockPos.MutableBlockPos CHUNK_POS = new BlockPos.MutableBlockPos();

    public static void spawnMobs(WorldServer level){
        if(!ScarecrowsTerritoryConfig.passiveMobSpawning.get())
            return;
        ScarecrowTracker scarecrows = ScarecrowTracker.get(level);
        if(scarecrows.isEmpty()
            || level.getWorldType() == WorldType.DEBUG_ALL_BLOCK_STATES
            || !level.getGameRules().getBoolean("doMobSpawning"))
            return;

        // Determine which categories may spawn, the same as WorldEntitySpawner#findChunksForSpawning
        boolean spawnEnemies = ((WorldAccessor)level).getSpawnHostileMobs();
        boolean spawnFriendlies = ((WorldAccessor)level).getSpawnPeacefulMobs();
        boolean spawnPersistent = level.getTotalWorldTime() % 400L == 0L;
        int categories = 0;
        for(EnumCreatureType category : SPAWNING_CATEGORIES){
            if((!category.getPeacefulCreature() || spawnFriendlies) && (category.getPeacefulCreature() || spawnEnemies) && (!category.getAnimal() || spawnPersistent))
                categories |= 1 << category.ordinal();
        }
        if(categories == 0)
            return;

        double range = ScarecrowsTerritoryConfig.passiveMobRange.get();
        LongArrayList chunks = scarecrows.getSpawnChunks(range);
        if(chunks.isEmpty())
            return;
        int start = level.rand.nextInt(chunks.size());
        for(int i = 0; i < chunks.size(); i++){
            long chunkPos = chunks.getLong((start + i) % chunks.size());
            int chunkX = ScarecrowTracker.getChunkX(chunkPos), chunkZ = ScarecrowTracker.getChunkZ(chunkPos);
            Chunk chunk = level.getChunkProvider().getLoadedChunk(chunkX, chunkZ);
            if(chunk == null || !canSpawnInChunk(level, chunkX, chunkZ))
                continue;

            for(EnumCreatureType category : SPAWNING_CATEGORIES){
                if((categories & (1 << category.ordinal())) != 0)
                    spawnCategoryForChunk(category, level, chunk, scarecrows, range);
            }
        }
    }

    private static void spawnCategoryForChunk(EnumCreatureType category, WorldServer level, Chunk chunk, ScarecrowTracker scarecrows, double range){
        BlockPos start = getRandomChunkPosition(level, chunk);
        if(start.getY() < 1)
            return;

        // Only spawn when the position is inside a scarecrow's area which hasn't reached its mob cap
        ScarecrowBlockEntity scarecrow = scarecrows.findSpawnArea(level, start, range, category);
        if(scarecrow != null)
            spawnCategoryForPosition(category, level, chunk, start, scarecrows, scarecrow, range);
    }

    /**
     * {@link WorldEntitySpawner#findChunksForSpawning(WorldServer, boolean, boolean, boolean)}
     */
    private static void spawnCategoryForPosition(EnumCreatureType category, WorldServer level, Chunk chunk, BlockPos start, ScarecrowTracker scarecrows, ScarecrowBlockEntity scarecrow, double range){
        if(chunk.getBlockState(start).isNormalCube())
            return;

        BlockPos scarecrowPos = scarecrow.getPos();
        double scarecrowX = scarecrowPos.getX() + 0.5, scarecrowY = scarecrowPos.getY(), scarecrowZ = scarecrowPos.getZ() + 0.5;
        int startX = start.getX(), y = start.getY(), startZ = start.getZ();
        BlockPos.MutableBlockPos pos = SPAWN_POS;
        int clusterSize = 0;

        // Try spawning a group 3 times
        for(int groupCount = 0; groupCount < 3; groupCount++){
            int x = startX;
            int z = startZ;
            Biome.SpawnListEntry spawnData = null;
            IEntityLivingData groupData = null;
            int max = MathHelper.ceil(Math.random() * 4.0D);

            // Try spawning the entities in the group
            for(int i = 0; i < max; i++){
                x += level.rand.nextInt(6) - level.rand.nextInt(6);
                z += level.rand.nextInt(6) - level.rand.nextInt(6);
                // Every mob in the group must be inside the scarecrow's area
                if(!ScarecrowTracker.isInArea(scarecrowPos, x, y, z, range) || !canSpawnInChunk(level, chunk, x, z))
                    continue;

                pos.setPos(x, y, z);
                double spawnX = x + 0.5;
                double spawnZ = z + 0.5;

                if(spawnData == null){
                    spawnData = level.getSpawnListEntryForTypeAt(category, pos);
                    if(spawnData == null)
                        break;
                }

                if(level.canCreatureTypeSpawnHere(category, spawnData, pos) && WorldEntitySpawner.canCreatureTypeSpawnAtLocation(EntitySpawnPlacementRegistry.getPlacementForEntity(spawnData.entityClass), level, pos)){
                    EntityLiving mob;
                    try{
                        mob = spawnData.newInstance(level);
                    }catch(Exception e){
                        ScarecrowsTerritory.LOGGER.error("Failed to create an entity of type '" + spawnData.entityClass.getName() + "' whilst spawning mobs near a scarecrow!", e);
                        return;
                    }

                    // Don't spawn mobs which would despawn right away
                    if(isFarFromEveryone(level, scarecrowX, scarecrowY, scarecrowZ, spawnX, y, spawnZ) && ((EntityLivingAccessor)mob).callCanDespawn())
                        continue;

                    mob.setLocationAndAngles(spawnX, y, spawnZ, level.rand.nextFloat() * 360.0F, 0.0F);
                    Event.Result canSpawn = ForgeEventFactory.canEntitySpawn(mob, level, (float)spawnX, y, (float)spawnZ, false);
                    if(canSpawn == Event.Result.ALLOW || (canSpawn == Event.Result.DEFAULT && (mob.getCanSpawnHere() && mob.isNotColliding()))){
                        if(!ForgeEventFactory.doSpecialSpawn(mob, level, (float)spawnX, y, (float)spawnZ))
                            groupData = mob.onInitialSpawn(level.getDifficultyForLocation(new BlockPos(mob)), groupData);

                        if(mob.isNotColliding()){
                            clusterSize++;
                            level.spawnEntity(mob);
                            scarecrows.onMobSpawned(scarecrow, mob, category);
                        }else
                            mob.setDead();

                        if(clusterSize >= ForgeEventFactory.getMaxSpawnPackSize(mob))
                            return;
                    }
                }
            }
        }
    }

    private static boolean isFarFromEveryone(WorldServer level, double scarecrowX, double scarecrowY, double scarecrowZ, double x, double y, double z){
        double distanceX = scarecrowX - x, distanceY = scarecrowY - y, distanceZ = scarecrowZ - z;
        if(distanceX * distanceX + distanceY * distanceY + distanceZ * distanceZ <= 16384.0D)
            return false;

        EntityPlayer player = level.getClosestPlayer(x, y, z, -1.0D, false);
        return player == null || player.getDistanceSq(x, y, z) > 16384.0D;
    }

    private static boolean canSpawnInChunk(WorldServer level, Chunk chunk, int x, int z){
        int chunkX = x >> 4, chunkZ = z >> 4;
        return (chunkX == chunk.x && chunkZ == chunk.z) || canSpawnInChunk(level, chunkX, chunkZ);
    }

    private static boolean canSpawnInChunk(WorldServer level, int chunkX, int chunkZ){
        int minX = chunkX << 4, minZ = chunkZ << 4;
        WorldBorder border = level.getWorldBorder();
        if(minX + 15 <= border.minX() || minX >= border.maxX() || minZ + 15 <= border.minZ() || minZ >= border.maxZ())
            return false;
        return level.isAreaLoaded(CHUNK_POS.setPos(minX + 8, 64, minZ + 8), 32);
    }

    /**
     * {@link WorldEntitySpawner#getRandomChunkPosition(net.minecraft.world.World, int, int)}
     */
    private static BlockPos getRandomChunkPosition(WorldServer level, Chunk chunk){
        int x = chunk.x * 16 + level.rand.nextInt(16);
        int z = chunk.z * 16 + level.rand.nextInt(16);
        int height = MathHelper.roundUp(chunk.getHeightValue(x & 15, z & 15) + 1, 16);
        int y = level.rand.nextInt(height > 0 ? height : chunk.getTopFilledSegment() + 16 - 1);
        return START_POS.setPos(x, y, z);
    }
}
