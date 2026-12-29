package cn.miststar;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

final class Electrolysis {
    private Electrolysis() {}

    static final int WATER=200, HYDROGEN=200, OXYGEN=100, TICKS=100;
    // 一批氢气在单机火电炉中回收的电量必须低于这批水的电解耗电
    static final int MIN_STEP_FE=HYDROGEN*GridHydrogen.YIELD/TICKS+1;
    static final ResourceLocation ID=Cocoon.id("industry/electrolyzer/water");

    // 氢气走常规产物仓
    // 氧气与氢气共用同一次工序检查和结算
    static final IndustrialWork.Job JOB=new IndustrialWork.Job(ID,TICKS,0,0,ItemStack.EMPTY,ItemStack.EMPTY,
            new FluidStack(Fluids.WATER,WATER),new FluidStack(ReactorGases.hydrogen(),HYDROGEN),
            null,ItemStack.EMPTY,null);
}
