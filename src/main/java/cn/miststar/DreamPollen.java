package cn.miststar;

import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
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

final class DreamPollen extends LeavesBlock implements HarvestTempo.Growth {
    static final String ID="dream_pollen_tree", LOG=ID+"_log", SEED=ID+"_sapling",
            WHITE=ID+"_white_leaves", GOLD=ID+"_gold_leaves", POLLEN=ID+"_pollen";
    static final BooleanProperty READY=BooleanProperty.create("ready");
    private static final TreeForms FORMS=new TreeForms(ID,"landing","twins","plume");

    // 两种树冠上的风旗附着点，仅供图鉴取景，树体与花粉状态不变
    static BlockPos streamer(int form) {
        return switch(form) {
            case 0 -> new BlockPos(-2,8,1);
            case 1 -> new BlockPos(3,9,1);
            default -> throw new IllegalArgumentException("No streamer for form "+form);
        };
    }

    static void register() {
        Miststar.FEATURES.register(ID,()->new Shore(ID));
        for (var key:new String[]{WHITE,GOLD}) Shore.parts.put(key,Miststar.BLOCKS.register(key,DreamPollen::new));
        Wildlife.item(POLLEN,()->new Item(new Item.Properties()) {
            @Override public InteractionResultHolder<ItemStack> use(Level world,Player player,InteractionHand hand) {
                var stack=player.getItemInHand(hand);
                if (!player.hasEffect(MobEffects.BLINDNESS) && !player.hasEffect(MobEffects.CONFUSION)
                        && !player.hasEffect(MobEffects.MOVEMENT_SLOWDOWN)) return InteractionResultHolder.pass(stack);
                if (world instanceof ServerLevel server) {
                    boolean relieved=player.removeEffect(MobEffects.BLINDNESS);
                    relieved|=player.removeEffect(MobEffects.CONFUSION);
                    relieved|=player.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
                    if (!relieved) return InteractionResultHolder.fail(stack);
                    stack.consume(1,player);
                    server.playSound(null,player.blockPosition(),SoundEvents.AMETHYST_BLOCK_CHIME,SoundSource.PLAYERS,.44f,1.35f);
                    server.sendParticles(ParticleTypes.WAX_OFF,player.getX(),player.getEyeY(),player.getZ(),7,.24,.16,.24,.01);
                }
                return InteractionResultHolder.sidedSuccess(stack,world.isClientSide);
            }
        });
    }
    static void structure(BlockPos p,int form,int turns,BiConsumer<BlockPos,BlockState> put) {
        FORMS.place(p,form,turns,put);
    }
    static boolean sand(BlockState s) { return s.is(BlockTags.SAND); }

    private DreamPollen() {
        super(Properties.ofFullCopy(Blocks.OAK_LEAVES));
        registerDefaultState(defaultBlockState().setValue(READY,true));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(READY);
    }
    private static boolean flowering(BlockState s) {
        return !s.getValue(PERSISTENT) && s.getValue(DISTANCE)<7 && !s.getValue(WATERLOGGED);
    }
    @Override protected void randomTick(BlockState s,ServerLevel w,BlockPos p,RandomSource r) {
        if (super.isRandomlyTicking(s)) super.randomTick(s,w,p,r);
    }
    @Override public boolean growBack(ServerLevel w,BlockPos p,BlockState s,int stage) {
        if (!flowering(s) || w.getMaxLocalRawBrightness(p.above())<9) return false;
        if (stage==2) w.setBlock(p,s.setValue(READY,true),UPDATE_CLIENTS);
        return true;
    }
    @Override public void animateTick(BlockState s,Level w,BlockPos p,RandomSource r) {
        super.animateTick(s,w,p,r);
        if (r.nextInt(12)==0 && s.getValue(READY) && flowering(s) && w.isEmptyBlock(p.below()))
            w.addParticle(ParticleTypes.FALLING_NECTAR,p.getX()+r.nextDouble(),p.getY()-.04,p.getZ()+r.nextDouble(),0,0,0);
    }
    @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState s,Level w,BlockPos p,Player player,
                                                         InteractionHand hand,BlockHitResult hit) {
        if (!stack.is(Items.BRUSH) || !flowering(s))
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (!s.getValue(READY)) {
            HarvestTempo.waiting(w,p,this,player,"message.miststar.harvest.plant.pollen");
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!player.mayBuild() || !w.mayInteract(player,p) || player.isSpectator()) return ItemInteractionResult.FAIL;
        if (w instanceof ServerLevel server && server.getBlockState(p)==s && server.setBlock(p,s.setValue(READY,false),UPDATE_CLIENTS)) {
            HarvestTempo.start(server,p,HarvestTempo.Cycle.SOFT);
            stack.hurtAndBreak(1,player,hand==InteractionHand.MAIN_HAND?EquipmentSlot.MAINHAND:EquipmentSlot.OFFHAND);
            player.getInventory().placeItemBackInInventory(new ItemStack(Wildlife.get(POLLEN)));
            server.playSound(null,p,SoundEvents.GRASS_HIT,SoundSource.BLOCKS,.5f,1.25f);
            server.sendParticles(ParticleTypes.WAX_OFF,hit.getLocation().x,hit.getLocation().y,hit.getLocation().z,6,.14,.15,.14,.018);
            Wildlife.award(player,"island_dream");
        }
        return ItemInteractionResult.sidedSuccess(w.isClientSide);
    }
}
