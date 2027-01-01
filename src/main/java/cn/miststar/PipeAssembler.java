package cn.miststar;

import java.util.ArrayList;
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
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

final class PipeAssembler {
    static final int START=26,STOP=27;
    static final String KIND="pipe_assembler";
    private static final List<DeferredHolder<Block,Unit>> UNITS=new ArrayList<>();
    private static final DeferredRegister<BlockEntityType<?>> TYPES=DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE,"miststar");
    static final DeferredHolder<BlockEntityType<?>,BlockEntityType<Entity>> TYPE=TYPES.register(KIND,()->
            BlockEntityType.Builder.of(Entity::new,UNITS.stream().map(DeferredHolder::get).toArray(Block[]::new)).build(null));

    private PipeAssembler() {}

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
            Wildlife.item(id,()->new AssemblerItem(block.get()));
        }
        TYPES.register(bus);
        PipeAssemblerMenu.register(bus);
        bus.addListener((RegisterCapabilitiesEvent event)->{
            event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK,TYPE.get(),Entity::power);
            event.registerBlockEntity(Capabilities.ItemHandler.BLOCK,TYPE.get(),PipeAssemblerPorts::port);
        });
    }

    static MutableComponent label(String key,Object... args) {
        return Component.translatable("menu.miststar.pipe_assembler."+key,args);
    }

    static boolean upgrade(Unit unit,ItemStack source,CompoundTag tag) {
        if (source.getMaxStackSize()!=1 || tag.contains("Ports") || !"miststar:pipe_assembler".equals(tag.getString("id")))
            return false;
        for (var key:List.of("Wear","Progress","BurnTime","BurnDuration")) tag.remove(key);
        if (unit.tier<2) for (var key:List.of("Sides","Energy")) tag.remove(key);
        if (unit.tier<3) for (var key:List.of("Pull","Push")) tag.remove(key);
        return true;
    }

    private static final class AssemblerItem extends BlockItem {
        private final int tier;
        AssemblerItem(Machines.Housing block) {
            super(block,new Properties());
            tier=block.tier;
        }

        @Override public Component getName(ItemStack stack) {
            return Machines.wornName(super.getName(stack),tier==0?Machines.wear(stack):0);
        }

        @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag) {
            super.appendHoverText(stack,context,lines,flag);
            if (tier==6) {
                lines.add(Component.translatable("machine.miststar.ice_joke").withColor(0x9fa9b4));
                return;
            }
            lines.add(label("time",PipeAssemblerTuning.duration(tier)).withColor(0x8cd8dc));
            if (tier<2) {
                lines.add(label(tier==0?"crank":"stone").withColor(0xffd374));
                if (tier==0) lines.add(Component.translatable("machine.miststar.uses_left",8-Machines.wear(stack)).withColor(0xffd374));
                return;
            }
            lines.add(label("cost",PipeAssemblerTuning.cost(tier),PipeAssemblerTuning.items(tier)).withColor(0xffd374));
            lines.add(label("power",PipeAssemblerTuning.capacity(tier),PipeAssemblerTuning.rate(tier)).withColor(0x95da99));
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
            if (player instanceof ServerPlayer server && !player.isSpectator() && level.getBlockEntity(pos) instanceof Entity machine) {
                if (tier<2 && hit.getDirection()==Direction.UP) machine.crank(server);
                else {
                    server.openMenu(machine,buf->buf.writeByte(tier));
                    if (server.containerMenu instanceof PipeAssemblerMenu menu) menu.broadcastChanges();
                }
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        @Override public void setPlacedBy(Level level,BlockPos pos,BlockState state,LivingEntity placer,ItemStack stack) {
            if (tier==0 && !level.isClientSide && level.getBlockEntity(pos) instanceof Entity machine) {
                machine.wear=Math.max(machine.wear,Machines.wear(stack));
                machine.setChanged();
                machine.updateLight(true);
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
                    && level.getBlockEntity(pos) instanceof Entity machine && !MachineWrench.packing(machine)) {
                Containers.dropContents(level,pos,machine.inventory);
                machine.inventory.clearContent();
            }
            super.onRemove(state,level,pos,next,moving);
        }
    }

    static final class Entity extends MachineLight implements MenuProvider {
        final int tier;
        final int[] sides=new int[5];
        final SimpleContainer inventory=new SimpleContainer(11);
        final PipeAssemblerPorts ports=new PipeAssemblerPorts(this);
        int energy,wear,burnTime,burnDuration,progress,mask;
        boolean split,armed,pull,push;
        private boolean busy,running,dirty=true;
        private Plan plan;
        private ServerPlayer operator;
        private long crankUntil,workTick=Long.MIN_VALUE,powerTick=Long.MIN_VALUE;
        private int coast,received;

        Entity(BlockPos pos,BlockState state) {
            super(TYPE.get(),pos,state);
            tier=((Unit)state.getBlock()).tier;
            pull=push=tier>=3;
            inventory.addListener(container->{
                dirty=true;
                setChanged();
            });
        }

        @Override public Component getDisplayName() { return Machines.wornName(getBlockState().getBlock().getName(),wear); }
        @Override public PipeAssemblerMenu createMenu(int window,Inventory inv,Player player) {
            return new PipeAssemblerMenu(window,inv,this,tier);
        }

        int capacity() { return PipeAssemblerTuning.capacity(tier); }
        int cost() { return PipeAssemblerTuning.cost(tier); }
        int rate() { return PipeAssemblerTuning.rate(tier); }
        private long sampleTick;
        private int clientDuration;
        int duration() {
            return clientDuration>0?clientDuration:PipeAssemblerTuning.duration(tier);
        }
        double phase(float partial) {
            if (!running || level==null) return 0;
            return Math.clamp((progress+level.getGameTime()-sampleTick+(double)partial)/duration(),0.0,1.0);
        }
        boolean busy() { return busy; }
        boolean active() { return running; }
        boolean turning() { return running || coast>0; }
        @Override int emission() { return active()?working(KIND,tier):0; }

        int mode(Direction face) {
            if (face==null || level==null || isRemoved()) return 0;
            var front=getBlockState().getValue(Machines.FACING);
            for (int i=0;i<sides.length;i++) if (MachinePorts.side(front,i)==face) return sides[i];
            return 0;
        }

        void setPort(int index,int mode) {
            if (tier<2 || busy || index<0 || index>=sides.length) return;
            if (mode==MachinePortState.REDSTONE) return;
            sides[index]=MachinePortState.FULL.current(mode);
            invalidateCapabilities();
            MachinePortState.changed(this,index);
            setChanged();
            updateLight(true);
        }

        int cycle(int index,boolean reverse) {
            if (index<0 || index>=sides.length) return 0;
            setPort(index,MachinePortState.FULL.next(sides[index],reverse));
            return sides[index];
        }

        boolean setting(int id) {
            if (busy || isRemoved()) return false;
            if (tier>=2 && id>=0 && id<=4) {
                setPort(id,MachinePortState.FULL.toggle(sides[id],false));
                return true;
            }
            if (tier>=2 && id>=9 && id<=13) {
                cycle(id-9,false);
                return true;
            }
            if (tier>=3 && id==7) pull=!pull;
            else if (tier>=3 && id==8) push=!push;
            else if (id==20 || id==START || id==STOP) {
                // 两位玩家同时按下停止时，后到的请求不能重启装配
                if (id==START && armed || id==STOP && !armed) return false;
                if (id==20) {
                    if (progress!=0) return false;
                    for (int i=0;i<10;i++) if (!inventory.getItem(i).isEmpty()) return false;
                    split=!split;
                    armed=split;
                    mask=0;
                } else if (armed) {
                    armed=false;
                    mask=0;
                } else {
                    // 按开机时的实物确定一批的通道，缺料时等待补齐而不改做更少通道的管道
                    if (!split) {
                        int selected=channels(inventory);
                        if (Integer.bitCount(selected)<2) return false;
                        mask=selected;
                    }
                    armed=true;
                }
                // 原料只在完工时扣除，停止时丢弃本次工步即可取回全部余料
                progress=coast=0;
                running=false;
                operator=null;
                plan=null;
                dirty=true;
                invalidateCapabilities();
            } else return false;
            setChanged();
            updateLight(true);
            return true;
        }

        @Override public void setBlockState(BlockState state) {
            var old=getBlockState();
            super.setBlockState(state);
            if (level==null || level.isClientSide || old.getValue(Machines.FACING)==state.getValue(Machines.FACING)) return;
            invalidateCapabilities();
            for (var face:Direction.Plane.HORIZONTAL) MachinePortState.dirty(level,worldPosition.relative(face));
        }

        private IEnergyStorage power(Direction face) {
            if (tier<2 || !MachinePortState.power(mode(face))) return null;
            return new IEnergyStorage() {
                @Override public boolean canReceive() { return !busy && MachinePortState.power(mode(face)); }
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

        private void charge() {
            var stack=inventory.getItem(10);
            if (stack.isEmpty()) return;
            int room=capacity()-energy;
            if (room<=0) return;
            int supply=EquipmentEnergy.source(stack);
            if (supply>0) {
                if (supply>room) return;
                var remainder=stack.getCraftingRemainingItem();
                stack.shrink(1);
                if (!remainder.isEmpty()) {
                    if (stack.isEmpty()) inventory.setItem(10,remainder);
                    else Block.popResource(level,worldPosition,remainder);
                }
            } else {
                var battery=stack.getCapability(Capabilities.EnergyStorage.ITEM);
                if (battery==null || !battery.canExtract() || stack.getCount()!=1) return;
                supply=battery.extractEnergy(room,false);
                if (supply<=0 || supply>room || isRemoved() || inventory.getItem(10)!=stack) return;
            }
            energy+=supply;
            setChanged();
        }

        void crank(ServerPlayer player) {
            if (tier>=2 || busy || !GridPowerCrank.canTurn(this,player)) return;
            operator=player;
            crankUntil=level.getGameTime()+4;
            boolean moving=turning();
            coast=7;
            if (!moving) updateLight(true);
        }

        private void wearDown() {
            if (++wear>=8) {
                level.playSound(null,worldPosition,SoundEvents.ANVIL_DESTROY,SoundSource.BLOCKS,.65f,1.2f);
                level.removeBlock(worldPosition,false);
            } else if (wear==3 || wear==6)
                level.playSound(null,worldPosition,SoundEvents.ITEM_BREAK,SoundSource.BLOCKS,.9f,.85f);
        }

        // 原件和结果同时核对，拆出的各根管占用各自的输出槽
        private record Plan(List<ItemStack> inputs,List<ItemStack> outputs) {
            boolean fits(SimpleContainer inventory) {
                for (int i=0;i<outputs.size();i++) {
                    var result=outputs.get(i);
                    if (result.isEmpty()) continue;
                    var old=inventory.getItem(i+5);
                    if (!old.isEmpty() && (!ItemStack.isSameItemSameComponents(old,result)
                            || old.getCount()>=old.getMaxStackSize())) return false;
                }
                return true;
            }

            boolean same(Plan other) {
                for (int i=0;i<inputs.size();i++)
                    if (!ItemStack.matches(inputs.get(i),other.inputs.get(i))) return false;
                return true;
            }

            void finish(SimpleContainer inventory) {
                for (int i=0;i<5;i++) {
                    if (!inputs.get(i).isEmpty()) inventory.removeItem(i,1);
                    var result=outputs.get(i);
                    if (!result.isEmpty()) inventory.setItem(i+5,result.copyWithCount(inventory.getItem(i+5).getCount()+1));
                }
            }
        }

        static int channels(SimpleContainer inventory) {
            int bits=0;
            for (int i=0;i<5;i++) if (!inventory.getItem(i).isEmpty()) bits|=1<<i;
            return bits;
        }

        static boolean accepts(int tier,int mask,boolean split,SimpleContainer inventory,int slot,ItemStack stack) {
            if (slot<0 || slot>=5 || stack.isEmpty() || !(Block.byItem(stack.getItem()) instanceof Conduits.Pipe pipe)) return false;
            if (pipe.tier==6?tier<2:pipe.tier>tier) return false;
            if (split) return slot==0 && pipe.kind==Conduits.Kind.BUNDLE && !BundleParts.split(stack).isEmpty();
            if (pipe.kind.ordinal()!=slot || mask!=0 && (mask&(1<<slot))==0
                    || !BundleParts.validSingle(stack)) return false;
            for (int i=0;i<5;i++) {
                var old=inventory.getItem(i);
                if (!old.isEmpty() && (!(Block.byItem(old.getItem()) instanceof Conduits.Pipe p) || p.tier!=pipe.tier))
                    return false;
            }
            return true;
        }

        private Plan prepare() {
            if (!armed) return null;
            var inputs=new ArrayList<ItemStack>(5);
            var outputs=new ArrayList<ItemStack>(5);
            var parts=new ArrayList<ItemStack>(5);
            for (int i=0;i<5;i++) {
                var stack=inventory.getItem(i);
                boolean used=split?i==0:(mask&(1<<i))!=0;
                if (used) {
                    if (!accepts(tier,mask,split,inventory,i,stack)) return null;
                    parts.add(stack.copyWithCount(1));
                } else if (!stack.isEmpty()) return null;
                inputs.add(stack.copyWithCount(1));
                outputs.add(ItemStack.EMPTY);
            }
            if (split) {
                var singles=BundleParts.split(inputs.getFirst());
                if (singles.size()<2 || singles.size()>5) return null;
                for (var pipe:singles) {
                    int index=Integer.numberOfTrailingZeros(BundleParts.mask(pipe));
                    if (index>=5 || pipe.getCount()!=1 || !outputs.get(index).isEmpty()) return null;
                    outputs.set(index,pipe);
                }
            } else {
                if (parts.size()<2) return null;
                var result=BundleParts.combine(parts);
                if (result.getCount()!=1 || BundleParts.mask(result)!=mask) return null;
                outputs.set(0,result);
            }
            return new Plan(inputs,outputs);
        }

        private boolean powered() {
            if (tier>=2) {
                if (energy<cost()) return false;
                energy-=cost();
                return true;
            }
            if (operator!=null) return true;
            if (tier==0) return false;
            if (burnTime==0) {
                var fuel=inventory.getItem(10);
                int ticks=LogisticsDriver.Entity.burnValue(fuel);
                if (ticks<=0) return false;
                var remainder=fuel.getCraftingRemainingItem();
                inventory.removeItem(10,1);
                if (!remainder.isEmpty()) inventory.setItem(10,remainder);
                burnDuration=burnTime=ticks;
            }
            if (--burnTime==0) burnDuration=0;
            return true;
        }

        private void process() {
            if (tier>=2) charge();
            if (!isRemoved() && tier>=3 && MachinePortState.transfers(sides,pull && armed,push)) ports.transfer();
            if (isRemoved()) return;
            if (operator!=null && (crankUntil<workTick || !GridPowerCrank.canTurn(this,operator))) operator=null;
            if (dirty) {
                var next=prepare();
                if (progress!=0 && (next==null || plan!=null && !plan.same(next))) {
                    progress=0;
                    setChanged();
                }
                plan=next;
                dirty=false;
            }
            if (plan==null || !plan.fits(inventory) || !powered()) return;
            running=true;
            setChanged();
            if (++progress<duration()) return;
            progress=0;
            plan.finish(inventory);
            if (tier==0) wearDown();
        }

        void tick() {
            if (level==null || level.isClientSide || isRemoved() || busy || workTick==level.getGameTime()) return;
            workTick=level.getGameTime();
            boolean before=running,moving=turning();
            running=false;
            busy=true;
            try { if (redstoneAllowed()) process(); }
            finally { busy=false; }
            coast=Math.max(running?3:0,coast-1);
            updateLight(before!=running || moving!=turning() || running && (progress==0 || (progress&3)==0));
        }

        private void saveSettings(CompoundTag tag) {
            tag.putBoolean("Split",split);
            tag.putBoolean("Armed",armed);
            if (split && !armed) tag.putBoolean("SplitStopped",true);
            tag.putInt("Mask",mask);
            tag.putInt("Progress",progress);
            if (tier==0) tag.putInt("Wear",wear);
        }

        @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider lookup) {
            super.saveAdditional(tag,lookup);
            saveSettings(tag);
            ContainerHelper.saveAllItems(tag,inventory.getItems(),lookup);
            if (tier==1 && burnTime>0) {
                tag.putInt("BurnTime",burnTime);
                tag.putInt("BurnDuration",burnDuration);
            }
            if (tier>=2) {
                tag.putInt("Energy",energy);
                tag.putIntArray("Sides",sides);
                tag.putBoolean("Pull",pull);
                tag.putBoolean("Push",push);
            }
        }

        @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider lookup) {
            super.loadAdditional(tag,lookup);
            wear=tier==0?Math.clamp(tag.getInt("Wear"),0,7):0;
            split=tag.getBoolean("Split");
            mask=tag.getInt("Mask")&31;
            armed=split?!tag.getBoolean("SplitStopped"):Integer.bitCount(mask)>=2 && tag.getBoolean("Armed");
            if (!armed || split) mask=0;
            if (tag.contains("Ports")) {
                sampleTick=level==null?0:level.getGameTime();
                clientDuration=Math.clamp(tag.getInt("Duration"),1,32000);
                int ports=tag.getInt("Ports");
                MachinePortState.decode(ports,sides);
                pull=tier>=3 && (ports&1024)!=0;
                push=tier>=3 && (ports&2048)!=0;
                running=tag.getBoolean("Running");
                coast=tag.getBoolean("Turning")?1:0;
            } else {
                inventory.getItems().clear();
                ContainerHelper.loadAllItems(tag,inventory.getItems(),lookup);
                energy=tier>=2?Math.max(0,tag.getInt("Energy")):0;
                burnDuration=tier==1?Math.max(0,tag.getInt("BurnDuration")):0;
                burnTime=Math.clamp(tag.getInt("BurnTime"),0,burnDuration);
                pull=tier>=3 && MachinePortState.automatic(tag,"Pull");
                push=tier>=3 && MachinePortState.automatic(tag,"Push");
                var saved=tag.getIntArray("Sides");
                for (int i=0;i<sides.length;i++) sides[i]=tier>=2 && saved.length==sides.length && saved[i]!=MachinePortState.REDSTONE
                        ?MachinePortState.FULL.current(saved[i]):0;
                operator=null;
                running=false;
                coast=0;
                dirty=true;
                plan=null;
            }
            progress=Math.clamp(tag.getInt("Progress"),0,duration()-1);
        }

        @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup) {
            var tag=new CompoundTag();
            saveSettings(tag);
            tag.putInt("Ports",MachinePortState.encode(sides,pull,push));
            tag.putInt("Duration",duration());
            tag.putBoolean("Running",running);
            tag.putBoolean("Turning",turning());
            return withLight(tag);
        }

        @Override public ClientboundBlockEntityDataPacket getUpdatePacket() {
            return ClientboundBlockEntityDataPacket.create(this);
        }
    }
}
