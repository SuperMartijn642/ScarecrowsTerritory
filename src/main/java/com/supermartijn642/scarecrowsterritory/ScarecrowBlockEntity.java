package com.supermartijn642.scarecrowsterritory;

import com.supermartijn642.core.block.BaseBlockEntity;
import net.minecraft.block.BlockState;
import net.minecraft.block.HorizontalBlock;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.DyeColor;
import net.minecraft.item.DyeItem;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;

/**
 * Created 11/30/2020 by SuperMartijn642
 */
public class ScarecrowBlockEntity extends BaseBlockEntity {

    private final ScarecrowType type;
    private boolean registered;
    // Cached mob counts for the mob caps, see ScarecrowTracker
    int[] capCounts;
    int[] capCountsCycle;

    public ScarecrowBlockEntity(ScarecrowType type){
        super(type.blockEntityType);
        this.type = type;
    }

    // Register once the block entity is in the level, the state can't be looked up whilst the chunk is still being loaded
    @Override
    public void onLoad(){
        super.onLoad();
        if(this.level != null && !this.registered && this.getBlockState().getValue(ScarecrowBlock.BOTTOM)){
            ScarecrowTracker.get(this.level).add(this);
            this.registered = true;
        }
    }

    @Override
    public void setRemoved(){
        super.setRemoved();
        this.unregister();
    }

    @Override
    public void onChunkUnloaded(){
        super.onChunkUnloaded();
        this.unregister();
    }

    private void unregister(){
        if(this.registered){
            ScarecrowTracker.get(this.level).remove(this);
            this.registered = false;
        }
    }

    public boolean rightClick(PlayerEntity player, Hand hand){
        ItemStack stack = player.getItemInHand(hand);
        if(!stack.isEmpty() && stack.getItem() instanceof DyeItem){
            if(!player.mayBuild())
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
                        .setValue(HorizontalBlock.FACING, state.getValue(HorizontalBlock.FACING))
                        .setValue(ScarecrowBlock.BOTTOM, bottom)
                        .setValue(ScarecrowBlock.WATERLOGGED, state.getValue(ScarecrowBlock.WATERLOGGED))
                );
                if(hasOtherHalf){
                    this.level.setBlockAndUpdate(otherPos,
                        this.type.blocks.get(color).defaultBlockState()
                            .setValue(HorizontalBlock.FACING, otherState.getValue(HorizontalBlock.FACING))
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
    protected CompoundNBT writeData(){
        return null;
    }

    @Override
    protected void readData(CompoundNBT compound){
    }
}
