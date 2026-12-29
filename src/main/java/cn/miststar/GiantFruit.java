package cn.miststar;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.IEventBus;

final class GiantFruit extends BlockItem {
    static void register(IEventBus bus) {
        RollingFruit.register();
        register(NativeCrops.GIANT);
        register(NativeCrops.GIANT_VINE);
        register(NativeCrops.GIANT_CRACKLE);
        register(NativeCrops.GIANT_GOURD);
    }

    private static void register(String id) {
        var block=Miststar.BLOCKS.register(id,()->new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.MELON)
                .noOcclusion().strength(.5f)));
        Shore.parts.put(id,block);
        Wildlife.item(id,()->new GiantFruit(block.get()));
    }

    private GiantFruit(Block block) { super(block,new Properties()); }

    @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand) {
        var stack=player.getItemInHand(hand);
        // 对准方块时只走原版摆放逻辑，摆放失败也不把手里的果子丢出去
        if (player.pick(player.blockInteractionRange(),1,false).getType()!=HitResult.Type.MISS || player.isSpectator())
            return InteractionResultHolder.pass(stack);
        if (!level.isClientSide && !RollingFruit.launch(player,stack)) return InteractionResultHolder.fail(stack);
        level.playSound(player,player.getX(),player.getY(),player.getZ(),SoundEvents.SNOWBALL_THROW,
                SoundSource.PLAYERS,.6f,.65f);
        stack.consume(1,player);
        return InteractionResultHolder.sidedSuccess(stack,level.isClientSide);
    }
}
