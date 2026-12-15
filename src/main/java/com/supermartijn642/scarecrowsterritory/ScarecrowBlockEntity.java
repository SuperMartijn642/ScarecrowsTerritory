package com.supermartijn642.scarecrowsterritory;

import com.supermartijn642.core.block.BaseBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Created 11/30/2020 by SuperMartijn642
 */
public class ScarecrowBlockEntity extends BaseBlockEntity {

    private final ScarecrowType type;
    private boolean registered;
    // Cached mob counts for the mob caps, see ScarecrowTracker
    int[] capCounts;
    int[] capCountsCycle;

    public ScarecrowBlockEntity(ScarecrowType type, BlockPos pos, BlockState state){
        super(type.blockEntityType, pos, state);
        this.type = type;
    }

    @Override
    public void clearRemoved(){
        super.clearRemoved();
        if(this.level != null && !this.registered && this.getBlockState().getValue(ScarecrowBlock.BOTTOM)){
            ScarecrowTracker.get(this.level).add(this);
            this.registered = true;
        }
    }

    @Override
    public void setRemoved(){
        super.setRemoved();
        if(this.registered){
            ScarecrowTracker.get(this.level).remove(this);
            this.registered = false;
        }
    }

    @Override
    public void onChunkUnloaded(){
        super.onChunkUnloaded();
        if(this.registered){
            ScarecrowTracker.get(this.level).remove(this);
            this.registered = false;
        }
    }

    public boolean rightClick(Player player, InteractionHand hand){
        ItemStack stack = player.getItemInHand(hand);
        if(!stack.isEmpty() && stack.getItem() instanceof DyeItem){
            if(!player.getAbilities().mayBuild)
                return false;
            DyeColor color = ((DyeItem)stack.getItem()).getDyeColor();
            BlockState state = this.level.getBlockState(this.worldPosition);
            if(state.getBlock() instanceof ScarecrowBlock){
                // Only recolor the other half if it belongs to the same scarecrow
                boolean bottom = state.getValue(ScarecrowBlock.BOTTOM);
                BlockPos otherPos = bottom ? this.worldPosition.above() : this.worldPosition.below();
                BlockState otherState = this.level.getBlockState(otherPos);
                boolean hasOtherHalf = ScarecrowBlock.isOtherHalf(state, otherState);

                this.level.setBlockAndUpdate(this.worldPosition,
                    this.type.blocks.get(color).defaultBlockState()
                        .setValue(HorizontalDirectionalBlock.FACING, state.getValue(HorizontalDirectionalBlock.FACING))
                        .setValue(ScarecrowBlock.BOTTOM, bottom)
                        .setValue(ScarecrowBlock.WATERLOGGED, state.getValue(ScarecrowBlock.WATERLOGGED))
                );
                if(hasOtherHalf){
                    this.level.setBlockAndUpdate(otherPos,
                        this.type.blocks.get(color).defaultBlockState()
                            .setValue(HorizontalDirectionalBlock.FACING, otherState.getValue(HorizontalDirectionalBlock.FACING))
                            .setValue(ScarecrowBlock.BOTTOM, !bottom)
                            .setValue(ScarecrowBlock.WATERLOGGED, otherState.getValue(ScarecrowBlock.WATERLOGGED))
                    );
                }
            }
            return true;
        }
        return false;
    }

    @Override
    protected CompoundTag writeData(){
        return null;
    }

    @Override
    protected void readData(CompoundTag compound){
    }
}
