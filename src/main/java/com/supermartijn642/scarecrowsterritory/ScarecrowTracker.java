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
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;

import javax.annotation.Nullable;
import java.util.function.Consumer;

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

    public static void registerListeners(){
        MinecraftForge.EVENT_BUS.addListener((Consumer<TickEvent.LevelTickEvent.Post>)e -> {
            if(e.level instanceof ServerLevel level)
                MobSpawningUtil.spawnMobs(level);
        });
    }

    public static boolean isInArea(BlockPos scarecrow, int x, int y, int z, double range){
        return Math.abs(x - scarecrow.getX()) <= range && Math.abs(y - scarecrow.getY()) <= range && Math.abs(z - scarecrow.getZ()) <= range;
    }

    // The position of a scarecrow is the bottom center of its bottom block, where a player standing in it would be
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

    public LongArrayList getSpawnChunks(double range){
        if(this.spawnChunksDirty || this.spawnChunksRange != range){
            this.spawnChunks.clear();
            this.spawnChunksSet.clear();
            int blocks = Mth.floor(range);
            for(ObjectArrayList<ScarecrowBlockEntity> scarecrows : this.byChunk.values()){
                for(int i = 0; i < scarecrows.size(); i++){
                    BlockPos pos = scarecrows.get(i).getBlockPos();
                    int minChunkX = (pos.getX() - blocks) >> 4, maxChunkX = (pos.getX() + blocks) >> 4;
                    int minChunkZ = (pos.getZ() - blocks) >> 4, maxChunkZ = (pos.getZ() + blocks) >> 4;
                    for(int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++){
                        for(int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++){
                            long chunk = ChunkPos.asLong(chunkX, chunkZ);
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

    // Returns a scarecrow whose area contains the position and which hasn't reached its mob cap for the category
    @Nullable
    public ScarecrowBlockEntity findSpawnArea(ServerLevel level, BlockPos pos, double range, MobCategory category){
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();
        int blocks = Mth.floor(range);
        int minChunkX = (x - blocks) >> 4, maxChunkX = (x + blocks) >> 4;
        int minChunkZ = (z - blocks) >> 4, maxChunkZ = (z + blocks) >> 4;
        for(int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++){
            for(int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++){
                ObjectArrayList<ScarecrowBlockEntity> scarecrows = this.byChunk.get(ChunkPos.asLong(chunkX, chunkZ));
                if(scarecrows == null)
                    continue;
                for(int i = 0; i < scarecrows.size(); i++){
                    ScarecrowBlockEntity scarecrow = scarecrows.get(i);
                    if(isInArea(scarecrow.getBlockPos(), x, y, z, range) && this.canSpawn(level, scarecrow, category))
                        return scarecrow;
                }
            }
        }
        return null;
    }

    public void onMobSpawned(ScarecrowBlockEntity scarecrow, Mob mob, boolean countedByVanilla){
        MobCategory category = mob.getClassification(true);
        if(category == MobCategory.MISC)
            return;
        // Vanilla already adds the mob to the local mob cap when it has a spawn state
        if(!countedByVanilla && this.mobCountsPerChunk != null)
            this.mobCountsPerChunk[category.ordinal()].addTo(ChunkPos.asLong(mob.blockPosition()), 1);
        if(scarecrow.capCountsCycle != null && scarecrow.capCountsCycle[category.ordinal()] == this.mobCountsCycle)
            scarecrow.capCounts[category.ordinal()]++;
    }

    public void resetMobCounts(ServerLevel level){
        if(this.mobCountsPerChunk == null){
            this.mobCountsPerChunk = new Long2IntOpenHashMap[MobCategory.values().length];
            for(int i = 0; i < this.mobCountsPerChunk.length; i++)
                this.mobCountsPerChunk[i] = new Long2IntOpenHashMap();
        }
        for(Long2IntOpenHashMap counts : this.mobCountsPerChunk)
            counts.clear();
        this.mobCountsTime = level.getGameTime();
        this.mobCountsCycle++;
    }

    public void addMob(ChunkPos pos, MobCategory category){
        if(this.mobCountsPerChunk != null)
            this.mobCountsPerChunk[category.ordinal()].addTo(pos.toLong(), 1);
    }

    private boolean canSpawn(ServerLevel level, ScarecrowBlockEntity scarecrow, MobCategory category){
        int cap = ScarecrowsTerritoryConfig.getMobCap(category);
        if(cap <= 0)
            return false;

        // The counts are normally taken by vanilla's pass in NaturalSpawner#createState, otherwise do our own
        if(this.mobCountsTime != level.getGameTime())
            this.countMobs(level);

        int ordinal = category.ordinal();
        if(scarecrow.capCounts == null){
            scarecrow.capCounts = new int[MobCategory.values().length];
            scarecrow.capCountsCycle = new int[MobCategory.values().length];
        }
        if(scarecrow.capCountsCycle[ordinal] != this.mobCountsCycle){
            scarecrow.capCounts[ordinal] = this.countMobsNear(scarecrow.getBlockPos(), ordinal);
            scarecrow.capCountsCycle[ordinal] = this.mobCountsCycle;
        }
        return scarecrow.capCounts[ordinal] < cap;
    }

    private int countMobsNear(BlockPos pos, int ordinal){
        Long2IntOpenHashMap counts = this.mobCountsPerChunk[ordinal];
        if(counts.isEmpty())
            return 0;
        int centerX = pos.getX() >> 4, centerZ = pos.getZ() >> 4;
        int sum = 0;
        for(int offsetX = -MOB_CAP_CHUNK_RANGE; offsetX <= MOB_CAP_CHUNK_RANGE; offsetX++){
            for(int offsetZ = -MOB_CAP_CHUNK_RANGE; offsetZ <= MOB_CAP_CHUNK_RANGE; offsetZ++){
                // Same distance check as ChunkMap#playerIsCloseEnoughForSpawning
                double distanceX = ((centerX + offsetX) << 4) + 8 - (pos.getX() + 0.5);
                double distanceZ = ((centerZ + offsetZ) << 4) + 8 - (pos.getZ() + 0.5);
                if(distanceX * distanceX + distanceZ * distanceZ < MOB_CAP_RANGE * MOB_CAP_RANGE)
                    sum += counts.get(ChunkPos.asLong(centerX + offsetX, centerZ + offsetZ));
            }
        }
        return sum;
    }

    private void countMobs(ServerLevel level){
        this.resetMobCounts(level);
        for(Entity entity : level.getAllEntities()){
            if(entity instanceof Mob mob && !mob.isPersistenceRequired() && !mob.requiresCustomPersistence()){
                MobCategory category = entity.getClassification(true);
                if(category != MobCategory.MISC)
                    this.mobCountsPerChunk[category.ordinal()].addTo(ChunkPos.asLong(entity.blockPosition()), 1);
            }
        }
    }
}
