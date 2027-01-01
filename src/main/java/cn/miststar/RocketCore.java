package cn.miststar;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.wrapper.InvWrapper;

final class RocketCore extends BlockEntity {
    static final int HYDROGEN=32000,OXYGEN=16000,ENERGY=512000,ASSEMBLY=120,GUIDANCE=100,OUTPUT=6;
    static final int INCOMPLETE=0,WAIT=1,NO_POWER=2,NO_COMPUTE=3,WORK=4,FULL=5,NO_FUEL=6,
            NO_TOWEL=7,READY=8,FLYING=9,ALIGN=10;
    final boolean pad,lander;
    final int kind;
    final SimpleContainer cargo;
    final InvWrapper items;
    final IEnergyStorage power=new Power();
    final IFluidHandler fuel=new Fuel();
    private final String name;
    private boolean complete,running;
    private BlockPos blocked;
    private long inspectAt;
    private final ComputeLoad credit=new ComputeLoad();
    private int stored,hydrogen,oxygen,selection,progress,total=1,stage,phase;
    private float before;
    private long sampledAt;
    private long liftoff=-1;
    private String route="";
    private final List<UUID> crew=new ArrayList<>();
    private UUID operator;

    RocketCore(BlockPos pos,BlockState state) {
        super(Rocket.TYPE.get(),pos,state);
        name=((Rocket.Control)state.getBlock()).id;
        kind=RocketPlan.IDS.indexOf(name);
        pad=RocketPlan.PAD.equals(name);
        lander=Rocket.LANDER.equals(name);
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
    boolean formed() { return complete; }
    boolean active() { return running; }
    float progress() { return (float)progress/Math.max(1,total); }
    float visualProgress(float partial) {
        float now=progress();
        if (level==null || now<before || !running) return now;
        return net.minecraft.util.Mth.lerp(Math.clamp((level.getGameTime()-sampledAt+partial)/10f,0f,1f),before,now);
    }
    int stages() { return flightTime()>=100?RocketPlan.STAGES.size():stage; }
    int flightTime() {
        if (liftoff<0 || level==null) return -1;
        long age=level.getGameTime()-liftoff;
        return age<0 || age>=300?-1:(int)age;
    }

    static int demand(int kind) { return switch(kind) { case 0 -> 32; case 1 -> 64; case 2 -> 96; case 3 -> 128; case 4 -> 256; default -> 0; }; }
    int demand() { return demand(kind); }
    static int draw(int kind) { return 128*(kind+1); }

    static boolean accepts(String id,int slot,ItemStack stack) {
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
        if (incoming.isEmpty()) return false;
        for (int i=0;i<OUTPUT;i++) if (i!=slot && cargo.getItem(i).is(incoming.getItem())) return false;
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
            default -> 0;
        };
    }

    void inspect() {
        blocked=RocketPlan.obstruction(level,worldPosition,facing(),name);
        boolean before=complete;
        complete=blocked==null;
        inspectAt=level.getGameTime()+40+Math.floorMod(worldPosition.hashCode(),11);
        if (before!=complete) send();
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

    private boolean has(ItemStack input) {
        int need=input.getCount();
        for (int i=0;i<OUTPUT;i++) {
            var stack=cargo.getItem(i);
            if (stack.is(input.getItem())) need-=stack.getCount();
        }
        return need<=0;
    }

    private void take(ItemStack input) {
        int left=input.getCount();
        for (int i=0;i<OUTPUT && left>0;i++) {
            var stack=cargo.getItem(i);
            if (stack.is(input.getItem())) left-=cargo.removeItem(i,left).getCount();
        }
    }

    private void send() {
        if (level!=null && !level.isClientSide) level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),Block.UPDATE_CLIENTS);
    }

    void tick() {
        if (level.getGameTime()>=inspectAt) inspect();
        int next=advance();
        boolean on=next==WORK || next==ALIGN || next==FLYING;
        phase=next;
        if (on!=running || on && (level.getGameTime()+worldPosition.asLong())%10==0) {
            running=on;
            send();
        }
    }

    private int advance() {
        if (liftoff>=0) return countdown();
        if (!complete) return INCOMPLETE;
        boolean guidance=pad && stage==RocketPlan.STAGES.size();
        var recipe=pad?null:Rocket.recipes(name).get(selection);
        if (guidance) {
            if (hydrogen<HYDROGEN || oxygen<OXYGEN) return NO_FUEL;
            String dest=destination(cargo.getItem(OUTPUT));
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
            if (!has(new ItemStack(Rocket.get(RocketPlan.STAGES.get(stage))))) return WAIT;
        } else {
            total=recipe.ticks();
            for (var input:recipe.inputs()) if (!has(input)) return WAIT;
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
            take(new ItemStack(Rocket.get(RocketPlan.STAGES.get(stage))));
            stage++;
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

    // 倒计时允许同伴在同一面板登舱。点火前取消不扣除已装箭体和推进剂
    boolean board(ServerPlayer p) {
        if (!pad || !Spaceflight.ready(p) || !cargo.stillValid(p) || flightTime()>=100
                || crew.size()>=4 || crew.contains(p.getUUID())) return false;
        inspect();
        if (!complete || !primed() || p.server.getLevel(Transit.MOONS.get(route))==null
                || level.dimension()!=Transit.STAR && level.dimension()!=Level.OVERWORLD) {
            p.displayClientMessage(Rocket.text("check"),true);
            return false;
        }
        if (crew.isEmpty()) liftoff=level.getGameTime();
        crew.add(p.getUUID());
        p.closeContainer();
        p.displayClientMessage(safety(p,route),false);
        p.displayClientMessage(Rocket.text("boarded",crew.size()),true);
        send();
        return true;
    }

    private boolean primed() {
        return stage==RocketPlan.STAGES.size() && progress==GUIDANCE && hydrogen==HYDROGEN && oxygen==OXYGEN
                && !route.isEmpty() && route.equals(destination(cargo.getItem(OUTPUT)));
    }

    private int countdown() {
        int time=flightTime();
        if (time>=100 && crew.isEmpty()) return FLYING;
        if (time<0) {
            liftoff=-1;
            crew.clear();
            send();
            return WAIT;
        }
        var playerList=((ServerLevel)level).getServer().getPlayerList();
        var pilot=crew.isEmpty()?null:playerList.getPlayer(crew.getFirst());
        if (time>=100) inspect();
        if (pilot==null || !present(pilot) || !primed() || !complete) {
            abort();
            return WAIT;
        }
        if (time<100) {
            if (time%20==0) {
                for (var id:crew) {
                    var player=playerList.getPlayer(id);
                    if (player!=null) player.displayClientMessage(Rocket.text("countdown",5-time/20),true);
                }
                level.playSound(null,worldPosition,SoundEvents.NOTE_BLOCK_PLING.value(),SoundSource.BLOCKS,1,1.2f);
            }
            return FLYING;
        }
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
            var player=playerList.getPlayer(crew.get(i));
            if (player!=null && present(player)) Spaceflight.launch(player,this,route,false);
        }
        pilot.getInventory().placeItemBackInInventory(cargo.removeItem(OUTPUT,1));
        crew.clear();
        progress=stage=hydrogen=oxygen=0;
        route="";
        setChanged();
        send();
        return FLYING;
    }

    private boolean present(ServerPlayer player) {
        return player.level()==level && player.distanceToSqr(worldPosition.getCenter())<=100 && Spaceflight.ready(player);
    }

    private void abort() {
        var players=((ServerLevel)level).getServer().getPlayerList();
        for (var id:crew) {
            var p=players.getPlayer(id);
            if (p!=null) p.displayClientMessage(Rocket.text("abort"),true);
        }
        crew.clear();
        liftoff=-1;
        send();
    }

    void scatter() {
        if (!crew.isEmpty()) abort();
        Containers.dropContents(level,worldPosition,cargo);
        for (int i=0;i<stage;i++) Block.popResource(level,worldPosition,new ItemStack(Rocket.get(RocketPlan.STAGES.get(i))));
        stage=0;
    }

    @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider lookup) {
        super.saveAdditional(tag,lookup);
        var stacks=NonNullList.withSize(cargo.getContainerSize(),ItemStack.EMPTY);
        for (int i=0;i<stacks.size();i++) stacks.set(i,cargo.getItem(i));
        ContainerHelper.saveAllItems(tag,stacks,lookup);
        tag.putInt("Energy",stored);
        tag.putInt("Hydrogen",hydrogen);
        tag.putInt("Oxygen",oxygen);
        tag.putInt("Stage",stage);
        tag.putInt("Progress",progress);
        tag.putInt("Selection",selection);
        tag.putString("Route",route);
        credit.save(tag);
    }

    @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider lookup) {
        super.loadAdditional(tag,lookup);
        if (tag.contains("Visual")) {
            before=running && stage==tag.getInt("Stage")?progress():0;
            sampledAt=level==null?0:level.getGameTime();
            complete=tag.getBoolean("Visual");
            running=tag.getBoolean("Running");
            stage=tag.getInt("Stage");
            progress=tag.getInt("Progress");
            total=tag.getInt("Total");
            liftoff=tag.getLong("Launch");
            return;
        }
        var stacks=NonNullList.withSize(cargo.getContainerSize(),ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag,stacks,lookup);
        for (int i=0;i<stacks.size();i++) cargo.setItem(i,stacks.get(i));
        stored=tag.getInt("Energy");
        hydrogen=tag.getInt("Hydrogen");
        oxygen=tag.getInt("Oxygen");
        stage=tag.getInt("Stage");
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
        return tag;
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
            return !isRemoved() && getTankCapacity(index)>0 && !stack.isEmpty() && stack.isComponentsPatchEmpty()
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
