package com.supermartijn642.scarecrowsterritory;

import com.supermartijn642.scarecrowsterritory.extensions.ScarecrowLevelExtension;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EnumCreatureType;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.util.List;

/**
 * Created 1/13/2021 by SuperMartijn642
 */
public class ScarecrowTracker {

    private static final int CATEGORY_COUNT = EnumCreatureType.values().length;
    // Same as the range of a vanilla mob cap
    private static final int MOB_CAP_RANGE = 128;
    private static final int MOB_CAP_CHUNK_RANGE = MOB_CAP_RANGE / 16;

    public static ScarecrowTracker get(World level){
        return ((ScarecrowLevelExtension)level).scarecrowsterritory$getScarecrows();
    }

    public static void registerListeners(){
        MinecraftForge.EVENT_BUS.register(new Object() {
            @SubscribeEvent
            public void worldTick(TickEvent.WorldTickEvent e){
                if(e.phase == TickEvent.Phase.END && e.world instanceof WorldServer)
                    MobSpawningUtil.spawnMobs((WorldServer)e.world);
            }
        });
    }

    public static boolean isInArea(BlockPos scarecrow, int x, int y, int z, double range){
        return Math.abs(x - scarecrow.getX()) <= range && Math.abs(y - scarecrow.getY()) <= range && Math.abs(z - scarecrow.getZ()) <= range;
    }

    public static int getChunkX(long chunk){
        return (int)chunk;
    }

    public static int getChunkZ(long chunk){
        return (int)(chunk >>> 32);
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
        long chunk = ChunkPos.asLong(scarecrow.getPos().getX() >> 4, scarecrow.getPos().getZ() >> 4);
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
        long chunk = ChunkPos.asLong(scarecrow.getPos().getX() >> 4, scarecrow.getPos().getZ() >> 4);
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

    // Same distance check as World#isAnyPlayerWithinRangeAt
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
                    if(distanceSqr(scarecrows.get(i).getPos(), x, y, z) < rangeSqr)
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
                        double distance = distanceSqr(scarecrows.get(i).getPos(), x, y, z);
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
            this.spawnChunksDirty = false;
            this.spawnChunksRange = range;
            this.spawnChunks.clear();
            this.spawnChunksSet.clear();
            for(ObjectArrayList<ScarecrowBlockEntity> scarecrows : this.byChunk.values()){
                for(int i = 0; i < scarecrows.size(); i++){
                    BlockPos pos = scarecrows.get(i).getPos();
                    int minChunkX = MathHelper.floor(pos.getX() - range) >> 4, maxChunkX = MathHelper.floor(pos.getX() + range) >> 4;
                    int minChunkZ = MathHelper.floor(pos.getZ() - range) >> 4, maxChunkZ = MathHelper.floor(pos.getZ() + range) >> 4;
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

    // Finds a scarecrow with the position in its spawn area which hasn't reached its mob cap for the category
    public ScarecrowBlockEntity findSpawnArea(World level, BlockPos pos, double range, EnumCreatureType category){
        int minChunkX = MathHelper.floor(pos.getX() - range) >> 4, maxChunkX = MathHelper.floor(pos.getX() + range) >> 4;
        int minChunkZ = MathHelper.floor(pos.getZ() - range) >> 4, maxChunkZ = MathHelper.floor(pos.getZ() + range) >> 4;
        for(int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++){
            for(int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++){
                ObjectArrayList<ScarecrowBlockEntity> scarecrows = this.byChunk.get(ChunkPos.asLong(chunkX, chunkZ));
                if(scarecrows == null)
                    continue;
                for(int i = 0; i < scarecrows.size(); i++){
                    ScarecrowBlockEntity scarecrow = scarecrows.get(i);
                    if(isInArea(scarecrow.getPos(), pos.getX(), pos.getY(), pos.getZ(), range) && this.hasMobCapRoom(level, scarecrow, category))
                        return scarecrow;
                }
            }
        }
        return null;
    }

    public void onMobSpawned(ScarecrowBlockEntity scarecrow, EntityLiving mob, EnumCreatureType category){
        this.mobCountsPerChunk[category.ordinal()].addTo(ChunkPos.asLong(MathHelper.floor(mob.posX) >> 4, MathHelper.floor(mob.posZ) >> 4), 1);
        scarecrow.capCounts[category.ordinal()]++;
    }

    private boolean hasMobCapRoom(World level, ScarecrowBlockEntity scarecrow, EnumCreatureType category){
        int cap = ScarecrowsTerritoryConfig.getMobCap(category);
        if(cap <= 0)
            return false;

        this.updateMobCounts(level);
        if(scarecrow.capCounts == null){
            scarecrow.capCounts = new int[CATEGORY_COUNT];
            scarecrow.capCountsCycle = new int[CATEGORY_COUNT];
        }
        int index = category.ordinal();
        if(scarecrow.capCountsCycle[index] != this.mobCountsCycle){
            scarecrow.capCounts[index] = this.countMobs(scarecrow.getPos(), index);
            scarecrow.capCountsCycle[index] = this.mobCountsCycle;
        }
        return scarecrow.capCounts[index] < cap;
    }

    // Counts the mobs in the chunks with their center within range of the scarecrow, like a player's local mob cap
    private int countMobs(BlockPos pos, int index){
        Long2IntOpenHashMap counts = this.mobCountsPerChunk[index];
        if(counts.isEmpty())
            return 0;

        int centerX = pos.getX() >> 4, centerZ = pos.getZ() >> 4;
        double scarecrowX = pos.getX() + 0.5, scarecrowZ = pos.getZ() + 0.5;
        int total = 0;
        for(int offsetX = -MOB_CAP_CHUNK_RANGE; offsetX <= MOB_CAP_CHUNK_RANGE; offsetX++){
            for(int offsetZ = -MOB_CAP_CHUNK_RANGE; offsetZ <= MOB_CAP_CHUNK_RANGE; offsetZ++){
                double distanceX = ((centerX + offsetX) << 4) + 8 - scarecrowX, distanceZ = ((centerZ + offsetZ) << 4) + 8 - scarecrowZ;
                if(distanceX * distanceX + distanceZ * distanceZ <= MOB_CAP_RANGE * MOB_CAP_RANGE)
                    total += counts.get(ChunkPos.asLong(centerX + offsetX, centerZ + offsetZ));
            }
        }
        return total;
    }

    // Counts the non-persistent mobs per chunk, at most once per tick
    private void updateMobCounts(World level){
        long time = level.getTotalWorldTime();
        if(this.mobCountsTime == time)
            return;

        if(this.mobCountsPerChunk == null){
            this.mobCountsPerChunk = new Long2IntOpenHashMap[CATEGORY_COUNT];
            for(int i = 0; i < CATEGORY_COUNT; i++)
                this.mobCountsPerChunk[i] = new Long2IntOpenHashMap();
        }
        this.mobCountsTime = time;
        this.mobCountsCycle++;
        for(Long2IntOpenHashMap counts : this.mobCountsPerChunk)
            counts.clear();

        List<Entity> entities = level.loadedEntityList;
        for(int i = 0; i < entities.size(); i++){
            Entity entity = entities.get(i);
            if(!(entity instanceof EntityLiving))
                continue;
            long chunk = ChunkPos.asLong(MathHelper.floor(entity.posX) >> 4, MathHelper.floor(entity.posZ) >> 4);
            for(EnumCreatureType category : MobSpawningUtil.SPAWNING_CATEGORIES){
                if(entity.isCreatureType(category, true))
                    this.mobCountsPerChunk[category.ordinal()].addTo(chunk, 1);
            }
        }
    }
}
