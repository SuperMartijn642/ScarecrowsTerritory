package com.supermartijn642.scarecrowsterritory.mixin;

import net.minecraft.entity.EntityLiving;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(EntityLiving.class)
public interface EntityLivingAccessor {

    @Invoker("canDespawn")
    boolean callCanDespawn();
}
