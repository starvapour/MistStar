package cn.miststar;

import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;

// 以实际工件和本轮已经消耗的燃料为准，避免刚投入的下一批提前改变流道色。
final class FactoryTint {
    private FactoryTint() {}
    private static final WeakHashMap<TextureAtlasSprite,Integer> COLORS=new WeakHashMap<>();

    static int color(BlockEntity core) {
        if (core instanceof GridPowerEntity unit) {
            if (unit.fuelVisual<0) {
                var liquid=BuiltInRegistries.FLUID.byId(-unit.fuelVisual);
                if (liquid!=null && liquid!=Fluids.EMPTY) return color(new FluidStack(liquid,1));
            }
            return unit.fuelVisual>0?color(new ItemStack(Item.byId(unit.fuelVisual))):-1;
        }
        if (core instanceof MachineEntity machine) {
            var work=machine.display;
            if (!work.workFluid().isEmpty()) return color(work.workFluid());
            if (!work.outputFluid().isEmpty()) return color(work.outputFluid());
            return color(work.first().isEmpty()?work.product():work.first());
        }
        return -1;
    }

    private static int color(FluidStack liquid) {
        if (liquid.is(Fluids.LAVA)) return 0xff6617;
        var key=MaterialPhases.key(liquid.getFluid());
        if (!key.isEmpty()) return MaterialPhases.color(key)&0xffffff;
        return IClientFluidTypeExtensions.of(liquid.getFluid()).getTintColor(liquid)&0xffffff;
    }

    private static int color(ItemStack stack) {
        if (stack.isEmpty()) return -1;
        var mc=Minecraft.getInstance();
        var model=mc.getItemRenderer().getModel(stack,mc.level,null,0);
        return COLORS.computeIfAbsent(model.getParticleIcon(),FactoryTint::pigment);
    }

    // 取图标中亮部的加权平均，透明边缘和黑色轮廓不参与着色。重载图集后旧缓存可回收。
    private static int pigment(TextureAtlasSprite icon) {
        int r=0,g=0,b=0,n=0;
        int width=icon.contents().width(),height=icon.contents().height();
        for (int y=0;y<height;y+=Math.max(1,height/16)) for (int x=0;x<width;x+=Math.max(1,width/16)) {
            int pixel=icon.getPixelRGBA(0,x,y);
            if ((pixel>>>24)<128) continue;
            int red=pixel&255,green=pixel>>8&255,blue=pixel>>16&255;
            int weight=Math.max(red,Math.max(blue,green));
            r+=red*weight;
            g+=green*weight;
            b+=blue*weight;
            n+=weight;
        }
        return n==0?-1:(r/n)<<16 | (g/n)<<8 | b/n;
    }
}
