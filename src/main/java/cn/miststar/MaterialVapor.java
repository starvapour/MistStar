package cn.miststar;

import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.fluids.FluidType;

final class MaterialVapor extends SealedFluid {
    final int sealedTint;
    MaterialVapor(Supplier<FluidType> type) { this(type,0); }
    MaterialVapor(Supplier<FluidType> type,int tint) {
        super(type);
        sealedTint=tint;
    }
}

// 密封低温液体与气体均不生成流动方块，物相仍按各自流体类型区分
abstract class SealedFluid extends Fluid {
    private final Supplier<FluidType> type;

    SealedFluid(Supplier<FluidType> type) { this.type=type; }

    @Override public FluidType getFluidType() { return type.get(); }
    @Override public Item getBucket() { return Items.AIR; }
    @Override public boolean isSource(FluidState state) { return false; }
    @Override public int getAmount(FluidState state) { return 0; }
    @Override public int getTickDelay(LevelReader level) { return 0; }
    @Override protected float getExplosionResistance() { return 0; }
    @Override public float getOwnHeight(FluidState state) { return 0; }
    @Override public float getHeight(FluidState state,BlockGetter level,BlockPos pos) { return 0; }
    @Override protected Vec3 getFlow(BlockGetter level,BlockPos pos,FluidState state) { return Vec3.ZERO; }
    @Override protected BlockState createLegacyBlock(FluidState state) { return Blocks.AIR.defaultBlockState(); }
    @Override public VoxelShape getShape(FluidState state,BlockGetter level,BlockPos pos) { return Shapes.empty(); }
    @Override protected boolean canBeReplacedWith(FluidState state,BlockGetter level,BlockPos pos,Fluid fluid,Direction side) {
        return true;
    }
}
