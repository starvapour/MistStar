package cn.miststar;

import net.neoforged.neoforge.common.util.TriState;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar")
final class Forgewire extends Ironbark {
    static final String ID="forgewire_vine",SEGMENT=ID+"_segment";
    static final IntegerProperty WRAP=IntegerProperty.create("wrap",0,3);
    static final BooleanProperty HOT=BooleanProperty.create("hot");
    // 首节记录下一节的位置，零为停长，一为等待旧的熄火刻
    static final IntegerProperty NEXT=IntegerProperty.create("next",0,3);
    static final int GROWTH=12*HarvestTempo.MINUTE;
    static final VoxelShape CORE=box(5,0,5,11,16,11);

    Forgewire() {
        super("trunk");
        registerDefaultState(defaultBlockState().setValue(WRAP,0).setValue(HOT,false).setValue(NEXT,0));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) {
        super.createBlockStateDefinition(b);
        b.add(WRAP,HOT,NEXT);
    }

    static boolean covered(BlockState state) {
        return state!=null && state.hasProperty(WRAP) && state.getValue(WRAP)>0;
    }

    static int remaining(ServerLevel w,BlockPos p,BlockState state) {
        if (!covered(state)) return 0;
        var root=p.below(state.getValue(WRAP)-1);
        var s=w.getBlockState(root);
        if (!s.is(state.getBlock()) || s.getValue(NEXT)==0) return 0;
        int left=HarvestTempo.scheduled(w,root,s.getBlock());
        return left>0?left+(3-s.getValue(NEXT))*GROWTH:0;
    }

    // 三段共用宿主树干的方块位置，不覆盖分枝或挤占周围空气
    static boolean wrap(Map<BlockPos,BlockState> tree) {
        for (var base:tree.keySet()) {
            if (!tree.get(base).is(Shore.block(Ironbark.ID+"_base"))) continue;
            boolean clear=true;
            for (int i=1;i<=3;i++) {
                var part=tree.get(base.above(i));
                if (part==null || !part.hasProperty(WRAP) || covered(part)) clear=false;
            }
            if (!clear) continue;
            for (int i=1;i<=3;i++) {
                var pos=base.above(i);
                tree.put(pos,tree.get(pos).setValue(WRAP,i));
            }
            return true;
        }
        return false;
    }

    @Override public boolean isLadder(BlockState s,LevelReader w,BlockPos p,LivingEntity e) {
        return covered(s);
    }

    @Override public void animateTick(BlockState s,Level w,BlockPos p,RandomSource r) {
        if (s.getValue(HOT)) w.addParticle(ParticleTypes.SMOKE,p.getX()+.5,p.getY()+.85,p.getZ()+.5,0,.04,0);
    }

    private static boolean host(Level w,BlockPos foot,int height) {
        var base=w.getBlockState(foot);
        if (!(base.getBlock() instanceof Base) || base.getValue(Base.SEAL)!=0
                || !w.getBlockState(foot.below()).is(BlockTags.DIRT)) return false;
        for (int i=1;i<=3;i++) {
            var trunk=w.getBlockState(foot.above(i));
            if (!(trunk.getBlock() instanceof Forgewire) || trunk.getValue(FACE)!=base.getValue(FACE)
                    || trunk.getValue(HOT) || trunk.getValue(WRAP)!=(i<=height?i:0)) return false;
        }
        return true;
    }

    // 潜行时原版会跳过方块交互，在受保护交互判定后处理藤段
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void graft(PlayerInteractEvent.RightClickBlock event) {
        var player=event.getEntity();
        if (!player.isShiftKeyDown() || !event.getItemStack().is(Wildlife.get(SEGMENT))
                || event.getUseBlock()==TriState.FALSE || event.getUseItem()==TriState.FALSE
                || player.isSpectator() || !player.mayBuild()) return;
        var w=event.getLevel();
        var foot=event.getPos();
        if (!w.hasChunkAt(foot)) return;
        for (int i=0;i<3 && w.getBlockState(foot).getBlock() instanceof Forgewire;i++) foot=foot.below();
        if (!host(w,foot,0)) return;
        for (int i=0;i<=3;i++) if (!w.mayInteract(player,foot.above(i))) return;
        if (w instanceof ServerLevel server) {
            var root=foot.above();
            var state=w.getBlockState(root);
            var block=state.getBlock();
            // 刚淬过的树干可能还留着熄火刻，同格同方块的两个计划刻会合并
            boolean cooling=server.getBlockTicks().hasScheduledTick(root,block);
            if (!server.setBlock(root,state.setValue(WRAP,1).setValue(NEXT,cooling?1:2),UPDATE_CLIENTS)) return;
            if (!cooling) server.scheduleTick(root,block,GROWTH);
            event.getItemStack().consume(1,player);
            server.playSound(null,root,SoundEvents.GRASS_PLACE,SoundSource.BLOCKS,.8f,1);
        }
        event.setCancellationResult(InteractionResult.sidedSuccess(w.isClientSide));
        event.setCanceled(true);
    }

    @Override protected void tick(BlockState s,ServerLevel w,BlockPos p,RandomSource r) {
        if (w.getBlockState(p)!=s) return;
        if (s.getValue(HOT)) {
            w.setBlockAndUpdate(p,s.setValue(HOT,false));
            return;
        }
        int next=s.getValue(NEXT);
        if (next==0) return;
        var foot=p.below();
        if (!host(w,foot,Math.max(1,next-1))) {
            w.setBlock(p,s.setValue(NEXT,0),UPDATE_CLIENTS);
            return;
        }
        if (next>1) {
            var target=foot.above(next);
            if (!w.setBlock(target,w.getBlockState(target).setValue(WRAP,next),UPDATE_CLIENTS)) {
                w.setBlock(p,s.setValue(NEXT,0),UPDATE_CLIENTS);
                return;
            }
        }
        w.setBlock(p,s.setValue(NEXT,next==3?0:next+1),UPDATE_CLIENTS);
        if (next<3) w.scheduleTick(p,this,GROWTH);
    }

    @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState s,Level w,BlockPos p,Player player,
                                                         InteractionHand hand,BlockHitResult hit) {
        if (!covered(s) || !stack.is(Items.TORCH) && !stack.is(Items.WATER_BUCKET))
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (!w.mayInteract(player,p) || !player.mayBuild() || player.isSpectator() || w.getBlockState(p)!=s)
            return ItemInteractionResult.FAIL;
        var root=w.getBlockState(p.below(s.getValue(WRAP)-1));
        if (root.is(this) && root.getValue(NEXT)!=0) {
            HarvestAnimal.notice(player,"message.miststar.harvest.plant.wrap");
            return ItemInteractionResult.FAIL;
        }
        boolean heat=stack.is(Items.TORCH);
        if (s.getValue(HOT)==heat) return ItemInteractionResult.FAIL;
        if (w instanceof ServerLevel server) {
            if (heat) {
                if (!server.setBlockAndUpdate(p,s.setValue(HOT,true))) return ItemInteractionResult.FAIL;
                server.scheduleTick(p,this,100);
                server.sendParticles(ParticleTypes.SMOKE,p.getX()+.5,p.getY()+.7,p.getZ()+.5,10,.24,.25,.24,.02);
                server.playSound(null,p,SoundEvents.FIRE_AMBIENT,SoundSource.BLOCKS,.6f,1.2f);
            } else {
                if (!server.setBlockAndUpdate(p,s.setValue(WRAP,0).setValue(HOT,false))) return ItemInteractionResult.FAIL;
                player.setItemInHand(hand,ItemUtils.createFilledResult(stack,player,new ItemStack(Items.BUCKET)));
                player.getInventory().placeItemBackInInventory(new ItemStack(Wildlife.get(SEGMENT)));
                server.playSound(null,p,SoundEvents.FIRE_EXTINGUISH,SoundSource.BLOCKS,.7f,1.3f);
                Wildlife.award(player,"quench_vine");
            }
        }
        return ItemInteractionResult.sidedSuccess(w.isClientSide);
    }
}
