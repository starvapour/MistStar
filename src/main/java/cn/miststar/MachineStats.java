package cn.miststar;

import java.util.List;
import java.util.function.IntUnaryOperator;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

// 只取本次悬浮时的实机参数。相同的数值只显示一次，升级箭头指向同类下一档。
final class MachineStats {
    private final List<Component> lines;
    private final int tier;
    private boolean comparison;

    private MachineStats(ItemTooltipEvent event,int tier) {
        lines=event.getToolTip();
        this.tier=tier;
    }

    static void tooltip(ItemTooltipEvent event) {
        if (!(event.getItemStack().getItem() instanceof BlockItem item)) return;
        var block=item.getBlock();
        if (block instanceof GridPower.Unit unit) {
            var stats=new MachineStats(event,unit.tier);
            if (unit.generator) stats.row("generation",t->GridPower.production(unit.kind,t));
            stats.row("energy",t->GridPower.capacity(t,unit.generator),!unit.generator);
            stats.row("transfer",GridPower::rate);
            if (unit.generator && !unit.kind.equals("solar_generator") && !unit.kind.equals(MachineGuide.HAND))
                stats.row("fuel",PowerTuning.ITEMS::get);
            stats.end();
        } else if (block instanceof Machines.Processor unit) {
            var stats=new MachineStats(event,unit.tier);
            String kind=unit.kind;
            stats.row("speed",t->ProcessorTuning.speed(kind,t));
            stats.row("draw",t->ProcessorTuning.speed(kind,t)*ProcessorTuning.energyPerStep(kind,t));
            stats.row("energy",t->ProcessorTuning.energyCapacity(kind,t));
            stats.row("reservoir",t->ProcessorTuning.fluidCapacity(kind,t));
            stats.row("supply",t->ProcessorTuning.energyRate(kind,t));
            if (!kind.equals("pump")) stats.row("cargo",t->ProcessorTuning.itemRate(kind,t));
            stats.row("fluid",t->ProcessorTuning.fluidRate(kind,t));
            stats.end();
        } else if (item instanceof PhaseTankItem tank) {
            var stats=new MachineStats(event,tank.tier);
            stats.row("tank",PhaseTank::capacity,true);
            stats.row("fluid",t->PhaseTank.rate(tank.gas,t),true);
            stats.end();
        } else if (block instanceof Conduits.Pipe pipe && pipe.operational()) {
            var stats=new MachineStats(event,pipe.tier);
            stats.row(switch (pipe.kind) {
                case ITEM -> "cargo";
                case LIQUID,GAS -> "fluid";
                case ENERGY -> "transfer";
            },pipe.kind::rate,true);
            stats.end();
        } else if (block instanceof Factories.Head head && !head.ice) {
            var plan=head.plan;
            if (plan.power()) {
                var line=new Factories.Line(plan.id(),0,0,0);
                var stats=new MachineStats(event,plan.tier());
                stats.row("generation",t->PowerStation.production(line,plan.kind(),t));
                stats.row("transfer",t->PowerStation.rate(line,t));
                if (plan.id().equals("solar")) {
                    stats.row("reservoir",t->PowerTuning.waterCapacity());
                    stats.row("water_use",t->PowerTuning.waterUse());
                    stats.row("fluid",PowerTuning::waterRate);
                }
                stats.end();
            }
            event.getToolTip().add(Component.translatable("stats.miststar.sockets",
                    plan.unlocked(4),plan.unlocked(5)).withColor(0x94d9dc));
        }
    }

    private void row(String key,IntUnaryOperator value) { row(key,value,false); }

    private void row(String key,IntUnaryOperator value,boolean listed) {
        int current=value.applyAsInt(tier);
        int next=tier<5?value.applyAsInt(tier+1):current;
        if (current==0 && next==0 || listed && current==next) return;
        var line=Component.translatable("stats.miststar."+key,current).withColor(0xaec8d5);
        if (next!=current) {
            int diff=next-current;
            line.append(Component.translatable("stats.miststar.change",next,diff>0?"+"+diff:Integer.toString(diff))
                    .withColor(diff>0?0x7ddfc9:0xffb986));
            comparison=true;
        }
        lines.add(line);
    }

    private void end() {
        if (comparison) lines.add(Component.translatable("stats.miststar.next",
                Component.translatable("atlas.miststar."+MachineGuide.AGES.get(tier+1))).withColor(0x93a1b5));
    }
}
