package cn.miststar;

import java.util.StringJoiner;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.entity.BlockEntity;

// 机组编号后每槽两格，型号与实际状态分开传送，客户端不依赖本地配置计算加成
final class ModuleReadout extends SimpleContainerData {
    private static final int COUNT=Factories.PLANS.stream().mapToInt(p->p.sockets().size()).max().orElseThrow();
    private static final Factories.ModuleState[] STATES=Factories.ModuleState.values();

    ModuleReadout() { super(1+COUNT*2); }

    void inspect(BlockEntity core,Factories.Plan plan,int tier) {
        if (plan==null && get(0)==0) return;
        show(plan,tier,plan==null?null:plan.modules(core.getLevel(),core.getBlockPos(),
                core.getBlockState().getValue(Machines.FACING)));
    }

    void show(Factories.Plan plan,int tier,Factories.Module[] parts) {
        set(0,plan==null?0:Factories.PLANS.indexOf(plan)+1);
        int n=plan==null?0:plan.sockets().size();
        if (n>0) {
            var upgrades=plan.evaluate(tier,parts);
            for (int i=0;i<n;i++) put(i,parts[i],upgrades.state(i),upgrades.bonus(i));
        }
        for (int i=n;i<COUNT;i++) put(i,null,Factories.ModuleState.EMPTY,0);
    }

    void put(int i,Factories.Module module,Factories.ModuleState state,int bonus) {
        set(1+2*i,module==null?0:1+Factories.OPTIONS.indexOf(module.part)*7+module.tier);
        set(2+2*i,state.ordinal()*128+bonus);
    }

    Factories.Plan plan() { return get(0)==0?null:Factories.PLANS.get(get(0)-1); }
    Factories.ModuleState state(int i) { return STATES[get(2+2*i)/128]; }
    int bonus(int i) { return get(2+2*i)%128; }

    Factories.Module module(int i) {
        int id=get(1+2*i)-1;
        if (id<0) return null;
        var name=Factories.id(Factories.OPTIONS.get(id/7),id%7);
        return (Factories.Module)((BlockItem)Machines.item(name)).getBlock();
    }

    private boolean matches(int i,String part) {
        int id=get(1+2*i)-1;
        return id>=0 && Factories.OPTIONS.get(id/7).equals(part);
    }

    int total(String part) {
        int sum=0;
        for (int i=0;i<COUNT;i++) if (matches(i,part)) sum+=bonus(i);
        return sum;
    }

    String rates() {
        var values=new StringJoiner(" / ").setEmptyValue("0%");
        for (int i=0;i<COUNT;i++) {
            if (matches(i,"catch") && state(i)==Factories.ModuleState.ACTIVE)
                values.add(bonus(i)+"%");
        }
        return values.toString();
    }
}
