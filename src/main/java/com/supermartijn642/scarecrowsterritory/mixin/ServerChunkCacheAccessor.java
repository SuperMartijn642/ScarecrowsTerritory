package com.supermartijn642.scarecrowsterritory.mixin;

import net.minecraft.server.level.ServerChunkCache;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ServerChunkCache.class)
public interface ServerChunkCacheAccessor {

    @Accessor("spawnEnemies")
    boolean getSpawnEnemies();

    @Accessor("spawnFriendlies")
    boolean getSpawnFriendlies();
}
