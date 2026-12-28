package cn.miststar;

import mcp.mobius.waila.api.IBlockAccessor;
import mcp.mobius.waila.api.ITooltipComponent;
import mcp.mobius.waila.api.component.ItemComponent;
import mcp.mobius.waila.api.component.ProgressBarComponent;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.inventory.InventoryMenu;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;
import mcp.mobius.waila.api.IBlockComponentProvider;
import mcp.mobius.waila.api.IClientRegistrar;
import mcp.mobius.waila.api.IPluginConfig;
import mcp.mobius.waila.api.ITooltip;
import mcp.mobius.waila.api.IWailaClientPlugin;
import mcp.mobius.waila.api.data.EnergyData;
import mcp.mobius.waila.api.data.FluidData;
import mcp.mobius.waila.api.data.ItemData;
import mcp.mobius.waila.api.data.ProgressData;

public final class WthitInspectClient implements IWailaClientPlugin,IBlockComponentProvider {
    private final Inspect.Reader reader=new Inspect.Reader();

    @Override public void register(IClientRegistrar registry) {
        for (var target:Inspect.targets()) registry.body(this,target.block(),0);
    }

    @Override public void appendBody(ITooltip tooltip,IBlockAccessor access,IPluginConfig config) {
        var data=access.getData();
        var lines=reader.read(data.raw());
        if (lines.isEmpty()) return;
        // 仅在收到专用读数时先于内置提供器去掉同一设备的通用读数
        data.invalidate(ProgressData.TYPE);
        data.invalidate(ItemData.TYPE);
        data.invalidate(EnergyData.TYPE);
        data.invalidate(FluidData.TYPE);
        for (int i=0;i<lines.size();i++) {
            var row=tooltip.addLine();
            float progress=-1;
            for (var visual:reader.visuals()) {
                if (visual.row()!=i) continue;
                if (!visual.item().isEmpty()) row.with(new ItemComponent(visual.item().copyWithCount(1)));
                if (!visual.fluid().isEmpty()) row.with(new FluidIcon(visual.fluid()));
                if (visual.progress()>=0) progress=visual.progress();
            }
            row.with(lines.get(i));
            if (progress>=0) tooltip.addLine(new ProgressBarComponent(4,0xff63ddbf,0xff35414c,progress));
        }
    }

    private record FluidIcon(FluidStack stack) implements ITooltipComponent {
        @Override public int getWidth() { return 16; }
        @Override public int getHeight() { return 14; }
        @Override public void render(GuiGraphics g,int x,int y,DeltaTracker delta) {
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
}
