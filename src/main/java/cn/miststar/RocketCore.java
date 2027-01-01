package cn.miststar;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.wrapper.InvWrapper;

final class RocketCore extends BlockEntity {
    static final ModelProperty<Boolean> ASSEMBLED=new ModelProperty<>();
    private static final ModelData COVERED=ModelData.builder().with(ASSEMBLED,true).build();
    static final int HYDROGEN=32000,OXYGEN=16000,ENERGY=512000,ASSEMBLY=120,GUIDANCE=100,OUTPUT=6;
    static final int BOARDING_RANGE=10;
    static final int INCOMPLETE=0,WAIT=1,NO_POWER=2,NO_COMPUTE=3,WORK=4,FULL=5,NO_FUEL=6,
            NO_TOWEL=7,READY=8,FLYING=9,ALIGN=10,NO_ROUTE=11,AWAITING=12;
    final boolean pad,lander;
    final int kind;
    final SimpleContainer cargo;
    final InvWrapper items;
    final IEnergyStorage power=new Power();
    final IFluidHandler fuel=new Fuel();
    final RocketPorts ports;
    private final String name;
    private boolean complete,running,assembling;
    private BlockPos blocked;
    private long inspectAt;
    private boolean firstInspection=true,supportsRaised;
    private final ComputeLoad credit=new ComputeLoad();
    private int stored,hydrogen,oxygen,selection,progress,total=1,stage,phase;
    private float before;
    private long sampledAt;
    private long liftoff=-1;
    private long preparedUntil=-1;
    private String route="";
    private final List<UUID> crew=new ArrayList<>();
    private final List<Spaceflight.Seat> hatches=new ArrayList<>();
    private UUID operator;
    // 着陆时剩下半份舱载推进剂，只够一次返航，不接入发射台的液氢、液氧储罐。
    private static final int RETURN_PERCENT=50;
    private static final String RETURN="LanderReturn",PILOT="miststar:lander_pilot",VESSEL="miststar:lander_flight";
    private record ReturnTrip(UUID pilot,UUID vessel,String moon,ResourceKey<Level> world,BlockPos center) {}
    private ReturnTrip trip;
    private boolean showReturnFuel;

    RocketCore(BlockPos pos,BlockState state) {
        super(Rocket.TYPE.get(),pos,state);
        name=((Rocket.Control)state.getBlock()).id;
        kind=RocketPlan.IDS.indexOf(name);
        pad=RocketPlan.PAD.equals(name);
        lander=Rocket.LANDER.equals(name);
        ports=lander?null:new RocketPorts(this);
        cargo=new SimpleContainer(lander?9:7) {
            @Override public boolean stillValid(Player player) {
                return !isRemoved() && player.level()==level && level.getBlockEntity(worldPosition)==RocketCore.this
                        && player.canInteractWithBlock(worldPosition,0) && level.mayInteract(player,worldPosition)
                        && player.isAlive() && !player.isSpectator();
            }
        };
        cargo.addListener(c->setChanged());
        items=new InvWrapper(cargo) {
            @Override public boolean isItemValid(int slot,ItemStack stack) {
                return !isRemoved() && (lander || slot>=0 && slot<OUTPUT && automaticInput(slot,stack));
            }
            @Override public ItemStack insertItem(int slot,ItemStack stack,boolean simulate) {
                return isItemValid(slot,stack)?super.insertItem(slot,stack,simulate):stack;
            }
            @Override public ItemStack extractItem(int slot,int count,boolean simulate) {
                return isRemoved() || !lander && (pad || slot!=OUTPUT)?ItemStack.EMPTY:super.extractItem(slot,count,simulate);
            }
        };
    }

    String id() { return name; }
    Direction facing() { return getBlockState().getValue(Machines.FACING); }
    @Override public ModelData getModelData() { return complete && !lander?COVERED:ModelData.EMPTY; }
    boolean formed() { return complete; }
    boolean active() { return running; }
    float progress() { return (float)progress/Math.max(1,total); }
    float visualProgress(float partial) {
        float now=progress();
        if (level==null || now<before || !running) return now;
        return net.minecraft.util.Mth.lerp(Math.clamp((level.getGameTime()-sampledAt+partial)/10f,0f,1f),before,now);
    }
    int stages() { return flightTime()>=Spaceflight.IGNITION?RocketPlan.STAGES.size():stage; }
    boolean assembling() { return assembling; }
    boolean prepared() { return preparedUntil>=0 && liftoff<0; }
    BlockPos center() { return RocketPlan.at(worldPosition.below(),facing(),0,0,8); }

    void armReturn(ServerPlayer player,ResourceKey<Level> world,BlockPos center) {
        if (!lander || trip!=null || center==null || world!=Transit.STAR && world!=Level.OVERWORLD
                || !present(player) || !Transit.lunar(level)) return;
        var target=player.server.getLevel(world);
        if (target==null || target.isOutsideBuildHeight(center) || !target.getWorldBorder().isWithinBounds(center)) return;
        // 只认成功部署时 LanderRecovery.bind 留在本舱的驾驶员与航次。离开卫星不会抹去资格。
        var data=getPersistentData();
        if (!data.hasUUID(VESSEL) || !data.hasUUID(PILOT) || !data.getUUID(PILOT).equals(player.getUUID())) return;
        trip=new ReturnTrip(player.getUUID(),data.getUUID(VESSEL),level.dimension().location().toString(),world,center.immutable());
        setChanged();
        send();
    }

    private boolean present(ServerPlayer player) {
        return !isRemoved() && player.level()==level && player.isAlive() && !player.isRemoved() && !player.isSpectator()
                && level.hasChunkAt(worldPosition) && level.getBlockEntity(worldPosition)==this;
    }

    private boolean bound() {
        if (trip==null) return false;
        var data=getPersistentData();
        return data.hasUUID(PILOT) && trip.pilot.equals(data.getUUID(PILOT))
                && data.hasUUID(VESSEL) && trip.vessel.equals(data.getUUID(VESSEL));
    }

    boolean hasReturnFuel() {
        return lander && !isRemoved() && level!=null && Transit.lunar(level)
                && (level.isClientSide?showReturnFuel:bound() && trip.moon.equals(level.dimension().location().toString()));
    }

    boolean returnReady(ServerPlayer player) {
        return hasReturnFuel() && trip!=null && trip.pilot.equals(player.getUUID()) && present(player)
                && player.mayBuild() && player.server.getLevel(trip.world)!=null;
    }

    BlockPos returnCenter() { return trip==null?null:trip.center; }
    ResourceKey<Level> returnWorld() { return trip==null?null:trip.world; }

    int flightTime() {
        if (liftoff<0 || level==null) return -1;
        long age=level.getGameTime()-liftoff;
        return age<0 || age>=Spaceflight.ORBIT?-1:(int)age;
    }

    static int demand(int kind) { return switch(kind) { case 0 -> 32; case 1 -> 64; case 2 -> 96; case 3 -> 128; case 4 -> 256; default -> 0; }; }
    int demand() { return demand(kind); }
    static int draw(int kind) { return 128*(kind+1); }

    private static boolean protectedCargo(ItemStack stack) {
        return (stack.has(DataComponents.CONTAINER) || stack.has(DataComponents.BLOCK_ENTITY_DATA))
                && stack.is(Rocket.get(Rocket.LANDER));
    }

    static boolean accepts(String id,int slot,ItemStack stack) {
        if (protectedCargo(stack)) return false;
        if (slot==OUTPUT) return RocketPlan.PAD.equals(id) && !destination(stack).isEmpty();
        if (RocketPlan.PAD.equals(id)) {
            for (var part:RocketPlan.STAGES) if (stack.is(Rocket.get(part))) return true;
        } else {
            for (var recipe:Rocket.recipes(id)) for (var input:recipe.inputs()) if (input.is(stack.getItem())) return true;
        }
        return false;
    }

    // 管线只补充当前工单需要的品种。每种料在六格中保留一格，避免先到的散件占满进料仓
    private boolean automaticInput(int slot,ItemStack incoming) {
        if (incoming.isEmpty() || protectedCargo(incoming)) return false;
        for (int i=0;i<OUTPUT;i++)
            if (i!=slot && cargo.getItem(i).is(incoming.getItem()) && !protectedCargo(cargo.getItem(i))) return false;
        if (pad) return accepts(name,slot,incoming);
        for (var input:Rocket.recipes(name).get(selection).inputs()) if (input.is(incoming.getItem())) return true;
        return false;
    }

    static String destination(ItemStack stack) {
        return stack.is(Miststar.TOWEL.get()) && PrismaticTowel.locked(stack)?Transit.towelRoute(stack):"";
    }

    static Component safety(Player player,String destination) {
        var status=Suit.safety(player,destination);
        var terminal=Miststar.PDA.get();
        if (player.isHolding(terminal) || player.getInventory().countItem(terminal)>0) return status;
        return status.copy().append("\n").append(Rocket.text("pack_pda").copy().withColor(0xff976f));
    }

    int data(int index) {
        return switch(index) {
            case RocketMenu.PHASE -> phase;
            case RocketMenu.FE_LOW -> stored&32767;
            case RocketMenu.FE_HIGH -> stored>>15;
            case RocketMenu.HYDROGEN -> hydrogen;
            case RocketMenu.OXYGEN -> oxygen;
            case RocketMenu.PROGRESS -> progress;
            case RocketMenu.TOTAL -> total;
            case RocketMenu.SELECTION -> selection;
            case RocketMenu.STAGE -> stages();
            case RocketMenu.FLIGHT -> flightTime();
            case RocketMenu.CREW -> crew.size();
            case RocketMenu.PREPARED -> prepared()?1:0;
            case RocketMenu.ASSEMBLING -> assembling?1:0;
            default -> 0;
        };
    }

    void inspect() {
        blocked=RocketPlan.obstruction(level,worldPosition.below(),facing(),name);
        if (blocked==null) blocked=ports.bind();
        boolean before=complete;
        boolean raised=pad && stages()>0;
        boolean update=blocked==null && (firstInspection || !before || raised!=supportsRaised);
        if (update) blocked=RocketShell.install(this);
        if (blocked!=null) {
            ports.detach();
            if ((before || firstInspection || update) && level instanceof ServerLevel server)
                RocketShell.clear(server,worldPosition,facing(),name,null);
        }
        firstInspection=false;
        supportsRaised=raised;
        complete=blocked==null;
        inspectAt=level.getGameTime()+40+Math.floorMod(worldPosition.hashCode(),11);
        if (before!=complete) {
            ports.refresh();
            send();
        }
    }

    void disconnected(BlockPos missing) {
        blocked=missing.immutable();
        complete=false;
        if (level instanceof ServerLevel server) RocketShell.clear(server,worldPosition,facing(),name,null);
        if (level instanceof ServerLevel && (prepared() || !crew.isEmpty())) abort();
        inspectAt=0;
        ports.detach();
        ports.refresh();
        send();
    }

    @Override public void onChunkUnloaded() {
        if (level instanceof ServerLevel && (prepared() || !crew.isEmpty())) abort();
        if (ports!=null) ports.detach();
        super.onChunkUnloaded();
    }

    @Override public void setRemoved() {
        if (ports!=null) ports.detach();
        super.setRemoved();
    }

    @Override public void setBlockState(BlockState state) {
        if (ports!=null && complete && state!=getBlockState()) disconnected(worldPosition);
        super.setBlockState(state);
    }

    Component fault() {
        if (blocked==null) return Rocket.text("ok");
        return Rocket.text("fault",blocked.getX(),blocked.getY(),blocked.getZ());
    }

    void visit(ServerPlayer player) {
        operator=player.getUUID();
    }

    void select(int delta) {
        selection=Math.floorMod(selection+delta,Rocket.recipes(name).size());
        progress=0;
        credit.reset();
        setChanged();
    }

    private boolean has(Item input,int need) {
        for (int i=0;i<OUTPUT;i++) {
            var stack=cargo.getItem(i);
            if (stack.is(input) && !protectedCargo(stack)) need-=stack.getCount();
            if (need<=0) return true;
        }
        return false;
    }

    private void take(ItemStack input) {
        int left=input.getCount();
        for (int i=0;i<OUTPUT && left>0;i++) {
            var stack=cargo.getItem(i);
            if (stack.is(input.getItem()) && !protectedCargo(stack)) left-=cargo.removeItem(i,left).getCount();
        }
    }

    void send() {
        if (level!=null && !level.isClientSide) level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),Block.UPDATE_CLIENTS);
    }

    void tick() {
        if (level.getGameTime()>=inspectAt) inspect();
        int next=advance();
        if (pad && complete && supportsRaised!=(stages()>0)) inspect();
        boolean on=next==WORK || next==ALIGN || next==FLYING;
        phase=next;
        if (on!=running || on && (level.getGameTime()+worldPosition.asLong())%10==0) {
            running=on;
            send();
        }
    }

    private Item nextStage() { return Rocket.get(RocketPlan.STAGES.get(stage)); }

    // 每枚火箭只接受一次组装指令。待料、断电和区块卸载保留本次指令，回收件只进仓
    boolean startAssembly(ServerPlayer player) {
        if (!pad || assembling || liftoff>=0 || stage>=RocketPlan.STAGES.size() || !has(nextStage(),1)) return false;
        String dest=destination(cargo.getItem(OUTPUT));
        if (!dest.isEmpty() && !Transit.rocketRoute(level,dest)) return false;
        inspect();
        if (!complete) return false;
        if (Lander.arriving(this)) {
            player.displayClientMessage(Rocket.text("landing_reserved"),false);
            return false;
        }
        assembling=true;
        setChanged();
        return true;
    }

    private int advance() {
        if (liftoff>=0) return countdown();
        if (prepared()) {
            if (!complete || !primed() || crew.isEmpty() && level.getGameTime()>=preparedUntil
                    || !crew.isEmpty() && !refreshCrew()) abort();
            else return READY;
        }
        if (!complete) return INCOMPLETE;
        boolean guidance=pad && stage==RocketPlan.STAGES.size();
        String dest=pad?destination(cargo.getItem(OUTPUT)):"";
        if (!dest.isEmpty() && !Transit.rocketRoute(level,dest)) return NO_ROUTE;
        var recipe=pad?null:Rocket.recipes(name).get(selection);
        if (guidance) {
            if (hydrogen<HYDROGEN || oxygen<OXYGEN) return NO_FUEL;
            if (!dest.equals(route)) {
                route=dest;
                progress=0;
                setChanged();
            }
            if (route.isEmpty()) return NO_TOWEL;
            total=GUIDANCE;
            if (progress>=total) return READY;
        } else if (pad) {
            total=ASSEMBLY;
            if (!has(nextStage(),1)) return WAIT;
            if (!assembling) return AWAITING;
        } else {
            total=recipe.ticks();
            for (var input:recipe.inputs()) if (!has(input.getItem(),input.getCount())) return WAIT;
            var out=cargo.getItem(OUTPUT);
            if (!out.isEmpty() && (!ItemStack.isSameItemSameComponents(out,recipe.result())
                    || out.getCount()+recipe.result().getCount()>out.getMaxStackSize())) return FULL;
        }
        if (stored<draw(kind)) return NO_POWER;
        int advance=credit.advance(this,demand(),1);
        if (advance<0) return NO_COMPUTE;
        if (advance==0) {
            setChanged();
            return guidance?ALIGN:WORK;
        }
        if (progress+1>=total) {
            inspect();
            if (!complete) return INCOMPLETE;
        }
        stored-=draw(kind);
        progress++;
        setChanged();
        if (guidance) return progress==total?READY:ALIGN;
        if (progress<total) return WORK;
        if (pad) {
            take(new ItemStack(nextStage()));
            stage++;
            if (stage==RocketPlan.STAGES.size()) assembling=false;
            level.playSound(null,worldPosition,SoundEvents.IRON_DOOR_CLOSE,SoundSource.BLOCKS,1,.65f);
        } else {
            for (var input:recipe.inputs()) take(input);
            var out=cargo.getItem(OUTPUT);
            if (out.isEmpty()) cargo.setItem(OUTPUT,recipe.result().copy());
            else out.grow(recipe.result().getCount());
            if (kind==2 && operator!=null && level.getPlayerByUUID(operator) instanceof ServerPlayer owner)
                Wildlife.award(owner,"rocket_engine");
        }
        progress=0;
        send();
        return WORK;
    }

    // 面板只开放登舱区。空置两分钟后收起，未点火的准备状态不存档。
    boolean prepare(ServerPlayer p) {
        if (!pad || p.level()!=level || liftoff>=0 || !withinBoardingRange(p,worldPosition) || !Spaceflight.ready(p)) return false;
        if (!cargo.stillValid(p) && !(p.containerMenu instanceof RocketMenu menu && menu.core==this && menu.stillValid(p)))
            return false;
        inspect();
        if (!complete || !primed() || p.server.getLevel(Transit.MOONS.get(route))==null) {
            p.displayClientMessage(Rocket.text("check"),true);
            return false;
        }
        if (!prepared() && !Spaceflight.open(this,hatches)) return false;
        preparedUntil=level.getGameTime()+2400;
        p.closeContainer();
        p.displayClientMessage(safety(p,route),false);
        p.displayClientMessage(Rocket.text("prepared"),false);
        send();
        return true;
    }

    boolean board(ServerPlayer player,Spaceflight.Seat hatch) {
        if (!prepared() || isRemoved() || !hatches.contains(hatch) || !hatch.reachable(player)
                || !level.mayInteract(player,worldPosition) || !Spaceflight.ready(player)) return false;
        if (crew.size()>=4) {
            player.displayClientMessage(Rocket.text("full_crew"),true);
            return false;
        }
        inspect();
        if (!complete || !primed() || crew.contains(player.getUUID())) return false;
        if (!Spaceflight.board(player,this,route,crew.isEmpty())) return false;
        crew.add(player.getUUID());
        player.displayClientMessage(safety(player,route),false);
        player.displayClientMessage(Rocket.text("boarded",crew.size()),true);
        return true;
    }

    private ServerPlayer passenger(UUID id) {
        var player=((ServerLevel)level).getServer().getPlayerList().getPlayer(id);
        return player!=null && Spaceflight.aboard(player,this)?player:null;
    }

    private boolean refreshCrew() {
        if (crew.isEmpty() || passenger(crew.getFirst())==null) return false;
        for (int i=crew.size()-1;i>0;i--) if (passenger(crew.get(i))==null) crew.remove(i);
        return true;
    }

    boolean ignite(ServerPlayer player) {
        if (!prepared() || crew.isEmpty() || !crew.getFirst().equals(player.getUUID()) || !refreshCrew()) return false;
        inspect();
        if (!complete || !primed() || player.server.getLevel(Transit.MOONS.get(route))==null) return false;
        if (player.getInventory().getFreeSlot()<0) {
            player.displayClientMessage(Rocket.text("space"),false);
            return false;
        }
        closeHatches();
        liftoff=level.getGameTime();
        for (var id:crew) Spaceflight.countdown(passenger(id));
        Spaceflight.warning(this);
        send();
        return true;
    }

    private void closeHatches() {
        preparedUntil=-1;
        for (var hatch:hatches) hatch.discard();
        hatches.clear();
    }

    private boolean primed() {
        return stage==RocketPlan.STAGES.size() && progress==GUIDANCE && hydrogen==HYDROGEN && oxygen==OXYGEN
                && Transit.rocketRoute(level,route) && route.equals(destination(cargo.getItem(OUTPUT)));
    }

    private int countdown() {
        int time=flightTime();
        if (time>=Spaceflight.IGNITION && crew.isEmpty()) {
            Spaceflight.exhaust(this,time);
            return FLYING;
        }
        if (time<0) {
            liftoff=-1;
            crew.clear();
            send();
            return WAIT;
        }
        if (time>=Spaceflight.IGNITION) inspect();
        if (!refreshCrew() || !primed() || !complete) {
            abort();
            return WAIT;
        }
        if (time<Spaceflight.IGNITION) {
            if (time>0) Spaceflight.exhaust(this,time);
            if (time>0 && time%20==0) Spaceflight.chime(this);
            return FLYING;
        }
        var pilot=passenger(crew.getFirst());
        if (pilot.getInventory().getFreeSlot()<0) {
            pilot.displayClientMessage(Rocket.text("space"),false);
            abort();
            return WAIT;
        }
        if (!Spaceflight.launch(pilot,this,route,true)) {
            abort();
            return WAIT;
        }
        for (int i=1;i<crew.size();i++) {
            var player=passenger(crew.get(i));
            if (player!=null) Spaceflight.launch(player,this,route,false);
        }
        pilot.getInventory().placeItemBackInInventory(cargo.removeItem(OUTPUT,1));
        crew.clear();
        progress=stage=hydrogen=oxygen=0;
        assembling=false;
        route="";
        Spaceflight.exhaust(this,time);
        setChanged();
        send();
        return FLYING;
    }

    static boolean withinBoardingRange(Player player,BlockPos head) {
        return player.distanceToSqr(head.getCenter())<=BOARDING_RANGE*BOARDING_RANGE;
    }

    private void abort() {
        closeHatches();
        var players=((ServerLevel)level).getServer().getPlayerList();
        for (var id:crew) {
            var p=players.getPlayer(id);
            if (p!=null) Spaceflight.cancel(p,this);
        }
        crew.clear();
        liftoff=-1;
        send();
    }

    void scatter() {
        if (prepared() || !crew.isEmpty()) abort();
        Containers.dropContents(level,worldPosition,cargo);
        for (int i=0;i<stage;i++) Block.popResource(level,worldPosition,new ItemStack(Rocket.get(RocketPlan.STAGES.get(i))));
        stage=0;
        assembling=false;
    }

    @Override protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        if (!lander) return;
        // 无论物品中是否带有方块实体数据，重新放下的舱只能使用货仓。
        trip=null;
        showReturnFuel=false;
        hydrogen=oxygen=0;
        LanderRecovery.unbind(this);
        Lander.restore(this,input.get(DataComponents.CONTAINER));
    }

    @Override public void removeComponentsFromTag(CompoundTag tag) {
        super.removeComponentsFromTag(tag);
        if (!lander) return;
        // 创造模式复制不继承原舱的凭证、燃料和实物库存。
        tag.remove(RETURN);
        tag.remove("Items");
        var data=tag.getCompound("NeoForgeData");
        data.remove(PILOT);
        data.remove(VESSEL);
    }

    private void saveReturn(CompoundTag tag) {
        if (!bound()) return;
        var saved=new CompoundTag();
        saved.putInt("FuelPercent",RETURN_PERCENT);
        saved.putUUID("Pilot",trip.pilot);
        saved.putUUID("Flight",trip.vessel);
        saved.putString("Moon",trip.moon);
        saved.putLong("Site",worldPosition.asLong());
        saved.putString("World",trip.world.location().toString());
        saved.putLong("Center",trip.center.asLong());
        tag.put(RETURN,saved);
    }

    private void loadReturn(CompoundTag saved) {
        trip=null;
        if (saved.getInt("FuelPercent")!=RETURN_PERCENT || !saved.hasUUID("Pilot") || !saved.hasUUID("Flight")
                || !saved.contains("Site",Tag.TAG_LONG) || saved.getLong("Site")!=worldPosition.asLong()
                || !saved.contains("Center",Tag.TAG_LONG)) return;
        var world=saved.getString("World");
        var target=world.equals(Transit.STAR.location().toString())?Transit.STAR:
                world.equals(Level.OVERWORLD.location().toString())?Level.OVERWORLD:null;
        var moon=saved.getString("Moon");
        if (target==null || level!=null && !moon.equals(level.dimension().location().toString())) return;
        trip=new ReturnTrip(saved.getUUID("Pilot"),saved.getUUID("Flight"),moon,target,BlockPos.of(saved.getLong("Center")));
        if (!bound()) trip=null;
    }

    @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider lookup) {
        super.saveAdditional(tag,lookup);
        if (lander) saveReturn(tag);
        var stacks=NonNullList.withSize(cargo.getContainerSize(),ItemStack.EMPTY);
        for (int i=0;i<stacks.size();i++) stacks.set(i,cargo.getItem(i));
        ContainerHelper.saveAllItems(tag,stacks,lookup);
        tag.putInt("Energy",stored);
        tag.putInt("Hydrogen",hydrogen);
        tag.putInt("Oxygen",oxygen);
        tag.putInt("Stage",stage);
        if (assembling) tag.putBoolean("Assembling",true);
        tag.putInt("Progress",progress);
        tag.putInt("Selection",selection);
        tag.putString("Route",route);
        if (ports!=null) ports.save(tag);
        credit.save(tag);
    }

    @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider lookup) {
        super.loadAdditional(tag,lookup);
        if (ports!=null) ports.load(tag);
        if (tag.contains("Visual")) {
            showReturnFuel=lander && tag.getBoolean("ReturnFuel");
            before=running && stage==tag.getInt("Stage")?progress():0;
            sampledAt=level==null?0:level.getGameTime();
            boolean changed=complete!=tag.getBoolean("Visual");
            complete=tag.getBoolean("Visual");
            if (ports!=null && level!=null) {
                if (complete) ports.bind();
                else ports.detach();
                if (changed && level.isClientSide) {
                    requestModelDataUpdate();
                    level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),Block.UPDATE_CLIENTS);
                }
            }
            running=tag.getBoolean("Running");
            stage=tag.getInt("Stage");
            progress=tag.getInt("Progress");
            total=tag.getInt("Total");
            liftoff=tag.getLong("Launch");
            preparedUntil=tag.getBoolean("Prepared")?Long.MAX_VALUE:-1;
            return;
        }
        var stacks=NonNullList.withSize(cargo.getContainerSize(),ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag,stacks,lookup);
        for (int i=0;i<stacks.size();i++) cargo.setItem(i,stacks.get(i));
        stored=tag.getInt("Energy");
        hydrogen=lander?0:tag.getInt("Hydrogen");
        oxygen=lander?0:tag.getInt("Oxygen");
        if (lander) loadReturn(tag.getCompound(RETURN));
        stage=tag.getInt("Stage");
        assembling=pad && stage<RocketPlan.STAGES.size() && tag.getBoolean("Assembling");
        progress=tag.getInt("Progress");
        selection=tag.getInt("Selection");
        route=tag.getString("Route");
        credit.load(tag);
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup) {
        var tag=new CompoundTag();
        tag.putBoolean("Visual",complete);
        tag.putBoolean("Running",running);
        tag.putInt("Stage",stage);
        tag.putInt("Progress",progress);
        tag.putInt("Total",total);
        tag.putLong("Launch",liftoff);
        tag.putBoolean("Prepared",prepared());
        if (lander) tag.putBoolean("ReturnFuel",hasReturnFuel());
        if (ports!=null) ports.save(tag);
        return tag;
    }

    @Override public void onLoad() {
        super.onLoad();
        if (ports==null) return;
        if (level.isClientSide && complete) ports.bind();
        if (!level.isClientSide) inspectAt=0;
    }

    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }

    private final class Power implements IEnergyStorage {
        @Override public int receiveEnergy(int max,boolean simulate) {
            if (isRemoved() || max<=0) return 0;
            int n=Math.min(ENERGY-stored,max);
            if (!simulate && n>0) {
                stored+=n;
                setChanged();
            }
            return n;
        }
        @Override public int extractEnergy(int max,boolean simulate) { return 0; }
        @Override public int getEnergyStored() { return stored; }
        @Override public int getMaxEnergyStored() { return ENERGY; }
        @Override public boolean canExtract() { return false; }
        @Override public boolean canReceive() { return !isRemoved(); }
    }

    private final class Fuel implements IFluidHandler {
        @Override public int getTanks() { return 2; }
        @Override public int getTankCapacity(int index) { return index==0?HYDROGEN:index==1?OXYGEN:0; }
        @Override public FluidStack getFluidInTank(int index) {
            int amount=index==0?hydrogen:index==1?oxygen:0;
            return amount==0?FluidStack.EMPTY:new FluidStack(ProcessFluids.get(index==0?"liquid_hydrogen":"liquid_oxygen"),amount);
        }
        @Override public boolean isFluidValid(int index,FluidStack stack) {
            return pad && !isRemoved() && getTankCapacity(index)>0 && !stack.isEmpty() && stack.isComponentsPatchEmpty()
                    && stack.getFluid()==ProcessFluids.get(index==0?"liquid_hydrogen":"liquid_oxygen");
        }
        @Override public int fill(FluidStack stack,FluidAction action) {
            int index=isFluidValid(0,stack)?0:isFluidValid(1,stack)?1:-1;
            if (index<0) return 0;
            int n=Math.min(stack.getAmount(),getTankCapacity(index)-(index==0?hydrogen:oxygen));
            if (action.execute() && n>0) {
                if (index==0) hydrogen+=n;
                else oxygen+=n;
                setChanged();
            }
            return n;
        }
        @Override public FluidStack drain(FluidStack requested,FluidAction action) { return FluidStack.EMPTY; }
        @Override public FluidStack drain(int max,FluidAction action) { return FluidStack.EMPTY; }
    }
}
