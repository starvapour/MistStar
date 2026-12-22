package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;

final class Heartbind extends RotatedPillarBlock {
    static final String RESIN="moonprayer_tree_cured_resin";
    static final net.minecraft.world.level.block.state.properties.BooleanProperty SEEP=
            net.minecraft.world.level.block.state.properties.BooleanProperty.create("seep");
    static final String ID="heartbind_vine",SEGMENT=ID+"_segment";
    static final IntegerProperty BAND=IntegerProperty.create("band",0,5);
    Heartbind(Properties props) {
        super(props.lightLevel(state->state.getValue(SEEP)?3:0));
        registerDefaultState(defaultBlockState().setValue(BAND,0).setValue(SEEP,false));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) {
        super.createBlockStateDefinition(b);
        b.add(BAND,SEEP);
    }
    static boolean covered(BlockState state) {
        return state.hasProperty(BAND) && state.getValue(BAND)>0;
    }
    static BlockState section(int i) {
        return Shore.block(Grove.MOON+"_log").defaultBlockState().setValue(BAND,i);
    }
    static boolean attach(ServerLevel w,BlockPos p) {
        var state=w.getBlockState(p);
        return state.getBlock() instanceof Heartbind && state.getValue(AXIS).isVertical() && !covered(state)
                && w.setBlockAndUpdate(p,state.setValue(BAND,1));
    }
    // 自然缺口和藤是两种独立状态。剪藤只改 BAND，收脂只改 SEEP。
    static void naturalSeep(java.util.Map<BlockPos,BlockState> plan,BlockPos foot) {
        var p=foot.above();
        var s=plan.get(p);
        if (s!=null && s.getBlock() instanceof Heartbind && s.getValue(AXIS).isVertical())
            plan.put(p,s.setValue(SEEP,true));
    }
    static boolean bearsResin(BlockPos foot) {
        return Math.floorMod(net.minecraft.util.Mth.getSeed(foot),6)==0;
    }
    @Override protected InteractionResult useWithoutItem(BlockState state,Level w,BlockPos p,Player player,BlockHitResult hit) {
        if (!state.getValue(SEEP) || !player.getMainHandItem().isEmpty()
                || hit.getDirection()!=net.minecraft.core.Direction.SOUTH) return InteractionResult.PASS;
        if (player.isSpectator() || !player.mayBuild() || !w.mayInteract(player,p)
                || !w.hasChunksAt(p.below(2),p.above()) || w.getBlockState(p)!=state
                || player.getEyePosition().distanceToSqr(hit.getLocation())>25
                || !state.getValue(AXIS).isVertical() || !w.getBlockState(p.below(2)).is(net.minecraft.tags.BlockTags.DIRT))
            return InteractionResult.FAIL;
        for (var q:java.util.List.of(p.below(),p.above())) {
            var part=w.getBlockState(q);
            if (!part.is(this) || !part.getValue(AXIS).isVertical()) return InteractionResult.FAIL;
        }
        if (w instanceof ServerLevel server) {
            if (!server.setBlockAndUpdate(p,state.setValue(SEEP,false))) return InteractionResult.FAIL;
            player.getInventory().placeItemBackInInventory(new ItemStack(Wildlife.get(RESIN)));
            server.playSound(null,p,SoundEvents.AMETHYST_BLOCK_HIT,SoundSource.BLOCKS,.45f,1.35f);
            Wildlife.award(player,"moon_in_the_bark");
        }
        return InteractionResult.sidedSuccess(w.isClientSide);
    }
    @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState state,Level w,BlockPos p,Player player,
                                                         InteractionHand hand,BlockHitResult hit) {
        if (!covered(state) || !stack.is(Items.SHEARS)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (w.getBlockState(p)!=state || !w.mayInteract(player,p) || !player.mayBuild() || player.isSpectator()) return ItemInteractionResult.FAIL;
        if (w instanceof ServerLevel server && server.setBlockAndUpdate(p,state.setValue(BAND,0))) {
            stack.hurtAndBreak(1,player,hand==InteractionHand.MAIN_HAND?EquipmentSlot.MAINHAND:EquipmentSlot.OFFHAND);
            player.getInventory().placeItemBackInInventory(new ItemStack(Wildlife.get(SEGMENT)));
            server.playSound(null,p,SoundEvents.SHEEP_SHEAR,SoundSource.BLOCKS,1,.8f);
            Wildlife.award(player,"spiral_cut");
        }
        return ItemInteractionResult.sidedSuccess(w.isClientSide);
    }

    // 握住藤段一段时间。认主凭证与手中藤段绑定，转手后须重新留下气味。
    static final class Cutting extends Item {
        Cutting() { super(new Item.Properties()); }
        @Override public InteractionResultHolder<ItemStack> use(Level w,Player player,InteractionHand hand) {
            var item=player.getItemInHand(hand);
            if (scented(item,player)) return InteractionResultHolder.pass(item);
            player.startUsingItem(hand);
            return InteractionResultHolder.consume(item);
        }
        @Override public int getUseDuration(ItemStack item,net.minecraft.world.entity.LivingEntity user) { return 100; }
        @Override public UseAnim getUseAnimation(ItemStack stack) { return UseAnim.BRUSH; }
        @Override public ItemStack finishUsingItem(ItemStack item,Level w,net.minecraft.world.entity.LivingEntity user) {
            if (w instanceof ServerLevel && user instanceof Player player) {
                net.minecraft.world.item.component.CustomData.update(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                        item,t->t.putUUID("MiststarScent",user.getUUID()));
                player.displayClientMessage(Component.translatable("message.miststar.heartbind_scent"),true);
            }
            return item;
        }
        static boolean scented(ItemStack stack,Player player) {
            var data=stack.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
            if (data==null) return false;
            var tag=data.copyTag();
            return tag.hasUUID("MiststarScent") && tag.getUUID("MiststarScent").equals(player.getUUID());
        }
    }
}
