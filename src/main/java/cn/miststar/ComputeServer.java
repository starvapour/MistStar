package cn.miststar;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

// 阵列只共享瞬时调度，电量、冷却工质和端口设置分别随各自的机柜保存
final class ComputeServer {
    static final String KIND="server",RACK="server_rack",TRAY="cable_tray",HEAT="cooling_unit";
    static final int COOLING=32;

    enum Coolant {
        WATER(3,COOLING,100),NITROGEN(4,12800,125),HELIUM(5,25600,150);
        final int minimum,heat,percent;

        Coolant(int minimum,int heat,int percent) {
            this.minimum=minimum;
            this.heat=heat;
            this.percent=percent;
        }

        int bonus(boolean magnet) { return this==HELIUM && magnet?200:percent; }

        Fluid fluid(boolean inlet) {
            return switch (this) {
                case WATER -> inlet?Fluids.WATER:ReactorGases.steam();
                case NITROGEN -> ProcessFluids.get(inlet?"liquid_nitrogen":"nitrogen");
                case HELIUM -> inlet?ProcessFluids.get("liquid_helium"):ReactorGases.helium();
            };
        }

        boolean matches(FluidStack stack,boolean inlet) {
            return !stack.isEmpty() && stack.isComponentsPatchEmpty()
                    && (inlet?stack.getFluid():ReactorGases.canonical(stack.getFluid()))==fluid(inlet);
        }

        static Coolant byId(int id) { return id==1?NITROGEN:id==2?HELIUM:WATER; }
    }

    private static final Coolant[] PRIORITY={Coolant.HELIUM,Coolant.NITROGEN,Coolant.WATER};
    static final BooleanProperty FORMED=BooleanProperty.create("formed");
    private static final List<String> IDS=variants(KIND),RACKS=variants(RACK),TRAYS=variants(TRAY),COOLERS=variants(HEAT);
    private static final List<DeferredHolder<Block,Unit>> UNITS=new ArrayList<>();
    private static final DeferredRegister<BlockEntityType<?>> TYPES=DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE,"miststar");
    static final DeferredHolder<BlockEntityType<?>,BlockEntityType<Entity>> TYPE=TYPES.register(KIND,()->
            BlockEntityType.Builder.of(Entity::new,UNITS.stream().map(DeferredHolder::get).toArray(Block[]::new)).build(null));

    enum Shape {
        SINGLE("server","S"),
        CLUSTER("server_cluster","SS","RR",
                                 "TT","HH"),
        CENTER("compute_center","SSS","RRR","SSS",
                                "SSS","RRR","SSS",
                                "TTT","HHH","TTT");
        final String id;
        final int width,height;
        private final String[] rows;
        private final int servers;
        Shape(String id,String... rows) {
            this.id=id;
            this.rows=rows;
            width=rows[0].length();
            height=rows.length/width;
            servers=(int)String.join("",rows).chars().filter(c->c=='S').count();
        }
        // 各层由下至上，每层自北向南，每行自西向东，单柜朝向只决定端口
        String kind(int x,int y,int z) {
            return switch (rows[y*width+z].charAt(x)) {
                case 'S' -> KIND;
                case 'R' -> RACK;
                case 'T' -> TRAY;
                case 'H' -> HEAT;
                default -> throw new IllegalStateException(id);
            };
        }
        String id(int tier,int x,int y,int z) { return ids(kind(x,y,z)).get(tier); }
        int size() { return width*width*height; }
        int servers() { return servers; }
        Component title() { return Component.translatable("menu.miststar."+id); }

        boolean outside(BlockPos origin,BlockPos pos,Direction face) {
            int x=pos.getX()+face.getStepX()-origin.getX();
            int y=pos.getY()+face.getStepY()-origin.getY();
            int z=pos.getZ()+face.getStepZ()-origin.getZ();
            return x<0 || x>=width || z<0 || z>=width || y<0 || y>=height;
        }
    }

    private record Settings(ModConfigSpec.IntValue work,ModConfigSpec.IntValue power,
                            ModConfigSpec.IntValue capacity,ModConfigSpec.IntValue input,
                            ModConfigSpec.IntValue tank,ModConfigSpec.IntValue coolantRate) {}
    private static final Settings[] TIERS=new Settings[6];
    private static ModConfigSpec.IntValue cluster,center;

    private ComputeServer() {}

    private static List<String> variants(String kind) {
        return List.of("wood","stone","iron","cnc","super","vein","ice").stream().map(age->age+"_"+kind).toList();
    }
    static List<String> ids() { return IDS; }
    static List<String> ids(String kind) {
        return switch (kind) {
            case KIND -> IDS;
            case RACK -> RACKS;
            case TRAY -> TRAYS;
            case HEAT -> COOLERS;
            default -> List.of();
        };
    }
    static boolean usable(int tier) { return tier>=3 && tier<=5; }

    static void define(ModConfigSpec.Builder builder) {
        builder.comment("One tick of work is shared across all output faces. Arrays multiply compute, not energy input.")
                .push("servers");
        cluster=builder.defineInRange("clusterPercent",150,100,1000);
        center=builder.defineInRange("centerPercent",200,100,1000);
        for (int tier=3;tier<=5;tier++) {
            builder.push(MachineGuide.TIERS.get(tier));
            TIERS[tier]=new Settings(builder.defineInRange("gflopPerTick",16<<(2*(tier-3)),1,1_000_000),
                    builder.defineInRange("energyPerTick",tier==3?64:tier==4?192:512,1,1_000_000),
                    builder.defineInRange("energyCapacity",100_000,1,100_000_000),
                    builder.defineInRange("energyRate",4000<<(2*(tier-3)),1,100_000_000),
                    builder.comment("Separate coolant and recovered gas storage per rack in a formed array, in mB.")
                            .defineInRange("coolantCapacity",4000,1,100_000_000),
                    builder.comment("Max mB/t for coolant intake and gas exhaust per rack, independently.")
                            .defineInRange("coolantRate",250<<(2*(tier-3)),1,100_000_000));
            builder.pop();
        }
        builder.pop();
    }

    private static int work(int tier,Shape shape) {
        if (!usable(tier)) return 0;
        return arrayWork(MachineTuning.get(TIERS[tier].work)*shape.servers(),shape);
    }

    private static int arrayWork(int base,Shape shape) {
        int percent=shape==Shape.SINGLE?100:MachineTuning.get(shape==Shape.CLUSTER?cluster:center);
        return (int)((long)base*percent/100);
    }

    static int chipSlots(int tier) { return usable(tier)?1<<(tier-3):0; }
    static Component chipName(int tier) { return Component.translatable("item.miststar."+MachineGuide.TIERS.get(tier)+"_compute_chip"); }

    private static int chipBudget(int tier,int count,boolean power) {
        int rated=power?cost(tier):work(tier,Shape.SINGLE);
        return Math.ceilDiv(count*rated,chipSlots(tier));
    }

    static Component chipStats(int tier) {
        return label("chip_stats",chipBudget(tier,1,false),chipBudget(tier,1,true));
    }

    private static int cost(int tier) { return usable(tier)?MachineTuning.get(TIERS[tier].power):0; }
    private static int capacity(int tier) { return usable(tier)?Math.max(cost(tier),MachineTuning.get(TIERS[tier].capacity)):0; }
    private static int input(int tier) { return usable(tier)?MachineTuning.get(TIERS[tier].input):0; }
    private static int tank(int tier) { return usable(tier)?MachineTuning.get(TIERS[tier].tank):0; }
    private static int coolantRate(int tier) { return usable(tier)?MachineTuning.get(TIERS[tier].coolantRate):0; }

    static void register(IEventBus bus) {
        for (var kind:List.of(KIND,RACK,TRAY,HEAT)) for (int i=0;i<IDS.size();i++) {
            int tier=i;
            String id=ids(kind).get(tier);
            var block=Miststar.BLOCKS.register(id,()->new Unit(tier,kind));
            UNITS.add(block);
            Wildlife.item(id,()->kind.equals(KIND)?new ServerItem(block.get()):new BlockItem(block.get(),new BlockItem.Properties()));
        }
        TYPES.register(bus);
        ComputeServerMenu.register(bus);
        bus.addListener((RegisterCapabilitiesEvent event)->{
            event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK,TYPE.get(),Entity::power);
            event.registerBlockEntity(Capabilities.FluidHandler.BLOCK,TYPE.get(),Entity::fluid);
        });
    }

    static boolean upgrade(Unit unit,ItemStack source,CompoundTag tag) {
        if (source.getMaxStackSize()!=1 || tag.contains("Ports") || tag.contains("ArraySize") || tag.contains("ArrayOrigin")
                || !"miststar:server".equals(tag.getString("id")) || !unit.kind.equals(savedKind(tag)))
            return false;
        if (!usable(unit.tier) || !KIND.equals(unit.kind)) {
            tag.remove("Energy");
            tag.remove("Water");
            tag.remove("Steam");
            tag.remove("CoolingHeat");
            tag.remove("Coolant");
            tag.remove("NitrogenHeat");
            tag.remove("HeliumHeat");
        }
        if (unit.tier!=5 || !KIND.equals(unit.kind)) tag.remove("CryogenicMagnet");
        if (!usable(unit.tier)) {
            tag.remove("Sides");
            tag.remove("ClusterSides");
            tag.remove("CenterSides");
            tag.remove("Pull");
            tag.remove("Push");
        }
        return true;
    }

    private static String savedKind(CompoundTag tag) {
        return tag.contains("ServerPart")?tag.getString("ServerPart"):KIND;
    }

    static boolean output(BlockEntity machine,Direction side) {
        if (machine instanceof CreativeSources.Unit source) return source.compute && !source.isRemoved() && side!=null;
        return machine instanceof Entity e && MachinePortState.compute(e.mode(side));
    }

    static boolean ready(BlockEntity machine,Direction side) {
        return output(machine,side) && (!(machine instanceof Entity server) || server.redstoneAllowed());
    }

    static int produce(BlockEntity machine,int requested,boolean simulate) {
        if (machine instanceof CreativeSources.Unit source) return source.compute(requested,simulate);
        if (requested<=0 || !(machine instanceof Entity e) || !usable(e.tier) || !e.assembled() || e.isRemoved()
                || e.getLevel()==null || e.getLevel().isClientSide || !e.hasOutput()) return 0;
        return e.bank.produce(e.getLevel().getGameTime(),requested,simulate);
    }

    static int serve(BlockEntity machine,BlockPos core,int requested) {
        if (!(machine instanceof Entity server)) return produce(machine,requested,false);
        var bank=server.bank;
        long now=server.getLevel().getGameTime();
        int available=bank.lastTick==now?bank.used:0;
        available+=produce(server,Integer.MAX_VALUE,true);
        int allowed=bank.share.allow(now,core,requested,available);
        int moved=produce(server,allowed,false);
        if (moved>0) bank.share.debit(core,moved);
        return moved;
    }

    static MutableComponent label(String key,Object... args) {
        return Component.translatable("menu.miststar.server."+key,args);
    }

    private static final class ServerItem extends BlockItem {
        private final int tier;

        ServerItem(Unit block) {
            super(block,new Properties());
            tier=block.tier;
        }

        @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag) {
            super.appendHoverText(stack,context,lines,flag);
            if (!usable(tier)) {
                lines.add(label(tier==6?"ice":"dummy").withColor(0x9fa9b4));
                return;
            }
            lines.add(label("sockets",chipSlots(tier),chipName(tier)).withColor(0xd0a4ff));
            lines.add(label("single",work(tier,Shape.SINGLE),cost(tier)).withColor(0xd0a4ff));
            lines.add(label("arrays",work(tier,Shape.CLUSTER),work(tier,Shape.CENTER)).withColor(0xabb9db));
            lines.add(label("energy",capacity(tier),input(tier)).withColor(0x95da99));
            lines.add(label(tier>=4?"cooling_deep":"cooling",tank(tier),coolantRate(tier)).withColor(0x8acbe8));
            if (tier>=4) lines.add(label(tier==5?"cryogenic_vein":"cryogenic_super").withColor(0x8ef0dc));
        }
    }

    static final class Unit extends Machines.Housing implements EntityBlock {
        final String kind;

        Unit(int tier) { this(tier,KIND); }

        Unit(int tier,String kind) {
            super(tier);
            this.kind=kind;
            registerDefaultState(defaultBlockState().setValue(FORMED,false));
        }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(FORMED);
        }
        @Override public boolean hasDynamicLightEmission(BlockState state) { return true; }
        @Override public Entity newBlockEntity(BlockPos pos,BlockState state) { return new Entity(pos,state); }
        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level,BlockState state,BlockEntityType<T> type) {
            if (level.isClientSide || type!=TYPE.get()) return null;
            return (world,pos,block,entity)->((Entity)entity).tick();
        }

        private void invalidateNeighbors(Level level,BlockPos pos) {
            if (level.isClientSide) return;
            for (var face:Direction.values()) {
                var near=pos.relative(face);
                var chunk=level.getChunkSource().getChunkNow(near.getX()>>4,near.getZ()>>4);
                if (chunk!=null && chunk.getBlockEntity(near) instanceof Entity part && part.tier==tier) part.bank.dirty=true;
            }
        }

        @Override protected void onPlace(BlockState state,Level level,BlockPos pos,BlockState old,boolean moving) {
            super.onPlace(state,level,pos,old,moving);
            if (!old.is(this)) invalidateNeighbors(level,pos);
        }

        @Override protected void onRemove(BlockState state,Level level,BlockPos pos,BlockState next,boolean moving) {
            if (!next.is(this)) {
                if (!level.isClientSide && level.getBlockEntity(pos) instanceof Entity part && part.parts!=null) {
                    part.parts.drop();
                    if (part.magnet!=null && !part.magnet.isEmpty() && !MachineWrench.packing(part))
                        Containers.dropContents(level,pos,part.magnet);
                }
                invalidateNeighbors(level,pos);
            }
            super.onRemove(state,level,pos,next,moving);
        }

        @Override protected void neighborChanged(BlockState state,Level level,BlockPos pos,Block block,BlockPos from,boolean moving) {
            super.neighborChanged(state,level,pos,block,from,moving);
            if (!level.isClientSide && state.getValue(FORMED) && level.getBlockEntity(pos) instanceof Entity part)
                part.bank.signalTick=Long.MIN_VALUE;
        }

        @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState state,Level level,BlockPos pos,
                                                            Player player,InteractionHand hand,BlockHitResult hit) {
            if (stack.getItem() instanceof BlockItem item && item.getBlock() instanceof Unit)
                return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
            return super.useItemOn(stack,state,level,pos,player,hand,hit);
        }

        @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit) {
            if (!KIND.equals(kind) && !state.getValue(FORMED)) return InteractionResult.PASS;
            if (!usable(tier)) {
                if (tier<3 && !state.getValue(FORMED) && hit.getDirection()==Direction.UP
                        && player instanceof ServerPlayer server && player.getMainHandItem().isEmpty()
                        && level.getBlockEntity(pos) instanceof Entity e && GridPowerCrank.canTurn(e,server)) {
                    e.turnUntil=level.getGameTime()+7;
                    level.blockEvent(pos,this,1,0);
                }
                if (tier==6) return super.useWithoutItem(state,level,pos,player,hit);
                if (!level.isClientSide) player.displayClientMessage(label("dummy"),true);
            } else if (player instanceof ServerPlayer server && !server.isSpectator()
                    && level.getBlockEntity(pos) instanceof Entity e && e.assembled() && e.bank.intact()) {
                server.openMenu(e,buf->buf.writeByte(tier).writeBoolean(e.server()));
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        @Override protected boolean triggerEvent(BlockState state,Level level,BlockPos pos,int event,int data) {
            if (event!=1 || tier>=3 || !KIND.equals(kind) || !(level.getBlockEntity(pos) instanceof Entity e)) return false;
            if (level.isClientSide) e.turnUntil=level.getGameTime()+7;
            return true;
        }
    }

    // 同一阵列的所有面共用一个执行预算，电量则逐台收取、逐台扣除，不在成型和解体时复制
    private static final class Bank {
        private static final Entity[] EMPTY=new Entity[0];
        final Entity[] members;
        final Entity[] servers;
        final ComputeShare share=new ComputeShare();
        final Shape shape;
        final BlockPos origin;
        boolean dirty,transferring;
        private long lastTick=Long.MIN_VALUE;
        private long signalTick=Long.MIN_VALUE;
        private boolean signalHigh;
        private int used;
        private Coolant billed;
        private int[] chips;

        Bank(Shape shape,BlockPos origin,Entity... members) {
            this.members=members;
            servers=shape==Shape.SINGLE?(members[0].server()?members:EMPTY)
                    :java.util.Arrays.stream(members).filter(Entity::server).toArray(Entity[]::new);
            this.shape=shape;
            this.origin=origin;
        }

        void chipsChanged() {
            chips=null;
            // 已出算力的机柜保留 workTick，换芯后本刻不再用新费率结算
            lastTick=Long.MIN_VALUE;
            used=0;
        }

        // 缓存各档实装枚数，配置仍按当前世界读取，阵列加成仅作用于算力
        int budget(boolean power) {
            if (chips==null) {
                chips=new int[TIERS.length];
                for (var server:servers) {
                    if (server.parts==null) continue;
                    for (int slot=0;slot<server.parts.getContainerSize();slot++) {
                        var chip=server.parts.getItem(slot);
                        if (server.parts.canPlaceItem(slot,chip)) chips[RunningParts.grade(chip)]++;
                    }
                }
            }
            int total=0;
            for (int tier=3;tier<=5;tier++) if (chips[tier]>0) total+=chipBudget(tier,chips[tier],power);
            if (power) return total;
            int base=arrayWork(total,shape);
            return shape==Shape.SINGLE?base:(int)((long)base*medium(true).bonus(magnet())/100);
        }

        int stored() {
            long sum=0;
            for (var part:servers) sum+=part.energy;
            return (int)Math.min(Integer.MAX_VALUE,sum);
        }

        boolean magnet() {
            if (shape!=Shape.CENTER || servers[0].magnet==null || servers[0].magnet.isEmpty()) return false;
            var stack=servers[0].magnet.getItem(0);
            return stack.getCount()==1 && stack.is(MachineGuide.item("cryogenic_magnet"));
        }

        // 普通阵列由两仓共同锁定一种介质。拆下的机柜带着存量重新组合时，各仓只暴露首种存量。
        Coolant medium(boolean inlet) {
            Coolant selected=Coolant.WATER;
            for (var part:servers) {
                if ((inlet?part.water:part.steam)>0) return part.coolant;
                if (part.water>0 || part.steam>0) selected=part.coolant;
            }
            return selected;
        }

        boolean compatible(Coolant medium) {
            if (servers.length==0 || servers[0].tier<medium.minimum) return false;
            for (var part:servers) if ((part.water>0 || part.steam>0) && part.coolant!=medium) return false;
            return true;
        }

        Coolant accepts(FluidStack stack) {
            for (var medium:PRIORITY)
                if (medium.matches(stack,true) && compatible(medium)) return medium;
            return null;
        }

        int fluid(boolean inlet) {
            var medium=medium(inlet);
            long sum=0;
            for (var part:servers) if (part.coolant==medium) sum+=inlet?part.water:part.steam;
            return (int)Math.min(Integer.MAX_VALUE,sum);
        }

        // 仓容由每个机柜提供，收发和汽化均只修改实际参与的机柜
        void adjust(Coolant medium,boolean water,int delta) {
            for (var part:servers) {
                if (delta==0) return;
                if (part.coolant!=medium && (delta<0 || part.water>0 || part.steam>0)) continue;
                int before=water?part.water:part.steam;
                int change=delta>0?Math.min(delta,Math.max(0,tank(part.tier)-before)):Math.max(delta,-before);
                if (change==0) continue;
                part.coolant=medium;
                if (water) part.water+=change;
                else part.steam+=change;
                part.setChanged();
                delta-=change;
            }
        }

        boolean intact() {
            if (servers.length==0 || shape!=Shape.SINGLE && dirty) return false;
            for (var part:members) if (part.isRemoved() || part.bank!=this || !part.online) return false;
            return true;
        }

        // 只有从未组装过的整套机柜才补默认口，全关同样是一份有效的配置
        void preparePorts() {
            boolean fresh=true,signal=false,steam=false,power=false,water=false,network=false;
            for (var part:members) {
                var ports=part.profile(shape);
                boolean changed=ports==null;
                if (changed) {
                    ports=part.singleSides.clone();
                    if (shape==Shape.CLUSTER) part.clusterSides=ports;
                    else part.centerSides=ports;
                } else fresh=false;
                var front=part.getBlockState().getValue(Machines.FACING);
                for (int i=0;i<ports.length;i++) {
                    var face=MachinePorts.side(front,i);
                    int mode=MachinePortState.FULL_COMPUTE.current(ports[i]);
                    if (!shape.outside(origin,part.getBlockPos(),face)) mode=0;
                    // 搬入已配置的机柜时按装配顺序保留一个出口，复合面仍保留电力与网线
                    if (mode==MachinePortState.REDSTONE) {
                        if (signal || i<2 || part.getBlockPos().getY()!=origin.getY()) mode=0;
                        else signal=true;
                    } else if (MachinePortState.material(mode)==2) {
                        if (steam) mode=MachinePortState.SERVER.current(mode);
                        else steam=true;
                    }
                    changed|=mode!=ports[i];
                    ports[i]=mode;
                    power|=MachinePortState.power(mode);
                    water|=MachinePortState.material(mode)==1;
                    network|=MachinePortState.compute(mode);
                }
                if (changed) part.setChanged();
            }
            if (!fresh) return;
            int n=shape.width-1;
            if (!signal) preset(members[0],Direction.WEST,MachinePortState.REDSTONE);
            if (!steam) preset(members[members.length-1],Direction.UP,2);
            if (!power) preset(members[n],Direction.EAST,3);
            if (!water) preset(members[n*shape.width],Direction.WEST,1);
            if (!network) preset(members[shape.width*shape.width-1],Direction.EAST,MachinePortState.COMPUTE);
        }

        // 每柜朝向独立，优先选同一角的另一面，避开现有单机接线
        private void preset(Entity preferred,Direction wanted,int mode) {
            Entity best=null;
            int index=-1,priority=-1;
            for (var part:members) {
                var ports=part.profile(shape);
                var front=part.getBlockState().getValue(Machines.FACING);
                for (int i=0;i<ports.length;i++) {
                    if (ports[i]!=0) continue;
                    var face=MachinePorts.side(front,i);
                    if (mode==MachinePortState.REDSTONE && (i<2 || part.getBlockPos().getY()!=origin.getY())
                            || wanted==Direction.UP && face!=Direction.UP || !shape.outside(origin,part.getBlockPos(),face)) continue;
                    int score=(part==preferred?4:0)+(face==wanted?2:0)+(i>=2?1:0);
                    if (score>priority) {
                        priority=score;
                        best=part;
                        index=i;
                    }
                }
            }
            if (best!=null) best.profile(shape)[index]=mode;
        }

        // 同一刻的各台机柜和模拟请求共享信号采样，邻居或端口改变时立即重查
        boolean powered(Level level) {
            long now=level.getGameTime();
            if (signalTick!=now) {
                signalTick=now;
                signalHigh=scanSignal(level);
            }
            return signalHigh;
        }

        private boolean scanSignal(Level level) {
            for (var part:members) for (int i=0;i<part.sides.length;i++) {
                if (part.sides[i]!=MachinePortState.REDSTONE) continue;
                var face=MachinePorts.side(part.getBlockState().getValue(Machines.FACING),i);
                if (part.exterior(face) && MachineRedstone.powered(level,part.getBlockPos(),face)) return true;
            }
            return false;
        }

        int receive(long now,int requested,boolean simulate) {
            if (requested<=0 || !intact()) return 0;
            int capacity=servers[0].capacity(),rate=input(servers[0].tier),accepted=0;
            for (var part:servers) {
                int before=part.inputTick==now?part.received:0;
                int n=Math.min(requested-accepted,Math.min(capacity-part.energy,rate-before));
                if (n<=0) continue;
                accepted+=n;
                if (!simulate) {
                    part.energy+=n;
                    part.inputTick=now;
                    part.received=before+n;
                    part.setChanged();
                }
                if (accepted==requested) break;
            }
            return accepted;
        }

        // 构件只借出端口，每刻的进液和排气额度仍分别记在各台服务器上
        int coolant(long now,boolean inlet,int requested,boolean execute) {
            int available=0;
            for (var part:servers) {
                if (available>=requested) break;
                int used=part.coolantTick==now?(inlet?part.filled:part.vented):0;
                int taken=Math.min(requested-available,part.coolantRate()-used);
                if (taken<=0) continue;
                available+=taken;
                if (execute) {
                    if (part.coolantTick!=now) {
                        part.coolantTick=now;
                        part.filled=part.vented=0;
                    }
                    if (inlet) part.filled+=taken;
                    else part.vented+=taken;
                }
            }
            return available;
        }

        // 用本刻累计工作量向上取整，分十次请求和一次请求的总耗电相同
        int produce(long now,int requested,boolean simulate) {
            if (transferring || !intact() || !servers[0].redstoneAllowed()) return 0;
            int start=lastTick==now?used:0;
            if (lastTick!=now) {
                // 同刻改组不能让已参与运算的机柜再领一次预算
                for (var part:servers) if (part.workTick==now) return 0;
            }
            var medium=medium(true);
            if (shape!=Shape.SINGLE && (!compatible(medium) || start>0 && billed!=medium)) return 0;
            int max=budget(false);
            if (start>=max) return 0;
            int power=budget(true);
            int paid=(int)Math.ceilDiv((long)start*power,max);
            var first=servers[0];
            long available=stored();
            if (shape!=Shape.SINGLE) {
                int coolant=Math.min(first.water(),first.coolantCapacity()-first.steam());
                available=Math.min(available,Math.max(0,(long)coolant*medium.heat-first.heat[medium.ordinal()]));
            }
            int end=(int)Math.min(max,(available+paid)*max/power);
            int amount=Math.min(requested,end-start);
            if (amount<=0 || simulate) return Math.max(0,amount);
            used=start+amount;
            billed=medium;
            lastTick=now;
            int bill=(int)Math.ceilDiv((long)used*power,max)-paid;
            if (shape!=Shape.SINGLE && bill>0) {
                // 不同冷媒的热量零头独立记账，换液、分批请求均不能免单或跨介质制气
                int heat=first.heat[medium.ordinal()]+bill;
                first.heat[medium.ordinal()]=heat%medium.heat;
                first.setChanged();
                adjust(medium,true,-(heat/medium.heat));
                adjust(medium,false,heat/medium.heat);
            }
            for (var part:members) part.workTick=now;
            for (var part:servers) {
                int n=Math.min(bill,part.energy);
                if (n>0) {
                    part.energy-=n;
                    bill-=n;
                    part.setChanged();
                }
            }
            return amount;
        }
    }

    static final class Entity extends MachineLight implements MenuProvider {
        final int tier;
        final String kind;
        final RunningParts parts;
        final SimpleContainer magnet;
        private final int[] singleSides=new int[5];
        private int[] clusterSides,centerSides;
        int[] sides=singleSides;
        int energy;
        int water,steam;
        boolean pull,push;
        private Coolant coolant=Coolant.WATER;
        private final int[] heat=new int[3];
        private int waterIn,steamOut,cursor;
        private int filled,vented;
        private long fluidTick=Long.MIN_VALUE,coolantTick=Long.MIN_VALUE;
        private long inputTick=Long.MIN_VALUE,workTick=Long.MIN_VALUE,turnUntil=Long.MIN_VALUE;
        private int received;
        private Bank bank;
        private boolean online=true,lit;
        Shape shape=Shape.SINGLE;
        BlockPos origin;

        Entity(BlockPos pos,BlockState state) {
            super(TYPE.get(),pos,state);
            var unit=(Unit)state.getBlock();
            tier=unit.tier;
            kind=unit.kind;
            pull=push=usable(tier);
            parts=server() && usable(tier)?new RunningParts(this,KIND,tier):null;
            origin=pos;
            bank=new Bank(Shape.SINGLE,pos,this);
            if (parts!=null) parts.addListener(container->bank.chipsChanged());
            magnet=server() && tier==5?new SimpleContainer(1):null;
            if (magnet!=null) magnet.addListener(container->{
                bank.chipsChanged();
                setChanged();
            });
            bank.dirty=true;
        }

        String id() { return ids(kind).get(tier); }
        boolean server() { return KIND.equals(kind); }
        boolean assembled() { return server() || shape!=Shape.SINGLE; }
        boolean intact() { return bank.intact(); }
        boolean busy() { return bank.transferring; }
        int capacity() { return server()?ComputeServer.capacity(tier):0; }
        int rate() { return server()?work(tier,Shape.SINGLE):0; }
        int limit() { return bank.budget(false); }
        int size() { return shape.size(); }
        private int count() { return assembled()?shape.servers():0; }
        int totalStored() { return bank.stored(); }
        int totalCapacity() { return Math.max(totalStored(),ComputeServer.capacity(tier)*count()); }
        int totalInput() { return input(tier)*count(); }
        int totalCost() { return bank.budget(true); }
        boolean cooling() { return usable(tier) && shape!=Shape.SINGLE; }
        Coolant medium(boolean inlet) { return bank.medium(inlet); }
        boolean mixed() { return cooling() && !bank.compatible(medium(true)); }
        boolean magnetBay() { return magnet!=null && shape==Shape.CENTER && signalOwner()==this; }
        boolean enhanced() { return bank.magnet(); }
        int water() { return bank.fluid(true); }
        int steam() { return bank.fluid(false); }
        int coolantCapacity() { return tank(tier)*count(); }
        int coolantRate() { return assembled()?ComputeServer.coolantRate(tier):0; }
        MachinePortState portOptions() { return cooling()?MachinePortState.FULL_COMPUTE:MachinePortState.SERVER; }
        private int[] profile(Shape layout) {
            return switch (layout) {
                case SINGLE -> singleSides;
                case CLUSTER -> clusterSides;
                case CENTER -> centerSides;
            };
        }
        int side(int index) {
            if (!assembled() || shape!=Shape.SINGLE && !exterior(MachinePorts.side(getBlockState().getValue(Machines.FACING),index))) return 0;
            if (sides[index]==MachinePortState.REDSTONE && !signalFace(index)) return 0;
            return portOptions().current(sides[index]);
        }
        int flow() { return level!=null && bank.lastTick>=level.getGameTime()-1 && redstoneAllowed()?bank.used:0; }
        boolean turning() { return level!=null && tier<3 && level.getGameTime()<turnUntil; }
        boolean running() { return lit; }
        @Override int emission() { return lit?working(KIND,tier):idle(tier); }

        // 成组时由西北底角的主机保存开关，其余机柜拆出后沿用自己的单机设置
        @Override Entity signalOwner() { return bank.members[0]; }
        @Override boolean signalPort() { return cooling() && (level.isClientSide || !bank.dirty); }
        @Override boolean redstoneAllowed() {
            if (shape==Shape.SINGLE) return super.redstoneAllowed();
            int mode=signalOwner().redstoneMode;
            return !bank.dirty && (mode==0 || bank.powered(level)==(mode==1));
        }

        boolean exterior(Direction face) {
            if (face==null || !assembled()) return false;
            if (shape==Shape.SINGLE) return true;
            if (level!=null && !level.isClientSide && bank.dirty) return false;
            return face!=getBlockState().getValue(Machines.FACING) && shape.outside(origin,worldPosition,face);
        }

        int mode(Direction face) {
            if (!usable(tier) || level==null || !online || isRemoved() || !exterior(face)) return 0;
            var front=getBlockState().getValue(Machines.FACING);
            for (int i=0;i<sides.length;i++) if (face==MachinePorts.side(front,i)) return side(i);
            return 0;
        }

        boolean hasOutput() {
            var front=getBlockState().getValue(Machines.FACING);
            for (int i=0;i<sides.length;i++)
                if (MachinePortState.compute(sides[i]) && exterior(MachinePorts.side(front,i))) return true;
            return false;
        }

        private boolean signalFace(int index) {
            return index>=2 && worldPosition.getY()==origin.getY() && signalPort();
        }

        private boolean available(int index,int mode) {
            boolean signal=mode==MachinePortState.REDSTONE;
            if (signal && !signalFace(index)) return false;
            if (!signal && MachinePortState.material(mode)!=2) return true;
            for (var part:bank.members) for (int i=0;i<part.sides.length;i++) {
                if (part==this && i==index) continue;
                if (signal?part.sides[i]==MachinePortState.REDSTONE:MachinePortState.material(part.sides[i])==2) return false;
            }
            return true;
        }

        int nextPort(int index,boolean reverse) {
            var options=portOptions();
            int next=side(index);
            do next=options.next(next,reverse,signalFace(index));
            while (!available(index,next));
            return next;
        }

        void setPort(int index,int mode) {
            if (!usable(tier) || index<0 || index>=sides.length || level==null || level.isClientSide
                    || isRemoved() || !exterior(MachinePorts.side(getBlockState().getValue(Machines.FACING),index))) return;
            int next=portOptions().current(mode);
            if (sides[index]==next || !available(index,next)) return;
            sides[index]=next;
            bank.signalTick=Long.MIN_VALUE;
            invalidateCapabilities();
            MachinePortState.changed(this,index);
            setChanged();
            updateLight(true);
        }

        void setActive(boolean pull,boolean push) {
            if (!cooling() || level==null || level.isClientSide || isRemoved()) return;
            this.pull=pull;
            this.push=push;
            setChanged();
            updateLight(true);
        }

        @Override public void setBlockState(BlockState state) {
            var old=getBlockState();
            super.setBlockState(state);
            if (level==null || level.isClientSide || old.getValue(Machines.FACING)==state.getValue(Machines.FACING)) return;
            bank.signalTick=Long.MIN_VALUE;
            if (shape!=Shape.SINGLE) bank.dirty=true;
            invalidateCapabilities();
            for (var face:Direction.Plane.HORIZONTAL) {
                MachinePortState.dirty(level,worldPosition.relative(face));
                MachineRedstone.refreshWire(this,face);
            }
        }

        private IEnergyStorage power(Direction face) {
            if (!MachinePortState.power(mode(face))) return null;
            return new IEnergyStorage() {
                @Override public boolean canReceive() { return MachinePortState.power(mode(face)) && bank.intact(); }
                @Override public boolean canExtract() { return false; }
                @Override public int extractEnergy(int amount,boolean simulate) { return 0; }
                @Override public int getEnergyStored() { return canReceive()?totalStored():0; }
                @Override public int getMaxEnergyStored() { return canReceive()?totalCapacity():0; }
                @Override public int receiveEnergy(int amount,boolean simulate) {
                    if (!canReceive() || !simulate && level.isClientSide) return 0;
                    return bank.receive(level.getGameTime(),amount,simulate);
                }
            };
        }

        private boolean open(Direction face,boolean inlet) {
            return cooling() && MachinePortState.material(mode(face))==(inlet?1:2)
                    && bank.intact();
        }

        private int remaining(boolean inlet) {
            return remaining(inlet,inlet?coolantCapacity()-water():steam());
        }

        private int remaining(boolean inlet,int amount) {
            long now=level.getGameTime();
            if (fluidTick!=now) {
                fluidTick=now;
                waterIn=steamOut=0;
            }
            int limit=coolantRate()-(inlet?waterIn:steamOut);
            return bank.coolant(now,inlet,Math.min(limit,amount),false);
        }

        private void transfer(Coolant medium,boolean inlet,int amount) {
            bank.coolant(level.getGameTime(),inlet,amount,true);
            if (inlet) waterIn+=amount;
            else steamOut+=amount;
            bank.adjust(medium,inlet,inlet?amount:-amount);
        }

        // 机柜重组后可能依次显示多种余液，旧面板的点击不能清掉下一种
        boolean discardCoolant(ServerPlayer player,Coolant expected) {
            if (!cooling() || busy() || !intact() || level!=player.serverLevel() || medium(true)!=expected) return false;
            int amount=water();
            if (amount<=0) return false;
            for (var part:bank.servers)
                if (part.coolant==expected && part.water>0 && !level.mayInteract(player,part.getBlockPos())) return false;
            bank.adjust(expected,true,-amount);
            return true;
        }

        // 便携罐用同一套端口限额。仅在面板上允许取回余液，不让自动化从进液口反抽。
        boolean decant(ItemStack tank,boolean inlet,boolean deposit) {
            if (!cooling() || busy() || !intact() || level==null || level.isClientSide || !PhaseTank.valid(tank)) return false;
            var port=tank.getCapability(Capabilities.FluidHandler.ITEM);
            if (port==null) return false;
            if (deposit) {
                if (!inlet) return false;
                var contents=PhaseTank.contents(tank);
                var type=bank.accepts(contents);
                if (type==null) return false;
                int amount=Math.min(remaining(true),contents.getAmount());
                if (amount<=0 || port.drain(contents.copyWithAmount(amount),IFluidHandler.FluidAction.EXECUTE).getAmount()!=amount)
                    return false;
                transfer(type,true,amount);
            } else {
                var type=medium(inlet);
                int available=inlet?water():steam();
                // 液体及气体回收均占用排出额度
                int amount=remaining(false,available);
                if (amount<=0) return false;
                int moved=port.fill(new FluidStack(type.fluid(inlet),amount),IFluidHandler.FluidAction.EXECUTE);
                if (moved<=0) return false;
                bank.coolant(level.getGameTime(),false,moved,true);
                steamOut+=moved;
                bank.adjust(type,inlet,-moved);
            }
            return true;
        }

        IFluidHandler fluid(Direction face) {
            boolean inlet=MachinePortState.material(mode(face))==1;
            return open(face,inlet)?new Port(this,face,inlet):null;
        }

        // 同一机柜的多个外露面共享本刻额度，主动传输时禁止同一阵列重入
        private void neighbors() {
            if (!cooling() || bank.transferring || !MachinePortState.transfers(sides,pull,push)
                    || !bank.intact() || !redstoneAllowed()) return;
            int first=cursor;
            var front=getBlockState().getValue(Machines.FACING);
            for (int i=0;i<sides.length;i++) {
                int index=(i+first)%sides.length;
                int kind=MachinePortState.material(sides[index]);
                boolean inlet=kind==1;
                if (kind==0 || !(inlet?pull:push)) continue;
                var side=MachinePorts.side(front,index);
                if (!exterior(side)) continue;
                int limit=remaining(inlet);
                if (limit<=0) continue;
                var pos=worldPosition.relative(side);
                if (!level.hasChunkAt(pos)) continue;
                var other=inlet?level.getCapability(Capabilities.FluidHandler.BLOCK,pos,side.getOpposite())
                        :ReactorGases.neighbor(level,pos,side.getOpposite());
                if (other==null || !open(side,inlet)) continue;
                var owner=bank;
                owner.transferring=true;
                try {
                    int moved=0;
                    var type=medium(inlet);
                    if (inlet) {
                        for (var candidate:PRIORITY) {
                            if (!owner.compatible(candidate)) continue;
                            var liquid=other.drain(new FluidStack(candidate.fluid(true),limit),IFluidHandler.FluidAction.EXECUTE);
                            if (liquid.isEmpty()) continue;
                            type=candidate;
                            if (type.matches(liquid,true)) moved=Math.min(limit,liquid.getAmount());
                            if (liquid.getAmount()>moved)
                                other.fill(liquid.copyWithAmount(liquid.getAmount()-moved),IFluidHandler.FluidAction.EXECUTE);
                            break;
                        }
                    } else {
                        moved=Math.clamp(other.fill(new FluidStack(type.fluid(false),limit),
                                IFluidHandler.FluidAction.EXECUTE),0,limit);
                    }
                    if (moved>0) {
                        transfer(type,inlet,moved);
                        if (cursor==first) cursor=(index+1)%sides.length;
                    }
                } finally {
                    owner.transferring=false;
                }
            }
        }

        @Override public void onLoad() {
            online=true;
            bank.dirty=true;
            super.onLoad();
        }
        @Override public void setRemoved() {
            online=false;
            bank.dirty=true;
            super.setRemoved();
        }
        @Override public void onChunkUnloaded() {
            online=false;
            bank.dirty=true;
            super.onChunkUnloaded();
        }

        private void tick() {
            if (!online || isRemoved()) return;
            if (bank.dirty || bank.members[0]==this && (level.getGameTime()+worldPosition.asLong())%40==0) rebuild();
            neighbors();
            boolean active=assembled() && workTick>=level.getGameTime()-4 && redstoneAllowed();
            if (active!=lit) {
                lit=active;
                updateLight(true);
            }
        }

        private Entity at(BlockPos pos) {
            var chunk=level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
            return chunk!=null && chunk.getBlockEntity(pos) instanceof Entity e
                    && e.tier==tier && e.online && !e.isRemoved()?e:null;
        }

        // 从本机向西、向下、向北找最小角，任何轴超过较大结构的尺寸立即拒绝
        private Bank detect() {
            BlockPos low=worldPosition;
            for (var side:List.of(Direction.WEST,Direction.DOWN,Direction.NORTH)) {
                int extent=1;
                while (at(low.relative(side))!=null) {
                    if (++extent>Shape.CENTER.width) return null;
                    low=low.relative(side);
                }
            }
            if (at(low.east())==null || at(low.south())==null || at(low.above())==null) return null;
            Shape candidate=at(low.east(2))==null?Shape.CLUSTER:Shape.CENTER;
            var members=new Entity[candidate.size()];
            int n=0;
            for (int y=0;y<candidate.height;y++) for (int z=0;z<candidate.width;z++) for (int x=0;x<candidate.width;x++) {
                BlockPos pos=low.offset(x,y,z);
                Entity part=at(pos);
                if (part==null || !part.kind.equals(candidate.kind(x,y,z))
                        || x==0 && at(pos.west())!=null || x==candidate.width-1 && at(pos.east())!=null
                        || z==0 && at(pos.north())!=null || z==candidate.width-1 && at(pos.south())!=null
                        || y==0 && at(pos.below())!=null || y==candidate.height-1 && at(pos.above())!=null) return null;
                members[n++]=part;
            }
            return new Bank(candidate,low,members);
        }

        private void rebuild() {
            var found=detect();
            if (found==null) {
                if (bank.shape==Shape.SINGLE) {
                    bank.dirty=false;
                    if (getBlockState().getValue(FORMED)) join(bank);
                } else {
                    var previous=bank;
                    for (var part:previous.members)
                        if (part.online && !part.isRemoved() && part.bank==previous)
                            part.join(new Bank(Shape.SINGLE,part.worldPosition,part));
                }
            } else if (bank.shape==found.shape && bank.origin.equals(found.origin)
                    && java.util.Arrays.equals(bank.members,found.members) && bank.intact()) {
                bank.dirty=false;
            } else {
                if (usable(tier)) found.preparePorts();
                for (var part:found.members) part.join(found);
            }
        }

        private void join(Bank next) {
            if (bank!=next) bank.dirty=true;
            bank=next;
            shape=next.shape;
            origin=next.origin;
            sides=usable(tier)?profile(shape):singleSides;
            var state=getBlockState();
            boolean formed=shape!=Shape.SINGLE;
            if (state.getValue(FORMED)!=formed) level.setBlock(worldPosition,state.setValue(FORMED,formed),Block.UPDATE_CLIENTS);
            invalidateCapabilities();
            for (var face:Direction.values()) MachinePortState.dirty(level,worldPosition.relative(face));
            for (var face:Direction.Plane.HORIZONTAL) MachineRedstone.refreshWire(this,face);
            updateLight(true);
        }

        @Override public Component getDisplayName() { return getBlockState().getBlock().getName(); }

        @Override public ComputeServerMenu createMenu(int id,Inventory inv,Player player) {
            return new ComputeServerMenu(id,inv,this,tier);
        }

        @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider lookup) {
            super.saveAdditional(tag,lookup);
            if (!server()) tag.putString("ServerPart",kind);
            if (usable(tier)) {
                if (server()) {
                    parts.save(tag,lookup);
                    tag.putInt("Energy",energy);
                    if (water>0) tag.putInt("Water",water);
                    if (steam>0) tag.putInt("Steam",steam);
                    if (water>0 || steam>0) tag.putByte("Coolant",(byte)coolant.ordinal());
                    if (heat[0]>0) tag.putInt("CoolingHeat",heat[0]);
                    if (heat[1]>0) tag.putInt("NitrogenHeat",heat[1]);
                    if (heat[2]>0) tag.putInt("HeliumHeat",heat[2]);
                    if (magnet!=null && !magnet.isEmpty()) tag.put("CryogenicMagnet",magnet.getItem(0).save(lookup));
                }
                tag.putIntArray("Sides",singleSides.clone());
                if (clusterSides!=null) tag.putIntArray("ClusterSides",clusterSides.clone());
                if (centerSides!=null) tag.putIntArray("CenterSides",centerSides.clone());
                tag.putBoolean("Pull",pull);
                tag.putBoolean("Push",push);
            }
        }

        @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider lookup) {
            super.loadAdditional(tag,lookup);
            bank.signalTick=Long.MIN_VALUE;
            if (tag.contains("Ports")) {
                int ports=tag.getInt("Ports");
                MachinePortState.decode(ports,sides);
                pull=usable(tier) && (ports&1024)!=0;
                push=usable(tier) && (ports&2048)!=0;
                lit=tag.getBoolean("Running");
                if (parts!=null) parts.receive(tag);
                int volume=tag.getByte("ArraySize");
                shape=volume==Shape.CLUSTER.size()?Shape.CLUSTER:volume==Shape.CENTER.size()?Shape.CENTER:Shape.SINGLE;
                origin=BlockPos.of(tag.getLong("ArrayOrigin"));
            } else {
                boolean valid=usable(tier) && kind.equals(savedKind(tag));
                boolean stores=valid && server();
                if (stores) {
                    parts.load(tag,lookup);
                    bank.chipsChanged();
                }
                energy=stores?Math.max(0,tag.getInt("Energy")):0;
                water=stores?Math.max(0,tag.getInt("Water")):0;
                steam=stores?Math.max(0,tag.getInt("Steam")):0;
                coolant=Coolant.byId(tag.getByte("Coolant"));
                heat[0]=stores?Math.clamp(tag.getInt("CoolingHeat"),0,COOLING-1):0;
                heat[1]=stores?Math.clamp(tag.getInt("NitrogenHeat"),0,Coolant.NITROGEN.heat-1):0;
                heat[2]=stores?Math.clamp(tag.getInt("HeliumHeat"),0,Coolant.HELIUM.heat-1):0;
                if (magnet!=null) {
                    var item=ItemStack.parseOptional(lookup,tag.getCompound("CryogenicMagnet"));
                    magnet.setItem(0,stores && item.is(MachineGuide.item("cryogenic_magnet"))?item.copyWithCount(1):ItemStack.EMPTY);
                }
                // 旧机柜只写开启的方向，已有单向设置时另一方向仍按关闭读取
                boolean preset=valid && !tag.contains("Pull") && !tag.contains("Push");
                pull=preset || valid && tag.getBoolean("Pull");
                push=preset || valid && tag.getBoolean("Push");
                var saved=tag.getIntArray("Sides");
                for (int i=0;i<singleSides.length;i++)
                    singleSides[i]=valid && saved.length==singleSides.length?MachinePortState.FULL_COMPUTE.current(saved[i]):0;
                var small=tag.getIntArray("ClusterSides");
                var large=tag.getIntArray("CenterSides");
                clusterSides=valid && small.length==singleSides.length?small.clone():null;
                centerSides=valid && large.length==singleSides.length?large.clone():null;
                sides=singleSides;
                if (shape!=Shape.SINGLE) bank.dirty=true;
            }
        }

        @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup) {
            var tag=new CompoundTag();
            tag.putInt("Ports",MachinePortState.encode(sides,pull,push));
            tag.putBoolean("Running",lit);
            if (parts!=null) parts.send(tag);
            tag.putByte("ArraySize",(byte)size());
            tag.putLong("ArrayOrigin",origin.asLong());
            return withLight(tag);
        }

        @Override public ClientboundBlockEntityDataPacket getUpdatePacket() {
            return ClientboundBlockEntityDataPacket.create(this);
        }
    }

    // 端口只记录面向和方向，使用时重新检查机组，防止拆机或换面后旧能力继续生效
    record Port(Entity machine,Direction face,boolean inlet) implements IFluidHandler {
        private boolean open() { return !machine.bank.transferring && machine.open(face,inlet); }
        @Override public int getTanks() { return 1; }
        @Override public int getTankCapacity(int tank) {
            return tank==0 && open()?Math.max(machine.coolantCapacity(),inlet?machine.water():machine.steam()):0;
        }
        @Override public FluidStack getFluidInTank(int tank) {
            if (tank!=0 || !open()) return FluidStack.EMPTY;
            int amount=inlet?machine.water():machine.steam();
            return amount==0?FluidStack.EMPTY:new FluidStack(machine.medium(inlet).fluid(inlet),amount);
        }
        @Override public boolean isFluidValid(int tank,FluidStack stack) {
            return inlet && tank==0 && open() && machine.bank.accepts(stack)!=null;
        }
        @Override public int fill(FluidStack stack,FluidAction action) {
            if (!inlet || !open() || action.execute() && machine.getLevel().isClientSide) return 0;
            var medium=machine.bank.accepts(stack);
            if (medium==null) return 0;
            int accepted=Math.min(stack.getAmount(),machine.remaining(true));
            if (action.execute() && accepted>0) machine.transfer(medium,true,accepted);
            return accepted;
        }
        @Override public FluidStack drain(FluidStack stack,FluidAction action) {
            return !inlet && open() && machine.medium(false).matches(stack,false)?drain(stack.getAmount(),action):FluidStack.EMPTY;
        }
        @Override public FluidStack drain(int max,FluidAction action) {
            if (inlet || !open() || action.execute() && machine.getLevel().isClientSide) return FluidStack.EMPTY;
            int amount=Math.min(max,machine.remaining(false));
            if (amount<=0) return FluidStack.EMPTY;
            var type=machine.medium(false);
            if (action.execute()) machine.transfer(type,false,amount);
            return new FluidStack(type.fluid(false),amount);
        }
    }
}
