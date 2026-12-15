package com.supermartijn642.scarecrowsterritory;

import com.supermartijn642.scarecrowsterritory.extensions.ScarecrowLevelExtension;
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
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;

import java.util.function.Consumer;

/**
 * Created 1/13/2021 by SuperMartijn642
 */
public class ScarecrowTracker {

    // Same as the range of a player's local mob cap in vanilla
    private static final int MOB_CAP_RANGE = 128;
    private static final int MOB_CAP_CHUNK_RANGE = MOB_CAP_RANGE / 16;

    public static ScarecrowTracker get(World level){
        return ((ScarecrowLevelExtension)level).scarecrowsterritory$getScarecrows();
    }

    public static void registerListeners(){
        MinecraftForge.EVENT_BUS.addListener((Consumer<TickEvent.WorldTickEvent>)e -> {
            if(e.phase == TickEvent.Phase.END && e.world instanceof ServerWorld)
                MobSpawningUtil.spawnMobs((ServerWorld)e.world);
        });
    }

    public static boolean isInArea(BlockPos scarecrow, int x, int y, int z, double range){
        return Math.abs(x - scarecrow.getX()) <= range && Math.abs(y - scarecrow.getY()) <= range && Math.abs(z - scarecrow.getZ()) <= range;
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

    // Same distance check as World#hasNearbyAlivePlayer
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
            this.spawnChunksDirty = false;
            this.spawnChunksRange = range;
            this.spawnChunks.clear();
            this.spawnChunksSet.clear();
            int blockRange = MathHelper.floor(range);
            for(ObjectArrayList<ScarecrowBlockEntity> scarecrows : this.byChunk.values()){
                for(int i = 0; i < scarecrows.size(); i++){
                    BlockPos pos = scarecrows.get(i).getBlockPos();
                    int minChunkX = (pos.getX() - blockRange) >> 4, maxChunkX = (pos.getX() + blockRange) >> 4;
                    int minChunkZ = (pos.getZ() - blockRange) >> 4, maxChunkZ = (pos.getZ() + blockRange) >> 4;
                    for(int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++){
                        for(int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++){
                            long chunk = ChunkPos.asLong(chunkX, chunkZ);
                            if(this.spawnChunksSet.add(chunk))
                                this.spawnChunks.add(chunk);
                        }
                    }
                }
            }
        }
        return this.spawnChunks;
    }

    // Finds a scarecrow whose area contains the position and which hasn't reached its mob cap for the category
    public ScarecrowBlockEntity findSpawnArea(ServerWorld level, BlockPos pos, double range, EntityClassification category){
        if(ScarecrowsTerritoryConfig.getMobCap(category) <= 0)
            return null;

        int blockRange = MathHelper.floor(range);
        int minChunkX = (pos.getX() - blockRange) >> 4, maxChunkX = (pos.getX() + blockRange) >> 4;
        int minChunkZ = (pos.getZ() - blockRange) >> 4, maxChunkZ = (pos.getZ() + blockRange) >> 4;
        for(int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++){
            for(int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++){
                ObjectArrayList<ScarecrowBlockEntity> scarecrows = this.byChunk.get(ChunkPos.asLong(chunkX, chunkZ));
                if(scarecrows == null)
                    continue;
                for(int i = 0; i < scarecrows.size(); i++){
                    ScarecrowBlockEntity scarecrow = scarecrows.get(i);
                    if(isInArea(scarecrow.getBlockPos(), pos.getX(), pos.getY(), pos.getZ(), range) && this.isBelowMobCap(level, scarecrow, category))
                        return scarecrow;
                }
            }
        }
        return null;
    }

    public void onMobSpawned(ScarecrowBlockEntity scarecrow, MobEntity mob){
        int category = mob.getType().getCategory().ordinal();
        BlockPos pos = mob.blockPosition();
        this.mobCountsPerChunk[category].addTo(ChunkPos.asLong(pos.getX() >> 4, pos.getZ() >> 4), 1);
        scarecrow.capCounts[category]++;
    }

    private boolean isBelowMobCap(ServerWorld level, ScarecrowBlockEntity scarecrow, EntityClassification category){
        this.updateMobCounts(level);
        int ordinal = category.ordinal();
        if(scarecrow.capCounts == null){
            int categories = EntityClassification.values().length;
            scarecrow.capCounts = new int[categories];
            scarecrow.capCountsCycle = new int[categories];
        }
        if(scarecrow.capCountsCycle[ordinal] != this.mobCountsCycle){
            scarecrow.capCounts[ordinal] = this.countMobsNear(scarecrow.getBlockPos(), ordinal);
            scarecrow.capCountsCycle[ordinal] = this.mobCountsCycle;
        }
        return scarecrow.capCounts[ordinal] < ScarecrowsTerritoryConfig.getMobCap(category);
    }

    // Counts the mobs in the chunks whose center is within range, the same as a player's local mob cap
    private int countMobsNear(BlockPos pos, int category){
        Long2IntOpenHashMap counts = this.mobCountsPerChunk[category];
        if(counts.isEmpty())
            return 0;

        double x = pos.getX() + 0.5, z = pos.getZ() + 0.5;
        int centerX = pos.getX() >> 4, centerZ = pos.getZ() >> 4;
        int total = 0;
        for(int chunkX = centerX - MOB_CAP_CHUNK_RANGE; chunkX <= centerX + MOB_CAP_CHUNK_RANGE; chunkX++){
            for(int chunkZ = centerZ - MOB_CAP_CHUNK_RANGE; chunkZ <= centerZ + MOB_CAP_CHUNK_RANGE; chunkZ++){
                double distanceX = chunkX * 16 + 8 - x, distanceZ = chunkZ * 16 + 8 - z;
                if(distanceX * distanceX + distanceZ * distanceZ < MOB_CAP_RANGE * MOB_CAP_RANGE)
                    total += counts.get(ChunkPos.asLong(chunkX, chunkZ));
            }
        }
        return total;
    }

    // Counts the non-persistent mobs per chunk, the same as WorldEntitySpawner#createState, at most once per tick
    private void updateMobCounts(ServerWorld level){
        long time = level.getGameTime();
        if(this.mobCountsPerChunk != null && this.mobCountsTime == time)
            return;

        if(this.mobCountsPerChunk == null){
            this.mobCountsPerChunk = new Long2IntOpenHashMap[EntityClassification.values().length];
            for(int i = 0; i < this.mobCountsPerChunk.length; i++)
                this.mobCountsPerChunk[i] = new Long2IntOpenHashMap();
        }else{
            for(Long2IntOpenHashMap counts : this.mobCountsPerChunk)
                counts.clear();
        }
        this.mobCountsTime = time;
        this.mobCountsCycle++;

        for(Entity entity : level.getAllEntities()){
            if(entity instanceof MobEntity && (((MobEntity)entity).isPersistenceRequired() || ((MobEntity)entity).requiresCustomPersistence()))
                continue;
            EntityClassification category = entity.getClassification(true);
            if(category == EntityClassification.MISC)
                continue;
            BlockPos pos = entity.blockPosition();
            this.mobCountsPerChunk[category.ordinal()].addTo(ChunkPos.asLong(pos.getX() >> 4, pos.getZ() >> 4), 1);
        }
    }

    private static double distanceSqr(BlockPos scarecrow, double x, double y, double z){
        double distanceX = scarecrow.getX() + 0.5 - x, distanceY = scarecrow.getY() - y, distanceZ = scarecrow.getZ() + 0.5 - z;
        return distanceX * distanceX + distanceY * distanceY + distanceZ * distanceZ;
    }
}
