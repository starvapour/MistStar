package cn.miststar;

import java.util.List;
import java.util.Map;
import java.util.HashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;

final class MachineEntity extends MachineLight implements WorldlyContainer, MenuProvider {
    static final int CAPACITY=100000,WATER=16000;
    private static final int[] NONE={};
    final String kind,id;
    final int tier;
    final MachinePorts ports=new MachinePorts();
    final MachinePortState portOptions;
    final int[] sides=new int[5];
    final MachineDisplay display=new MachineDisplay(this);
    private static final int SIGNAL_PORT=8192;
    private int shownPorts;
    boolean computePort;
    // 只由单机状态包触发，初次载入区块和读取存档不重放完工特效。
    boolean impactPending;

    private final NonNullList<ItemStack> items;
    final MachineAssembler assembler;
    final IndustrialFluids fluids;
    final IndustrialWork industry;
    final RunningParts parts;
    private final Map<ResourceLocation,Integer> smelted=new HashMap<>();
    int progress,duration,wear,energy,water,mode;
    int burnTime,burnDuration;
    private int coast;

    boolean turning() { return active || coast>0; }
    boolean pull,push,active;
    ResourceLocation recipeId;
    private ResourceLocation lockId;
    private int marked=-1;
    private boolean premixed,industrialLock;
    private long crankUntil=-1;
    private ServerPlayer operator;
    private List<RecipeHolder<MachineRecipe>> source,recipes=List.of();
    private RecipeHolder<MachineRecipe> pinned;
    private Job cached;
    private ItemStack lastA=ItemStack.EMPTY,lastB=ItemStack.EMPTY;
    private final net.minecraft.world.item.crafting.RecipeManager.CachedCheck<SingleRecipeInput,SmeltingRecipe> furnace=
            net.minecraft.world.item.crafting.RecipeManager.createCheck(RecipeType.SMELTING);

    MachineEntity(BlockPos pos,BlockState state) {
        super(Machines.TYPE.get(),pos,state);
        var machine=(Machines.Processor)state.getBlock();
        kind=machine.kind;
        tier=machine.tier;
        id=machine.id;
        parts=new RunningParts(this,kind,tier);
        items=NonNullList.withSize(kind.equals("assembler")?14:kind.equals("sawmill")?6:5,ItemStack.EMPTY);
        fluids=new IndustrialFluids(this);
        industry=new IndustrialWork(this);
        assembler=kind.equals("assembler")?new MachineAssembler(this):null;
        portOptions=MachinePorts.inputs(this)>0 || fluids.inlet?MachinePortState.FULL:MachinePortState.NO_INPUT;
        if (fluids.rockFormer && tier>=2) {
            sides[1]=2; // 底部出料
            sides[2]=sides[3]=1; // 左右均可接水或熔岩
            sides[4]=3; // 背面供电
        }
        push=tier>=3;
    }

    private boolean canPull() { return tier>=3 && portOptions.current(1)!=0; }

    @Override public Component getDisplayName() { return Machines.wornName(getBlockState().getBlock().getName(),wear); }
    @Override public net.minecraft.world.inventory.AbstractContainerMenu createMenu(int window,Inventory inventory,Player player) {
        return assembler==null?new MachineMenu(window,inventory,this):assembler.menu(window,inventory);
    }
    @Override public int getContainerSize() { return items.size(); }
    @Override public boolean isEmpty() { return items.stream().allMatch(ItemStack::isEmpty); }
    @Override public ItemStack getItem(int index) { return items.get(index); }
    @Override public void setItem(int index,ItemStack stack) {
        items.set(index,stack);
        stack.limitSize(getMaxStackSize(stack));
        changed();
    }
    @Override public ItemStack removeItem(int index,int amount) {
        var stack=ContainerHelper.removeItem(items,index,amount);
        if (!stack.isEmpty()) changed();
        return stack;
    }
    @Override public ItemStack removeItemNoUpdate(int index) { return ContainerHelper.takeItem(items,index); }
    @Override public void clearContent() { items.clear(); industry.clear(); changed(); }
    @Override public boolean stillValid(Player player) { return Container.stillValidBlockEntity(this,player); }

    // 原版漏斗回退路径也不能绕过单面配置和整机每刻限额
    @Override public int[] getSlotsForFace(Direction face) { return NONE; }
    @Override public boolean canPlaceItemThroughFace(int slot,ItemStack stack,Direction face) { return false; }
    @Override public boolean canTakeItemThroughFace(int slot,ItemStack stack,Direction face) { return false; }
    @Override public void setBlockState(BlockState state) {
        var old=getBlockState();
        super.setBlockState(state);
        if (level!=null && old.getValue(Machines.FACING)!=state.getValue(Machines.FACING)) MachinePorts.invalidate(this);
    }

    private int speed() { return ProcessorTuning.speed(kind,tier); }
    String partLine() {
        if (tier<3 || !(kind.equals("pump") || kind.equals("squeezer"))) return "";
        var plan=Factories.workingPlan(this);
        return plan==null?"":plan.id();
    }

    int energyPerStep() {
        if (kind.equals("melter") && level!=null && !getItem(0).isEmpty())
            return industry.stepCost(industry.job());
        return ProcessorTuning.energyPerStep(kind,tier);
    }
    private int ratedPower() {
        long base=(long)speed()*energyPerStep();
        return (int)((base*parts.percent(partLine())*(100-parts.saving())+9999)/10000);
    }
    int energyCapacity() { return ProcessorTuning.energyCapacity(kind,tier); }
    int fluidCapacity() { return ProcessorTuning.fluidCapacity(kind,tier); }
    void changed() { setChanged(); }

    private int portBits() {
        int bits=MachinePortState.encode(sides,pull,push)|(computePort?4096:0);
        for (int i=2;i<sides.length;i++) if (sides[i]==MachinePortState.REDSTONE) return signalPort()?bits|SIGNAL_PORT:bits;
        return bits;
    }

    // 拆散后保留红石口的配置，单机只接收相邻方块的信号
    int shownPort(int index) {
        int mode=sides[index];
        if (mode!=MachinePortState.REDSTONE) return mode;
        if (index<2) return 0;
        boolean formed=level!=null && level.isClientSide?(shownPorts&SIGNAL_PORT)!=0:signalPort();
        return formed?mode:0;
    }

    private int storedPort(int index,int mode) {
        if (mode==MachinePortState.REDSTONE && (tier<3 || index<2)) return 0;
        return portOptions.withCompute(tier>=3).current(mode);
    }

    private boolean hasComputePort() {
        for (int mode:sides) if (MachinePortState.compute(mode)) return true;
        return FactoryPorts.hasCompute(this);
    }

    private void refreshCompute() {
        if (tier<3) return;
        boolean needed=hasComputePort() && ComputeNetwork.requires(this);
        if (needed==computePort) return;
        computePort=needed;
        for (int i=0;i<sides.length;i++) if (MachinePortState.compute(sides[i])) MachinePortState.changed(this,i);
    }

    @Override int emission() {
        int working=turning()?MachineLight.working(kind,tier):0;
        return Math.max(Math.max(working,fluid(fluids.oxygen)),Math.max(fluid(fluids.input),fluid(fluids.output)));
    }

    private List<RecipeHolder<MachineRecipe>> recipes() {
        var all=MachineRecipe.all(level);
        if (all!=source) {
            source=all;
            recipes=all.stream().filter(r->r.value().kind().equals(kind)).toList();
            pinned=null;
            cached=null;
        }
        return recipes;
    }

    // 重载后按原配方标识复查，缺失时保持锁定并停机
    private RecipeHolder<IndustrialRecipe> industrialChoice(ItemStack sample,boolean verify) {
        if (tier<3 || !kind.equals("alloy") || sample.isEmpty()) return null;
        var index=industry.lineIndex();
        if (index<1 || index>Factories.PLANS.size()) return null;
        String line=Factories.PLANS.get(index-1).id();
        RecipeHolder<IndustrialRecipe> choice=null;
        for (var holder:IndustrialRecipe.all(level)) {
            var r=holder.value();
            if (r.tier()>tier || !kind.equals(r.kind()) || !line.equals(r.line()) || !r.output().is(sample.getItem())) continue;
            if (verify && lockId!=null && !lockId.equals(holder.id())) continue;
            if (choice!=null) return null;
            choice=holder;
        }
        return choice;
    }

    boolean canMarkIndustry(ItemStack sample) {
        return industrialChoice(sample,false)!=null;
    }

    boolean permits(RecipeHolder<IndustrialRecipe> recipe) {
        return marked<0 || industrialLock && recipe.value().output().is(Item.byId(marked))
                && (lockId==null || lockId.equals(recipe.id()));
    }

    MachineRecipe locked() {
        if (marked<0) return null;
        if (industrialLock) {
            var recipe=industrialChoice(new ItemStack(Item.byId(marked)),true);
            if (recipe==null) return null;
            // 界面仅需两种原料和产物，实际加工始终使用完整的工业配方
            var r=recipe.value();
            return new MachineRecipe(kind,r.first(),r.firstCount(),r.second(),r.secondCount(),r.output(),1,0,-1,r.ticks());
        }
        recipes();
        if (pinned==null) {
            for (var holder:recipes) {
                var r=holder.value();
                if (Item.getId(r.output().getItem())==marked && (r.secondCount()==0)==premixed
                        && (lockId==null || lockId.equals(holder.id()))) {
                    pinned=holder;
                    break;
                }
            }
        }
        return pinned==null?null:pinned.value();
    }

    boolean pin(ItemStack stack) { return bind(stack,false); }

    private boolean bind(ItemStack stack,boolean mix) {
        if (tier<3 || !kind.equals("alloy") || progress>0) return false;
        var advanced=mix?null:industrialChoice(stack,false);
        RecipeHolder<MachineRecipe> choice=null;
        if (advanced!=null) {
            var r=advanced.value();
            var a=getItem(0);
            var b=getItem(1);
            if (!fitsOutput(r.output(),false) || !pair(r.first(),r.second(),a,b) && !pair(r.first(),r.second(),b,a)) return false;
        } else if (!stack.isEmpty()) {
            for (var holder:recipes()) {
                var r=holder.value();
                if (r.output().is(stack.getItem()) && (r.secondCount()==0)==mix
                        && compatible(r,getItem(0),getItem(1)) && fitsOutput(r.output(),false)) {
                    if (choice!=null) return false;
                    choice=holder;
                }
            }
            if (choice==null) return false;
        }
        cached=null;
        pinned=choice;
        industrialLock=advanced!=null;
        lockId=advanced!=null?advanced.id():choice==null?null:choice.id();
        marked=stack.isEmpty()?-1:Item.getId(stack.getItem());
        premixed=mix;
        changed();
        return true;
    }

    void setPort(int index,int mode) {
        if (index<0 || index>=sides.length) return;
        if (mode==MachinePortState.REDSTONE && (index<2 || !signalPort())) return;
        int next=storedPort(index,mode);
        if (!FactoryPorts.allowed(this,index,next)) return;
        sides[index]=next;
        MachinePorts.invalidate(this);
        MachinePortState.changed(this,index);
        changed();
    }

    // 进料仓按当前界面分开清空，取消尚未结算的工序，保留物品、其他仓和已扣电量
    boolean discardInput(boolean extraTank) {
        if (tier<2 || fluids.busy || level==null || level.isClientSide) return false;
        if (extraTank && fluids.rockFormer) {
            if (fluids.output.isEmpty()) return false;
            fluids.output=FluidStack.EMPTY;
        } else if (extraTank) {
            if (!kind.equals("freezer") || water<=0) return false;
            water=0;
        } else {
            if (!fluids.inlet || fluids.input.isEmpty()) return false;
            fluids.input=FluidStack.EMPTY;
        }
        progress=duration=coast=0;
        recipeId=null;
        cached=null;
        industry.resetCycle();
        active=false;
        display.begin(0);
        display.finish(false);
        changed();
        updateLight(true);
        return true;
    }

    boolean setting(int key) {
        if (tier<2) return false;
        if (key>=9 && key<=13) {
            int i=key-9;
            var options=portOptions.withCompute(ComputeNetwork.requires(this));
            boolean signal=i>=2 && signalPort();
            int next=shownPort(i);
            do next=options.next(next,false,signal);
            while (next!=0 && !FactoryPorts.allowed(this,i,next));
            setPort(i,next);
            return true;
        } else if (key==7 && canPull()) pull=!pull;
        else if (tier>=3 && key==8) push=!push;
        else if (key==15 && marked>=0 && !industrialLock) return bind(new ItemStack(Item.byId(marked)),!premixed);
        else if (key>=20 && progress==0 && (key<=24 && kind.equals("freezer")
                || key<=22 && kind.equals("rock_former") || key<=21 && kind.equals("filler"))) {
            mode=key-20;
            cached=null;
        }
        else return false;
        changed();
        return true;
    }

    // 未填满的两格也必须能分别对应两种配料
    private static boolean pair(Ingredient x,Ingredient y,ItemStack a,ItemStack b) {
        return (a.isEmpty() || x.test(a)) && (b.isEmpty() || y.test(b));
    }
    private static boolean compatible(MachineRecipe r,ItemStack a,ItemStack b) {
        return pair(r.first(),r.second(),a,b) || pair(r.first(),r.second(),b,a);
    }
    @Override public boolean canPlaceItem(int slot,ItemStack stack) {
        if (slot==3 && tier==1) return burnValue(stack)>0;
        if (slot==3) return tier>=2 && LogisticsDriver.Entity.acceptsBattery(stack);
        if (assembler!=null) return assembler.accepts(slot,stack);
        if (slot<0 || slot>=MachinePorts.inputs(this) || stack.isEmpty()) return false;
        if (industrialLock) return industry.accepts(slot,stack);
        if (marked<0 && industry.accepts(slot,stack)) return true;
        if (slot==1 && !kind.equals("alloy") && !kind.equals("freezer") || stack.isEmpty()) return false;
        if (kind.equals("kiln")) return furnace.getRecipeFor(new SingleRecipeInput(stack),level).isPresent();
        if (kind.equals("freezer") && slot==0 && mode<4 && stack.is(Items.WATER_BUCKET)) return water<=fluidCapacity()-1000;
        var other=getItem(1-slot);
        if (marked>=0) {
            var r=locked();
            return r!=null && compatible(r,stack,other);
        }
        for (var holder:recipes()) {
            var r=holder.value();
            if (kind.equals("freezer") && r.mode()!=mode) continue;
            if (compatible(r,stack,other)) return true;
        }
        return false;
    }

    private boolean fitsOutput(ItemStack output,boolean count) {
        var current=getItem(2);
        return (current.isEmpty() || ItemStack.isSameItemSameComponents(current,output)) &&
                (!count || current.getCount()+output.getCount()<=getMaxStackSize(output));
    }

    private record Job(ResourceLocation recipe,ItemStack output,int ticks,int a,int b,int water,float chance) {}

    private Job match() {
        if (industrialLock) return null;
        var a=getItem(0);
        var b=getItem(1);
        if (kind.equals("kiln")) {
            if (a.isEmpty()) return null;
            var input=new SingleRecipeInput(a);
            var holder=furnace.getRecipeFor(input,level).orElse(null);
            if (holder==null) return null;
            var r=holder.value();
            return new Job(holder.id(),r.assemble(input,level.registryAccess()),r.getCookingTime(),1,0,0,1);
        }
        if (a.isEmpty() && b.isEmpty() && (!kind.equals("freezer") || water==0 || mode>=4)) return null;
        var available=recipes();
        // 配方表、工序、锁或投料变动才重新筛选。加水可能改变可用配方。
        if (!kind.equals("freezer") && cached!=null && ItemStack.matches(lastA,a) && ItemStack.matches(lastB,b))
            return cached;
        if (marked>=0 && locked()==null) return null;
        Job found=null;
        for (var holder:available) {
            if (marked>=0 && holder!=pinned) continue;
            var r=holder.value();
            if (kind.equals("freezer") && (r.mode()!=mode || water<r.water())) continue;
            if (r.firstCount()==0) {
                if (!b.isEmpty() || !a.isEmpty() && !a.is(Items.BUCKET)) continue;
            } else if (!compatible(r,a,b)) continue;
            boolean swap=r.firstCount()!=0 && !r.first().test(a);
            int n=swap?r.secondCount():r.firstCount(),m=swap?r.firstCount():r.secondCount();
            if (a.getCount()<n || b.getCount()<m) continue;
            if (found!=null) return null;
            found=new Job(holder.id(),r.output(),r.ticks(),n,m,r.water(),r.chance());
        }
        if (found!=null && !kind.equals("freezer")) {
            cached=found;
            lastA=a.copy();
            lastB=b.copy();
        }
        return found;
    }

    int inspectionState() {
        if (industry.pending()) return -1;
        if (assembler!=null) return assembler.inspectionState();
        int extra=marked<0 || industrialLock?industry.inspection():0;
        if (extra!=0) return extra;
        var job=match();
        return job==null?0:job.output.isEmpty() || !fitsOutput(job.output,true)?-1:job.ticks;
    }

    void inspect(Inspect.Rows lines) {
        fluids.inspect(lines);
        industry.inspect(lines);
        for (int slot=4;slot<=(kind.equals("sawmill")?5:4);slot++) {
            var product=getItem(slot);
            lines.item(product);
            if (!product.isEmpty()) lines.add(Component.translatable("machine.miststar.byproduct",
                    Component.translatable(product.getDescriptionId()),product.getCount()));
        }
    }

    boolean hasSecondary() { return hasSecondary(kind); }

    static boolean hasSecondary(String kind) {
        return switch (kind) {
            case "sawmill","squeezer","mill","sifter","filler" -> true;
            default -> false;
        };
    }

    void crank(ServerPlayer player) {
        if (tier>=2 || player.isSpectator() || !stillValid(player)) return;
        operator=player;
        crankUntil=level.getGameTime()+4;
    }

    private void charge() {
        var battery=getItem(3);
        if (battery.isEmpty()) return;
        int room=energyCapacity()-energy;
        if (room<=0) return;
        int amount=EquipmentEnergy.source(battery);
        if (amount>0) {
            if (amount>room) return;
            energy+=amount;
            var bottle=battery.getCraftingRemainingItem();
            battery.shrink(1);
            if (!bottle.isEmpty()) {
                if (battery.isEmpty()) items.set(3,bottle);
                else Block.popResource(level,worldPosition,bottle);
            }
        } else {
            var cell=battery.getCapability(Capabilities.EnergyStorage.ITEM);
            if (cell==null || !cell.canExtract()) return;
            int received=cell.extractEnergy(room,false);
            if (received<=0 || received>room) return;
            energy+=received;
        }
        changed();
    }

    boolean sufficientPower() {
        if (tier<2) return true;
        // 正常满电时不重复检索配方，余电低于最高单步耗电时再按实际配方及节能量判断。
        int peak=IndustrialWork.peakStepCost(kind,ProcessorTuning.energyPerStep(kind,tier));
        return energy>=peak || energy>0 && industry.discountedStep();
    }

    private static int burnValue(ItemStack stack) {
        if (stack.isEmpty() || stack.getCount()>1 && stack.hasCraftingRemainingItem()) return 0;
        return Math.max(0,stack.getBurnTime(RecipeType.SMELTING));
    }

    private void ignite(int value) {
        var fuel=getItem(3);
        var remainder=fuel.getCraftingRemainingItem();
        fuel.shrink(1);
        if (fuel.isEmpty()) items.set(3,remainder);
        burnTime=burnDuration=value;
    }

    void tick() {
        refreshCompute();
        // 红石暂停在主动收发、充电和加工之前生效，保留本批工时及分数工步
        if (Factories.auxiliary(this) || Factories.displayOnly(this) || !redstoneAllowed()) {
            if (assembler!=null) assembler.refresh();
            operator=null;
            coast=0;
            display.begin(0);
            int bits=portBits();
            boolean changed=display.finish(false) || active || shownPorts!=bits;
            shownPorts=bits;
            active=false;
            updateLight(changed);
            return;
        }
        boolean running;
        boolean manual=false;
        int ignition=0;
        if (tier<2) {
            running=operator!=null && level.getGameTime()<=crankUntil && operator.isAlive()
                    && operator.level()==level && stillValid(operator) && operator.containerMenu==operator.inventoryMenu;
            if (!running) operator=null;
            manual=running;
            if (tier==1 && !manual) {
                if (burnTime==0) ignition=burnValue(getItem(3));
                running=burnTime>0 || ignition>0;
            }
        } else {
            MachinePorts.tick(this);
            industry.flush();
            charge();
            if (kind.equals("freezer") && mode<4 && getItem(0).is(Items.WATER_BUCKET) && water<=fluidCapacity()-1000) {
                items.set(0,new ItemStack(Items.BUCKET));
                water+=1000;
                changed();
            }
            running=parts.percent(partLine())>0 && sufficientPower();
        }
        // 断电或松开曲柄时保留同一批的进度，取走必要原料后应能立刻换方。
        if (assembler==null && !running && progress>0 && !industry.paused()) {
            var paused=match();
            if (paused==null || !paused.recipe.equals(recipeId)) {
                progress=0;
                changed();
            }
        }
        int speed=assembler!=null || running?speed():0;
        display.begin(speed);
        boolean next=assembler!=null?assembler.work(speed):running && work(speed);
        if (!isRemoved()) {
            // 只有能实际推进加工时才点燃新燃料。已经点燃的燃料和熔炉一样持续燃烧。
            if (next && ignition>0) ignite(ignition);
            if (burnTime>0) {
                if (--burnTime==0) burnDuration=0;
                changed();
            }
            boolean previous=turning();
            // 手摇脉冲之间留三刻惯性，刚交付一批时也不中断转动。余转不推进配方。
            if (next && manual) coast=4;
            else if (running || progress==0 && getItem(0).isEmpty()) coast=0;
            else if (coast>0) coast--;
            int bits=portBits();
            boolean changed=display.finish(next) || active!=next || previous!=(next || coast>0) || shownPorts!=bits;
            shownPorts=bits;
            active=next;
            updateLight(changed);
        }
    }

    // 以配方为单位提交，缺电或出料受阻时保留同一批的进度
    boolean work(int speed) {
        if (parts.percent(partLine())==0 || !industry.flush()) return false;
        if (industry.well!=null && partLine().equals("drilling") && industry.well.advance()) return true;
        if (marked<0 || industrialLock) {
            var job=industry.job();
            if (job!=null) {
                display.operation(job);
                return industry.work(job,speed);
            }
        }
        var job=match();
        if (job==null || !job.recipe.equals(recipeId) || job.ticks!=duration) {
            if (progress!=0) {
                progress=0;
                changed();
            }
            if (job==null) return false;
            recipeId=job.recipe;
            duration=job.ticks;
            industry.resetCycle();
        }
        if (job.output.isEmpty() || !fitsOutput(job.output,true)) return false;
        if (job.water>0) display.water();
        int step=industry.advance(speed,0,0,0,energyPerStep());
        if (step<=0) return false;
        progress+=step;
        changed();
        if (progress<duration) return true;
        progress=0;
        if (kind.equals("kiln")) smelted.merge(job.recipe,regrind(getItem(0),job.output)?0:1,Integer::sum);
        getItem(0).shrink(job.a);
        getItem(1).shrink(job.b);
        water-=job.water;
        if (job.chance>=1 || level.random.nextFloat()<job.chance) {
            if (getItem(2).isEmpty()) items.set(2,job.output.copy());
            else getItem(2).grow(job.output.getCount());
        }
        completed();
        return true;
    }

    void completed() {
        if (tier==0) {
            if (wear==7) {
                level.playSound(null,worldPosition,SoundEvents.ANVIL_DESTROY,SoundSource.BLOCKS,.65f,1.2f);
                level.removeBlock(worldPosition,false);
            } else restoreWear(wear+1);
        }
    }

    void restoreWear(int n) {
        wear=n;
        int state=n>=6?2:n>=3?1:0;
        if (getBlockState().getValue(Machines.DAMAGE)!=state) {
            level.setBlock(worldPosition,getBlockState().setValue(Machines.DAMAGE,state),Block.UPDATE_ALL);
            if (n==3 || n==6) level.playSound(null,worldPosition,SoundEvents.ITEM_BREAK,SoundSource.BLOCKS,.9f,.85f);
        }
        changed();
    }

    // 同一种粉经换矿后仍可由成品原量磨回时，照常解锁烧炼配方，但和本地金属粉一样不再累积经验
    private boolean regrind(ItemStack powder,ItemStack product) {
        if (product.getCount()!=1) return false;
        return powder.getTags().anyMatch(tag->{
            var id=tag.location();
            if (!id.getNamespace().equals("c") || !id.getPath().startsWith("dusts/")) return false;
            var ingot=ResourceLocation.fromNamespaceAndPath("c","ingots/"+id.getPath().substring("dusts/".length()));
            if (!product.is(TagKey.create(Registries.ITEM,ingot))) return false;
            for (var holder:MachineRecipe.all(level)) {
                var r=holder.value();
                if (r.kind().equals("mill") && r.firstCount()==1 && r.second().isEmpty() && r.chance()==1
                        && r.water()==0 && r.output().getCount()==1 && r.output().is(tag)
                        && r.first().test(product)) return true;
            }
            for (var holder:IndustrialRecipe.all(level)) {
                var r=holder.value();
                if (r.kind().equals("mill") && r.line().isEmpty() && r.firstCount()==1 && r.second().isEmpty()
                        && r.inputFluid().isEmpty() && r.output().getCount()==1 && r.output().is(tag)
                        && r.first().test(product)) return true;
            }
            return false;
        });
    }

    void award(Player player) {
        if (!(level instanceof ServerLevel world) || smelted.isEmpty()) return;
        var known=new java.util.ArrayList<RecipeHolder<?>>();
        for (var entry:smelted.entrySet()) {
            var holder=world.getRecipeManager().byKey(entry.getKey()).orElse(null);
            if (holder==null || !(holder.value() instanceof SmeltingRecipe r)) continue;
            known.add(holder);
            float xp=r.getExperience()*entry.getValue();
            int count=(int)xp;
            if (world.random.nextFloat()<xp-count) count++;
            if (count>0) ExperienceOrb.award(world,player==null?Vec3.atCenterOf(worldPosition):player.position(),count);
        }
        if (player!=null) player.awardRecipes(known);
        smelted.clear();
        changed();
    }

    @Override protected void applyImplicitComponents(DataComponentInput components) {
        super.applyImplicitComponents(components);
        components.get(net.minecraft.core.component.DataComponents.MAX_STACK_SIZE);
        // 放置回调单独恢复物品上的磨损或电量，方块不能再持有另一份过期读数。
        components.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
    }

    @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider lookup) {
        super.saveAdditional(tag,lookup);
        ContainerHelper.saveAllItems(tag,items,lookup);
        parts.save(tag,lookup);
        tag.putInt("Wear",wear);
        fluids.save(tag,lookup);
        industry.save(tag,lookup);
        if (assembler!=null) assembler.save(tag,lookup);
        tag.putInt("Progress",progress);
        tag.putInt("Duration",duration);
        tag.putInt("Energy",energy);
        if (burnTime>0) {
            tag.putInt("BurnTime",burnTime);
            tag.putInt("BurnDuration",burnDuration);
        }
        tag.putInt("Water",water);
        display.save(tag);
        tag.putInt("Mode",mode);
        tag.putIntArray("Sides",(standaloneSides==null?sides:standaloneSides).clone());
        tag.putBoolean("Pull",pull);
        tag.putBoolean("Push",push);
        if (recipeId!=null) tag.putString("Recipe",recipeId.toString());
        if (lockId!=null) {
            tag.putString("Lock",lockId.toString());
            tag.putString("Metal",BuiltInRegistries.ITEM.getKey(Item.byId(marked)).toString());
            tag.putBoolean("Mix",premixed);
            tag.putBoolean("IndustrialLock",industrialLock);
        }
        var used=new CompoundTag();
        smelted.forEach((key,n)->used.putInt(key.toString(),n));
        tag.put("Smelted",used);
    }

    @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider lookup) {
        super.loadAdditional(tag,lookup);
        if (tag.contains("Active")) {
            active=tag.getBoolean("Active");
            coast=tag.getBoolean("Turning")?1:0;
            wear=tag.getInt("Wear");
            display.receive(tag);
            parts.receive(tag);
            if (tag.contains("Ports")) {
                int bits=tag.getInt("Ports");
                shownPorts=bits;
                MachinePortState.decode(bits,sides);
                computePort=(bits&4096)!=0;
                for (int i=0;i<sides.length;i++) sides[i]=storedPort(i,sides[i]);
                pull=canPull() && (bits&1024)!=0;
                push=tier>=3 && (bits&2048)!=0;
            }
            return;
        }
        items.clear();
        cached=null;
        ContainerHelper.loadAllItems(tag,items,lookup);
        parts.load(tag,lookup);
        fluids.load(tag,lookup);
        industry.load(tag,lookup);
        if (assembler!=null) assembler.load(tag,lookup);
        wear=tag.getInt("Wear");
        progress=tag.getInt("Progress");
        duration=tag.getInt("Duration");
        // 降低上限只停止新入库，已存能量和水仍可用于后续加工。
        energy=Math.max(0,tag.getInt("Energy"));
        burnDuration=tier==1?Math.max(0,tag.getInt("BurnDuration")):0;
        burnTime=Math.clamp(tag.getInt("BurnTime"),0,burnDuration);
        water=Math.max(0,tag.getInt("Water"));
        mode=tag.getInt("Mode");
        int[] saved=tag.getIntArray("Sides");
        for (int i=0;i<sides.length;i++)
            sides[i]=saved.length==sides.length?storedPort(i,saved[i]):0;
        pull=canPull() && MachinePortState.automatic(tag,"Pull");
        push=tier>=3 && MachinePortState.automatic(tag,"Push");
        recipeId=tag.contains("Recipe")?ResourceLocation.tryParse(tag.getString("Recipe")):null;
        display.restore(tag);
        lockId=tag.contains("Lock")?ResourceLocation.tryParse(tag.getString("Lock")):null;
        marked=lockId==null?-1:Item.getId(BuiltInRegistries.ITEM.get(ResourceLocation.parse(tag.getString("Metal"))));
        pinned=null;
        premixed=tag.getBoolean("Mix");
        industrialLock=marked>=0 && tag.getBoolean("IndustrialLock");
        smelted.clear();
        var used=tag.getCompound("Smelted");
        for (String key:used.getAllKeys()) smelted.put(ResourceLocation.parse(key),used.getInt(key));
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        var tag=new CompoundTag();
        tag.putBoolean("Active",active);
        if (coast>0) tag.putBoolean("Turning",true);
        tag.putInt("Wear",wear);
        if (tier>=2) tag.putInt("Ports",portBits());
        display.send(tag);
        parts.send(tag);
        return withLight(tag);
    }
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }

    @Override public void onDataPacket(Connection connection,ClientboundBlockEntityDataPacket packet,HolderLookup.Provider lookup) {
        int serial=display.serial();
        super.onDataPacket(connection,packet,lookup);
        if (serial!=display.serial()) impactPending=display.finished(0) && !display.multiblock();
    }

    final ContainerData data=new ContainerData() {
        // 只有打开客户端界面的机器才需要缓存来自服务器的额定值。
        private int[] remote;
        private boolean tuning(int key) { return key==16 || key>=MachineMenu.ENERGY_CAP && key<getCount(); }
        @Override public int getCount() { return MachineMenu.DATA_SIZE; }
        @Override public int get(int key) {
            if (remote!=null && tuning(key)) return remote[key];
            return switch (key) {
                case 0 -> progress;
                case 1 -> duration;
                case 2 -> energy&65535;
                case 3 -> energy>>>16;
                case 4 -> water&65535;
                case 5 -> mode;
                case 6 -> wear;
                case 7 -> pull?1:0;
                case 8 -> push?1:0;
                case 9,10,11,12,13 -> level!=null && level.isClientSide?sides[key-9]:shownPort(key-9);
                case 14 -> marked;
                case 15 -> industrialLock?2:premixed?1:0;
                case 16 -> ratedPower()&65535;
                case 17,18,19,20,MachineMenu.INPUT_HIGH,MachineMenu.OUTPUT_HIGH -> fluids.data(key);
                case 21 -> industry.lineIndex();
                case MachineMenu.WATER_HIGH -> water>>>16;
                case MachineMenu.ENERGY_CAP -> energyCapacity()&65535;
                case MachineMenu.ENERGY_CAP+1 -> energyCapacity()>>>16;
                case MachineMenu.FLUID_CAP -> fluidCapacity()&65535;
                case MachineMenu.FLUID_CAP+1 -> fluidCapacity()>>>16;
                case MachineMenu.RATE_HIGH -> ratedPower()>>>16;
                case MachineMenu.STEP_COST -> energyPerStep();
                case MachineMenu.BURN_TIME -> burnTime&65535;
                case MachineMenu.BURN_TIME+1 -> burnTime>>>16;
                case MachineMenu.BURN_DURATION -> burnDuration&65535;
                case MachineMenu.BURN_DURATION+1 -> burnDuration>>>16;
                case MachineMenu.COMPUTE_DEMAND -> ComputeLoad.demand(MachineEntity.this)&65535;
                case MachineMenu.COMPUTE_DEMAND+1 -> ComputeLoad.demand(MachineEntity.this)>>>16;
                case MachineMenu.COMPUTE_RECEIVED -> ComputeNetwork.received(MachineEntity.this)&65535;
                case MachineMenu.COMPUTE_RECEIVED+1 -> ComputeNetwork.received(MachineEntity.this)>>>16;
                case MachineMenu.OXYGEN -> fluids.oxygen.getAmount()&65535;
                case MachineMenu.OXYGEN+1 -> fluids.oxygen.getAmount()>>>16;
                case MachineMenu.OXYGEN_ID -> net.minecraft.core.registries.BuiltInRegistries.FLUID.getId(fluids.oxygen.getFluid());
                case MachineMenu.WELL_DEPTH -> industry.well==null?0:industry.well.depth();
                case MachineMenu.WELL_STATUS -> industry.well==null?0:industry.well.status();
                default -> 0;
            };
        }
        @Override public void set(int key,int value) {
            if (tuning(key)) {
                if (remote==null) remote=new int[getCount()];
                remote[key]=value&65535;
                return;
            }
            switch (key) {
                case 0 -> progress=value;
                case 1 -> duration=value;
                case 2 -> energy=(energy&~65535)|(value&65535);
                case 3 -> energy=(energy&65535)|(value<<16);
                case 4 -> water=MachineMenu.join(value,water>>>16);
                case MachineMenu.WATER_HIGH -> water=MachineMenu.join(water,value);
                case 5 -> mode=value;
                case 6 -> wear=value;
                case 7 -> pull=canPull() && value!=0;
                case 8 -> push=tier>=3 && value!=0;
                case 9,10,11,12,13 -> sides[key-9]=storedPort(key-9,value);
                case 14 -> { marked=value; pinned=null; }
                case 15 -> { industrialLock=value==2; premixed=value==1; pinned=null; }
                case 17,18,19,20,MachineMenu.INPUT_HIGH,MachineMenu.OUTPUT_HIGH -> fluids.set(key,value);
                case 21 -> industry.clientLine=value;
            }
        }
    };
}
