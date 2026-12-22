package cn.miststar;

import java.util.function.BiConsumer;
import net.minecraft.core.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.*;
import net.minecraft.world.*;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;

final class Ghostface extends RotatedPillarBlock {
    static final String ID="ghostface_tree_living", LOG=ID+"_log", LEAVES=ID+"_leaves", SEED=ID+"_sapling";
    static final String BOARD=ID+"_planks", SAP=ID+"_sap", ROOT=ID+"_root", BARK="ghostface_tree_bark";
    static final BooleanProperty ROOTED=BooleanProperty.create("rooted"), FRESH=BooleanProperty.create("fresh");
    static final ResourceLocation HOME=ResourceLocation.parse("miststar:gulong_rainforest");
    private static final TreeForms FORMS=new TreeForms(ID,"spire","arch","lee");

    static void register() {
        Shore.parts.put(LOG,Miststar.BLOCKS.register(LOG,Ghostface::new));
        Shore.parts.put(LEAVES,Miststar.BLOCKS.register(LEAVES,()->new LeavesBlock(Properties.ofFullCopy(Blocks.OAK_LEAVES))));
        Shore.parts.put(BOARD,Miststar.BLOCKS.register(BOARD,()->new Block(Properties.ofFullCopy(Blocks.OAK_PLANKS))));
        Wildlife.item(SAP,Sap::new);
        Wildlife.item(ROOT,()->new Item(new Item.Properties()));
        Wildlife.item(BARK,()->new Item(new Item.Properties()));
        Miststar.FEATURES.register(ID,()->new Shore(ID));
    }

    Ghostface() {
        super(Properties.ofFullCopy(Blocks.OAK_LOG));
        registerDefaultState(defaultBlockState().setValue(ROOTED,false).setValue(FRESH,false));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) {
        super.createBlockStateDefinition(b);
        b.add(ROOTED,FRESH);
    }

    static void structure(BlockPos base,int form,int turns,BiConsumer<BlockPos,BlockState> put) {
        var upper=base.above();
        FORMS.place(base,form,turns,(p,s)->{
            if (p.equals(base)) s=s.setValue(ROOTED,true).setValue(FRESH,true);
            else if (p.equals(upper)) s=s.setValue(FRESH,true);
            put.accept(p,s);
        });
    }

    static boolean wild(WorldGenLevel w,BlockPos p) {
        return w.getBiome(p).is(HOME) && w.isEmptyBlock(p) && Grove.grow(w,p,ID,w.getRandom().nextInt(3));
    }

    @Override protected ItemInteractionResult useItemOn(ItemStack held,BlockState s,Level w,BlockPos p,Player player,
                                                       InteractionHand hand,BlockHitResult hit) {
        boolean lower=s.getValue(ROOTED);
        if (!s.getValue(FRESH) || !held.is(lower?Items.SHEARS:Items.BRUSH))
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (player.isSpectator() || !player.mayBuild() || !w.mayInteract(player,p)) return ItemInteractionResult.FAIL;
        if (!w.isClientSide && w.setBlock(p,s.setValue(FRESH,false),UPDATE_CLIENTS)) {
            held.hurtAndBreak(1,player,hand==InteractionHand.MAIN_HAND?EquipmentSlot.MAINHAND:EquipmentSlot.OFFHAND);
            player.getInventory().placeItemBackInInventory(new ItemStack(Wildlife.get(lower?BARK:SAP)));
            w.playSound(null,p,lower?SoundEvents.SHEEP_SHEAR:SoundEvents.WOOD_HIT,SoundSource.BLOCKS,.7f,1f);
        }
        return ItemInteractionResult.sidedSuccess(w.isClientSide);
    }

    private static final class Sap extends Item {
        Sap() { super(new Item.Properties()); }
        @Override public InteractionResultHolder<ItemStack> use(Level w,Player player,InteractionHand hand) {
            var sap=player.getItemInHand(hand);
            var herb=player.getOffhandItem();
            if (hand!=InteractionHand.MAIN_HAND || player.isSpectator()) return InteractionResultHolder.pass(sap);
            var effect=herb.is(Wildlife.get(BARK))?MobEffects.POISON:herb.is(Wildlife.get(ROOT))?MobEffects.WEAKNESS:null;
            if (effect==null || !player.hasEffect(effect)) return InteractionResultHolder.pass(sap);
            if (player instanceof ServerPlayer server && server.removeEffect(effect)) {
                sap.consume(1,server);
                herb.consume(1,server);
                Wildlife.award(server,"ghostface_remedy");
            }
            return InteractionResultHolder.sidedSuccess(sap,w.isClientSide);
        }
    }
}
