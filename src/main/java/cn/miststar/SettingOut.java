package cn.miststar;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

final class SettingOut extends Item {
    enum Tool {
        LINE("lacquer_line",LacquerBorer.DROP,128),
        COMPASS("bone_compass",OceanSquid.SHATTER_ID+"_bone_fragment",128),
        DIVIDER("spire_divider",SpireTree.CHIP,160);

        final String id,repair;
        final int durability;
        final Map<ServerPlayer,Work> active=new WeakHashMap<>();
        Tool(String id,String repair,int durability) {
            this.id=id;
            this.repair=repair;
            this.durability=durability;
        }
    }

    private static final List<Tool> BUILD_TOOLS=List.of(Tool.COMPASS,Tool.DIVIDER);
    private final Tool tool;

    private SettingOut(Tool tool) {
        super(new Properties().durability(tool.durability));
        this.tool=tool;
    }

    static void register(IEventBus bus) {
        for(var kind:Tool.values()) Wildlife.item(kind.id,()->new SettingOut(kind));
        bus.addListener(SettingOut::payload);
        var events=NeoForge.EVENT_BUS;
        events.addListener(SettingOut::tick);
        events.addListener(EventPriority.LOWEST,SettingOut::placed);
        events.addListener(EventPriority.LOWEST,SettingOut::broken);
        events.addListener((PlayerEvent.PlayerLoggedOutEvent e)->{
            for(var kind:Tool.values()) kind.active.remove(e.getEntity());
        });
        events.addListener((PlayerEvent.PlayerChangedDimensionEvent e)->{
            if(e.getEntity() instanceof ServerPlayer p) for(var kind:Tool.values()) clear(p,kind);
        });
    }

    @Override public boolean isValidRepairItem(ItemStack stack,ItemStack material) {
        return material.is(Wildlife.get(tool.repair));
    }

    @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag) {
        lines.add(Component.translatable("hint.miststar."+tool.id).withStyle(ChatFormatting.GRAY));
    }

    // 只向操作者发送几何参数，服务端与客户端分别由同一规则展开格位
    record Guide(Tool tool,BlockPos first,BlockPos last,Direction face,int size,boolean alternate,int ticks)
            implements CustomPacketPayload {
        static final Type<Guide> TYPE=MiststarPayloads.type("setting_out");
        @Override public Type<Guide> type() { return TYPE; }

        boolean pending() { return tool!=Tool.COMPASS && first.equals(last); }
        boolean canShift() { return tool==Tool.DIVIDER && length()%2==1 && size%2==0; }
        int length() { return first.distManhattan(last); }
        Direction right() {
            if(tool==Tool.DIVIDER) return first.getX()==last.getX()?Direction.SOUTH:Direction.EAST;
            return face.getAxis().isVertical()?Direction.EAST:face.getCounterClockWise();
        }
        Direction up() { return face.getAxis().isVertical()?Direction.NORTH:Direction.UP; }
        int width() { return Math.abs(right().getAxis().choose(last.getX()-first.getX(),0,last.getZ()-first.getZ()))+1; }
        int height() { return length()+2-width(); }
        int frame() { return width()*height()-Math.max(0,width()-2)*Math.max(0,height()-2); }
        BlockPos column(int index) { return first.relative(right(),offset(length(),size,index,alternate)); }

        List<BlockPos> targets() {
            if(pending()) return List.of();
            if(tool==Tool.COMPASS && alternate && size>=4) {
                var plane=first.relative(face);
                return List.of(plane.relative(right(),-size),plane.relative(right(),size),plane.above(size));
            }
            if(tool==Tool.DIVIDER && size==6 && length()%6!=0)
                return List.of(column(1),column(2),column(3),column(4),column(5));
            return List.of();
        }
    }

    private static void payload(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(Guide.TYPE,StreamCodec.ofMember(
                (s,b)->{
                    b.writeEnum(s.tool);
                    b.writeBlockPos(s.first);
                    b.writeBlockPos(s.last);
                    b.writeEnum(s.face);
                    b.writeVarInt(s.size);
                    b.writeBoolean(s.alternate);
                    b.writeVarInt(s.ticks);
                },
                b->new Guide(b.readEnum(Tool.class),b.readBlockPos(),b.readBlockPos(),b.readEnum(Direction.class),
                        b.readVarInt(),b.readBoolean(),b.readVarInt())),(s,ctx)->SettingOutView.receive(s));
    }

    // 距圆心最远的斜邻格足以判定八邻域是否越出圆盘
    static boolean rim(int r,int x,int y) {
        int d=2*r+1,a=Math.abs(x)+1,b=Math.abs(y)+1;
        return 4*(x*x+y*y)<=d*d && 4*(a*a+b*b)>d*d;
    }

    // 正好半格时向较近的端柱靠拢，唯一的正中柱可独立改向
    static int offset(int length,int spans,int i,boolean right) {
        int n=length*i,rem=2*(n%spans);
        boolean upper=rem>spans || rem==spans && (2*i>spans || 2*i==spans && right);
        return n/spans+(upper?1:0);
    }

    static final class Work {
        final Guide guide;
        final long until;
        final ItemStack ruler;
        final BlockState start;
        final List<BlockPos> targets;
        final Map<BlockPos,Block> placed=new HashMap<>();

        Work(ServerPlayer p,Guide guide) {
            this.guide=guide;
            until=p.serverLevel().getGameTime()+guide.ticks;
            ruler=guide.tool==Tool.DIVIDER?p.getMainHandItem():ItemStack.EMPTY;
            start=guide.tool==Tool.LINE && guide.pending()?p.level().getBlockState(guide.first):null;
            targets=guide.targets();
        }

        boolean valid(ServerPlayer p) {
            if(!p.isAlive() || p.isSpectator() || p.level().getGameTime()>=until) return false;
            return switch(guide.tool) {
                case COMPASS -> p.distanceToSqr(guide.first.getCenter())<=32*32;
                case DIVIDER -> !ruler.isEmpty() && (p.getMainHandItem()==ruler || p.getOffhandItem()==ruler);
                case LINE -> true;
            };
        }
    }

    private static void show(ServerPlayer p,Guide g) {
        g.tool.active.put(p,new Work(p,g));
        PacketDistributor.sendToPlayer(p,g);
    }

    private static void clear(ServerPlayer p,Tool kind) {
        if(kind.active.remove(p)!=null)
            PacketDistributor.sendToPlayer(p,new Guide(kind,BlockPos.ZERO,BlockPos.ZERO,Direction.UP,0,false,0));
    }

    static Guide current(ServerPlayer p,Tool kind) {
        var work=kind.active.get(p);
        if(work==null) return null;
        if(work.valid(p)) return work.guide;
        clear(p,kind);
        return null;
    }

    private static void tick(PlayerTickEvent.Post event) {
        if(event.getEntity() instanceof ServerPlayer p)
            for(var kind:Tool.values()) current(p,kind);
    }

    private static void message(ServerPlayer p,String name,Object... args) {
        p.displayClientMessage(Component.translatable("setting.miststar."+name,args),true);
    }

    // 复核玩家实际点到的表面，视线短射线不跨入未加载区块
    private boolean reachable(ServerPlayer p,UseOnContext ctx) {
        var w=p.serverLevel();
        var q=ctx.getClickedPos();
        var side=ctx.getClickedFace();
        var eye=p.getEyePosition();
        var hit=ctx.getClickLocation();
        double reach=tool==Tool.LINE?Math.min(4,p.blockInteractionRange()):p.blockInteractionRange();
        var from=BlockPos.containing(eye);
        var end=hit.lerp(q.getCenter(),.01);
        if(!p.canInteractWithBlock(q,0) || eye.distanceToSqr(hit)>reach*reach || !w.mayInteract(p,q)
                || !BlockPos.containing(end).equals(q) || !w.hasChunksAt(Math.min(from.getX(),q.getX()),
                Math.min(from.getZ(),q.getZ()),Math.max(from.getX(),q.getX()),Math.max(from.getZ(),q.getZ()))) return false;
        var state=w.getBlockState(q);
        if(tool==Tool.DIVIDER?side!=Direction.UP || !state.isFaceSturdy(w,q,side)
                :!state.isCollisionShapeFullBlock(w,q)) return false;
        var ray=w.clip(new ClipContext(eye,end,ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,p));
        return ray.getType()==HitResult.Type.BLOCK && ray.getBlockPos().equals(q) && ray.getDirection()==side;
    }

    @Override public InteractionResult onItemUseFirst(ItemStack stack,UseOnContext ctx) {
        if(ctx.getHand()!=InteractionHand.MAIN_HAND || ctx.getPlayer()==null) return InteractionResult.PASS;
        var user=ctx.getPlayer();
        if(user.isSpectator() || !user.isAlive() || user.getMainHandItem()!=stack) return InteractionResult.FAIL;
        if(user.isShiftKeyDown() && tool==Tool.DIVIDER) {
            user.startUsingItem(ctx.getHand());
            return InteractionResult.CONSUME;
        }
        if(!(user instanceof ServerPlayer p)) return InteractionResult.SUCCESS;
        if(cancelled(p)) return InteractionResult.CONSUME;
        if(!reachable(p,ctx)) {
            message(p,tool==Tool.DIVIDER?"top":"face");
            return InteractionResult.CONSUME;
        }
        var q=ctx.getClickedPos().immutable();
        var face=ctx.getClickedFace();
        var previous=current(p,tool);
        boolean done=switch(tool) {
            case LINE -> line(p,q,face,previous);
            case DIVIDER -> divide(p,q,previous);
            case COMPASS -> circle(p,q,face);
        };
        if(done && !p.hasInfiniteMaterials()) stack.hurtAndBreak(1,p,EquipmentSlot.MAINHAND);
        return InteractionResult.CONSUME;
    }

    private boolean cancelled(ServerPlayer p) {
        if(!p.isShiftKeyDown() || tool!=Tool.LINE && (tool!=Tool.COMPASS || !p.getOffhandItem().isEmpty())) return false;
        clear(p,tool);
        message(p,"clear");
        return true;
    }

    private boolean line(ServerPlayer p,BlockPos q,Direction face,Guide old) {
        if(old==null || !old.pending()) {
            show(p,new Guide(tool,q,q,face,0,false,600));
            message(p,"corner");
            return false;
        }
        var w=p.serverLevel();
        var start=old.first;
        var front=start.relative(old.face);
        if(!w.hasChunkAt(start) || !w.hasChunkAt(front) || w.getBlockState(start)!=tool.active.get(p).start
                || !w.getBlockState(front).getShape(w,front).isEmpty()) {
            clear(p,tool);
            message(p,"lost");
            return false;
        }
        var d=q.subtract(start);
        var g=new Guide(tool,start,q,face,0,false,200);
        if(q.equals(start) || face!=old.face || face.getAxis().choose(d.getX(),d.getY(),d.getZ())!=0
                || g.width()>32 || g.height()>32) {
            message(p,"plane");
            return false;
        }
        show(p,g);
        message(p,"rectangle",g.width(),g.height(),g.frame(),g.width()*g.height());
        if(g.frame()==64 && Math.min(g.width(),g.height())>=3) Wildlife.award(p,tool.id);
        return true;
    }

    private boolean circle(ServerPlayer p,BlockPos q,Direction face) {
        var sample=p.getOffhandItem();
        int r=sample.getCount();
        if(face==Direction.DOWN || r<2 || r>16 || !sample.isStackable() || !(sample.getItem() instanceof BlockItem)) {
            message(p,"sample");
            return false;
        }
        boolean half=p.isShiftKeyDown() && face.getAxis().isHorizontal();
        show(p,new Guide(tool,q,q,face,r,half,1200));
        message(p,half?"arch":"circle",r,2*r+1,half?4*r+1:8*r);
        return true;
    }

    private boolean divide(ServerPlayer p,BlockPos q,Guide old) {
        var rods=p.getOffhandItem();
        int spans=rods.getCount();
        if(!rods.is(Items.STICK) || spans<2 || spans>16) {
            message(p,"rods");
            return false;
        }
        if(old==null || !old.pending()) {
            show(p,new Guide(tool,q,q,Direction.UP,spans,false,400));
            message(p,"post",spans);
            return false;
        }
        var a=old.first;
        int length=a.distManhattan(q);
        if(!p.level().hasChunkAt(a)) {
            clear(p,tool);
            message(p,"lost");
            return false;
        }
        if(a.getY()!=q.getY() || a.getX()!=q.getX() && a.getZ()!=q.getZ() || length<2*spans || length>64) {
            message(p,"straight",2*spans);
            return false;
        }
        boolean reverse=a.getX()>q.getX() || a.getZ()>q.getZ();
        var g=new Guide(tool,reverse?q:a,reverse?a:q,Direction.UP,spans,false,1800);
        show(p,g);
        message(p,g.canShift()?"uneven":"even",length,spans,spans-1);
        return true;
    }

    @Override public InteractionResultHolder<ItemStack> use(Level w,Player user,InteractionHand hand) {
        var stack=user.getItemInHand(hand);
        if(hand!=InteractionHand.MAIN_HAND || user.isSpectator()) return InteractionResultHolder.pass(stack);
        if(tool==Tool.DIVIDER && user.isShiftKeyDown()) {
            user.startUsingItem(hand);
            return InteractionResultHolder.consume(stack);
        }
        if(!user.isShiftKeyDown() && tool!=Tool.DIVIDER) return InteractionResultHolder.pass(stack);
        if(user instanceof ServerPlayer p && !cancelled(p) && tool==Tool.DIVIDER) {
            var g=current(p,tool);
            if(g!=null && g.canShift()) {
                int remain=(int)(tool.active.get(p).until-w.getGameTime());
                show(p,new Guide(tool,g.first,g.last,g.face,g.size,!g.alternate,remain));
                message(p,"middle",offset(g.length(),g.size,g.size/2,!g.alternate));
            } else message(p,"rods");
        }
        return InteractionResultHolder.sidedSuccess(stack,w.isClientSide);
    }

    @Override public int getUseDuration(ItemStack stack,LivingEntity entity) { return 12; }

    @Override public ItemStack finishUsingItem(ItemStack stack,Level w,LivingEntity user) {
        if(tool==Tool.DIVIDER && user instanceof ServerPlayer p && p.isShiftKeyDown()) {
            clear(p,tool);
            message(p,"clear");
        }
        return stack;
    }

    private static boolean upright(BlockState state) {
        return state.getOptionalValue(BlockStateProperties.AXIS).orElse(null)==Direction.Axis.Y
                && Timber.ALL.stream().anyMatch(t->state.is(t.log.get()));
    }

    private static void broken(BlockEvent.BreakEvent event) {
        if(!(event.getLevel() instanceof ServerLevel level)) return;
        for(var kind:BUILD_TOOLS) {
            if(kind.active.isEmpty()) continue;
            for(var entry:kind.active.entrySet()) {
                var work=entry.getValue();
                if(entry.getKey().level()!=level || !work.targets.contains(event.getPos())) continue;
                // 同一刻内也可能被同伴拆掉重建，按原事件顺序撤销该点的放置记录
                var q=event.getPos().immutable();
                var server=level.getServer();
                server.tell(new TickTask(server.getTickCount()+1,()->{
                    if(!event.isCanceled()) work.placed.remove(q);
                }));
            }
        }
    }

    private static void placed(BlockEvent.EntityPlaceEvent event) {
        if(!(event.getEntity() instanceof ServerPlayer p) || event instanceof BlockEvent.EntityMultiPlaceEvent) return;
        var q=event.getPos().immutable();
        var state=event.getPlacedBlock();
        for(var kind:BUILD_TOOLS) {
            var work=kind.active.get(p);
            if(work==null || !work.targets.contains(q) || !work.valid(p) || !p.isHolding(state.getBlock().asItem())
                    || kind==Tool.DIVIDER && !upright(state)) continue;
            // 等所有放置监听器结束和可能的回滚完成，再检查本人放下的成品
            p.server.tell(new TickTask(p.server.getTickCount()+1,()->{
                if(event.isCanceled() || kind.active.get(p)!=work || !work.valid(p)) return;
                var w=p.serverLevel();
                if(!w.hasChunkAt(q) || !w.getBlockState(q).is(state.getBlock())) return;
                work.placed.put(q,state.getBlock());
                if(work.placed.size()!=work.targets.size()) return;
                if(kind==Tool.DIVIDER && !endsPresent(w,work.guide)) return;
                for(var target:work.targets) {
                    if(!w.hasChunkAt(target) || work.placed.get(target)!=state.getBlock()) return;
                    var now=w.getBlockState(target);
                    if(!now.is(state.getBlock()) || kind==Tool.DIVIDER && (!upright(now) || !w.isEmptyBlock(target.above()))) return;
                }
                Wildlife.award(p,kind.id);
            }));
        }
    }

    private static boolean endsPresent(ServerLevel w,Guide g) {
        return w.hasChunkAt(g.first) && w.hasChunkAt(g.last)
                && w.getBlockState(g.first).isFaceSturdy(w,g.first,Direction.UP)
                && w.getBlockState(g.last).isFaceSturdy(w,g.last,Direction.UP);
    }
}
