package com.supermartijn642.scarecrowsterritory;

import com.supermartijn642.scarecrowsterritory.extensions.ScarecrowLevelExtension;
import com.supermartijn642.scarecrowsterritory.mixin.ServerWorldAccessor;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityClassification;
import net.minecraft.entity.MobEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.server.ServerWorld;

/**
 * Created 1/13/2021 by SuperMartijn642
 */
public class ScarecrowTracker {

    // Same as the range of a player's local mob cap
    private static final int MOB_CAP_RANGE = 128;
    private static final int MOB_CAP_CHUNK_RANGE = MOB_CAP_RANGE / 16;

    public static ScarecrowTracker get(World level){
        return ((ScarecrowLevelExtension)level).scarecrowsterritory$getScarecrows();
    }

    public static boolean isInArea(BlockPos scarecrow, int x, int y, int z, double range){
        return Math.abs(x - scarecrow.getX()) <= range && Math.abs(y - scarecrow.getY()) <= range && Math.abs(z - scarecrow.getZ()) <= range;
    }

    public static int getChunkX(long chunk){
        return (int)chunk;
    }

    public static int getChunkZ(long chunk){
        return (int)(chunk >> 32);
    }

    // The scarecrow's position is the bottom center of the bottom block, where a player standing in it would be
    private static double distanceSqr(BlockPos scarecrow, double x, double y, double z){
        double distanceX = scarecrow.getX() + 0.5 - x;
        double distanceY = scarecrow.getY() - y;
        double distanceZ = scarecrow.getZ() + 0.5 - z;
        return distanceX * distanceX + distanceY * distanceY + distanceZ * distanceZ;
    }

    private final Long2ObjectOpenHashMap<ObjectArrayList<ScarecrowBlockEntity>> byChunk = new Long2ObjectOpenHashMap<>();
    private int size;
    // Chunks which touch at least one scarecrow's spawn area
    private final LongArrayList spawnChunks = new LongArrayList();
    private final LongOpenHashSet spawnChunksSet = new LongOpenHashSet();
    private double spawnChunksRange;
    private boolean spawnChunksDirty;
    // Non-persistent mobs per chunk for each category, server only
    private Long2IntOpenHashMap[] mobCountsPerChunk;
    private long mobCountsTime = Long.MIN_VALUE;
    private int mobCountsCycle;

    public void add(ScarecrowBlockEntity scarecrow){
        long chunk = ChunkPos.asLong(scarecrow.getBlockPos().getX() >> 4, scarecrow.getBlockPos().getZ() >> 4);
        ObjectArrayList<ScarecrowBlockEntity> scarecrows = this.byChunk.get(chunk);
        if(scarecrows == null){
            scarecrows = new ObjectArrayList<>();
            this.byChunk.put(chunk, scarecrows);
        }
        scarecrows.add(scarecrow);
        this.size++;
        this.spawnChunksDirty = true;
    }

    public void remove(ScarecrowBlockEntity scarecrow){
        long chunk = ChunkPos.asLong(scarecrow.getBlockPos().getX() >> 4, scarecrow.getBlockPos().getZ() >> 4);
        ObjectArrayList<ScarecrowBlockEntity> scarecrows = this.byChunk.get(chunk);
        if(scarecrows == null || !scarecrows.remove(scarecrow))
            return;
        if(scarecrows.isEmpty())
            this.byChunk.remove(chunk);
        this.size--;
        this.spawnChunksDirty = true;
    }

    public boolean isEmpty(){
        return this.size == 0;
    }

    // Same distance check as IEntityReader#hasNearbyAlivePlayer
    public boolean hasScarecrowWithin(double x, double y, double z, double range){
        int minChunkX = MathHelper.floor(x - range) >> 4, maxChunkX = MathHelper.floor(x + range) >> 4;
        int minChunkZ = MathHelper.floor(z - range) >> 4, maxChunkZ = MathHelper.floor(z + range) >> 4;
        double rangeSqr = range * range;
        for(int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++){
            for(int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++){
                ObjectArrayList<ScarecrowBlockEntity> scarecrows = this.byChunk.get(ChunkPos.asLong(chunkX, chunkZ));
                if(scarecrows == null)
                    continue;
                for(int i = 0; i < scarecrows.size(); i++){
                    if(distanceSqr(scarecrows.get(i).getBlockPos(), x, y, z) < rangeSqr)
                        return true;
                }
            }
        }
        return false;
    }

    // Searches rings of chunks around the position, returns Double.MAX_VALUE when there's no scarecrow within maxDistance
    public double nearestDistanceSqr(double x, double y, double z, double maxDistance){
        int centerX = MathHelper.floor(x) >> 4, centerZ = MathHelper.floor(z) >> 4;
        int rings = MathHelper.ceil(maxDistance / 16);
        double maxDistanceSqr = maxDistance * maxDistance;
        double nearest = Double.MAX_VALUE;
        for(int ring = 0; ring <= rings; ring++){
            // Chunks in this ring are at least (ring - 1) chunks away
            double ringDistance = Math.max(ring - 1, 0) * 16;
            if(ringDistance * ringDistance >= Math.min(nearest, maxDistanceSqr))
                break;
            for(int offsetX = -ring; offsetX <= ring; offsetX++){
                boolean edge = offsetX == -ring || offsetX == ring;
                for(int offsetZ = -ring; offsetZ <= ring; offsetZ += edge ? 1 : ring * 2){
                    ObjectArrayList<ScarecrowBlockEntity> scarecrows = this.byChunk.get(ChunkPos.asLong(centerX + offsetX, centerZ + offsetZ));
                    if(scarecrows == null)
                        continue;
                    for(int i = 0; i < scarecrows.size(); i++){
                        double distance = distanceSqr(scarecrows.get(i).getBlockPos(), x, y, z);
                        if(distance < nearest && distance <= maxDistanceSqr)
                            nearest = distance;
                    }
                }
            }
        }
        return nearest;
    }

    public LongArrayList getSpawnChunks(double range){
        if(this.spawnChunksDirty || this.spawnChunksRange != range){
            this.spawnChunks.clear();
            this.spawnChunksSet.clear();
            int blockRange = MathHelper.ceil(range);
            for(ObjectArrayList<ScarecrowBlockEntity> scarecrows : this.byChunk.values()){
                for(int i = 0; i < scarecrows.size(); i++){
                    BlockPos pos = scarecrows.get(i).getBlockPos();
                    int minX = (pos.getX() - blockRange) >> 4, maxX = (pos.getX() + blockRange) >> 4;
                    int minZ = (pos.getZ() - blockRange) >> 4, maxZ = (pos.getZ() + blockRange) >> 4;
                    for(int x = minX; x <= maxX; x++){
                        for(int z = minZ; z <= maxZ; z++){
                            long chunk = ChunkPos.asLong(x, z);
                            if(this.spawnChunksSet.add(chunk))
                                this.spawnChunks.add(chunk);
                        }
                    }
                }
            }
            this.spawnChunksRange = range;
            this.spawnChunksDirty = false;
        }
        return this.spawnChunks;
    }

    /**
     * @return a scarecrow whose area contains the position and which hasn't reached its mob cap for the category
     */
    public ScarecrowBlockEntity findSpawnArea(ServerWorld level, BlockPos pos, double range, EntityClassification category){
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();
        int blockRange = MathHelper.ceil(range);
        int minChunkX = (x - blockRange) >> 4, maxChunkX = (x + blockRange) >> 4;
        int minChunkZ = (z - blockRange) >> 4, maxChunkZ = (z + blockRange) >> 4;
        for(int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++){
            for(int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++){
                ObjectArrayList<ScarecrowBlockEntity> scarecrows = this.byChunk.get(ChunkPos.asLong(chunkX, chunkZ));
                if(scarecrows == null)
                    continue;
                for(int i = 0; i < scarecrows.size(); i++){
                    ScarecrowBlockEntity scarecrow = scarecrows.get(i);
                    if(isInArea(scarecrow.getBlockPos(), x, y, z, range) && this.isUnderMobCap(level, scarecrow, category))
                        return scarecrow;
                }
            }
        }
        return null;
    }

    public void onMobSpawned(ScarecrowBlockEntity scarecrow, MobEntity mob){
        int category = mob.getClassification(true).ordinal();
        if(this.mobCountsPerChunk != null)
            this.mobCountsPerChunk[category].addTo(ChunkPos.asLong(MathHelper.floor(mob.x) >> 4, MathHelper.floor(mob.z) >> 4), 1);
        if(scarecrow.capCounts != null)
            scarecrow.capCounts[category]++;
    }

    private boolean isUnderMobCap(ServerWorld level, ScarecrowBlockEntity scarecrow, EntityClassification category){
        int cap = ScarecrowsTerritoryConfig.getMobCap(category);
        if(cap <= 0)
            return false;

        this.updateMobCounts(level);
        int ordinal = category.ordinal();
        if(scarecrow.capCounts == null){
            scarecrow.capCounts = new int[this.mobCountsPerChunk.length];
            scarecrow.capCountsCycle = new int[this.mobCountsPerChunk.length];
        }
        if(scarecrow.capCountsCycle[ordinal] != this.mobCountsCycle){
            // Count the mobs in the chunks whose center is within range of the scarecrow
            BlockPos pos = scarecrow.getBlockPos();
            double scarecrowX = pos.getX() + 0.5, scarecrowZ = pos.getZ() + 0.5;
            int centerChunkX = pos.getX() >> 4, centerChunkZ = pos.getZ() >> 4;
            Long2IntOpenHashMap counts = this.mobCountsPerChunk[ordinal];
            int count = 0;
            for(int offsetX = -MOB_CAP_CHUNK_RANGE; offsetX <= MOB_CAP_CHUNK_RANGE; offsetX++){
                for(int offsetZ = -MOB_CAP_CHUNK_RANGE; offsetZ <= MOB_CAP_CHUNK_RANGE; offsetZ++){
                    int chunkX = centerChunkX + offsetX, chunkZ = centerChunkZ + offsetZ;
                    double distanceX = chunkX * 16 + 8 - scarecrowX, distanceZ = chunkZ * 16 + 8 - scarecrowZ;
                    if(distanceX * distanceX + distanceZ * distanceZ < MOB_CAP_RANGE * MOB_CAP_RANGE)
                        count += counts.get(ChunkPos.asLong(chunkX, chunkZ));
                }
            }
            scarecrow.capCounts[ordinal] = count;
            scarecrow.capCountsCycle[ordinal] = this.mobCountsCycle;
        }
        return scarecrow.capCounts[ordinal] < cap;
    }

    // Counts the non-persistent mobs per chunk and category, at most once per tick
    private void updateMobCounts(ServerWorld level){
        long time = level.getGameTime();
        if(this.mobCountsTime == time)
            return;

        if(this.mobCountsPerChunk == null){
            this.mobCountsPerChunk = new Long2IntOpenHashMap[EntityClassification.values().length];
            for(int i = 0; i < this.mobCountsPerChunk.length; i++)
                this.mobCountsPerChunk[i] = new Long2IntOpenHashMap();
        }
        for(Long2IntOpenHashMap counts : this.mobCountsPerChunk)
            counts.clear();

        for(Entity entity : ((ServerWorldAccessor)level).getEntitiesById().values()){
            if(entity instanceof MobEntity && (((MobEntity)entity).isPersistenceRequired() || ((MobEntity)entity).requiresCustomPersistence()))
                continue;
            EntityClassification category = entity.getClassification(true);
            if(category != EntityClassification.MISC)
                this.mobCountsPerChunk[category.ordinal()].addTo(ChunkPos.asLong(MathHelper.floor(entity.x) >> 4, MathHelper.floor(entity.z) >> 4), 1);
        }

        this.mobCountsTime = time;
        this.mobCountsCycle++;
    }
}
