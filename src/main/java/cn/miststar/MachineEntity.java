package cn.miststar;

import java.util.List;
import java.util.Map;
import java.util.HashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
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
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;

final class MachineEntity extends BlockEntity implements WorldlyContainer, MenuProvider {
    static final int CAPACITY=100000,WATER=16000;
    private static final int[] NONE={};
    final String kind,id;
    final int tier;
    final MachinePorts ports=new MachinePorts();
    final int[] sides={1,2,0,0,3};
    private final NonNullList<ItemStack> items=NonNullList.withSize(4,ItemStack.EMPTY);
    private final Map<ResourceLocation,Integer> smelted=new HashMap<>();
    int progress,duration,wear,energy,water,mode;
    boolean pull,push,active;
    private ResourceLocation recipeId,lockId;
    private int marked=-1;
    private boolean premixed;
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
    }

    @Override public Component getDisplayName() { return Machines.wornName(getBlockState().getBlock().getName(),wear); }
    @Override public MachineMenu createMenu(int window,Inventory inventory,Player player) {
        return new MachineMenu(window,inventory,this);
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
    @Override public void clearContent() { items.clear(); changed(); }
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

    private int speed() { return tier<2?tier+1:1<<(tier-2); }
    void changed() { setChanged(); }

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
    MachineRecipe locked() {
        if (marked<0) return null;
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
        RecipeHolder<MachineRecipe> choice=null;
        if (!stack.isEmpty()) {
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
        lockId=choice==null?null:choice.id();
        marked=stack.isEmpty()?-1:Item.getId(stack.getItem());
        premixed=mix;
        changed();
        return true;
    }

    boolean setting(int key) {
        if (tier<2) return false;
        if (key>=9 && key<=13) {
            int i=key-9;
            sides[i]=(sides[i]+1)%4;
            MachinePorts.invalidate(this);
        } else if (tier>=3 && key==7) pull=!pull;
        else if (tier>=3 && key==8) push=!push;
        else if (key==15 && marked>=0) return bind(new ItemStack(Item.byId(marked)),!premixed);
        else if (key>=20 && key<=24 && kind.equals("freezer") && progress==0) {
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
        if (slot==3) return tier>=2 && (EquipmentEnergy.source(stack)>0 || stack.getCapability(Capabilities.EnergyStorage.ITEM)!=null);
        if (slot>1 || slot==1 && !kind.equals("alloy") && !kind.equals("freezer") || stack.isEmpty()) return false;
        if (kind.equals("kiln")) return furnace.getRecipeFor(new SingleRecipeInput(stack),level).isPresent();
        if (kind.equals("freezer") && slot==0 && mode<4 && stack.is(Items.WATER_BUCKET)) return water<=WATER-1000;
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

    void crank(ServerPlayer player) {
        if (tier>=2 || player.isSpectator() || !stillValid(player)) return;
        operator=player;
        crankUntil=level.getGameTime()+4;
    }

    private void charge() {
        var battery=getItem(3);
        if (battery.isEmpty() || energy>=CAPACITY) return;
        int amount=EquipmentEnergy.source(battery);
        if (amount>0) {
            if (amount>CAPACITY-energy) return;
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
            int received=cell.extractEnergy(CAPACITY-energy,false);
            if (received<=0) return;
            energy+=received;
        }
        changed();
    }

    void tick() {
        boolean running;
        if (tier<2) {
            running=operator!=null && level.getGameTime()<=crankUntil && operator.isAlive()
                    && operator.level()==level && stillValid(operator) && operator.containerMenu==operator.inventoryMenu;
            if (!running) operator=null;
        } else {
            MachinePorts.tick(this);
            charge();
            if (kind.equals("freezer") && mode<4 && getItem(0).is(Items.WATER_BUCKET) && water<=WATER-1000) {
                items.set(0,new ItemStack(Items.BUCKET));
                water+=1000;
                changed();
            }
            running=energy>=16;
        }
        // 断电或松开曲柄时保留同一批的进度，取走必要原料后应能立刻换方。
        if (!running && progress>0) {
            var paused=match();
            if (paused==null || !paused.recipe.equals(recipeId)) {
                progress=0;
                changed();
            }
        }
        boolean next=running && work(speed());
        if (!isRemoved() && active!=next) {
            active=next;
            var state=getBlockState();
            level.sendBlockUpdated(worldPosition,state,state,Block.UPDATE_CLIENTS);
        }
    }

    // 以配方为单位提交，缺电或出料受阻时保留同一批的进度
    boolean work(int speed) {
        var job=match();
        if (job==null || !job.recipe.equals(recipeId) || job.ticks!=duration) {
            if (progress!=0) {
                progress=0;
                changed();
            }
            if (job==null) return false;
            recipeId=job.recipe;
            duration=job.ticks;
        }
        if (job.output.isEmpty() || !fitsOutput(job.output,true)) return false;
        int step=Math.min(speed,duration-progress);
        if (tier>=2) step=Math.min(step,energy/16);
        if (step<=0) return false;
        if (tier>=2) energy-=16*step;
        progress+=step;
        changed();
        if (progress<duration) return true;
        progress=0;
        getItem(0).shrink(job.a);
        getItem(1).shrink(job.b);
        water-=job.water;
        if (job.chance>=1 || level.random.nextFloat()<job.chance) {
            if (getItem(2).isEmpty()) items.set(2,job.output.copy());
            else getItem(2).grow(job.output.getCount());
        }
        if (kind.equals("kiln")) smelted.merge(job.recipe,1,Integer::sum);
        if (tier==0) {
            if (wear==7) {
                level.playSound(null,worldPosition,SoundEvents.ANVIL_DESTROY,SoundSource.BLOCKS,.65f,1.2f);
                level.removeBlock(worldPosition,false);
            } else restoreWear(wear+1);
        }
        return true;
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

    @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider lookup) {
        super.saveAdditional(tag,lookup);
        ContainerHelper.saveAllItems(tag,items,lookup);
        tag.putInt("Wear",wear);
        tag.putInt("Progress",progress);
        tag.putInt("Duration",duration);
        tag.putInt("Energy",energy);
        tag.putInt("Water",water);
        tag.putInt("Mode",mode);
        tag.putIntArray("Sides",sides);
        tag.putBoolean("Pull",pull);
        tag.putBoolean("Push",push);
        if (recipeId!=null) tag.putString("Recipe",recipeId.toString());
        if (lockId!=null) {
            tag.putString("Lock",lockId.toString());
            tag.putString("Metal",BuiltInRegistries.ITEM.getKey(Item.byId(marked)).toString());
            tag.putBoolean("Mix",premixed);
        }
        var used=new CompoundTag();
        smelted.forEach((key,n)->used.putInt(key.toString(),n));
        tag.put("Smelted",used);
    }

    @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider lookup) {
        super.loadAdditional(tag,lookup);
        if (tag.contains("Active")) {
            active=tag.getBoolean("Active");
            wear=tag.getInt("Wear");
            return;
        }
        items.clear();
        cached=null;
        ContainerHelper.loadAllItems(tag,items,lookup);
        wear=tag.getInt("Wear");
        progress=tag.getInt("Progress");
        duration=tag.getInt("Duration");
        energy=tag.getInt("Energy");
        water=tag.getInt("Water");
        mode=tag.getInt("Mode");
        int[] saved=tag.getIntArray("Sides");
        if (saved.length==5) System.arraycopy(saved,0,sides,0,5);
        pull=tag.getBoolean("Pull");
        push=tag.getBoolean("Push");
        recipeId=tag.contains("Recipe")?ResourceLocation.tryParse(tag.getString("Recipe")):null;
        lockId=tag.contains("Lock")?ResourceLocation.tryParse(tag.getString("Lock")):null;
        marked=lockId==null?-1:Item.getId(BuiltInRegistries.ITEM.get(ResourceLocation.parse(tag.getString("Metal"))));
        pinned=null;
        premixed=tag.getBoolean("Mix");
        smelted.clear();
        var used=tag.getCompound("Smelted");
        for (String key:used.getAllKeys()) smelted.put(ResourceLocation.parse(key),used.getInt(key));
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        var tag=new CompoundTag();
        tag.putBoolean("Active",active);
        tag.putInt("Wear",wear);
        return tag;
    }
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }

    final ContainerData data=new ContainerData() {
        @Override public int getCount() { return 17; }
        @Override public int get(int key) {
            return switch (key) {
                case 0 -> progress;
                case 1 -> duration;
                case 2 -> energy&65535;
                case 3 -> energy>>>16;
                case 4 -> water;
                case 5 -> mode;
                case 6 -> wear;
                case 7 -> pull?1:0;
                case 8 -> push?1:0;
                case 9,10,11,12,13 -> sides[key-9];
                case 14 -> marked;
                case 15 -> premixed?1:0;
                default -> tier<2?0:speed()*16;
            };
        }
        @Override public void set(int key,int value) {
            switch (key) {
                case 0 -> progress=value;
                case 1 -> duration=value;
                case 2 -> energy=(energy&~65535)|(value&65535);
                case 3 -> energy=(energy&65535)|(value<<16);
                case 4 -> water=value;
                case 5 -> mode=value;
                case 6 -> wear=value;
                case 7 -> pull=value!=0;
                case 8 -> push=value!=0;
                case 9,10,11,12,13 -> sides[key-9]=value;
                case 14 -> { marked=value; pinned=null; }
                case 15 -> { premixed=value!=0; pinned=null; }
            }
        }
    };
}
