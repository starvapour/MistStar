package cn.miststar;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.ItemAbility;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static net.minecraft.world.level.block.DoorBlock.*;

final class WingSpanner extends Item {
    static final String ID="wing_spanner";
    static final int PREVIEW=40;
    private static final int HOLD=8;
    private static final ItemAbility TURN=ItemAbility.get("miststar:move_hinge");
    private static final Map<ServerPlayer,Work> active=new WeakHashMap<>();

    static void register(IEventBus bus) {
        Wildlife.item(ID,WingSpanner::new);
        bus.addListener(WingSpanner::payload);
        var events=NeoForge.EVENT_BUS;
        events.addListener(EventPriority.LOWEST,WingSpanner::guard);
        events.addListener(WingSpanner::tick);
        events.addListener((PlayerEvent.PlayerLoggedOutEvent e)->active.remove(e.getEntity()));
        events.addListener((PlayerEvent.PlayerChangedDimensionEvent e)->{
            if(e.getEntity() instanceof ServerPlayer p) clear(p);
        });
    }

    private WingSpanner() { super(new Properties().durability(192)); }

    @Override public boolean isValidRepairItem(ItemStack stack,ItemStack material) {
        return material.is(Wildlife.get(Ironwing.DROP));
    }

    @Override public boolean canPerformAction(ItemStack stack,ItemAbility action) { return action==TURN; }

    @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag) {
        lines.add(Component.translatable("hint.miststar."+ID).withStyle(ChatFormatting.GRAY));
    }

    record Guide(BlockPos foot,int stage) implements CustomPacketPayload {
        static final Type<Guide> TYPE=MiststarPayloads.type(ID);
        @Override public Type<Guide> type() { return TYPE; }
    }

    private static void payload(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(Guide.TYPE,StreamCodec.ofMember(
                (s,b)->{ b.writeBlockPos(s.foot); b.writeByte(s.stage); },
                b->new Guide(b.readBlockPos(),b.readUnsignedByte())),(s,ctx)->WingSpannerView.receive(s));
    }

    private static void clear(ServerPlayer p) {
        if(active.remove(p)!=null) PacketDistributor.sendToPlayer(p,new Guide(BlockPos.ZERO,0));
    }

    private static void message(ServerPlayer p,String key) {
        p.displayClientMessage(Component.translatable("wing_spanner.miststar."+key),true);
    }

    private static boolean wooden(BlockState state) {
        if(!(state.getBlock() instanceof DoorBlock door) || !door.type().canOpenByHand()) return false;
        for(var wood:Timber.ALL) if(state.is(wood.block("door"))) return true;
        return false;
    }

    private static boolean loaded(Level w,BlockPos pos) {
        return w instanceof ServerLevel server ? server.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4)!=null
                : w.hasChunkAt(pos);
    }

    private static boolean loaded(ServerLevel w,AABB area) {
        for(int x=Mth.floor(area.minX)>>4;x<=(Mth.floor(area.maxX)>>4);x++)
            for(int z=Mth.floor(area.minZ)>>4;z<=(Mth.floor(area.maxZ)>>4);z++)
                if(w.getChunkSource().getChunkNow(x,z)==null) return false;
        return true;
    }

    // 冒险模式可能在调用物品前就返回 PASS。持扳手点门时也不能回落到开门或再用副手。
    private static void guard(PlayerInteractEvent.RightClickBlock e) {
        var p=e.getEntity();
        if(!(p.getMainHandItem().getItem() instanceof WingSpanner) || !loaded(p.level(),e.getPos())
                || !(p.level().getBlockState(e.getPos()).getBlock() instanceof DoorBlock)) return;
        if(e.getHand()!=MAIN_HAND || !p.mayBuild() || e.getUseBlock().isFalse() || e.getUseItem().isFalse()) {
            e.setCanceled(true);
            e.setCancellationResult(InteractionResult.FAIL);
            if(p instanceof ServerPlayer player && e.getHand()==MAIN_HAND) clear(player);
        }
    }

    // 第一次必须松开，持续按住预览不会由客户端的长按连点误触确认。
    private enum Phase { PREVIEWING, READY, TURNING }

    private static final class Work {
        final ItemStack tool;
        final ResourceKey<Level> dimension;
        final BlockPos foot;
        final BlockState lower,upper;
        Phase phase=Phase.PREVIEWING;
        int age,ticks;

        Work(ServerPlayer p,BlockPos pos,BlockState clicked) {
            tool=p.getMainHandItem();
            dimension=p.level().dimension();
            foot=(clicked.getValue(HALF)==DoubleBlockHalf.LOWER?pos:pos.below()).immutable();
            lower=clicked.setValue(HALF,DoubleBlockHalf.LOWER);
            upper=clicked.setValue(HALF,DoubleBlockHalf.UPPER);
        }

        BlockHitResult check(ServerPlayer p) {
            var w=p.serverLevel();
            var top=foot.above();
            if(age>=PREVIEW || !p.isAlive() || p.isSpectator() || !p.mayBuild() || w.dimension()!=dimension
                    || p.getMainHandItem()!=tool || tool.isEmpty() || p.getCooldowns().isOnCooldown(tool.getItem())
                    || !p.canInteractWithBlock(foot,0) || !p.canInteractWithBlock(top,0)
                    || w.isOutsideBuildHeight(foot) || w.isOutsideBuildHeight(top)) return null;
            var eye=p.getEyePosition();
            var end=eye.add(p.getLookAngle().scale(Math.min(p.blockInteractionRange(),eye.distanceTo(foot.getCenter())+2)));
            // 固体邻块还能从下一格传导信号。先检查射线和两圈邻格，再读门和电路。
            var area=new AABB(eye,end).minmax(new AABB(foot)).inflate(2);
            if(!loaded(w,area) || w.getBlockState(foot)!=lower || w.getBlockState(top)!=upper || !lower.canSurvive(w,foot)
                    || lower.getValue(OPEN) || lower.getValue(POWERED) || w.hasNeighborSignal(foot) || w.hasNeighborSignal(top)
                    || !w.mayInteract(p,foot) || !w.mayInteract(p,top)) return null;
            var hit=w.clip(new ClipContext(eye,end,ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,p));
            if(hit.getType()!=HitResult.Type.BLOCK || !hit.getBlockPos().equals(foot) && !hit.getBlockPos().equals(top)
                    || !p.mayUseItemAt(foot,hit.getDirection(),tool) || !p.mayUseItemAt(top,hit.getDirection(),tool)) return null;
            return hit;
        }

        boolean allowed(ServerPlayer p,BlockHitResult hit,boolean simulate) {
            return allowHalf(p,hit,foot,lower,simulate) && allowHalf(p,hit,foot.above(),upper,simulate)
                    && check(p)!=null;
        }

        private boolean allowHalf(ServerPlayer p,BlockHitResult hit,BlockPos pos,BlockState state,boolean simulate) {
            var point=hit.getLocation().add(0,pos.getY()-hit.getBlockPos().getY(),0);
            var ctx=new UseOnContext(p,MAIN_HAND,new BlockHitResult(point,hit.getDirection(),pos,hit.isInside()));
            var event=new BlockEvent.BlockToolModificationEvent(state,ctx,TURN,simulate);
            var after=state.cycle(HINGE);
            event.setFinalState(after);
            return !NeoForge.EVENT_BUS.post(event).isCanceled() && event.getFinalState()==after;
        }

        boolean apply(ServerPlayer p) {
            var hit=check(p);
            if(hit==null || !allowed(p,hit,false)) return false;
            var w=p.serverLevel();
            var top=foot.above();
            var next=lower.cycle(HINGE);
            var other=upper.cycle(HINGE);
            // 下半的竖向 updateShape 同步上半。邻居有权响应变化，不用原状态覆盖外部编辑。
            if(!w.setBlock(foot,next,Block.UPDATE_ALL)) return false;
            var low=w.getBlockState(foot);
            var high=w.getBlockState(top);
            if(low==next && high==other) return true;
            int flags=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE;
            if(low==next && high==upper) w.setBlock(foot,lower,flags);
            if(high==other && low==lower) w.setBlock(top,upper,flags);
            return false;
        }
    }

    @Override public InteractionResult onItemUseFirst(ItemStack stack,UseOnContext ctx) {
        var user=ctx.getPlayer();
        var w=ctx.getLevel();
        var pos=ctx.getClickedPos();
        if(user==null || ctx.getHand()!=MAIN_HAND || user.getMainHandItem()!=stack) return InteractionResult.PASS;
        if(!loaded(w,pos)) return InteractionResult.FAIL;
        var state=w.getBlockState(pos);
        if(!(state.getBlock() instanceof DoorBlock)) return InteractionResult.PASS;
        if(user.isUsingItem() || user.getCooldowns().isOnCooldown(this)) return InteractionResult.FAIL;
        String issue=!wooden(state)?"wood":state.getValue(OPEN) || state.getValue(POWERED)?"closed":null;
        if(issue!=null) {
            if(user instanceof ServerPlayer p) {
                clear(p);
                message(p,issue);
            }
            return InteractionResult.FAIL;
        }
        if(user instanceof ServerPlayer p) {
            var a=new Work(p,pos,state);
            var hit=a.check(p);
            if(hit==null || !a.allowed(p,hit,true)) {
                clear(p);
                message(p,"blocked");
                return InteractionResult.FAIL;
            }
            var prev=active.get(p);
            if(prev!=null && prev.phase==Phase.READY && prev.foot.equals(a.foot) && prev.check(p)!=null) {
                prev.phase=Phase.TURNING;
            } else {
                active.put(p,a);
                int stage=a.lower.getValue(HINGE)==DoorHingeSide.RIGHT?1:2;
                PacketDistributor.sendToPlayer(p,new Guide(a.foot,stage));
                message(p,stage==1?"left":"right");
            }
        }
        user.startUsingItem(MAIN_HAND);
        if(user instanceof ServerPlayer p && !p.isUsingItem()) clear(p);
        return InteractionResult.SUCCESS_NO_ITEM_USED;
    }

    @Override public int getUseDuration(ItemStack stack,LivingEntity user) {
        if(user instanceof ServerPlayer p) {
            var a=active.get(p);
            if(a!=null && a.phase==Phase.TURNING) return HOLD;
        }
        return PREVIEW;
    }

    @Override public void releaseUsing(ItemStack stack,Level level,LivingEntity user,int remaining) {
        if(user instanceof ServerPlayer p) {
            var a=active.get(p);
            if(a!=null && a.phase==Phase.PREVIEWING && a.tool==stack) a.phase=Phase.READY;
        }
    }

    @Override public void onStopUsing(ItemStack stack,LivingEntity user,int remaining) {
        if(user instanceof ServerPlayer p) {
            var a=active.get(p);
            if(a!=null && a.phase!=Phase.READY) clear(p);
        }
    }

    private static void tick(PlayerTickEvent.Post e) {
        if(!(e.getEntity() instanceof ServerPlayer p)) return;
        var a=active.get(p);
        if(a==null) return;
        if(++a.age>=PREVIEW || (a.phase==Phase.READY ? p.isUsingItem() || a.check(p)==null : p.getUseItem()!=a.tool)) {
            clear(p);
            if(p.getUseItem()==a.tool) p.stopUsingItem();
        }
    }

    @Override public void onUseTick(Level level,LivingEntity user,ItemStack stack,int remaining) {
        if(!(user instanceof ServerPlayer p)) return;
        var a=active.get(p);
        if(a==null || a.tool!=stack || a.check(p)==null || a.phase==Phase.READY
                || a.phase==Phase.TURNING && a.ticks++!=HOLD-remaining) p.stopUsingItem();
    }

    @Override public ItemStack finishUsingItem(ItemStack stack,Level level,LivingEntity user) {
        if(!(user instanceof ServerPlayer p)) return stack;
        var a=active.get(p);
        clear(p);
        if(a==null || a.tool!=stack || a.phase!=Phase.TURNING || a.ticks!=HOLD) return stack;
        if(!a.apply(p)) {
            message(p,"blocked");
            return stack;
        }
        p.getCooldowns().addCooldown(this,10);
        p.awardStat(Stats.ITEM_USED.get(this));
        stack.hurtAndBreak(1,p,EquipmentSlot.MAINHAND);
        level.playSound(null,a.foot,SoundEvents.CHAIN_PLACE,SoundSource.BLOCKS,.55f,1.3f);
        message(p,"changed");
        Wildlife.award(p,ID);
        return stack;
    }
}
