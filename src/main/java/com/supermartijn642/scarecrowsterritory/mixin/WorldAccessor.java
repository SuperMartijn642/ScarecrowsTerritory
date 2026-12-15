package com.supermartijn642.scarecrowsterritory.mixin;

import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(World.class)
public interface WorldAccessor {

    @Accessor("spawnHostileMobs")
    boolean getSpawnHostileMobs();

    @Accessor("spawnPeacefulMobs")
    boolean getSpawnPeacefulMobs();
}
