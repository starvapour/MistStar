package cn.miststar;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

final class LogisticsDriver {
    static final String KIND="logistics_driver";
    private static final List<DeferredHolder<Block,Unit>> UNITS=new ArrayList<>();
    private static final DeferredRegister<BlockEntityType<?>> TYPES=DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE,"miststar");
    static final DeferredHolder<BlockEntityType<?>,BlockEntityType<Entity>> TYPE=TYPES.register(KIND,()->
            BlockEntityType.Builder.of(Entity::new,UNITS.stream().map(DeferredHolder::get).toArray(Block[]::new)).build(null));

    private LogisticsDriver() {}

    static List<String> ids() {
        return List.of("wood","stone","iron","cnc","super","vein","ice").stream().map(t->t+"_"+KIND).toList();
    }

    static void register(IEventBus bus) {
        var ids=ids();
        for (int i=0;i<ids.size();i++) {
            int tier=i;
            String id=ids.get(i);
            DeferredHolder<Block,? extends Machines.Housing> block;
            if (tier==6) block=Miststar.BLOCKS.register(id,()->new Machines.Housing(tier));
            else {
                var unit=Miststar.BLOCKS.register(id,()->new Unit(tier));
                UNITS.add(unit);
                block=unit;
            }
            Wildlife.item(id,()->new DriverItem(block.get()));
        }
        TYPES.register(bus);
        LogisticsDriverMenu.register(bus);
        bus.addListener((RegisterCapabilitiesEvent event)->
                event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK,TYPE.get(),Entity::power));
    }

    static MutableComponent label(String key,Object... args) {
        return Component.translatable("menu.miststar.driver."+key,args);
    }

    static Component status(int batches,int connected,int energy,int cost) {
        if (batches>0) return label("working",batches);
        return label(connected==0?"unlinked":energy<cost?"empty":"idle");
    }

    private static final class DriverItem extends BlockItem {
        private final int tier;
        DriverItem(Machines.Housing block) {
            super(block,new Properties());
            tier=block.tier;
        }

        @Override public Component getName(ItemStack stack) {
            return Machines.wornName(super.getName(stack),tier==0?Machines.wear(stack):0);
        }

        @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag) {
            super.appendHoverText(stack,context,lines,flag);
            if (tier==6) {
                lines.add(label("ice").withColor(0x9fa9b4));
                return;
            }
            if (tier<2) {
                lines.add(label("crank").withColor(0x8cd8dc));
                if (tier==0) lines.add(Component.translatable("machine.miststar.uses_left",8-Machines.wear(stack)).withColor(0xffd374));
                else lines.add(label("stone").withColor(0xffd374));
            } else {
                lines.add(label("ports").withColor(0x8cd8dc));
                lines.add(label("cost",LogisticsTuning.cost(tier)).withColor(0xffd374));
            }
            lines.add(label("limits",LogisticsTuning.limit(Conduits.Kind.ITEM,tier),
                    LogisticsTuning.limit(Conduits.Kind.LIQUID,tier),LogisticsTuning.limit(Conduits.Kind.GAS,tier)).withColor(0x8cd8dc));
            if (tier<2) return;
            lines.add(label("power",LogisticsTuning.capacity(tier),LogisticsTuning.rate(tier)).withColor(0x95da99));
            lines.add(label("battery_help").withColor(0x9fa9b4));
        }
    }

    static final class Unit extends Machines.Housing implements EntityBlock {
        Unit(int tier) { super(tier); }

        @Override public boolean hasDynamicLightEmission(BlockState state) { return true; }
        @Override public Entity newBlockEntity(BlockPos pos,BlockState state) { return new Entity(pos,state); }
        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level,BlockState state,BlockEntityType<T> type) {
            if (level.isClientSide || type!=TYPE.get()) return null;
            return (world,pos,block,entity)->((Entity)entity).tick();
        }

        @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit) {
            if (player instanceof ServerPlayer server && !player.isSpectator() && level.getBlockEntity(pos) instanceof Entity driver) {
                if (tier<2 && hit.getDirection()==Direction.UP) driver.crank(server);
                else {
                    server.openMenu(driver,buf->buf.writeByte(tier));
                    if (server.containerMenu instanceof LogisticsDriverMenu menu) menu.broadcastChanges();
                }
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        @Override public void setPlacedBy(Level level,BlockPos pos,BlockState state,LivingEntity placer,ItemStack stack) {
            if (tier==0 && !level.isClientSide && level.getBlockEntity(pos) instanceof Entity driver) {
                driver.wear=Math.max(driver.wear,Machines.wear(stack));
                driver.setChanged();
                driver.updateLight(true);
            }
        }

        @Override protected List<ItemStack> getDrops(BlockState state,LootParams.Builder params) {
            var drops=super.getDrops(state,params);
            if (tier==0 && params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof Entity e && e.wear>0)
                for (var stack:drops) if (stack.is(asItem()))
                    CustomData.update(DataComponents.CUSTOM_DATA,stack,tag->tag.putInt("miststar_wear",e.wear));
            return drops;
        }

        @Override protected void onRemove(BlockState state,Level level,BlockPos pos,BlockState next,boolean moving) {
            if (!next.is(this) && !level.isClientSide && !level.restoringBlockSnapshots
                    && level.getBlockEntity(pos) instanceof Entity driver && !MachineWrench.packing(driver)) {
                Containers.dropContents(level,pos,driver.inventory);
                driver.inventory.clearContent();
            }
            super.onRemove(state,level,pos,next,moving);
        }
    }

    static final class Entity extends MachineLight implements MenuProvider {
        final int tier;
        final int[] sides=new int[5];
        final SimpleContainer inventory=new SimpleContainer(1);
        final DriverFilter filter=new DriverFilter();
        private final LogisticsNetwork network=new LogisticsNetwork();
        int energy,batches,wear,burnTime,burnDuration;
        private int drivenFaces;
        static final int INTERVAL=4;
        private ServerPlayer operator;
        private long crankUntil,nextBatch;
        private int cursor,received,coast;
        private long powerTick=Long.MIN_VALUE,workTick=Long.MIN_VALUE;
        private boolean busy;

        Entity(BlockPos pos,BlockState state) {
            super(TYPE.get(),pos,state);
            tier=((Unit)state.getBlock()).tier;
            if (tier<2) Arrays.fill(sides,1);
            inventory.addListener(container->setChanged());
        }

        @Override public Component getDisplayName() { return Machines.wornName(getBlockState().getBlock().getName(),wear); }
        @Override public LogisticsDriverMenu createMenu(int window,Inventory inv,Player player) {
            return new LogisticsDriverMenu(window,inv,this,tier);
        }

        int capacity() { return LogisticsTuning.capacity(tier); }
        int cost() { return LogisticsTuning.cost(tier); }
        int rate() { return LogisticsTuning.rate(tier); }
        int limit(Conduits.Kind kind) { return LogisticsTuning.limit(kind,tier); }
        boolean busy() { return busy; }
        boolean active() { return batches>0; }
        boolean driving(Direction face) { return (drivenFaces&(1<<face.ordinal()))!=0; }
        boolean turning() { return active() || coast>0; }
        @Override int emission() { return active()?working(KIND,tier):0; }

        int mode(Direction face) {
            if (face==null || level==null || isRemoved()) return 0;
            var front=getBlockState().getValue(Machines.FACING);
            for (int i=0;i<sides.length;i++) if (MachinePorts.side(front,i)==face) return sides[i];
            return 0;
        }

        boolean accepts(Direction face) { return mode(face)==1; }

        private static final Conduits.Kind[] MEDIA={Conduits.Kind.ITEM,Conduits.Kind.LIQUID,Conduits.Kind.GAS};
        private final int[] channel=new int[6];

        // 复合管的物品、液体、气体轮流获得机会，无货或过滤不通过时继续试下一通道
        private boolean medium(Direction face,boolean move) {
            var pos=worldPosition.relative(face);
            if (!level.hasChunkAt(pos) || !(level.getBlockEntity(pos) instanceof ConduitEntity pipe)) return false;
            int start=channel[face.ordinal()];
            for (int i=0;i<MEDIA.length;i++) {
                int index=(start+i)%MEDIA.length;
                var kind=MEDIA[index];
                if (!pipe.open(kind,face.getOpposite())) continue;
                if (!move) return true;
                if (network.pump(this,face,kind,limit(kind))>0) {
                    channel[face.ordinal()]=(index+1)%MEDIA.length;
                    return true;
                }
            }
            return false;
        }

        int connected() {
            if (level==null || isRemoved()) return 0;
            var front=getBlockState().getValue(Machines.FACING);
            int count=0;
            for (int i=0;i<sides.length;i++)
                if (sides[i]==1 && medium(MachinePorts.side(front,i),false)) count++;
            return count;
        }

        Component status() { return LogisticsDriver.status(batches,connected(),energy,cost()); }

        int cycle(int index,boolean reverse) {
            if (tier<2) return 1;
            sides[index]=MachinePortState.DRIVER.next(sides[index],reverse);
            network.detach(filter);
            invalidateCapabilities();
            MachinePortState.changed(this,index);
            setChanged();
            updateLight(true);
            return sides[index];
        }

        boolean setting(int id) {
            if (tier<2 || busy || id<9 || id>13) return false;
            cycle(id-9,false);
            return true;
        }

        @Override public void setBlockState(BlockState state) {
            var old=getBlockState();
            super.setBlockState(state);
            if (level==null || level.isClientSide || old.getValue(Machines.FACING)==state.getValue(Machines.FACING)) return;
            network.detach(filter);
            invalidateCapabilities();
            for (var face:Direction.Plane.HORIZONTAL) MachinePortState.dirty(level,worldPosition.relative(face));
        }

        @Override public void onChunkUnloaded() {
            network.detach(filter);
            super.onChunkUnloaded();
        }

        @Override public void setRemoved() {
            network.detach(filter);
            super.setRemoved();
        }

        private IEnergyStorage power(Direction face) {
            if (tier<2 || mode(face)!=3) return null;
            return new IEnergyStorage() {
                @Override public boolean canReceive() { return !busy && mode(face)==3; }
                @Override public boolean canExtract() { return false; }
                @Override public int extractEnergy(int amount,boolean simulate) { return 0; }
                @Override public int getEnergyStored() { return canReceive()?energy:0; }
                @Override public int getMaxEnergyStored() { return canReceive()?Math.max(capacity(),energy):0; }
                @Override public int receiveEnergy(int amount,boolean simulate) {
                    if (amount<=0 || !canReceive() || !simulate && level.isClientSide) return 0;
                    long now=level.getGameTime();
                    if (now!=powerTick) {
                        powerTick=now;
                        received=0;
                    }
                    int n=Math.min(amount,Math.min(rate()-received,capacity()-energy));
                    if (n<=0) return 0;
                    if (!simulate) {
                        received+=n;
                        energy+=n;
                        setChanged();
                    }
                    return n;
                }
            };
        }

        static boolean acceptsBattery(ItemStack stack) {
            if (stack.isEmpty()) return false;
            if (EquipmentEnergy.source(stack)>0) return true;
            var battery=stack.getCapability(Capabilities.EnergyStorage.ITEM);
            return battery!=null && battery.canExtract();
        }

        // 和加工机相同，电池直接放电，充电材料仅在可以完整接收时消耗一份。
        private void charge() {
            var stack=inventory.getItem(0);
            if (stack.isEmpty()) return;
            int room=capacity()-energy;
            if (room<=0) return;
            int supply=EquipmentEnergy.source(stack);
            if (supply>0) {
                if (supply>room) return;
                var remainder=stack.getCraftingRemainingItem();
                stack.shrink(1);
                if (!remainder.isEmpty()) {
                    if (stack.isEmpty()) inventory.setItem(0,remainder);
                    else Block.popResource(level,worldPosition,remainder);
                }
            } else {
                var battery=stack.getCapability(Capabilities.EnergyStorage.ITEM);
                if (battery==null || !battery.canExtract() || stack.getCount()!=1) return;
                supply=battery.extractEnergy(room,false);
                if (supply<=0 || supply>room || isRemoved() || inventory.getItem(0)!=stack) return;
            }
            energy+=supply;
            setChanged();
        }

        // 单次按下只授权一批。重复交互只能更新操作人和有效期，不能叠加次数或重置机身冷却。
        void crank(ServerPlayer player) {
            if (tier>=2 || busy || !GridPowerCrank.canTurn(this,player)) return;
            operator=player;
            crankUntil=level.getGameTime()+INTERVAL;
            boolean moving=turning();
            coast=INTERVAL+3;
            if (!moving) updateLight(true);
        }

        static int burnValue(ItemStack stack) {
            if (stack.isEmpty() || stack.getCount()>1 && stack.hasCraftingRemainingItem()) return 0;
            return Math.max(0,stack.getBurnTime(RecipeType.SMELTING));
        }

        private void wearDown() {
            if (++wear>=8) {
                level.playSound(null,worldPosition,SoundEvents.ANVIL_DESTROY,SoundSource.BLOCKS,.65f,1.2f);
                level.removeBlock(worldPosition,false);
            } else if (wear==3 || wear==6)
                level.playSound(null,worldPosition,SoundEvents.ITEM_BREAK,SoundSource.BLOCKS,.9f,.85f);
        }

        private int mechanical() {
            if (operator!=null && (workTick>crankUntil || !GridPowerCrank.canTurn(this,operator))) operator=null;
            if (workTick<nextBatch) return 0;
            boolean manual=operator!=null;
            if (!manual && tier==0) return 0;
            var fuel=inventory.getItem(0);
            int ignition=0,items=0;
            if (!manual && burnTime<INTERVAL) {
                ignition=burnValue(fuel);
                if (ignition<=0) return 0;
                items=Math.ceilDiv(INTERVAL-burnTime,ignition);
                if (items>fuel.getCount()) return 0;
            }
            if (work(1,0)==0) return 0;
            nextBatch=workTick+INTERVAL;
            if (manual) {
                operator=null;
                if (tier==0) wearDown();
            } else {
                // 堵塞不点火。跨件结转不足四刻的零头，熔岩桶等容器原槽退回。
                if (items>0) {
                    var remainder=fuel.getCraftingRemainingItem();
                    fuel.shrink(items);
                    if (fuel.isEmpty()) inventory.setItem(0,remainder);
                    burnDuration=ignition;
                }
                burnTime=(int)(burnTime+(long)items*ignition-INTERVAL);
                if (burnTime==0) burnDuration=0;
            }
            return 1;
        }

        // 每面各有一次机会。从上次成功的下一面开始，木石机或只够一次的电量也能轮流服务各管。
        private int work(int maximum,int fee) {
            int start=cursor,count=0;
            var front=getBlockState().getValue(Machines.FACING);
            for (int i=0;i<sides.length && count<maximum && energy>=fee && !isRemoved();i++) {
                int index=(start+i)%sides.length;
                if (sides[index]!=1) continue;
                var face=MachinePorts.side(front,index);
                if (!medium(face,true)) continue;
                drivenFaces|=1<<face.ordinal();
                energy-=fee;
                count++;
                cursor=(index+1)%sides.length;
            }
            if (count>0) setChanged();
            return count;
        }

        void tick() {
            if (level==null || level.isClientSide || isRemoved() || busy || workTick==level.getGameTime()) return;
            workTick=level.getGameTime();
            boolean running=active(),moving=turning();
            int previous=drivenFaces;
            drivenFaces=0;
            busy=true;
            try {
                if (!redstoneAllowed()) batches=coast=0;
                else if (tier<2) batches=mechanical();
                else {
                    charge();
                    if (!isRemoved()) batches=work(sides.length,cost());
                }
            } finally {
                busy=false;
            }
            coast=Math.max(active()?3:0,coast-1);
            if (running!=active() || moving!=turning() || previous!=drivenFaces) updateLight(true);
        }

        @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider lookup) {
            super.saveAdditional(tag,lookup);
            if (tier>0) ContainerHelper.saveAllItems(tag,inventory.getItems(),lookup);
            if (tier==0) tag.putInt("Wear",wear);
            if (tier==1 && burnTime>0) {
                tag.putInt("BurnTime",burnTime);
                tag.putInt("BurnDuration",burnDuration);
            }
            if (tier<2) {
                if (level!=null && nextBatch>level.getGameTime()) tag.putLong("NextBatch",nextBatch);
            } else {
                tag.putInt("Energy",energy);
                tag.putIntArray("Sides",sides);
            }
            tag.putInt("Cursor",cursor);
            filter.save(tag);
        }

        @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider lookup) {
            super.loadAdditional(tag,lookup);
            wear=tier==0?Math.clamp(tag.getInt("Wear"),0,7):0;
            if (tag.contains("Ports")) {
                MachinePortState.decode(tag.getShort("Ports"),sides);
                drivenFaces=tag.getByte("DrivenFaces")&63;
                batches=Integer.bitCount(drivenFaces);
                coast=tag.getBoolean("Turning")?1:0;
            } else {
                inventory.getItems().clear();
                filter.load(tag);
                if (tier>0) ContainerHelper.loadAllItems(tag,inventory.getItems(),lookup);
                energy=tier>=2?Math.max(0,tag.getInt("Energy")):0;
                burnDuration=tier==1?Math.max(0,tag.getInt("BurnDuration")):0;
                burnTime=Math.clamp(tag.getInt("BurnTime"),0,burnDuration);
                nextBatch=tier<2?tag.getLong("NextBatch"):0;
                operator=null;
                cursor=Math.floorMod(tag.getInt("Cursor"),sides.length);
                var saved=tag.getIntArray("Sides");
                for (int i=0;i<sides.length;i++) sides[i]=saved.length==sides.length?saved[i]:0;
            }
            for (int i=0;i<sides.length;i++) sides[i]=tier<2?1:MachinePortState.DRIVER.current(sides[i]);
        }

        @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup) {
            var tag=new CompoundTag();
            tag.putShort("Ports",(short)MachinePortState.encode(sides,false,false));
            if (tier==0) tag.putInt("Wear",wear);
            tag.putByte("DrivenFaces",(byte)drivenFaces);
            tag.putBoolean("Turning",turning());
            return withLight(tag);
        }

        @Override public ClientboundBlockEntityDataPacket getUpdatePacket() {
            return ClientboundBlockEntityDataPacket.create(this);
        }
    }
}
