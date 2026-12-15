package com.supermartijn642.scarecrowsterritory;

import com.supermartijn642.scarecrowsterritory.extensions.ScarecrowLevelExtension;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

/**
 * Created 1/13/2021 by SuperMartijn642
 */
public class ScarecrowTracker {

    // Same as the range of a player's local mob cap in LocalMobCapCalculator
    private static final int MOB_CAP_RANGE = 128;
    private static final int MOB_CAP_CHUNK_RANGE = MOB_CAP_RANGE / 16;

    public static ScarecrowTracker get(Level level){
        return ((ScarecrowLevelExtension)level).scarecrowsterritory$getScarecrows();
    }

    public static boolean isInArea(BlockPos scarecrow, int x, int y, int z, double range){
        return Math.abs(x - scarecrow.getX()) <= range && Math.abs(y - scarecrow.getY()) <= range && Math.abs(z - scarecrow.getZ()) <= range;
    }

    private static double distanceSqr(BlockPos scarecrow, double x, double y, double z){
        double distanceX = scarecrow.getX() + 0.5 - x, distanceY = scarecrow.getY() - y, distanceZ = scarecrow.getZ() + 0.5 - z;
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
        long chunk = ChunkPos.asLong(scarecrow.getBlockPos());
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
        long chunk = ChunkPos.asLong(scarecrow.getBlockPos());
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

    // Same distance check as Level#hasNearbyAlivePlayer
    public boolean hasScarecrowWithin(double x, double y, double z, double range){
        int minChunkX = Mth.floor(x - range) >> 4, maxChunkX = Mth.floor(x + range) >> 4;
        int minChunkZ = Mth.floor(z - range) >> 4, maxChunkZ = Mth.floor(z + range) >> 4;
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
        int centerX = Mth.floor(x) >> 4, centerZ = Mth.floor(z) >> 4;
        int rings = Mth.ceil(maxDistance / 16);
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

    // Returns the chunks which touch at least one scarecrow's spawn area
    public LongArrayList getSpawnChunks(double range){
        if(this.spawnChunksDirty || this.spawnChunksRange != range){
            this.spawnChunksSet.clear();
            int blockRange = (int)Math.floor(range);
            for(ObjectArrayList<ScarecrowBlockEntity> scarecrows : this.byChunk.values()){
                for(int i = 0; i < scarecrows.size(); i++){
                    BlockPos pos = scarecrows.get(i).getBlockPos();
                    int minChunkX = (pos.getX() - blockRange) >> 4, maxChunkX = (pos.getX() + blockRange) >> 4;
                    int minChunkZ = (pos.getZ() - blockRange) >> 4, maxChunkZ = (pos.getZ() + blockRange) >> 4;
                    for(int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++){
                        for(int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++)
                            this.spawnChunksSet.add(ChunkPos.asLong(chunkX, chunkZ));
                    }
                }
            }
            this.spawnChunks.clear();
            this.spawnChunks.addAll(this.spawnChunksSet);
            this.spawnChunksRange = range;
            this.spawnChunksDirty = false;
        }
        return this.spawnChunks;
    }

    // Returns a scarecrow whose area contains the position and which hasn't reached its mob cap for the category
    public ScarecrowBlockEntity findSpawnArea(ServerLevel level, BlockPos pos, double range, MobCategory category){
        int minChunkX = Mth.floor(pos.getX() - range) >> 4, maxChunkX = Mth.floor(pos.getX() + range) >> 4;
        int minChunkZ = Mth.floor(pos.getZ() - range) >> 4, maxChunkZ = Mth.floor(pos.getZ() + range) >> 4;
        for(int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++){
            for(int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++){
                ObjectArrayList<ScarecrowBlockEntity> scarecrows = this.byChunk.get(ChunkPos.asLong(chunkX, chunkZ));
                if(scarecrows == null)
                    continue;
                for(int i = 0; i < scarecrows.size(); i++){
                    ScarecrowBlockEntity scarecrow = scarecrows.get(i);
                    if(isInArea(scarecrow.getBlockPos(), pos.getX(), pos.getY(), pos.getZ(), range) && this.getMobCount(level, scarecrow, category) < ScarecrowsTerritoryConfig.getMobCap(category))
                        return scarecrow;
                }
            }
        }
        return null;
    }

    // Called by the mob cap calculator at the start of vanilla's once-per-tick mob count
    public void startMobCounts(ServerLevel level){
        this.prepareMobCounts();
        this.mobCountsTime = level.getGameTime();
    }

    public void addMob(ChunkPos chunkPos, MobCategory category){
        this.mobCountsPerChunk[category.ordinal()].addTo(chunkPos.toLong(), 1);
    }

    public void onMobSpawned(ScarecrowBlockEntity scarecrow, Mob mob){
        int category = mob.getType().getCategory().ordinal();
        if(this.mobCountsPerChunk == null || category >= this.mobCountsPerChunk.length)
            return;
        this.mobCountsPerChunk[category].addTo(ChunkPos.asLong(mob.blockPosition()), 1);
        if(scarecrow.capCounts != null && scarecrow.capCountsCycle[category] == this.mobCountsCycle)
            scarecrow.capCounts[category]++;
    }

    private void prepareMobCounts(){
        if(this.mobCountsPerChunk == null){
            this.mobCountsPerChunk = new Long2IntOpenHashMap[MobCategory.values().length];
            for(int i = 0; i < this.mobCountsPerChunk.length; i++)
                this.mobCountsPerChunk[i] = new Long2IntOpenHashMap();
        }
        for(Long2IntOpenHashMap counts : this.mobCountsPerChunk)
            counts.clear();
        this.mobCountsCycle++;
    }

    private int getMobCount(ServerLevel level, ScarecrowBlockEntity scarecrow, MobCategory category){
        // Vanilla's count wasn't taken this tick, count the mobs ourselves
        if(this.mobCountsTime != level.getGameTime()){
            this.prepareMobCounts();
            for(Entity entity : level.getAllEntities()){
                if(entity instanceof Mob mob && !mob.isPersistenceRequired() && !mob.requiresCustomPersistence()){
                    int ordinal = entity.getType().getCategory().ordinal();
                    if(entity.getType().getCategory() != MobCategory.MISC)
                        this.mobCountsPerChunk[ordinal].addTo(ChunkPos.asLong(entity.blockPosition()), 1);
                }
            }
            this.mobCountsTime = level.getGameTime();
        }

        int ordinal = category.ordinal();
        if(scarecrow.capCounts == null){
            scarecrow.capCounts = new int[this.mobCountsPerChunk.length];
            scarecrow.capCountsCycle = new int[this.mobCountsPerChunk.length];
        }
        if(scarecrow.capCountsCycle[ordinal] != this.mobCountsCycle){
            Long2IntOpenHashMap counts = this.mobCountsPerChunk[ordinal];
            BlockPos pos = scarecrow.getBlockPos();
            double centerX = pos.getX() + 0.5, centerZ = pos.getZ() + 0.5;
            int scarecrowChunkX = pos.getX() >> 4, scarecrowChunkZ = pos.getZ() >> 4;
            int total = 0;
            for(int offsetX = -MOB_CAP_CHUNK_RANGE; offsetX <= MOB_CAP_CHUNK_RANGE; offsetX++){
                for(int offsetZ = -MOB_CAP_CHUNK_RANGE; offsetZ <= MOB_CAP_CHUNK_RANGE; offsetZ++){
                    int chunkX = scarecrowChunkX + offsetX, chunkZ = scarecrowChunkZ + offsetZ;
                    double distanceX = chunkX * 16 + 8 - centerX, distanceZ = chunkZ * 16 + 8 - centerZ;
                    if(distanceX * distanceX + distanceZ * distanceZ < MOB_CAP_RANGE * MOB_CAP_RANGE)
                        total += counts.get(ChunkPos.asLong(chunkX, chunkZ));
                }
            }
            scarecrow.capCounts[ordinal] = total;
            scarecrow.capCountsCycle[ordinal] = this.mobCountsCycle;
        }
        return scarecrow.capCounts[ordinal];
    }
}
