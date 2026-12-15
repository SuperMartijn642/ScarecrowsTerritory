package com.supermartijn642.scarecrowsterritory;

import com.supermartijn642.core.TextComponents;
import com.supermartijn642.core.block.BaseBlock;
import com.supermartijn642.core.block.EntityHoldingBlock;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.function.Consumer;

/**
 * Created 11/30/2020 by SuperMartijn642
 */
public class ScarecrowBlock extends BaseBlock implements EntityHoldingBlock, SimpleWaterloggedBlock {

    public static final BooleanProperty BOTTOM = BooleanProperty.create("bottom");
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;
    // Vanilla's default spawner player range
    private static final int SPAWNER_RANGE = 16;

    private final ScarecrowType type;

    public ScarecrowBlock(ScarecrowType type, DyeColor color){
        super(false, type.getBlockProperties(color));
        this.type = type;

        this.registerDefaultState(this.defaultBlockState().setValue(FACING, Direction.NORTH).setValue(BOTTOM, true).setValue(WATERLOGGED, false));
    }

    @Override
    protected InteractionFeedback interact(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, Direction hitSide, Vec3 hitLocation){
        BlockEntity entity = level.getBlockEntity(pos);
        if(entity instanceof ScarecrowBlockEntity)
            return ((ScarecrowBlockEntity)entity).rightClick(player, hand) ? InteractionFeedback.SUCCESS : InteractionFeedback.PASS;
        return super.interact(state, level, pos, player, hand, hitSide, hitLocation);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context){
        return this.type.getBlockShape(state.getValue(FACING), state.getValue(BOTTOM)).getUnderlying();
    }

    @Override
    public boolean useShapeForLightOcclusion(BlockState state){
        return true;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context){
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        if(this.type.is2BlocksHigh() && (level.isOutsideBuildHeight(pos.above()) || !level.getBlockState(pos.above()).canBeReplaced(context)))
            return null;
        FluidState fluidState = level.getFluidState(pos);
        return this.defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite()).setValue(WATERLOGGED, fluidState.getType() == Fluids.WATER);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack){
        if(this.type.is2BlocksHigh() && level.getBlockState(pos.above()).canBeReplaced()){
            FluidState fluidState = level.getFluidState(pos.above());
            level.setBlockAndUpdate(pos.above(), state.setValue(BOTTOM, false).setValue(WATERLOGGED, fluidState.getType() == Fluids.WATER));
        }
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean isMoving){
        // Don't remove the other half when the scarecrow only changed color
        if(this.type.is2BlocksHigh() && !(level.getBlockState(pos).getBlock() instanceof ScarecrowBlock)){
            boolean bottom = state.getValue(BOTTOM);
            BlockState state1 = level.getBlockState(bottom ? pos.above() : pos.below());
            if(isOtherHalf(state, state1))
                level.setBlockAndUpdate(bottom ? pos.above() : pos.below(),
                    state1.getValue(WATERLOGGED) ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState());
        }
        super.affectNeighborsAfterRemoval(state, level, pos, isMoving);
    }

    public static boolean isOtherHalf(BlockState state, BlockState otherState){
        return otherState.getBlock() instanceof ScarecrowBlock && otherState.getValue(BOTTOM) != state.getValue(BOTTOM);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder){
        builder.add(FACING, BOTTOM, WATERLOGGED);
    }

    @Override
    public BlockEntity createNewBlockEntity(BlockPos pos, BlockState state){
        return this.type.createBlockEntity(pos, state);
    }

    @Override
    public FluidState getFluidState(BlockState state){
        return state.getValue(WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess tickAccess, BlockPos pos, Direction direction, BlockPos neighborPos, BlockState neighborState, RandomSource random){
        // Check for a missing other half in the next tick, as the top half is only placed after the bottom half
        if(this.type.is2BlocksHigh() && direction == (state.getValue(BOTTOM) ? Direction.UP : Direction.DOWN) && !isOtherHalf(state, neighborState))
            tickAccess.scheduleTick(pos, this, 1);
        if(state.getValue(WATERLOGGED))
            tickAccess.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        return super.updateShape(state, level, tickAccess, pos, direction, neighborPos, neighborState, random);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random){
        // Remove the half when the other half is missing
        if(this.type.is2BlocksHigh() && !isOtherHalf(state, level.getBlockState(state.getValue(BOTTOM) ? pos.above() : pos.below())))
            level.setBlockAndUpdate(pos, state.getValue(WATERLOGGED) ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState());
    }

    @Override
    public void appendItemInformation(ItemStack stack, Consumer<Component> info, boolean advanced){
        boolean spawners = ScarecrowsTerritoryConfig.loadSpawners.get();
        boolean passive = ScarecrowsTerritoryConfig.passiveMobSpawning.get();

        if(spawners && passive){
            Component spawnerRange = TextComponents.number(SPAWNER_RANGE).color(ChatFormatting.GOLD).get();
            Component passiveRange = TextComponents.number(Math.round(ScarecrowsTerritoryConfig.passiveMobRange.get())).color(ChatFormatting.GOLD).get();
            info.accept(TextComponents.translation("scarecrowsterritory.primitive_scarecrow.info.both", spawnerRange, passiveRange).color(ChatFormatting.GRAY).get());
        }else if(spawners){
            Component spawnerRange = TextComponents.number(SPAWNER_RANGE).color(ChatFormatting.GOLD).get();
            info.accept(TextComponents.translation("scarecrowsterritory.primitive_scarecrow.info.spawners", spawnerRange).color(ChatFormatting.GRAY).get());
        }else if(passive){
            Component passiveRange = TextComponents.number(Math.round(ScarecrowsTerritoryConfig.passiveMobRange.get())).color(ChatFormatting.GOLD).get();
            info.accept(TextComponents.translation("scarecrowsterritory.primitive_scarecrow.info.passive", passiveRange).color(ChatFormatting.GRAY).get());
        }
    }
}
