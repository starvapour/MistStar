package cn.miststar;

import java.util.function.Supplier;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.material.MapColor;

final class DecorativeBricks {
    private DecorativeBricks() {}

    static void register() {
        // 透明砖沿用玻璃的透光和接面行为，砌块均无重力或融化逻辑
        brick("ice_bricks",()->new TransparentBlock(Properties.ofFullCopy(Blocks.GLASS)
                .mapColor(MapColor.ICE).strength(.8f).friction(.98f)) {});
        brick("glass_bricks",()->new TransparentBlock(Properties.ofFullCopy(Blocks.GLASS).strength(.8f)) {});
        brick("sand_bricks",()->new Block(Properties.ofFullCopy(Blocks.SAND).strength(.8f)));
        brick("red_sand_bricks",()->new Block(Properties.ofFullCopy(Blocks.RED_SAND).strength(.8f)));
        brick("soul_bricks",()->new Block(Properties.ofFullCopy(Blocks.SOUL_SAND).strength(.8f).speedFactor(1)));
        brick("snow_bricks",()->new Block(Properties.ofFullCopy(Blocks.SNOW_BLOCK).strength(.8f)));
    }

    private static void brick(String id,Supplier<Block> create) {
        var block=Miststar.BLOCKS.register(id,create);
        Wildlife.item(id,()->new BlockItem(block.get(),new Item.Properties()));
    }
}
