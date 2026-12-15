package com.supermartijn642.scarecrowsterritory.mixin;

import com.supermartijn642.scarecrowsterritory.ScarecrowTracker;
import com.supermartijn642.scarecrowsterritory.extensions.ScarecrowLevelExtension;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(World.class)
public class WorldMixin implements ScarecrowLevelExtension {

    private final ScarecrowTracker scarecrowsterritory$scarecrows = new ScarecrowTracker();

    @Override
    public ScarecrowTracker scarecrowsterritory$getScarecrows(){
        return this.scarecrowsterritory$scarecrows;
    }
}
