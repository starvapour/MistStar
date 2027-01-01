package cn.miststar;

import java.util.function.BiConsumer;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;

final class Needlewood extends RotatedPillarBlock {
    static final String ID="needlewood_tree", LOG=ID+"_log", LEAVES=ID+"_leaves",
            SEED=ID+"_sapling", NEEDLE=ID+"_needle";
    static final BooleanProperty THORNY=BooleanProperty.create("thorny");
    private static final TreeForms FORMS=new TreeForms(ID,"dome","shelf","lean");
    private static final VoxelShape TRUNK=box(.5,0,.5,15.5,16,15.5);

    Needlewood() {
        super(Properties.ofFullCopy(Blocks.OAK_LOG));
        registerDefaultState(defaultBlockState().setValue(THORNY,true));
    }

    static void register() {
        Miststar.FEATURES.register(ID,()->new Shore(ID));
        Wildlife.item(NEEDLE,Needle::new);
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) {
        super.createBlockStateDefinition(b);
        b.add(THORNY);
    }

    static boolean host(BlockState s) {
        return s.getBlock() instanceof Needlewood && s.getValue(AXIS)==Direction.Axis.Y && s.getValue(THORNY);
    }

    static void structure(BlockPos p,int form,int turns,BiConsumer<BlockPos,BlockState> put) {
        FORMS.place(p,form,turns,put);
    }

    static boolean wild(WorldGenLevel w,BlockPos p,RandomSource random) {
        if (!Grove.grow(w,p,ID,random.nextInt(3))) return false;
        // Only the base of a naturally grown tree may seed one colony, once the chunk actually ticks.
        if (random.nextInt(3)==0) w.scheduleTick(p.above(),Shore.block(LOG),20+random.nextInt(90));
        return true;
    }

    @Override protected void tick(BlockState s,ServerLevel w,BlockPos p,RandomSource random) {
        if (host(s)) NeedleParasite.colonize(w,p);
    }

    // A narrow contact strip along the trunk allows local contact callbacks without a global movement listener.
    @Override protected VoxelShape getCollisionShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext ctx) {
        return host(s)?TRUNK:Shapes.block();
    }

    @Override protected VoxelShape getBlockSupportShape(BlockState s,BlockGetter w,BlockPos p) {
        return Shapes.block();
    }

    @Override public PathType getBlockPathType(BlockState state,BlockGetter level,BlockPos pos,Mob mob) {
        return host(state)?PathType.DAMAGE_OTHER:super.getBlockPathType(state,level,pos,mob);
    }

    @Override protected void entityInside(BlockState s,Level w,BlockPos p,Entity e) {
        if (!w.isClientSide && host(s) && e instanceof LivingEntity && !(e instanceof NeedleParasite)
                && !e.isShiftKeyDown() && e.invulnerableTime==0) {
            boolean hit=e.hurt(MistDamage.NEEDLEWOOD_SPINES.source(w),e.isSprinting()?3:1);
            if (hit && e instanceof LanxingNpc npc) npc.defense.backAway(p);
        }
    }

    @Override protected InteractionResult useWithoutItem(BlockState s,Level w,BlockPos p,Player player,BlockHitResult hit) {
        if (!s.getValue(THORNY) || !player.isShiftKeyDown() || !player.getMainHandItem().isEmpty()
                || !player.mayBuild() || !w.mayInteract(player,p)) return InteractionResult.PASS;
        if (!w.isClientSide && w.setBlockAndUpdate(p,s.setValue(THORNY,false))) {
            player.getInventory().placeItemBackInInventory(new ItemStack(Wildlife.get(NEEDLE)));
            w.playSound(null,p,SoundEvents.SWEET_BERRY_BUSH_PICK_BERRIES,SoundSource.BLOCKS,.7f,.8f);
        }
        return InteractionResult.sidedSuccess(w.isClientSide);
    }

    private static final class Needle extends Item {
        Needle() { super(new Item.Properties()); }

        @Override public InteractionResultHolder<ItemStack> use(Level w,Player player,InteractionHand hand) {
            var held=player.getItemInHand(hand);
            var leather=player.getOffhandItem();
            if (hand!=InteractionHand.MAIN_HAND || !leather.isDamaged()
                    || !(leather.getItem() instanceof ArmorItem armor) || !(armor.getMaterial().equals(ArmorMaterials.LEATHER) || leather.is(Wildlife.get(CrystalGear.COAT))))
                return InteractionResultHolder.pass(held);
            var inventory=player.getInventory();
            int slot=inventory.findSlotMatchingItem(new ItemStack(Items.STRING));
            if (slot<0) return InteractionResultHolder.pass(held);
            if (!w.isClientSide) {
                leather.setDamageValue(Math.max(0,leather.getDamageValue()-48));
                inventory.getItem(slot).consume(1,player);
                held.consume(1,player);
                w.playSound(null,player.blockPosition(),SoundEvents.ARMOR_EQUIP_LEATHER.value(),SoundSource.PLAYERS,1,.9f);
                Wildlife.award(player,"forest_tailor");
            }
            return InteractionResultHolder.sidedSuccess(held,w.isClientSide);
        }
    }
}
