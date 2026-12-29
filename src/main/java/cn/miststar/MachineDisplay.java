package cn.miststar;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * 单格机与机组共用一次真实加工的时钟。仅发送外观编号、颜色和动作节点。
 * 展示栈在接收端独立重建，不接触菜单里的库存、样本、名称或容器内容。
 */
final class MachineDisplay {
    // 每个物品或流体占两个整数，依次为注册编号和可选的纯显示色。
    private static final int A=0,B=2,PRODUCT=4,INPUT=6,OUTPUT=8,MEDIUM=10,IN_LEVEL=12,OUT_LEVEL=13;
    private static final int STEP=14,TOTAL=15,RATE=16,LINE=17,SERIAL=18,FRACTION=19,BASE=20;
    // 只有真实产出后的短暂停留窗口才附加上一批，供高速加工和管道立即抽走成品时显示。
    private static final int LEFT=20,HOLD=21,LAST_LINE=22,LAST_A=23,LAST_B=25,LAST_PRODUCT=27,
            LAST_MEDIUM=29,LAST_OUTPUT=31,INSTANT=33,SIZE=34;
    private static final int POTION=0x1000000,DYE=0x2000000;
    private final MachineEntity e;
    private final int[] data=new int[SIZE];
    private int before,priorTotal,priorFraction,stock,stored,rate,line,fluid,color;
    private ResourceLocation recipe;
    private boolean industrial,dirty;
    private long anchor,completed,lastLevel;
    private int shownIn,shownOut;
    private View view;

    MachineDisplay(MachineEntity machine) { e=machine; }

    private long now() { return e.getLevel()==null?0:e.getLevel().getGameTime(); }
    private static int tint(PotionContents contents) {
        return contents==null?0:POTION|(contents.getColor()&0xffffff);
    }
    private static boolean pair(int[] d,int index,int id,int rgb) {
        if (d[index]==id && d[index+1]==rgb) return false;
        d[index]=id;
        d[index+1]=rgb;
        return true;
    }
    private static boolean item(int[] d,int index,ItemStack stack) {
        if (stack.isEmpty()) return pair(d,index,0,0);
        int rgb=tint(stack.get(DataComponents.POTION_CONTENTS));
        var dye=stack.get(DataComponents.DYED_COLOR);
        if (dye!=null) rgb=DYE|(dye.rgb()&0xffffff);
        return pair(d,index,Item.getId(stack.getItem()),rgb);
    }
    private static int id(FluidStack f) {
        return f.isEmpty()?0:BuiltInRegistries.FLUID.getId(f.getFluid());
    }
    private static int tint(FluidStack f) { return f.isEmpty()?0:tint(f.get(DataComponents.POTION_CONTENTS)); }
    private static int level(int amount,int capacity) {
        return amount<=0 || capacity<=0?0:Math.clamp((255L*amount+capacity-1)/capacity,1,255);
    }

    private boolean sample(int[] d) {
        ItemStack a=ItemStack.EMPTY,b=ItemStack.EMPTY;
        int slots=MachinePorts.inputs(e);
        for (int i=0;i<slots;i++) {
            int slot=MachinePorts.inputSlot(e,i);
            var stack=e.getItem(slot);
            if (stack.isEmpty() || e.assembler!=null && e.assembler.returned(slot)
                    || slot==0 && e.kind.equals("freezer") && e.mode<4 && stack.is(Items.BUCKET)) continue;
            if (a.isEmpty()) a=stack;
            else {
                b=stack;
                if (!a.is(b.getItem())) break;
            }
        }
        boolean changed=item(d,A,a);
        changed|=item(d,B,b);
        changed|=item(d,PRODUCT,e.getItem(2));
        boolean water=e.kind.equals("freezer") && e.water>0;
        var in=e.fluids.input;
        var out=e.fluids.output;
        changed|=pair(d,INPUT,water?BuiltInRegistries.FLUID.getId(Fluids.WATER):id(in),water?0:tint(in));
        changed|=pair(d,OUTPUT,id(out),tint(out));
        int capacity=water || !in.isEmpty() || !out.isEmpty() || e.fluids.electrolyzer?e.fluidCapacity():0;
        d[IN_LEVEL]=level(water?e.water:in.getAmount(),capacity);
        // 电解机的两个气仓介质固定，沿用同一读数字段的低字节传氢压、高字节传氧压
        int pressure=level(out.getAmount(),capacity);
        if (e.fluids.electrolyzer) {
            int oxygen=level(e.fluids.oxygen.getAmount(),capacity);
            changed|=(d[OUT_LEVEL]>>>8==0)!=(oxygen==0);
            pressure|=oxygen<<8;
        }
        d[OUT_LEVEL]=pressure;
        return changed;
    }

    private static int index(String name) {
        if (!name.isEmpty()) for (int i=0;i<Factories.PLANS.size();i++)
            if (Factories.PLANS.get(i).id().equals(name)) return i+1;
        return 0;
    }
    private static String name(int index) {
        return index>0 && index<=Factories.PLANS.size()?Factories.PLANS.get(index-1).id():"";
    }

    // 主动输送与加料完成后、真正扣料前取样，不把旧成品或手动塞入的物品当成新出货。
    void begin(int speed) {
        dirty=sample(data);
        before=e.progress;
        priorTotal=e.duration;
        priorFraction=e.industry.fractionalStep();
        stock=e.getItem(2).getCount();
        stored=e.fluids.output.getAmount();
        recipe=e.recipeId;
        rate=speed*100;
        line=fluid=color=0;
        industrial=false;
    }
    void operation(IndustrialWork.Job job) {
        industrial=true;
        if (job.line()!=null) {
            line=index(job.line().id());
            rate=(int)((long)rate*(100+job.line().speed())/100);
        }
        fluid=id(job.consumed());
        color=tint(job.consumed());
    }
    void rate(int hundredths) { rate=hundredths; }
    void water() { fluid=BuiltInRegistries.FLUID.getId(Fluids.WATER); }

    private void commit(boolean item,boolean liquid) {
        data[SERIAL]=data[SERIAL]==Integer.MAX_VALUE?1:data[SERIAL]+1;
        data[HOLD]=data[LEFT]=Math.clamp(25L*e.duration/Math.max(1,rate),1,10);
        completed=now();
        data[LAST_LINE]=line;
        System.arraycopy(data,A,data,LAST_A,4);
        pair(data,LAST_MEDIUM,fluid,color);
        item(data,LAST_PRODUCT,item?e.getItem(2):ItemStack.EMPTY);
        var output=liquid?e.fluids.output:FluidStack.EMPTY;
        pair(data,LAST_OUTPUT,id(output),tint(output));
    }

    boolean finish(boolean ran) {
        long time=now();
        boolean same=priorTotal==e.duration && java.util.Objects.equals(recipe,e.recipeId);
        int fraction=ran && industrial?e.industry.fractionalStep():0;
        int actual=0;
        if (ran && e.progress==0) {
            boolean item=e.getItem(2).getCount()>stock;
            boolean liquid=e.fluids.output.getAmount()>stored;
            if (item || liquid) {
                commit(item,liquid);
                data[INSTANT]=before==0 || !same?1:0;
                dirty=true;
            } else {
                dirty|=data[LEFT]>0;
                data[LEFT]=0;
            }
            dirty|=sample(data);
        } else if (ran) {
            int advance=e.progress-(same?before:0);
            int prior=same && industrial?priorFraction:0;
            // 节能或供电不足时以实走步数为准。分数步进用百分之一工步，避免交替增量逐刻发包。
            actual=advance==(rate+prior)/100?rate:Math.max(0,advance*100);
            dirty|=!same || data[LINE]!=line;
            data[LINE]=line;
            dirty|=pair(data,MEDIUM,fluid,color);
        }
        if (e.progress==0) {
            dirty|=data[STEP]!=0 || data[LINE]!=0;
            data[LINE]=0;
            pair(data,MEDIUM,0,0);
        }
        dirty|=actual!=data[RATE] || e.progress!=0 && (data[STEP]!=before || data[TOTAL]!=e.duration);
        data[RATE]=actual;
        data[STEP]=e.progress;
        data[FRACTION]=fraction;
        data[TOTAL]=ran || e.progress>0?e.duration:0;
        anchor=time;
        // 连续注液时限制液面包。介质变化、开停及成功不等待下一次液面采样。
        int delta=Math.max(Math.abs(shownIn-data[IN_LEVEL]),Math.abs((shownOut&255)-(data[OUT_LEVEL]&255)));
        if (e.fluids.electrolyzer) delta=Math.max(delta,Math.abs((shownOut>>>8)-(data[OUT_LEVEL]>>>8)));
        if (dirty || delta>0 && time-lastLevel>=(delta>=16?4:20)) {
            shownIn=data[IN_LEVEL];
            shownOut=data[OUT_LEVEL];
            lastLevel=time;
            view=null;
            return true;
        }
        return false;
    }

    void save(CompoundTag tag) {
        if (data[SERIAL]!=0) tag.putInt("WorkSerial",data[SERIAL]);
        if (e.progress>0) {
            if (data[LINE]!=0) tag.putString("WorkLine",lineId());
            if (data[MEDIUM]!=0) tag.putBoolean("WorkFluid",true);
        }
    }
    void restore(CompoundTag tag) {
        Arrays.fill(data,0);
        view=null;
        data[SERIAL]=Math.max(0,tag.getInt("WorkSerial"));
        if (e.progress>0) {
            data[LINE]=index(tag.getString("WorkLine"));
            if (tag.getBoolean("WorkFluid")) {
                sample(data);
                pair(data,MEDIUM,data[INPUT],data[INPUT+1]);
            }
        }
    }

    void send(CompoundTag tag) {
        // 服务端区块可能在下一刻、下一次机器 tick 前才组包，不能吞掉只持续一刻的回执。
        long time=now();
        long observed=time-anchor>1?time:anchor;
        int left=Math.clamp(data[LEFT]-Math.max(0L,observed-completed),0,10);
        // 区块首次发送或同步前刚被管道取走时，以此刻实物为准。完工窗口独立倒计时。
        int[] packet=Arrays.copyOf(data,left>0?SIZE:BASE);
        sample(packet);
        packet[STEP]=e.progress;
        if (e.progress>0) packet[TOTAL]=e.duration;
        if (left>0) packet[LEFT]=left;
        if (packet[SERIAL]==0 && packet[STEP]==0 && packet[A]==0 && packet[PRODUCT]==0
                && packet[INPUT]==0 && packet[OUTPUT]==0 && packet[OUT_LEVEL]==0) return;
        tag.putIntArray("Workpiece",packet);
    }
    void receive(CompoundTag tag) {
        long time=now();
        int serial=data[SERIAL];
        long remaining=data[LEFT]-Math.max(0L,time-completed);
        Arrays.fill(data,0);
        int[] packet=tag.getIntArray("Workpiece");
        if (packet.length==BASE || packet.length==SIZE) System.arraycopy(packet,0,data,0,packet.length);
        // 同一回执的灯光、端口或取货更新只能缩短剩余时间，不得重新压合一次。
        if (serial!=0 && data[SERIAL]==serial) data[LEFT]=Math.clamp(remaining,0,Math.max(0,data[LEFT]));
        anchor=completed=time;
        view=null;
    }

    private static PotionContents potion(int color) {
        return new PotionContents(Optional.empty(),Optional.of(color&0xffffff),List.of());
    }
    private ItemStack item(int key) {
        if (data[key]<=0) return ItemStack.EMPTY;
        var value=Item.byId(data[key]);
        if (value==null || value==Items.AIR) return ItemStack.EMPTY;
        var result=new ItemStack(value);
        int tint=data[key+1];
        if ((tint&POTION)!=0) result.set(DataComponents.POTION_CONTENTS,potion(tint));
        if ((tint&DYE)!=0) result.set(DataComponents.DYED_COLOR,new DyedItemColor(tint&0xffffff,false));
        return result;
    }
    private FluidStack fluid(int key) {
        if (data[key]<=0) return FluidStack.EMPTY;
        var value=BuiltInRegistries.FLUID.byId(data[key]);
        if (value==null || value==Fluids.EMPTY) return FluidStack.EMPTY;
        var result=new FluidStack(value,1000);
        if ((data[key+1]&POTION)!=0) result.set(DataComponents.POTION_CONTENTS,potion(data[key+1]));
        return result;
    }
    private final class View {
        final ItemStack a=item(A),b=item(B),product=item(PRODUCT),lastA=item(LAST_A),lastB=item(LAST_B),
                lastProduct=item(LAST_PRODUCT);
        final FluidStack in=fluid(INPUT),out=fluid(OUTPUT),medium=fluid(MEDIUM),lastMedium=fluid(LAST_MEDIUM),
                lastOut=fluid(LAST_OUTPUT);
    }
    private View view() {
        if (view==null) view=new View();
        return view;
    }

    ItemStack first() { return view().a; }
    ItemStack second() { return view().b; }
    ItemStack product() { return finished(0)?view().lastProduct:view().product; }
    ItemStack lastFirst() { return view().lastA; }
    ItemStack lastSecond() { return view().lastB; }
    FluidStack inputFluid() { return view().in; }
    FluidStack outputFluid() { return finished(0)?view().lastOut:view().out; }
    FluidStack workFluid() { return view().medium; }
    FluidStack lastInputFluid() { return view().lastMedium; }
    float inputLevel() { return data[IN_LEVEL]/255f; }
    float outputLevel() { return (data[OUT_LEVEL]&255)/255f; }
    float oxygenLevel() { return (data[OUT_LEVEL]>>>8)/255f; }
    String lineId() { return name(data[LINE]); }
    String lastLineId() { return name(data[LAST_LINE]); }
    boolean multiblock() { return (finished(0)?data[LAST_LINE]:data[LINE])!=0; }
    int serial() { return data[SERIAL]; }
    int duration() { return data[TOTAL]; }
    float speed() { return data[RATE]/100f; }
    boolean working() { return data[STEP]>0 && duration()>0; }
    boolean instant() { return data[INSTANT]!=0; }
    boolean hold(float partial) { return finished(partial); }
    boolean finished(float partial) { return flash(partial)>0; }
    float flash(float partial) {
        if (data[HOLD]<=0) return 0;
        return Math.clamp((data[LEFT]-Math.max(0L,now()-completed)-partial)/data[HOLD],0f,1f);
    }
    float progress(float partial) {
        if (!working()) return 0;
        long ticks=Math.clamp(now()-anchor,0,Integer.MAX_VALUE);
        // 先按整刻还原实际进度，再在前后两次整数步之间插值，避免分数加速导致回跳。
        long hundredths=ticks*data[RATE]+data[FRACTION];
        long whole=hundredths/100;
        long next=(hundredths+data[RATE])/100;
        double step=data[STEP]+whole+(next-whole)*(double)partial;
        return (float)Math.clamp(step/duration(),0,.999);
    }
}
