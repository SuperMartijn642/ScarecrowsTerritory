package com.supermartijn642.scarecrowsterritory.mixin;

import com.supermartijn642.scarecrowsterritory.ScarecrowTracker;
import com.supermartijn642.scarecrowsterritory.extensions.ScarecrowLevelExtension;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(Level.class)
public class LevelMixin implements ScarecrowLevelExtension {

    @Unique
    private final ScarecrowTracker scarecrowsterritory$scarecrows = new ScarecrowTracker();

    @Override
    public ScarecrowTracker scarecrowsterritory$getScarecrows(){
        return this.scarecrowsterritory$scarecrows;
    }
}
