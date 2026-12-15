package com.supermartijn642.scarecrowsterritory;

import com.supermartijn642.core.block.BaseBlockEntity;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.ItemDye;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumHand;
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

    @Override
    public void onLoad(){
        super.onLoad();
        if(this.world != null && !this.registered && !this.isInvalid() && this.getBlockState().getValue(ScarecrowBlock.BOTTOM)){
            ScarecrowTracker.get(this.world).add(this);
            this.registered = true;
        }
    }

    @Override
    public void invalidate(){
        super.invalidate();
        this.unregister();
    }

    @Override
    public void onChunkUnload(){
        super.onChunkUnload();
        this.unregister();
    }

    private void unregister(){
        if(this.registered){
            ScarecrowTracker.get(this.world).remove(this);
            this.registered = false;
        }
    }

    public boolean rightClick(EntityPlayer player, EnumHand hand){
        ItemStack stack = player.getHeldItem(hand);
        if(!stack.isEmpty() && stack.getItem() instanceof ItemDye && player.capabilities.allowEdit){
            EnumDyeColor color = EnumDyeColor.byDyeDamage(stack.getMetadata());
            IBlockState state = this.world.getBlockState(this.pos);
            if(state.getBlock() instanceof ScarecrowBlock){
                // Only recolor the other half if it belongs to the same scarecrow
                boolean bottom = state.getValue(ScarecrowBlock.BOTTOM);
                BlockPos otherPos = bottom ? this.pos.up() : this.pos.down();
                IBlockState otherState = this.world.getBlockState(otherPos);
                boolean hasOtherHalf = ScarecrowBlock.isOtherHalf(state, otherState);

                this.world.setBlockState(this.pos,
                    this.type.blocks.get(color).getDefaultState()
                        .withProperty(BlockHorizontal.FACING, state.getValue(BlockHorizontal.FACING))
                        .withProperty(ScarecrowBlock.BOTTOM, bottom)
                );
                if(hasOtherHalf){
                    this.world.setBlockState(otherPos,
                        this.type.blocks.get(color).getDefaultState()
                            .withProperty(BlockHorizontal.FACING, otherState.getValue(BlockHorizontal.FACING))
                            .withProperty(ScarecrowBlock.BOTTOM, !bottom)
                    );
                }
            }
            return true;
        }
        return false;
    }

    @Override
    protected NBTTagCompound writeData(){
        return null;
    }

    @Override
    protected void readData(NBTTagCompound compound){
    }
}
