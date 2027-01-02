package cn.miststar;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.fluids.FluidStack;

// 每个单元只持久化自己的库存。整机视图由成形时选出的单元临时维护
final class StorageCore extends BlockEntity {
    static final DeferredHolder<BlockEntityType<?>,BlockEntityType<StorageCore>> TYPE=Storage.TYPES.register("storage_unit",()->
            BlockEntityType.Builder.of(StorageCore::new,Storage.CORES.stream().map(s->s.get()).toArray(Block[]::new)).build(null));

    static void register() { StorageStructure.register(); }

    final Storage.Kind kind;
    final int tier;
    final StorageStock local;
    final StoragePool stock;
    final MetalTable.Inputs grid;
    ResourceLocation craftRecipe;
    final StorageTransfer transfer=new StorageTransfer();
    int width,depth,height,cells;
    boolean formed,dirty=true,jacket;
    StorageCore leader;
    StorageStructure layout;
    private boolean pending,shapeChanged;
    private long checkAt;
    private BlockPos frontCenter;
    private List<BlockPos> portPositions=List.of(),cellPositions=List.of();
    long shown;
    int tint,shownTypes;
    String medium="";
    private FluidStack output=FluidStack.EMPTY;

    FluidStack marked() { return output; }
    void mark(FluidStack sample) {
        output=sample.isEmpty()?FluidStack.EMPTY:sample.copyWithAmount(1);
        changed();
    }

    FluidStack displayedFluid() {
        if (!output.isEmpty() && !stock.drain(output,1,true).isEmpty()) return output;
        return stock.fluid();
    }

    StorageCore(BlockPos pos,BlockState state) {
        super(TYPE.get(),pos,state);
        var unit=(Storage.Unit)state.getBlock();
        tier=unit.tier;
        kind=Storage.Kind.valueOf(unit.part.name());
        grid=kind==Storage.Kind.ITEM?new MetalTable.Inputs():null;
        if (grid!=null) grid.addListener(c->{
            if (grid.isEmpty()) craftRecipe=null;
            setChanged();
        });
        local=new StorageStock(this);
        stock=new StoragePool(this);
        frontCenter=pos;
    }

    Direction front() { return Direction.NORTH; }
    BlockPos origin() { return frontCenter; }
    List<BlockPos> portPositions() { return portPositions; }
    List<BlockPos> cellPositions() { return cellPositions; }
    List<StoragePort> ports() { return layout==null?List.of():layout.ports; }
    boolean includes(BlockPos pos) { return layout!=null && layout.contains(pos); }
    boolean workingTier() { return tier>=2 && tier<=5; }
    boolean operational() {
        return workingTier() && formed && !dirty && !isRemoved() && layout!=null && layout.loaded();
    }
    int typeLimit() { return StorageConfig.types(tier)*cells; }
    int rate() { return StorageConfig.rate(kind,tier); }
    long capacity() { return (long)StorageConfig.unit(kind,tier)*cells; }
    boolean insulate() {
        if (jacket || kind!=Storage.Kind.LIQUID || tier!=4 || isRemoved()) return false;
        jacket=true;
        changed();
        if (leader!=null) leader.stock.jackets++;
        return true;
    }

    void changed() {
        setChanged();
        if (leader!=null) leader.pending=true;
    }

    void tick() {
        if (leader!=null && leader!=this) return;
        long now=level.getGameTime();
        if (dirty || now>=checkAt) rebuild();
        if (!formed) return;
        if (operational()) StorageTransfer.tick(this);
        if (pending && (now+worldPosition.asLong())%4==0) send();
    }

    void rebuild() {
        if (level==null || level.isClientSide || isRemoved()) return;
        if (leader!=null && leader!=this) {
            leader.rebuild();
            return;
        }
        dirty=false;
        checkAt=level.getGameTime()+40+Math.floorMod(worldPosition.hashCode(),13);
        var next=StorageStructure.scan(this);
        if (layout!=null && layout.matches(next)) return;
        release();
        if (next!=null) next.form();
    }

    void attach(StorageStructure structure) {
        shapeChanged=true;
        layout=structure;
        formed=true;
        dirty=false;
        checkAt=level.getGameTime()+40+Math.floorMod(worldPosition.hashCode(),13);
        width=structure.x;
        height=structure.y;
        depth=structure.z;
        cells=structure.units.size();
        frontCenter=structure.min.offset(width-1-width/2,1,0);
        portPositions=structure.ports.stream().map(BlockEntity::getBlockPos).toList();
        cellPositions=structure.units.stream().map(BlockEntity::getBlockPos).toList();
        stock.bind(structure.units);
        if (grid!=null) for (var unit:structure.units) {
            if (unit==this || unit.grid.isEmpty()) continue;
            // 扩建或合并后主单元可能改变。保留第一份摆法，多余材料入库，满仓时随原单元保留。
            boolean move=grid.isEmpty();
            if (move) craftRecipe=unit.craftRecipe;
            for (int i=0;i<9;i++) {
                var item=unit.grid.getItem(i);
                if (item.isEmpty()) continue;
                if (move) grid.setItem(i,unit.grid.removeItemNoUpdate(i));
                else unit.grid.setItem(i,stock.insert(item,false));
            }
            unit.grid.setChanged();
        }
    }

    void release() {
        if (leader!=null && leader!=this) {
            leader.release();
            return;
        }
        if (layout==null) return;
        var old=layout;
        layout=null;
        formed=false;
        stock.bind(List.of());
        width=height=depth=cells=0;
        portPositions=cellPositions=List.of();
        old.detach();
        send();
    }

    void send() {
        pending=false;
        if (!isRemoved() && VaporCloud.loaded(level,worldPosition) && level.getBlockEntity(worldPosition)==this)
            level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),Block.UPDATE_CLIENTS);
    }

    static boolean hasContents(ItemStack stack) {
        return stack.getOrDefault(DataComponents.BLOCK_ENTITY_DATA,CustomData.EMPTY).contains(StorageStock.KEY);
    }

    boolean needsPacking() { return local.amount()>0 || jacket || !output.isEmpty() || grid!=null && !grid.isEmpty(); }

    ItemStack pack() {
        var stack=new ItemStack(getBlockState().getBlock());
        if (needsPacking()) {
            saveToItem(stack,level.registryAccess());
            stack.set(DataComponents.MAX_STACK_SIZE,1);
        }
        return stack;
    }

    @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider provider) {
        super.saveAdditional(tag,provider);
        local.save(tag,provider);
        if (!output.isEmpty()) tag.put("OutputFilter",output.saveOptional(provider));
        if (jacket) tag.putBoolean("VacuumJacket",true);
        // 空仓仍保留类型供升级时核对，输出标记不计入库存
        if (jacket || !output.isEmpty() || grid!=null && !grid.isEmpty()) {
            var contents=tag.getCompound(StorageStock.KEY);
            contents.putString("Kind",kind.name());
            if (grid!=null && !grid.isEmpty()) {
                var craft=new CompoundTag();
                ContainerHelper.saveAllItems(craft,grid.getItems(),provider);
                if (craftRecipe!=null) craft.putString("Recipe",craftRecipe.toString());
                contents.put("Craft",craft);
            }
            tag.put(StorageStock.KEY,contents);
        }
    }

    @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider provider) {
        super.loadAdditional(tag,provider);
        if (tag.contains("View")) {
            formed=tag.getBoolean("View");
            width=tag.getInt("X");
            height=tag.getInt("Y");
            depth=tag.getInt("Z");
            frontCenter=BlockPos.of(tag.getLong("Center"));
            portPositions=positions(tag,"Ports",portPositions);
            cells=tag.getInt("Cells");
            shown=tag.getLong("Amount");
            shownTypes=tag.getInt("Types");
            medium=tag.getString("Medium");
            tint=tag.getInt("Tint");
        } else {
            jacket=kind==Storage.Kind.LIQUID && tier==4 && tag.getBoolean("VacuumJacket");
            local.load(tag,provider);
            if (grid!=null) {
                var craft=tag.getCompound(StorageStock.KEY).getCompound("Craft");
                grid.getItems().clear();
                ContainerHelper.loadAllItems(craft,grid.getItems(),provider);
                craftRecipe=craft.contains("Recipe")?ResourceLocation.tryParse(craft.getString("Recipe")):null;
            }
            var filter=FluidStack.parseOptional(provider,tag.getCompound("OutputFilter"));
            output=StorageMedia.allowed(kind,filter)?filter.copyWithAmount(1):FluidStack.EMPTY;
            dirty=true;
        }
    }

    private static List<BlockPos> positions(CompoundTag tag,String key,List<BlockPos> previous) {
        if (!tag.contains(key)) return previous;
        var data=tag.getLongArray(key);
        if (previous.size()==data.length) {
            int i=0;
            while (i<data.length && previous.get(i).asLong()==data[i]) i++;
            if (i==data.length) return previous;
        }
        return java.util.Arrays.stream(data).mapToObj(BlockPos::of).toList();
    }

    // 只同步外观和聚合读数。仓库明细由菜单按页发送
    private CompoundTag view(boolean shape) {
        var tag=new CompoundTag();
        tag.putBoolean("View",formed);
        if (!formed) return tag;
        tag.putInt("X",width);
        tag.putInt("Y",height);
        tag.putInt("Z",depth);
        tag.putLong("Center",frontCenter.asLong());
        if (shape) {
            tag.putLongArray("Ports",portPositions.stream().mapToLong(BlockPos::asLong).toArray());
        }
        tag.putInt("Cells",cells);
        tag.putLong("Amount",stock.amount());
        if (kind==Storage.Kind.ITEM && stock.size()>0)
            tag.putString("Medium",BuiltInRegistries.ITEM.getKey(stock.sample(0).getItem()).toString());
        if (kind==Storage.Kind.GAS || kind==Storage.Kind.LIQUID) {
            tag.putInt("Types",stock.types());
            var fluid=displayedFluid();
            if (!fluid.isEmpty()) {
                tag.putString("Medium",BuiltInRegistries.FLUID.getKey(fluid.getFluid()).toString());
                var key=MaterialPhases.key(fluid.getFluid());
                tag.putInt("Tint",key.isEmpty()?ReactorGases.tint(fluid.getFluid()):MaterialPhases.color(key));
            }
        }
        return tag;
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider provider) { return view(true); }
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() {
        boolean shape=shapeChanged;
        shapeChanged=false;
        return ClientboundBlockEntityDataPacket.create(this,(entity,access)->view(shape));
    }
}
