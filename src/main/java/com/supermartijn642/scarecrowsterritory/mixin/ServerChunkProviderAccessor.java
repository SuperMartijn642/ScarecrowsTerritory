package com.supermartijn642.scarecrowsterritory.mixin;

import net.minecraft.world.server.ServerChunkProvider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ServerChunkProvider.class)
public interface ServerChunkProviderAccessor {

    @Accessor("spawnEnemies")
    boolean getSpawnEnemies();

    @Accessor("spawnFriendlies")
    boolean getSpawnFriendlies();
}
