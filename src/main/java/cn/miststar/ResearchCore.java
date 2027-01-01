package cn.miststar;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.items.IItemHandler;

final class ResearchCore extends BlockEntity {
    static final int STOCK_CAP=64,GAS_CAP=6_400,GAS=100,FIELD=2_048,CHARGE=48_000,CHARGE_TICKS=500,BEAM_TICKS=100;
    static final int CYCLE=CHARGE_TICKS+BEAM_TICKS,STORED=CHARGE*CHARGE_TICKS;
    private static final Map<Level,List<ResearchCore>> FIELDS=new HashMap<>(),DELIVERIES=new HashMap<>();
    private static final int REMOVE=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE;
    private static final int ARC=1_024;

    enum Status {
        OFF,INCOMPLETE,UNLOADED,FIELD,POWER,GAS,PIPE,ALIGN,TRAP,FULL,CHARGE,BEAM,COMPUTE,COLLECT,WAIT,DATA_FULL,DISCARD;
        Component label() { return Research.text("state."+name().toLowerCase(Locale.ROOT)); }
    }

    private final boolean tank;
    private final List<ResearchPlan.Part> plan;
    private final BlockPos[] positions;
    private record Feed(BlockPos source,Direction side) {}
    private final Feed[] feeds;
    private final BlockPos[] chunkPoints;
    private final ResearchSupply supply;
    final SimpleContainer modules;
    final ResearchOutput output;
    private boolean ready,detaching,enabled,field,working;
    private int cycle;
    private int pulseLength,pulseAge;
    private long nextCheck,lastTick=Long.MIN_VALUE,acceptedTick=Long.MIN_VALUE;
    private int accepted;
    private UUID operator;
    private boolean collisionAwarded;
    private int missing=-1;
    private int init;
    int stock,energy,hydrogen,compute;
    Status status=Status.OFF;
    Status lastDelivery;
    BlockPos fault;

    ResearchCore(BlockPos pos,BlockState state) {
        super(Research.CORE.get(),pos,state);
        tank=state.is(Research.get(Research.TRAP));
        supply=tank?new ResearchSupply():null;
        output=tank?null:new ResearchOutput(this);
        enabled=tank;
        plan=ResearchPlan.layout(tank);
        positions=new BlockPos[plan.size()];
        feeds=tank?null:new Feed[4];
        Map<Long,BlockPos> chunks=new LinkedHashMap<>();
        int pin=0;
        for (int i=0;i<plan.size();i++) {
            var part=plan.get(i);
            var point=ResearchPlan.pos(pos,facing(),tank,part);
            positions[i]=point;
            chunks.put(ChunkPos.asLong(point),point);
            if (part.port()==null) continue;
            if (tank && part.id().equals("vacuum_feedthrough") || !tank && part.id().equals("beam_synchronizer")) {
                var side=ResearchPlan.turn(part.port(),facing());
                var outside=point.relative(side);
                if (!tank) feeds[pin++]=new Feed(outside,side.getOpposite());
                chunks.put(ChunkPos.asLong(outside),outside);
            }
        }
        if (!tank) {
            // 外形延伸到没有实际构件的格子，装配时一次合并整座方环覆盖的区块
            int half=ResearchPlan.half(false);
            var center=pos.relative(facing().getOpposite(),half);
            for (int x=-half;x<=half;x+=half) for (int z=-half;z<=half;z+=half) {
                var corner=center.offset(x,0,z);
                chunks.putIfAbsent(ChunkPos.asLong(corner),corner);
            }
        }
        chunkPoints=chunks.values().toArray(BlockPos[]::new);
        modules=new SimpleContainer(tank?0:2);
        modules.addListener(c->setChanged());
    }

    boolean tank() { return tank; }
    boolean formed() { return getBlockState().getValue(Research.FORMED); }
    boolean online() { return ready && !detaching && formed() && !isRemoved(); }
    boolean enabled() { return enabled; }
    boolean running() { return working; }
    Direction facing() { return getBlockState().getValue(Research.FACING); }
    boolean powered() { return field; }
    int progress() { return cycle; }
    int capacity() { return tank?FIELD:CHARGE; }
    int demand() { return tank?0:cycle>=CHARGE_TICKS?4*ARC:ARC; }
    IItemHandler items(Direction face) { return !tank && face==Direction.DOWN?output.port():null; }

    private boolean loaded() {
        for (var point:chunkPoints) if (!VaporCloud.loaded(level,point)) return false;
        return true;
    }

    // 先核验全部方块以及归属，再统一附接，避免两个交叉的方环争用同一束管
    void inspect() {
        if (!(level instanceof ServerLevel) || isRemoved() || detaching) return;
        nextCheck=level.getGameTime()+(formed()?80:20);
        if (!loaded()) {
            suspend();
            return;
        }
        missing=-1;
        var nodes=new ResearchNode[positions.length];
        for (int i=1;i<plan.size();i++) {
            var point=positions[i];
            if (!(level.getBlockEntity(point) instanceof ResearchNode node)
                    || !node.getBlockState().is(Research.get(plan.get(i).id())) || !node.free(this)) {
                missing=i;
                if (formed() || stock>0) breakPart(null);
                status=Status.INCOMPLETE;
                fault=point;
                return;
            }
            nodes[i]=node;
        }
        if (!tank) {
            var blocked=ColliderShell.assemble(this);
            if (blocked!=null) {
                if (formed()) breakPart(null);
                status=Status.INCOMPLETE;
                fault=blocked;
                return;
            }
        }
        boolean initial=!ready || !formed();
        ready=true;
        if (!formed()) level.setBlock(worldPosition,getBlockState().setValue(Research.FORMED,true),Block.UPDATE_CLIENTS);
        for (int i=1;i<plan.size();i++) {
            var side=ResearchPlan.turn(plan.get(i).port(),facing());
            nodes[i].bind(this,side,initial);
        }
        if (initial) {
            if (!tank) output.reconnect();
            init=2;
            status=enabled?Status.WAIT:Status.OFF;
            sync();
        }
    }

    private void suspend() {
        boolean notify=working || field;
        boolean disconnect=ready && !tank;
        ready=false;
        if (disconnect) output.reconnect();
        pulseLength=0;
        nextCheck=level.getGameTime()+5;
        working=false;
        field=false;
        status=Status.UNLOADED;
        if (notify) sync();
    }

    // 正常解体只释放属于自身的部件。装料磁阱解除约束则只清除此阱，不调用原版爆炸
    void breakPart(BlockPos removed) {
        if (detaching || !(level instanceof ServerLevel world)) return;
        detaching=true;
        if (!tank) ColliderShell.clear(this);
        ready=false;
        boolean burst=tank && stock>0;
        stock=0;
        pulseLength=0;
        enabled=tank;
        operator=null;
        lastDelivery=null;
        working=field=false;
        nextCheck=0;
        fault=null;
        if (!tank) output.reconnect();
        if (worldPosition.equals(removed)) {
            if (!modules.isEmpty()) Containers.dropContents(world,worldPosition,modules);
            if (!tank && !output.isEmpty()) Containers.dropContents(world,worldPosition,output);
        }
        for (int i=1;i<positions.length;i++) {
            var point=positions[i];
            if (point.equals(removed) || !VaporCloud.loaded(level,point)
                    || !(level.getBlockEntity(point) instanceof ResearchNode node) || !node.belongs(worldPosition)) continue;
            if (burst) level.setBlock(point,Blocks.AIR.defaultBlockState(),REMOVE);
            else node.clear();
        }
        if (!worldPosition.equals(removed)) {
            if (burst) level.setBlock(worldPosition,Blocks.AIR.defaultBlockState(),REMOVE);
            else if (formed()) level.setBlock(worldPosition,getBlockState().setValue(Research.FORMED,false),Block.UPDATE_CLIENTS);
        }
        if (burst) {
            var center=worldPosition.relative(facing().getOpposite(),2).above(3);
            ResearchBurst.emit(world,center);
            for (var player:List.copyOf(world.players()))
                if (player.isAlive() && !player.isSpectator() && !player.isCreative() && player.distanceToSqr(center.getCenter())<=2500)
                    player.kill();
        }
        detaching=false;
        if (!isRemoved()) setChanged();
    }

    void open(ServerPlayer player,BlockPos access) {
        if (!online()) inspect();
        if (!online()) {
            Component problem=status==Status.UNLOADED?Research.text("unloaded")
                    :missing>=0?Research.text("missing",Research.get(plan.get(missing).id()).getName(),positions[missing].toShortString())
                    :fault!=null?Research.text("obstructed",fault.toShortString()):Research.text("unloaded");
            player.displayClientMessage(problem,true);
            return;
        }
        player.openMenu(new SimpleMenuProvider((id,inv,p)->new ResearchMenu(id,inv,this,access,tank),
                getBlockState().getBlock().getName()),buf->buf.writeBoolean(tank));
    }

    void toggle(ServerPlayer player) {
        if (!online() || tank && stock!=0) return;
        enabled=!enabled;
        operator=enabled?player.getUUID():null;
        collisionAwarded=false;
        working=false;
        status=enabled?Status.WAIT:Status.OFF;
        sync();
    }

    int receive(int max,boolean simulate,BlockPos source) {
        if (!enabled || !tank && (cycle>=CHARGE_TICKS || output.full()) || !(level instanceof ServerLevel world)
                || !world.getServer().isSameThread()) return 0;
        long now=level.getGameTime();
        int n=Math.min(max,Math.min(capacity()-energy,capacity()-(acceptedTick==now?accepted:0)));
        if (!simulate && n>0) {
            accepted=acceptedTick==now?accepted+n:n;
            acceptedTick=now;
            energy+=n;
            if (tank) supply.received(source);
            setChanged();
        }
        return n;
    }

    void tick() {
        long now=level.getGameTime();
        if (lastTick==now) return;
        // 搭建完成后主动自检可能早于方块的第一次 tick。仅真正跳过运行刻才按区块恢复处理。
        if (lastTick!=Long.MIN_VALUE && lastTick!=now-1 && ready) suspend();
        lastTick=now;
        if (now>=nextCheck) inspect();
        if (!online()) return;
        if (!loaded()) {
            suspend();
            return;
        }
        if (tank) {
            if (enabled || field || stock>0) FIELDS.computeIfAbsent(level,l->new ArrayList<>()).add(this);
            return;
        }
        output.send((ServerLevel)level,now);
        if (!online()) return;
        if (pulseLength>0) lightPipe((ServerLevel)level);
        if (enabled && cycle==CYCLE-1) {
            DELIVERIES.computeIfAbsent(level,l->new ArrayList<>()).add(this);
            return;
        }
        advance();
    }

    private void advance() {
        boolean wasWorking=working,wasPowered=field;
        var previous=status;
        fault=null;
        field=energy==capacity() || cycle>=CHARGE_TICKS;
        working=false;
        compute=0;
        status=enabled?run((ServerLevel)level):Status.OFF;
        if (previous!=status || wasWorking!=working || wasPowered!=field || working && (cycle%5==0 || cycle==CYCLE-1)) sync();
    }

    // 电网、罐体与对撞机可能以任意顺序更新。先结算本刻的维持电力，再复核最后一刻的束流。
    // 空罐恰好失供时，探测板仍记录本轮数据，束流不能凭上一刻的场就绪信号入罐
    static void finish(LevelTickEvent.Post event) {
        var tanks=FIELDS.remove(event.getLevel());
        if (tanks!=null) for (var core:tanks) if (core.online()) core.maintain();
        if (DELIVERIES.isEmpty()) return;
        var pending=DELIVERIES.remove(event.getLevel());
        if (pending!=null) for (var core:pending) if (core.online() && core.loaded()) core.advance();
    }

    private void maintain() {
        if (!loaded()) {
            suspend();
            return;
        }
        boolean was=field;
        field=enabled && energy>=FIELD;
        if (field) {
            init=0;
            energy-=FIELD;
            if (stock>0) supply.track((ServerLevel)level);
            status=Status.FIELD;
        } else if (stock>0) {
            // 仅完整读档或区块恢复时等待供电网完成第一次重连，运行中断线当刻结算
            if (supply.suspended((ServerLevel)level)) {
                init=2;
                status=Status.UNLOADED;
            } else if (init>0) {
                init--;
                status=Status.WAIT;
            } else {
                breakPart(null);
                return;
            }
        } else status=enabled?Status.POWER:Status.OFF;
        working=field;
        if (was!=field) sync();
    }

    private Status run(ServerLevel world) {
        if (output.full()) return Status.DATA_FULL;
        if (hydrogen<GAS) return Status.GAS;
        if (cycle<CHARGE_TICKS && energy<CHARGE) return Status.POWER;
        if (!draw(world)) return Status.COMPUTE;
        if (cycle<CHARGE_TICKS) energy-=CHARGE;
        working=true;
        cycle++;
        setChanged();
        if (cycle<CYCLE) return cycle<=CHARGE_TICKS?Status.CHARGE:Status.BEAM;
        cycle=0;
        hydrogen-=GAS;
        output.record();
        lastDelivery=deliver(world);
        boolean collected=lastDelivery==Status.COLLECT;
        if (operator!=null && (!collisionAwarded || collected)) {
            ResearchAwards.complete(world,operator,collected);
            collisionAwarded=true;
            if (collected) operator=null;
        }
        return collected?Status.COLLECT:Status.DISCARD;
    }

    // 仅在对撞完成时查验一次实际通路。未入罐的粒子不在主机或管道里缓存
    private Status deliver(ServerLevel world) {
        var front=facing();
        var cursor=worldPosition.above().mutable();
        var magnetic=Research.get(Research.MAGNETIC);
        long chunk=ChunkPos.asLong(cursor);
        int length=0;
        ResearchCore target;
        while (true) {
            cursor.move(front);
            long next=ChunkPos.asLong(cursor);
            if (chunk!=next && !VaporCloud.loaded(world,cursor)) return stop(Status.UNLOADED,cursor);
            chunk=next;
            var state=world.getBlockState(cursor);
            if (state.is(magnetic)) {
                if (state.getValue(Research.AXIS)!=front.getAxis()) return stop(Status.ALIGN,cursor);
                length++;
                continue;
            }
            if (length==0 || !(world.getBlockEntity(cursor) instanceof ResearchNode node)
                    || !node.particle(front.getOpposite())) return stop(Status.PIPE,cursor);
            target=node.owner();
            if (target==null || !target.readyToReceive(world.getGameTime())) return stop(Status.TRAP,cursor);
            if (target.stock>=STOCK_CAP) return stop(Status.FULL,cursor);
            break;
        }
        target.stock++;
        if (target.stock==1) target.supply.track(world);
        target.sync();
        pulseLength=length;
        pulseAge=0;
        lightPipe(world);
        return Status.COLLECT;
    }

    // 入罐结算已完成。按离引出口的距离逐段点亮管壁，拆管或卸载只影响这段余光
    private void lightPipe(ServerLevel world) {
        int frames=Math.min(8,pulseLength);
        int start=pulseLength*pulseAge/frames;
        int end=pulseLength*++pulseAge/frames;
        for (int i=start+1;i<=end;i++) {
            var point=worldPosition.above().relative(facing(),i);
            if (!VaporCloud.loaded(world,point)) {
                pulseLength=0;
                return;
            }
            var pipe=world.getBlockState(point);
            if (!pipe.is(Research.get(Research.MAGNETIC)) || pipe.getValue(Research.AXIS)!=facing().getAxis()) {
                pulseLength=0;
                return;
            }
            world.setBlock(point,pipe.setValue(Research.LIT,true),Block.UPDATE_CLIENTS);
            world.scheduleTick(point,pipe.getBlock(),4);
        }
        if (pulseAge>=frames) pulseLength=0;
    }

    private Status stop(Status reason,BlockPos pos) {
        fault=pos.immutable();
        return reason;
    }

    private boolean readyToReceive(long minimum) {
        return tank && lastTick>=minimum && online() && field && enabled && loaded();
    }

    private boolean draw(ServerLevel world) {
        int need=demand()/4;
        for (var feed:feeds) {
            var side=feed.side();
            var source=feed.source();
            var machine=world.getBlockEntity(source);
            int supply=0;
            if (machine instanceof ConduitEntity pipe) {
                var lane=pipe.lane(Conduits.Kind.COMPUTE);
                if (lane!=null && lane.open(Conduits.Kind.COMPUTE,side))
                    supply=ComputeNetwork.pull(world,lane,side,worldPosition,need);
            } else if (ComputeServer.ready(machine,side)) supply=ComputeServer.serve(machine,worldPosition,need);
            compute+=supply;
            if (supply<need && fault==null) fault=source;
        }
        return fault==null;
    }

    void sync() {
        setChanged();
        if (!isRemoved() && level!=null)
            level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),Block.UPDATE_CLIENTS);
    }

    @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider provider) {
        super.saveAdditional(tag,provider);
        tag.putInt("Energy",energy);
        tag.putInt("Gas",hydrogen);
        tag.putInt("Stock",stock);
        tag.putInt("Cycle",cycle);
        tag.putBoolean("Enabled",enabled);
        if (tank) supply.save(tag);
        else output.save(tag,provider);
        if (operator!=null) {
            tag.putUUID("Operator",operator);
            tag.putBoolean("CollisionAwarded",collisionAwarded);
        }
        if (!modules.isEmpty()) tag.put("ResearchModules",ContainerHelper.saveAllItems(new CompoundTag(),modules.getItems(),provider));
    }

    @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider provider) {
        super.loadAdditional(tag,provider);
        stock=tank?Math.clamp(tag.getInt("Stock"),0,STOCK_CAP):0;
        cycle=Math.clamp(tag.getInt("Cycle"),0,CYCLE-1);
        if (tag.contains("Visual")) {
            field=tag.getBoolean("Field");
            working=tag.getBoolean("Working");
            status=Status.values()[Math.clamp(tag.getInt("State"),0,Status.values().length-1)];
            if (!tank) {
                hydrogen=Math.clamp(tag.getInt("Gas"),0,GAS_CAP);
                output.readVisual(tag);
            }
            return;
        }
        energy=Math.clamp(tag.getInt("Energy"),0,capacity());
        hydrogen=Math.clamp(tag.getInt("Gas"),0,GAS_CAP);
        enabled=tag.getBoolean("Enabled") || stock>0;
        if (tank) supply.load(tag);
        else output.load(tag,provider);
        operator=tag.hasUUID("Operator")?tag.getUUID("Operator"):null;
        collisionAwarded=tag.getBoolean("CollisionAwarded");
        if (tag.contains("ResearchModules")) ContainerHelper.loadAllItems(tag.getCompound("ResearchModules"),modules.getItems(),provider);
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider provider) {
        var tag=new CompoundTag();
        tag.putBoolean("Visual",true);
        tag.putBoolean("Field",field);
        tag.putBoolean("Working",working);
        tag.putInt("State",status.ordinal());
        if (!tank) {
            tag.putInt("Gas",hydrogen);
            output.writeVisual(tag);
        }
        tag.putInt("Stock",stock);
        tag.putInt("Cycle",cycle);
        return tag;
    }

    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
