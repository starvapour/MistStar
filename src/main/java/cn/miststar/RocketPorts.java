package cn.miststar;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.items.IItemHandler;

import static cn.miststar.FactoryFaces.Face;
import static cn.miststar.MachinePortState.*;

// 基座只转发到当前成型的主控，接口随图纸转向，外侧和底面可分别设置
final class RocketPorts {
    private static final Map<Level,Long2ObjectOpenHashMap<WeakReference<RocketPorts>>> WORLDS=new WeakHashMap<>();
    private static final Map<String,List<Face>> LAYOUTS=new HashMap<>();
    static {
        for (String id:RocketPlan.IDS) {
            var parts=RocketPlan.parts(id);
            int radius=0,end=0;
            for (var part:parts) if (part.y()==0) {
                radius=Math.max(radius,part.x());
                end=Math.max(end,part.z());
            }
            var list=new ArrayList<Face>();
            // 从前方看操作台，左邻接电，右邻接算力
            list.add(new Face(-1,-1,0,Direction.SOUTH,0));
            list.add(new Face(1,-1,0,Direction.SOUTH,1));
            list.add(new Face(-radius,-1,end/2,Direction.WEST,2));
            list.add(new Face(radius,-1,end/2,Direction.EAST,3));
            list.add(new Face(0,-1,end,Direction.NORTH,4));
            for (var part:parts) if (part.id().equals("rocket_foundation")) {
                int x=part.x(),z=part.z();
                if (x==-radius && z!=end/2) list.add(new Face(x,-1,z,Direction.WEST,-1));
                if (x==radius && z!=end/2) list.add(new Face(x,-1,z,Direction.EAST,-1));
                if (z==end && x!=0) list.add(new Face(x,-1,z,Direction.NORTH,-1));
                list.add(new Face(x,-1,z,Direction.DOWN,-1));
            }
            for (int x=-radius;x<=radius;x++) if (Math.abs(x)!=1)
                list.add(new Face(x,-1,0,Direction.SOUTH,-1));
            LAYOUTS.put(id,List.copyOf(list));
        }
    }

    private final RocketCore core;
    private final List<Face> faces;
    private final int[] modes,active;
    private final Port[] links;
    private int count;
    private int[] saved;
    private Direction front;
    private long[] members;

    RocketPorts(RocketCore core) {
        this.core=core;
        faces=LAYOUTS.get(core.id());
        modes=new int[faces.size()];
        links=new Port[modes.length];
        active=new int[modes.length];
        modes[0]=3;
        modes[1]=COMPUTE;
        modes[2]=1;
        modes[3]=core.pad?1:2;
        modes[4]=3;
        rebuild();
    }

    static MachinePortState options(boolean pad) { return pad?INPUT_COMPUTE:FULL_COMPUTE; }
    int activeCount() { return count; }
    Face activeFace(int i) { return faces.get(active[i]); }
    int activeMode(int i) { return modes[active[i]]; }
    int mode(int i) { return modes[i]; }

    private void rebuild() {
        count=0;
        for (int i=0;i<modes.length;i++) if (modes[i]!=0) active[count++]=i;
        saved=new int[count];
        for (int j=0;j<count;j++) saved[j]=(active[j]<<4)|activeMode(j);
    }

    void save(CompoundTag tag) { tag.putIntArray("RocketPorts",saved); }

    void load(CompoundTag tag) {
        if (!tag.contains("RocketPorts")) return;
        int[] data=tag.getIntArray("RocketPorts");
        if (Arrays.equals(saved,data)) return;
        Arrays.fill(links,null);
        Arrays.fill(modes,0);
        for (int item:data) {
            int i=item>>>4,mode=item&15;
            if (allowed(i,mode)) modes[i]=mode;
        }
        rebuild();
    }

    boolean allowed(int i,int value) {
        if (i<0 || i>=modes.length || value==REDSTONE || options(core.pad).current(value)!=value) return false;
        if (material(value)==2) for (int j=0;j<modes.length;j++)
            if (i!=j && material(modes[j])==2) return false;
        return true;
    }

    boolean configure(int i,int value) {
        if (members==null || core.getLevel().isClientSide || !allowed(i,value) || value==modes[i]) return false;
        modes[i]=value;
        links[i]=null;
        rebuild();
        core.setChanged();
        core.send();
        notifyFace(i);
        return true;
    }

    private void notifyFace(int slot) {
        var level=core.getLevel();
        var face=faces.get(slot);
        var pos=face.locate(core.getBlockPos(),core.facing());
        if (!level.hasChunkAt(pos)) return;
        level.invalidateCapabilities(pos);
        dirty(level,pos.relative(face.direction(core.facing())));
    }

    void refresh() {
        if (core.getLevel()==null || core.getLevel().isClientSide) return;
        for (int j=0;j<count;j++) notifyFace(active[j]);
    }

    FactoryPorts.Neighbor neighbor(int i) {
        var face=activeFace(i);
        var side=face.direction(front);
        return new FactoryPorts.Neighbor(face.locate(core.getBlockPos(),front).relative(side),side);
    }

    // 仅在成型与拆解时批量更新归属，管线和探查不扫描周围区块
    BlockPos bind() {
        if (members!=null) return null;
        var parts=RocketPlan.parts(core.id());
        var offsets=new long[parts.size()];
        var direction=core.facing();
        var base=core.getBlockPos().below();
        for (int i=0;i<offsets.length;i++) {
            var p=parts.get(i);
            offsets[i]=RocketPlan.at(base,direction,p.x(),p.y(),p.z()).asLong();
        }
        synchronized (WORLDS) {
            var map=WORLDS.computeIfAbsent(core.getLevel(),k->new Long2ObjectOpenHashMap<>());
            for (long key:offsets) {
                var old=map.get(key);
                if (old!=null && old.get()!=null) return BlockPos.of(key);
            }
            var owner=new WeakReference<>(this);
            for (long key:offsets) map.put(key,owner);
            members=offsets;
            front=direction;
        }
        return null;
    }

    void detach() {
        if (members==null) return;
        synchronized (WORLDS) {
            var map=WORLDS.get(core.getLevel());
            for (long key:members) map.remove(key);
            if (map.isEmpty()) WORLDS.remove(core.getLevel());
            members=null;
        }
        Arrays.fill(links,null);
    }

    private static RocketPorts owner(Level level,BlockPos pos) {
        synchronized (WORLDS) {
            var map=WORLDS.get(level);
            var entry=map==null?null:map.get(pos.asLong());
            return entry==null?null:entry.get();
        }
    }

    static void removed(Level level,BlockPos pos) {
        var group=owner(level,pos);
        if (group!=null) group.core.disconnected(pos);
    }

    static RocketCore controller(Level level,BlockPos pos) {
        var group=owner(level,pos);
        return group==null || group.core.isRemoved() || !group.core.formed()?null:group.core;
    }

    static Port port(Level level,BlockPos pos,Direction side) {
        if (side==null || side==Direction.UP) return null;
        var core=controller(level,pos);
        if (core==null) return null;
        var group=core.ports;
        var origin=core.getBlockPos();
        if (pos.getY()!=origin.getY()-1) return null;
        var front=group.front;
        int dx=pos.getX()-origin.getX(),dz=pos.getZ()-origin.getZ();
        int x=dx*front.getStepZ()-dz*front.getStepX(),z=-dx*front.getStepX()-dz*front.getStepZ();
        for (int i=0;i<group.faces.size();i++) {
            var face=group.faces.get(i);
            if (face.x()!=x || face.z()!=z || face.direction(front)!=side) continue;
            if (group.links[i]==null) group.links[i]=new Port(group.core,i);
            return group.links[i];
        }
        return null;
    }

    record Port(RocketCore core,int index) implements FactoryPorts.Link {
        int mode() { return core.ports.mode(index); }
        @Override public boolean open() {
            return !core.isRemoved() && core.formed() && core.ports.links[index]==this;
        }
    }

    static void register(RegisterCapabilitiesEvent e) {
        var blocks=Rocket.block("rocket_foundation");
        e.registerBlock(Capabilities.EnergyStorage.BLOCK,(w,p,s,b,f)->{
            var link=port(w,p,f);
            return link!=null && power(link.mode())?new FactoryPorts.Energy(link,link.core.power):null;
        },blocks);
        e.registerBlock(Capabilities.FluidHandler.BLOCK,(w,p,s,b,f)->{
            var link=port(w,p,f);
            return link!=null && link.core.pad && material(link.mode())==1?new FactoryPorts.Fluids(link,link.core.fuel):null;
        },blocks);
        e.registerBlock(Capabilities.ItemHandler.BLOCK,(w,p,s,b,f)->{
            var link=port(w,p,f);
            return link==null || material(link.mode())==0?null:new Items(link,material(link.mode())==1);
        },blocks);
    }

    // 发射台导航槽只由驾驶员操作，普通出口只允许取走工单成品
    private record Items(Port link,boolean input) implements IItemHandler {
        private boolean visible(int i) {
            return i>=0 && (input?i<RocketCore.OUTPUT:i==RocketCore.OUTPUT) && link.open();
        }
        @Override public int getSlots() { return link.open()?link.core.items.getSlots():0; }
        @Override public int getSlotLimit(int i) { return visible(i)?link.core.items.getSlotLimit(i):0; }
        @Override public ItemStack getStackInSlot(int i) { return visible(i)?link.core.items.getStackInSlot(i):ItemStack.EMPTY; }
        @Override public boolean isItemValid(int i,ItemStack stack) {
            return input && visible(i) && link.core.items.isItemValid(i,stack);
        }
        @Override public ItemStack insertItem(int i,ItemStack stack,boolean simulate) {
            return input && visible(i)?link.core.items.insertItem(i,stack,simulate):stack;
        }
        @Override public ItemStack extractItem(int i,int amount,boolean simulate) {
            return !input && visible(i)?link.core.items.extractItem(i,amount,simulate):ItemStack.EMPTY;
        }
    }
}
