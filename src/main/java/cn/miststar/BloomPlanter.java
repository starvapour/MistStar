package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.*;

final class BloomPlanter extends Block {
    static final String ID="cloud_bloom_indigo_planter";
    private static final VoxelShape POT=box(3,0,3,13,6,13);
    private static final VoxelShape SHAPE=Shapes.or(POT,box(4,6,4,12,14.25,12));

    BloomPlanter() { super(Properties.ofFullCopy(Blocks.FLOWER_POT)); }

    @Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context) {
        return SHAPE;
    }

    @Override protected VoxelShape getCollisionShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context) {
        return POT;
    }

    static final class Recipe extends CustomRecipe {
        Recipe(CraftingBookCategory category) { super(category); }

        @Override public boolean canCraftInDimensions(int width,int height) { return width*height>=4; }

        // 同一物品的两种花色必须分别匹配，不能把一叠同色花当成双色
        @Override public boolean matches(CraftingInput grid,Level level) {
            if (grid.ingredientCount()!=4) return false;
            boolean blue=false,red=false,pot=false,soil=false;
            for (int i=0;i<grid.size();i++) {
                var stack=grid.getItem(i);
                if (stack.is(Items.FLOWER_POT)) pot=true;
                else if (stack.is(Shore.block("indigo_mat_soil").asItem())) soil=true;
                else if (stack.is(Shore.block("cloud_bloom_flower").asItem())) {
                    var dye=Shore.Bloom.dye(stack);
                    if (dye==Items.BLUE_DYE) blue=true;
                    if (dye==Items.RED_DYE) red=true;
                }
            }
            return blue && red && pot && soil;
        }

        @Override public ItemStack assemble(CraftingInput grid,HolderLookup.Provider registries) {
            return new ItemStack(Shore.block(ID));
        }

        @Override public RecipeSerializer<?> getSerializer() { return FieldRecipes.PLANTER.get(); }
    }
}
