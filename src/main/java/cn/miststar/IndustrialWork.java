package cn.miststar;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

final class IndustrialWork {
    // 熔岩可直接进地热井。单机熔岩每桶至少 5000 × 960 FE，高于能脉井满配的 3,737,600 FE。
    // 只按正在执行的工序判定，不能因为出液仓还剩熔岩就给下一批金属加价。
    static int peakStepCost(String kind,int base) {
        return base>0 && kind.equals("melter")?Math.max(base,960):base;
    }

    static int stepCost(IndustrialRecipe recipe,int base) {
        return recipe!=null && recipe.line().isEmpty() && recipe.outputFluid().is(Fluids.LAVA)
                ?peakStepCost(recipe.kind(),base):base;
    }

    int stepCost(Job job) {
        return stepCost(job==null?null:job.recipe,ProcessorTuning.energyPerStep(e.kind,e.tier));
    }

    private final MachineEntity e;
    private final IndustrialPump pump;
    final OilWell well;
    private boolean gasFirst;
    private List<RecipeHolder<IndustrialRecipe>> source,recipes=List.of();
    private int extraStep,refund;
    private final ComputeLoad compute=new ComputeLoad();
    int fractionalStep() { return extraStep; }
    int clientLine;
    private boolean committing;

    IndustrialWork(MachineEntity machine) {
        e=machine;
        pump=e.kind.equals("pump")?new IndustrialPump(e):null;
        well=pump!=null && e.tier>=3 && e.tier<=5?new OilWell(e):null;
    }

    private List<RecipeHolder<IndustrialRecipe>> recipes() {
        var all=IndustrialRecipe.all(e.getLevel());
        if (source!=all) {
            source=all;
            feeds=null;
            media=null;
            current=previous=null;
            lastA=lastB=ItemStack.EMPTY;
            recipes=all.stream().filter(h->h.value().kind().equals(e.kind) && h.value().acceptsTier(e.tier))
                    .sorted(java.util.Comparator.comparing(h->h.value().line().isEmpty())).toList();
            custom=recipes.stream().anyMatch(h->!ordinary(h.value().first()) || !ordinary(h.value().second()));
        }
        return recipes;
    }

    // 按配方快照惰性建立本机流体索引，管道每次试送只查对应介质和已成型的工艺
    private java.util.Map<Fluid,List<IndustrialRecipe>> media;

    boolean lineFluid(FluidStack feed) {
        var available=recipes();
        if (media==null) {
            media=new java.util.IdentityHashMap<>();
            for (var holder:available) {
                var r=holder.value();
                if (!r.line().isEmpty() && !r.inputFluid().isEmpty())
                    media.computeIfAbsent(r.inputFluid().getFluid(),key->new ArrayList<>()).add(r);
            }
        }
        var options=media.get(feed.getFluid());
        if (options==null) return false;
        var plan=Factories.workingPlan(e);
        if (plan==null) return false;
        for (var r:options) if (r.line().equals(plan.id()) && FluidStack.isSameFluidSameComponents(r.inputFluid(),feed)) return true;
        return false;
    }

    boolean casts(FluidStack feed) {
        for (var holder:recipes()) {
            var fluid=holder.value().inputFluid();
            if (!fluid.isEmpty() && FluidStack.isSameFluidSameComponents(fluid,feed)) return true;
        }
        return false;
    }

    private static boolean pair(IndustrialRecipe r,ItemStack a,ItemStack b) {
        return (a.isEmpty() || r.first().test(a)) && (b.isEmpty() || r.second().test(b));
    }

    private static boolean matches(IndustrialRecipe r,ItemStack a,ItemStack b) {
        return pair(r,a,b) || r.secondCount()>0 && pair(r,b,a);
    }

    private static boolean ordinary(Ingredient ingredient) {
        return ingredient.getClass()==Ingredient.class && !ingredient.isCustom();
    }

    // 自定义配料的展示样本不能代表实际判定，保留原先逐次进料检查和带组件的工作快照
    private boolean custom;
    private ItemStack lastA=ItemStack.EMPTY,lastB=ItemStack.EMPTY;

    // 进料只记首个物品匹配位置，未命中也能在第一条满足的配方处停止，不为换料生成新列表
    private static final class Feeds {
        private final Item[] first=new Item[16],second=new Item[first.length];
        private final int[] start=new int[first.length];
        private int next;

        int find(List<RecipeHolder<IndustrialRecipe>> recipes,ItemStack a,ItemStack b) {
            Item x=a.getItem(),y=b.getItem();
            for (int i=0;i<first.length && first[i]!=null;i++)
                if (first[i]==x && second[i]==y) return start[i];
            int index=0;
            while (index<recipes.size() && !matches(recipes.get(index).value(),a,b)) index++;
            first[next]=x;
            second[next]=y;
            start[next]=index;
            next=(next+1)%first.length;
            return index;
        }
    }
    private Feeds feeds;

    // 工作与进料互不淘汰。只为首个普通单机配方复用固定物料描述，不记录能否开工
    private record Selection(Item a,Item b,Fluid medium,List<RecipeHolder<IndustrialRecipe>> rows,
                             boolean reverse,Job head) {
        boolean same(Item first,Item second,Fluid fluid) {
            return a==first && b==second && medium==fluid;
        }
    }
    private Selection current,previous;

    private Selection candidates(ItemStack a,ItemStack b) {
        var available=recipes();
        if (available.isEmpty()) return null;
        if (custom) {
            if (current==null || !ItemStack.matches(lastA,a) || !ItemStack.matches(lastB,b)) {
                lastA=a.copy();
                lastB=b.copy();
                var rows=available.stream().filter(h->matches(h.value(),a,b)).toList();
                current=new Selection(null,null,null,rows,false,null);
            }
            return current;
        }
        Item first=a.getItem(),second=b.getItem();
        // 铸造模具通用于多种熔液，工作时才按介质缩小范围，实际流体组件仍在下方核对
        Fluid medium=e.fluids.input.isEmpty()?null:e.fluids.input.getFluid();
        if (current!=null && current.same(first,second,medium)) return current;
        if (previous!=null && previous.same(first,second,medium)) {
            var hit=previous;
            previous=current;
            return current=hit;
        }
        var rows=new ArrayList<RecipeHolder<IndustrialRecipe>>();
        for (var holder:available) {
            var r=holder.value();
            if (medium!=null && !r.inputFluid().isEmpty() && !r.inputFluid().is(medium)) continue;
            if (a.isEmpty() && b.isEmpty() && r.firstCount()!=0) continue;
            if (matches(r,a,b)) rows.add(holder);
        }
        var head=rows.isEmpty()?null:rows.getFirst();
        boolean reverse=head!=null && !pair(head.value(),a,b);
        Job fixed=head!=null && head.value().line().isEmpty()?plan(head,reverse,null):null;
        previous=current;
        return current=new Selection(first,second,medium,rows,reverse,fixed);
    }

    private boolean packable(ItemStack item) {
        var handler=item.copyWithCount(1).getCapability(Capabilities.FluidHandler.ITEM);
        if (handler==null) return false;
        if (e.mode==1) {
            var content=handler.drain(1000,FluidAction.SIMULATE);
            return !content.isEmpty() && (e.fluids.output.isEmpty() || FluidStack.isSameFluidSameComponents(content,e.fluids.output));
        }
        var feed=e.fluids.input;
        if (feed.isEmpty()) {
            for (int i=0;i<handler.getTanks();i++) if (handler.getFluidInTank(i).getAmount()<handler.getTankCapacity(i)) return true;
            return false;
        }
        if (item.is(Items.BUCKET) && (feed.getFluidType().isLighterThanAir() || !feed.isComponentsPatchEmpty())) return false;
        return handler.fill(feed.copyWithAmount(1000),FluidAction.SIMULATE)>0;
    }

    boolean accepts(int slot,ItemStack stack) {
        if (e.fluids.rockFormer) return false;
        if (e.kind.equals("filler")) return slot==0 && packable(stack);
        var a=slot==0?stack:e.getItem(0);
        var b=slot==1?stack:e.getItem(1);
        Factories.Line line=null;
        var choices=recipes();
        if (choices.isEmpty()) return false;
        if (!custom && feeds==null) feeds=new Feeds();
        int start=custom?0:feeds.find(choices,a,b);
        for (int i=start;i<choices.size();i++) {
            var holder=choices.get(i);
            if (!e.permits(holder)) continue;
            var r=holder.value();
            // 索引只跳过前段。第三方程序化配方有时会把样本堆直接交给机器，仍须核对当前配料。
            if (r.mode()>=0 && e.mode!=r.mode() || !matches(r,a,b)) continue;
            if (r.line().isEmpty()) return true;
            if (line==null) line=Factories.inspect(e);
            if (line.id().equals(r.line())) return true;
        }
        return false;
    }

    record Job(ResourceLocation id,int ticks,int a,int b,ItemStack result,ItemStack byproduct,
               FluidStack consumed,FluidStack produced,Factories.Line line,ItemStack bark,IndustrialRecipe recipe) {
        FluidStack secondary() {
            return recipe==null?FluidStack.EMPTY:recipe.secondaryFluid();
        }
    }

    private IndustrialRecipe lastRecovery;
    private OreRecovery.Profile recovery;

    private OreRecovery.Profile profile(IndustrialRecipe recipe) {
        if (recipe==null) return null;
        if (recipe!=lastRecovery) {
            lastRecovery=recipe;
            recovery=OreRecovery.profile(recipe);
        }
        return recovery;
    }

    // 只保存已经结算但尚未装入输出槽的物品，待取完才允许下一批开工
    private NonNullList<ItemStack> pending;

    boolean pending() { return pending!=null; }
    void clear() { pending=null; }

    void dropPending() {
        if (pending!=null) {
            Containers.dropContents(e.getLevel(),e.getBlockPos(),pending);
            clear();
        }
    }

    private void deliver(int slot,ItemStack stack) {
        var before=e.getItem(slot);
        if (!before.isEmpty() && !ItemStack.isSameItemSameComponents(before,stack)) return;
        int space=e.getMaxStackSize(stack)-before.getCount();
        if (space>0) put(slot,stack.split(Math.min(space,stack.getCount())));
    }

    boolean flush() {
        if (pending==null) return true;
        boolean waiting=false;
        for (int i=0;i<pending.size();i++) {
            var item=pending.get(i);
            if (item.isEmpty()) continue;
            deliver(i<2?2:4,item);
            if (!item.isEmpty()) waiting=true;
        }
        if (!waiting) clear();
        return !waiting;
    }

    private void reward(Job job,OreRecovery.Profile profile) {
        var roll=profile.roll(e.getLevel().random,job.line);
        if (roll.extra()==0 && roll.companions().isEmpty()) return;
        // 额外主产物按物品堆叠上限拆分，前两格留给主产物，后续格保存伴生矿
        var extra=job.result.copyWithCount(roll.extra());
        pending=NonNullList.withSize(2+roll.companions().size(),ItemStack.EMPTY);
        if (!extra.isEmpty()) {
            pending.set(0,extra.split(Math.min(extra.getMaxStackSize(),extra.getCount())));
            if (!extra.isEmpty()) pending.set(1,extra);
        }
        for (int i=0;i<roll.companions().size();i++) pending.set(i+2,roll.companions().get(i));
        flush();
    }

    private static ResourceLocation key(String action,FluidStack fluid) {
        var medium=BuiltInRegistries.FLUID.getKey(fluid.getFluid());
        return Cocoon.id("industry/"+action+"/"+medium.getNamespace()+"/"+medium.getPath()+"/"+fluid.getAmount());
    }

    // 仅改动单件副本，容器的实际返回物和进出仓差额一同写回
    private Job container() {
        var item=e.getItem(0);
        if (item.isEmpty() || e.mode==0 && e.fluids.input.isEmpty()) return null;
        var handler=item.copyWithCount(1).getCapability(Capabilities.FluidHandler.ITEM);
        if (handler==null) return null;
        FluidStack fluid;
        boolean fill=e.mode==0;
        if (fill) {
            var feed=e.fluids.input;
            if (item.is(Items.BUCKET) && (feed.getFluidType().isLighterThanAir() || !feed.isComponentsPatchEmpty())) return null;
            int n=handler.fill(feed.copyWithAmount(Math.min(feed.getAmount(),1000)),FluidAction.EXECUTE);
            if (n<=0 || n>Math.min(1000,feed.getAmount())) return null;
            fluid=feed.copyWithAmount(n);
        } else {
            fluid=handler.drain(1000,FluidAction.EXECUTE);
            if (fluid.isEmpty() || fluid.getAmount()>1000) return null;
        }
        var result=handler.getContainer();
        if (!result.isEmpty() && (result.getCount()!=1 || ItemStack.isSameItemSameComponents(item,result))) return null;
        return new Job(key(fill?"fill":"empty",fluid),40,1,0,result.copy(),ItemStack.EMPTY,
                fill?fluid:FluidStack.EMPTY,fill?FluidStack.EMPTY:fluid,null,ItemStack.EMPTY,null);
    }

    // 已成形的专用机先留给匹配的工序，不能在等待水或另一种料时误做低阶产品
    private static final Job WAITING=new Job(null,0,0,0,ItemStack.EMPTY,ItemStack.EMPTY,
            FluidStack.EMPTY,FluidStack.EMPTY,null,ItemStack.EMPTY,null);

    private static Job plan(RecipeHolder<IndustrialRecipe> holder,boolean reverse,Factories.Line line) {
        var r=holder.value();
        int first=r.mold()?0:r.firstCount(),second=r.secondCount();
        return new Job(holder.id(),r.ticks(),reverse?second:first,reverse?first:second,r.output(),
                r.byproduct(),r.inputFluid(),r.outputFluid(),r.line().isEmpty()?null:line,r.bark(),r);
    }

    // 一次只取一个真实源块。整批提交后才换仓，堵住一路时另一条仍可工作。
    private Job extraction() {
        for (int i=0;i<2;i++) {
            boolean gas=gasFirst==(i==0);
            var held=gas?e.fluids.oxygen:e.fluids.output;
            if (held.getAmount()>e.fluidCapacity()-1000) continue;
            var bucket=well.preview(held,gas);
            if (bucket.isEmpty()) continue;
            int ticks=e.tier==3?20:e.tier==4?10:5;
            return new Job(key("drilling",bucket),ticks,0,0,ItemStack.EMPTY,ItemStack.EMPTY,FluidStack.EMPTY,
                    bucket,Factories.inspect(e),ItemStack.EMPTY,null);
        }
        return null;
    }

    private boolean gasWell(Job job) {
        return well!=null && job.line!=null && job.line.id().equals("drilling")
                && job.produced.is(ProcessFluids.get("natural_gas"));
    }

    Job job() {
        if (committing || e.parts.percent(e.partLine())==0) return null;
        if (well!=null && e.partLine().equals("drilling")) return extraction();
        if (pump!=null) {
            var bucket=pump.preview(e.fluids.output);
            if (bucket.isEmpty()) return null;
            return new Job(key("pump",bucket),60,0,0,ItemStack.EMPTY,ItemStack.EMPTY,FluidStack.EMPTY,bucket,null,ItemStack.EMPTY,null);
        }
        if (e.fluids.electrolyzer) return Electrolysis.JOB;
        if (e.kind.equals("filler")) return container();
        var a=e.getItem(0);
        var b=e.getItem(1);
        if (a.isEmpty() && b.isEmpty() && e.fluids.input.isEmpty() && !e.fluids.rockFormer) return null;
        Factories.Line line=null;
        boolean reserved=false;
        var selection=candidates(a,b);
        if (selection==null) return null;
        var choices=selection.rows;
        for (int i=0;i<choices.size();i++) {
            var holder=choices.get(i);
            if (!e.permits(holder)) continue;
            var r=holder.value();
            if (r.mode()>=0 && r.mode()!=e.mode) continue;
            if (!r.line().isEmpty()) {
                if (line==null) line=Factories.inspect(e);
                if (!r.line().equals(line.id())) continue;
            } else if (reserved) break;
            var feed=r.inputFluid();
            if (!feed.isEmpty() && !e.fluids.input.isEmpty() && !FluidStack.isSameFluidSameComponents(feed,e.fluids.input)) continue;
            // 只有相同投料可做液氦批次时才保留物料，其他固体工序允许仓内留有冷媒
            if (r.line().equals("cryo") && feed.isEmpty() && !e.fluids.input.isEmpty()
                    && hasCoolantBatch(choices)) continue;
            boolean reverse=!pair(r,a,b);
            if (!custom && reverse && (r.secondCount()==0 || !pair(r,b,a))) continue;
            boolean fixed=i==0 && selection.head!=null && selection.reverse==reverse;
            int n=reverse?r.secondCount():r.firstCount(),m=reverse?r.firstCount():r.secondCount();
            if (a.getCount()<n || b.getCount()<m) {
                if (!r.line().isEmpty() && (!a.isEmpty() || !b.isEmpty())) reserved=true;
                continue;
            }
            if (!feed.isEmpty() && e.fluids.input.isEmpty()
                    && !feed.is(Fluids.WATER) && !ReactorGases.isSteam(feed)) continue;
            return fixed?selection.head:plan(holder,reverse,line);
        }
        return reserved?WAITING:null;
    }

    private boolean hasCoolantBatch(List<RecipeHolder<IndustrialRecipe>> choices) {
        for (var holder:choices) {
            var r=holder.value();
            if (r.line().equals("cryo") && (r.mode()<0 || r.mode()==e.mode) && e.permits(holder)
                    && FluidStack.isSameFluidSameComponents(r.inputFluid(),e.fluids.input)) return true;
        }
        return false;
    }

    private boolean supplied(Job job) {
        if (job.recipe!=null && !job.recipe.hasLava(e.fluids.output)) return false;
        return job.consumed.isEmpty() || FluidStack.isSameFluidSameComponents(job.consumed,e.fluids.input)
                && e.fluids.input.getAmount()>=job.consumed.getAmount();
    }

    private boolean room(int slot,ItemStack product) {
        if (product.isEmpty()) return true;
        var current=e.getItem(slot);
        return ((current.isEmpty() || ItemStack.isSameItemSameComponents(current,product))
                && current.getCount()+product.getCount()<=e.getMaxStackSize(product));
    }

    private boolean ready(Job job) {
        if (job.line!=null && !job.line.collectors().isEmpty()) {
            var side=e.getItem(4);
            if (!side.isEmpty() && side.getCount()>=e.getMaxStackSize(side) && profile(job.recipe)!=null) return false;
        }
        return room(2,job.result) && room(4,job.byproduct) && room(5,job.bark)
                && (gasWell(job)?e.fluids.fits(FluidStack.EMPTY,job.produced):e.fluids.fits(job.produced,job.secondary()))
                && (job.produced.isEmpty() || PhaseTank.allowsTemperature(e.tier,job.produced.getFluidType().getTemperature(job.produced)));
    }

    boolean paused() {
        if (e.recipeId==null || !e.recipeId.getPath().startsWith("industry/")) return false;
        var job=job();
        return job!=null && job!=WAITING && job.id.equals(e.recipeId) && job.ticks==e.duration;
    }

    int inspection() {
        if (well!=null && e.partLine().equals("drilling")) return e.progress>0 || e.active?e.duration:0;
        if (pump!=null) return e.progress>0 || e.active?60:e.fluids.output.getAmount()>e.fluidCapacity()-1000?-1:0;
        var job=job();
        if (job==null) return 0;
        if (job==WAITING) return -3;
        if (job.recipe!=null && !job.recipe.hasLava(e.fluids.output)) return -3;
        if (!supplied(job)) return job.consumed.is(Fluids.WATER)?-2:-3;
        return ready(job)?job.ticks:-1;
    }

    void inspect(List<Component> lines) {
        if (pending!=null) for (var stack:pending) if (!stack.isEmpty())
            lines.add(Component.translatable("machine.miststar.awaiting_output",stack.getHoverName(),stack.getCount()));
        var line=Factories.inspect(e);
        if (line.id().isEmpty()) return;
        lines.add(line.readout("machine.miststar.assembled",Machines.item(Factories.id(line.id(),e.tier)).getDescription()));
    }

    int lineIndex() {
        if (e.getLevel()==null || e.getLevel().isClientSide) return clientLine;
        return Factories.lineIndex(e);
    }

    private void put(int slot,ItemStack stack) {
        if (stack.isEmpty()) return;
        var before=e.getItem(slot);
        e.setItem(slot,stack.copyWithCount(before.getCount()+stack.getCount()));
    }

    private int saving(int module) {
        // 节能部件和原有回热模块分开折算，合计节省不能超过满额耗电
        return module+(100-module)*e.parts.saving()/100;
    }

    boolean discountedStep() {
        if (e.tier<2 || e.energy<=0) return false;
        var job=job();
        int saved=saving(job!=null && job.line!=null?Math.clamp(job.line.saving(),0,99):0);
        int cost=stepCost(job);
        return e.energy>=cost-(refund+cost*saved)/100;
    }

    void resetCycle() {
        extraStep=refund=0;
        compute.reset();
    }

    // 单机与成型机共用百分之一工步和不足一 FE 的余量，槽位只改变速率与耗电
    int advance(int speed,int bonus,int discount,int demand,int cost) {
        int percent=e.parts.percent(e.partLine());
        if (percent==0) return 0;
        int saving=saving(discount);
        int rate=(int)((long)speed*(100+bonus)*percent/100);
        if (demand>0) {
            if (e.energy<cost-(refund+cost*saving)/100) return 0;
            rate=compute.advance(e,demand,rate);
            if (rate<0) return 0;
        }
        e.display.rate(rate);
        long scaled=(long)rate+extraStep;
        int step=(int)Math.min(scaled/100,e.duration-e.progress);
        if (e.tier>=2) {
            // 允许恰好够支付节能后最后一步的余电，含上一步不足 1 FE 的结转
            long max=(e.energy*100L+refund)/(cost*(100-saving));
            step=(int)Math.min(step,max);
        }
        // 很低的算力可能要多刻才折合一个工步，工步完成时才扣电
        if (step<=0) {
            if (demand==0) return 0;
            extraStep=(int)scaled;
            e.changed();
            return -1;
        }
        if (e.tier>=2) {
            extraStep=(int)(scaled%100);
            long gross=(long)step*cost;
            long credit=refund+gross*saving;
            e.energy-=(int)(gross-credit/100);
            refund=(int)(credit%100);
        }
        return step;
    }

    boolean work(Job job,int speed) {
        if (job==WAITING) {
            if (e.progress!=0) {
                e.progress=0;
                e.changed();
            }
            return false;
        }
        if (!job.id.equals(e.recipeId) || e.duration!=job.ticks) {
            e.recipeId=job.id;
            e.duration=job.ticks;
            e.progress=0;
            resetCycle();
            e.changed();
        }
        if (!supplied(job) || !ready(job)) return false;
        int cost=stepCost(job);
        int step=job.line==null?advance(speed,0,0,0,cost):advance(speed,job.line.speed(),
                Math.clamp(job.line.saving(),0,99),ComputeLoad.demand(job.line.id(),e.tier),cost);
        if (step<=0) return step<0;
        e.progress+=step;
        e.changed();
        if (e.progress<e.duration) return true;
        e.progress=0;
        if (pump!=null) {
            committing=e.fluids.busy=true;
            try {
                if (well!=null && job.line!=null) {
                    if (!well.collect(job.produced) || e.isRemoved()) return false;
                    gasFirst=!gasWell(job);
                } else if (!pump.collect(job.produced) || e.isRemoved()) return false;
            } finally { committing=e.fluids.busy=false; }
        }
        e.getItem(0).shrink(job.a);
        e.getItem(1).shrink(job.b);
        if (e.kind.equals("rock_former") && job.recipe.mode()==2) {
            e.fluids.output.shrink(IndustrialRecipe.LAVA_MB);
            if (e.fluids.output.isEmpty()) e.fluids.output=FluidStack.EMPTY;
        }
        if (gasWell(job)) e.fluids.finish(FluidStack.EMPTY,FluidStack.EMPTY,job.produced);
        else e.fluids.finish(job.consumed,job.produced,job.secondary());
        put(2,job.result);
        put(4,job.byproduct);
        put(5,job.bark);
        if (job.line!=null) {
            var ore=profile(job.recipe);
            if (ore!=null) reward(job,ore);
            else if (job.line.recovery()>0 && e.getLevel().random.nextInt(100)<job.line.recovery()) {
                // 非选矿工序按原回收率回收至多四分之一的基础耗电
                int room=Math.max(0,e.energyCapacity()-e.energy);
                e.energy+=(int)Math.min(room,(long)job.ticks*cost/4);
            }
        }
        e.completed();
        return true;
    }

    void save(CompoundTag tag,HolderLookup.Provider lookup) {
        if (pending!=null) {
            var outputs=new CompoundTag();
            ContainerHelper.saveAllItems(outputs,pending,lookup);
            tag.put("OreOutputs",outputs);
        }
        if (well!=null) well.save(tag);
        compute.save(tag);
        if (extraStep!=0) tag.putInt("FractionalStep",extraStep);
        if (refund!=0) tag.putInt("HeatCredit",refund);
    }
    void load(CompoundTag tag,HolderLookup.Provider lookup) {
        clear();
        if (tag.contains("OreOutputs")) {
            pending=NonNullList.withSize(6,ItemStack.EMPTY);
            ContainerHelper.loadAllItems(tag.getCompound("OreOutputs"),pending,lookup);
        }
        if (well!=null) well.load(tag);
        compute.load(tag);
        extraStep=Math.floorMod(tag.getInt("FractionalStep"),100);
        refund=Math.floorMod(tag.getInt("HeatCredit"),100);
    }
}
