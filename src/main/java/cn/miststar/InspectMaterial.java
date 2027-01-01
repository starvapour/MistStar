package cn.miststar;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.inventory.InventoryMenu;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;

// 两个探查插件共用原料角标。显示实际槽量，包括单件，流体保留完整毫桶数。
class InspectMaterial {
    private final Inspect.Visual visual;
    private final String count;
    private final int textWidth;

    InspectMaterial(Inspect.Visual visual) {
        this.visual=visual;
        count=visual.amount()+(visual.fluid().isEmpty()?"":"mB");
        textWidth=Minecraft.getInstance().font.width(count);
    }

    public int getWidth() { return Math.max(18,textWidth+6); }
    public int getHeight() { return 18; }

    void draw(GuiGraphics g,int x,int y) {
        if (visual.fluid().isEmpty()) g.renderItem(visual.item(),x+1,y+1);
        else fluid(g,visual.fluid(),x+1,y+1);
        g.pose().pushPose();
        g.pose().translate(0,0,250);
        g.drawString(Minecraft.getInstance().font,count,x+getWidth()-1-textWidth,y+9,0xffffffff,true);
        g.pose().popPose();
    }

    static void fluid(GuiGraphics g,FluidStack stack,int x,int y) {
        var style=IClientFluidTypeExtensions.of(stack.getFluid());
        var texture=style.getStillTexture(stack);
        int rgb=style.getTintColor(stack);
        if (texture==null) {
            g.fill(x+1,y+1,x+13,y+13,rgb|0xff000000);
            return;
        }
        var sprite=Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(texture);
        g.blit(x+1,y+1,0,12,12,sprite,(rgb>>16&255)/255f,(rgb>>8&255)/255f,(rgb&255)/255f,1);
    }
}
