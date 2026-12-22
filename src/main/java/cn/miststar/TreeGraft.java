package cn.miststar;

import java.util.*;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.gameevent.GameEvent;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.*;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar")
public final class TreeGraft {
    private static final int LIMIT=6;
    private static final String KEY="miststar:placed_trunks";
    private static final Map<LevelChunk,IntOpenHashSet> BUILT=Collections.synchronizedMap(new WeakHashMap<>());

    // 只收录有对应活叶的岚星原木，排除木板、加工木和无叶的特殊结构
    private static final class Hosts {
        static final Map<Block,Set<Block>> CROWNS=new HashMap<>();
        static {
            CROWNS.put(Miststar.STRIPE_LOG.get(),Set.of(Miststar.STRIPE_LEAVES.get()));
            CROWNS.put(Shore.block(DreamPollen.LOG),Set.of(Shore.block(DreamPollen.WHITE),Shore.block(DreamPollen.GOLD)));
            for (var wood:Timber.ALL) {
                if (wood.name.equals(Grove.ELDER)) continue;
                var leaves=Shore.parts.get(wood.name+"_leaves");
                if (leaves!=null && leaves.get() instanceof LeavesBlock) CROWNS.put(wood.log.get(),Set.of(leaves.get()));
            }
        }
    }

    // 每个有人工原木的区块只存一组局部坐标，异步读盘不查世界也不持有区块强引用
    private static int local(BlockPos p) { return p.getY()<<8 | (p.getZ()&15)<<4 | p.getX()&15; }
    @SubscribeEvent public static void load(ChunkDataEvent.Load event) {
        if (event.getChunk() instanceof LevelChunk chunk && event.getData().contains(KEY))
            BUILT.put(chunk,new IntOpenHashSet(event.getData().getIntArray(KEY)));
    }
    @SubscribeEvent public static void save(ChunkDataEvent.Save event) {
        if (!(event.getChunk() instanceof LevelChunk chunk)) return;
        var marks=BUILT.get(chunk);
        if (marks==null) return;
        var it=marks.iterator();
        while (it.hasNext()) {
            int i=it.nextInt();
            var p=chunk.getPos().getBlockAt(i&15,i>>8,(i>>4)&15);
            if (!Hosts.CROWNS.containsKey(chunk.getBlockState(p).getBlock())) it.remove();
        }
        if (marks.isEmpty()) BUILT.remove(chunk);
        else event.getData().putIntArray(KEY,marks.toIntArray());
    }
    private static boolean built(ServerLevel w,BlockPos p) {
        var marks=BUILT.get(w.getChunkAt(p));
        return marks!=null && marks.contains(local(p));
    }
    private static void mark(ServerLevel w,BlockPos p) {
        if (w.hasChunkAt(p)) BUILT.computeIfAbsent(w.getChunkAt(p),k->new IntOpenHashSet()).add(local(p));
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void place(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getLevel() instanceof ServerLevel w) || !(event.getEntity() instanceof Player player)
                || event instanceof BlockEvent.EntityMultiPlaceEvent) return;
        var block=event.getPlacedBlock().getBlock();
        if (Hosts.CROWNS.containsKey(block) && player.isHolding(block.asItem())) mark(w,event.getPos());
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void remove(BlockEvent.BreakEvent event) {
        if (event.getLevel() instanceof ServerLevel w && Hosts.CROWNS.containsKey(event.getState().getBlock())) {
            var marks=BUILT.get(w.getChunkAt(event.getPos()));
            if (marks!=null) marks.remove(local(event.getPos()));
        }
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void piston(PistonEvent.Pre event) {
        if (!(event.getLevel() instanceof ServerLevel w)
                || !event.getPistonMoveType().isExtend && !event.getState().is(Blocks.STICKY_PISTON)) return;
        var plan=event.getStructureHelper();
        if (plan!=null && plan.resolve()) for (var p:plan.getToPush())
            if (Hosts.CROWNS.containsKey(w.getBlockState(p).getBlock())) mark(w,p.relative(plan.getPushDirection()));
    }

    private static boolean loaded(ServerLevel w,BlockPos p) {
        return !w.isOutsideBuildHeight(p) && w.getWorldBorder().isWithinBounds(p) && w.hasChunkAt(p);
    }
    private static boolean upright(BlockState state,Block log) {
        return state.is(log) && state.getOptionalValue(RotatedPillarBlock.AXIS).orElse(null)==Direction.Axis.Y
                && !state.hasBlockEntity() && !Heartbind.covered(state);
    }
    private static boolean crown(ServerLevel w,BlockPos p,Set<Block> leaves) {
        if (!loaded(w,p)) return false;
        var s=w.getBlockState(p);
        return leaves.contains(s.getBlock()) && !s.getValue(LeavesBlock.PERSISTENT);
    }
    private static boolean living(ServerLevel w,BlockPos base,Block log) {
        var leaves=Hosts.CROWNS.get(log);
        if (leaves==null || !loaded(w,base.below()) || !w.getBlockState(base.below()).is(BlockTags.DIRT)) return false;
        // 树冠可能高于接种范围，纹叶树的高冠还会在顶部分叉
        for (int y=0;y<32;y++) {
            var p=base.above(y);
            if (!loaded(w,p) || !upright(w.getBlockState(p),log)) return false;
            if (y==0) continue;
            if (crown(w,p.above(),leaves)) return true;
            for (var side:Direction.Plane.HORIZONTAL) {
                var branch=p.relative(side);
                if (crown(w,branch,leaves)) return true;
                if (loaded(w,branch) && w.getBlockState(branch).is(log) && !built(w,branch)
                        && upright(w.getBlockState(branch.above()),log) && crown(w,branch.above(2),leaves)) return true;
            }
        }
        return false;
    }
    private static boolean clear(ServerLevel w,BlockPos p,Block log) {
        if (built(w,p)) return false;
        for (var side:Direction.Plane.HORIZONTAL) {
            var q=p.relative(side);
            if (!loaded(w,q)) return false;
            var s=w.getBlockState(q);
            if (s.hasBlockEntity()) return false;
            if (s.isAir() || s.is(BlockTags.DIRT) || s.is(BlockTags.FLOWERS) || s.is(Blocks.SHORT_GRASS)
                    || s.is(Blocks.TALL_GRASS) || s.is(Blocks.SNOW) || s.is(Blocks.VINE)) continue;
            if (s.is(BlockTags.LEAVES) && !s.getOptionalValue(LeavesBlock.PERSISTENT).orElse(true)) continue;
            if (!s.is(log) || built(w,q)) return false;
        }
        return true;
    }

    private static void graft(ServerLevel w,Player player,BlockPos base,Direction face,ItemStack held,boolean thread) {
        var log=w.getBlockState(base).getBlock();
        if (!living(w,base,log)) {
            player.displayClientMessage(Component.translatable("message.miststar.graft.need_tree"),true);
            return;
        }
        var host=Shore.block(thread?GlassThread.LOG:Hostwood.LOG).defaultBlockState();
        int count=0;
        // 逐格重新验证，保护事件拒绝时仅撤回当前格，绝不跨越断点
        for (;count<LIMIT;count++) {
            var p=base.above(count);
            if (!loaded(w,p) || !upright(w.getBlockState(p),log) || !clear(w,p,log)
                    || !w.mayInteract(player,p) || !player.mayUseItemAt(p,face,held)) break;
            var before=BlockSnapshot.create(w.dimension(),w,p);
            var next=thread?host.setValue(GlassThread.GRAIN,(count&1)!=0):host;
            if (!w.setBlock(p,next,Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE)) break;
            if (EventHooks.onBlockPlace(player,before,face)) {
                before.restore(Block.UPDATE_CLIENTS);
                break;
            }
            w.sendParticles(thread?ParticleTypes.WHITE_ASH:ParticleTypes.HAPPY_VILLAGER,
                    p.getX()+.5,p.getY()+.5,p.getZ()+.5,10,.48,.4,.48,.015);
        }
        if (count==0) {
            player.displayClientMessage(Component.translatable("message.miststar.graft.protected"),true);
            return;
        }
        held.consume(1,player);
        w.playSound(null,base,SoundEvents.BONE_MEAL_USE,SoundSource.BLOCKS,.9f,thread?1.25f:.85f);
        w.gameEvent(player,GameEvent.BLOCK_CHANGE,base);
        player.displayClientMessage(Component.translatable("message.miststar.graft.done",count),true);
        Wildlife.award(player,"graft_trunk");
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void use(PlayerInteractEvent.RightClickBlock event) {
        var player=event.getEntity();
        if (!player.isShiftKeyDown() || player.isSpectator() || !player.mayBuild()
                || event.getUseItem()==TriState.FALSE || event.getUseBlock()==TriState.FALSE) return;
        var stack=event.getItemStack();
        boolean thread=stack.is(Wildlife.get(GlassThread.SAMPLE));
        if (!thread && !stack.is(Wildlife.get(Hostwood.SAMPLE))) return;
        var level=event.getLevel();
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
        if (level instanceof ServerLevel w && loaded(w,event.getPos()))
            graft(w,player,event.getPos(),event.getHitVec().getDirection(),stack,thread);
    }
}
