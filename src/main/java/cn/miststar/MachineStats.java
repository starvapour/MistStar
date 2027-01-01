package cn.miststar;

import java.util.List;
import java.util.function.IntUnaryOperator;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

// 只取本次悬浮时的实机参数。储电箱容量、储罐和管道已有自身读数。
final class MachineStats {
    private final List<Component> lines;
    private final int tier;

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
            if (unit.generator) stats.row("energy",t->GridPower.capacity(t,true));
            stats.row("transfer",GridPower::rate);
            if (unit.kind.equals("geothermal_generator")) stats.geothermal();
            else if (unit.generator && !unit.kind.equals("solar_generator") && !unit.kind.equals(MachineGuide.HAND))
                stats.row("fuel",PowerTuning.ITEMS::get);
        } else if (block instanceof Machines.Processor unit) {
            var stats=new MachineStats(event,unit.tier);
            String kind=unit.kind;
            stats.row("speed",t->ProcessorTuning.speed(kind,t));
            stats.row("draw",t->ProcessorTuning.speed(kind,t)*ProcessorTuning.energyPerStep(kind,t));
            if (kind.equals("melter")) stats.row("lava_draw",t->ProcessorTuning.speed(kind,t)
                    *IndustrialWork.peakStepCost(kind,ProcessorTuning.energyPerStep(kind,t)));
            stats.row("energy",t->ProcessorTuning.energyCapacity(kind,t));
            stats.row("reservoir",t->ProcessorTuning.fluidCapacity(kind,t));
            stats.row("supply",t->ProcessorTuning.energyRate(kind,t));
            if (!kind.equals("pump")) stats.row("cargo",t->ProcessorTuning.itemRate(kind,t));
            stats.row("fluid",t->ProcessorTuning.fluidRate(kind,t));
        } else if (block instanceof Factories.Head head && !head.ice) {
            var plan=head.plan;
            if (head.tier<plan.tier()) return;
            if (plan.power()) {
                var line=new Factories.Line(plan.id(),0,0,0);
                var stats=new MachineStats(event,head.tier);
                stats.row("generation",t->PowerStation.production(line,plan.kind(),t));
                stats.row("transfer",t->PowerStation.rate(line,t));
                if (plan.id().equals("geothermal")) stats.geothermal();
                if (plan.id().equals("solar")) {
                    stats.row("reservoir",t->PowerTuning.waterCapacity());
                    stats.row("water_use",t->PowerTuning.waterUse());
                    stats.row("fluid",PowerTuning::waterRate);
                }
            }
            int slots=plan.unlocked(head.tier);
            if (slots>0) event.getToolTip().add(Component.translatable("stats.miststar.sockets",slots).withColor(0x94d9dc));
        }
    }

    private void geothermal() {
        row("reservoir",PowerTuning::heatCapacity);
        row("fluid",PowerTuning::heatRate);
        lines.add(Component.translatable("stats.miststar.heat_min",PowerTuning.heatMinimum()).withColor(0x94d9dc));
    }

    private void row(String key,IntUnaryOperator value) {
        int current=value.applyAsInt(tier);
        if (current>0) lines.add(Component.translatable("stats.miststar."+key,current).withColor(0xaec8d5));
    }
}
