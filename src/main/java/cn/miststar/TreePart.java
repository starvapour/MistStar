package cn.miststar;

import java.util.HashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.HitResult;

abstract class TreePart extends Block {
    TreePart(Properties properties) { super(properties); }

    static final class PieceItem extends BlockItem {
        PieceItem(Block block) { super(block,new Properties()); }

        @Override protected BlockState getPlacementState(net.minecraft.world.item.context.BlockPlaceContext context) {
            var state=super.getPlacementState(context);
            var props=context.getItemInHand().get(DataComponents.BLOCK_STATE);
            return state==null || props==null ? state : props.apply(state);
        }

        @Override protected boolean placeBlock(net.minecraft.world.item.context.BlockPlaceContext context,BlockState state) {
            // 复制来的叶柄朝向在原版落点检查之后才生效，写入前须按最终朝向确认树干。
            if (state.getBlock() instanceof Frontier && !state.canSurvive(context.getLevel(),context.getClickedPos())) return false;
            return super.placeBlock(context,state);
        }
    }

    @Override public ItemStack getCloneItemStack(BlockState state,HitResult target,LevelReader level,BlockPos pos,Player player) {
        var stack=new ItemStack(this);
        var properties=new HashMap<String,String>();
        var facing=BlockStateProperties.HORIZONTAL_FACING;
        if (state.hasProperty(facing)) properties.put(facing.getName(),state.getValue(facing).getSerializedName());
        if (this instanceof ThawTree) {
            int part=state.getValue(ThawTree.PART);
            properties.put("part",Integer.toString(part));
            stack.set(DataComponents.CUSTOM_MODEL_DATA,new CustomModelData(part+1));
        }
        // 只复制几何状态，含水和发光仍由落点环境决定
        if (!properties.isEmpty()) stack.set(DataComponents.BLOCK_STATE,new BlockItemStateProperties(properties));
        return stack;
    }
}
