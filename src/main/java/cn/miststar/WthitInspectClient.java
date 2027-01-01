package cn.miststar;

import java.util.stream.Stream;
import mcp.mobius.waila.api.IWailaConfig;
import mcp.mobius.waila.api.WailaConstants;
import mcp.mobius.waila.api.IBlockAccessor;
import mcp.mobius.waila.api.ITooltipComponent;
import mcp.mobius.waila.api.component.ItemComponent;
import mcp.mobius.waila.api.component.ProgressBarComponent;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.fluids.FluidStack;
import mcp.mobius.waila.api.IBlockComponentProvider;
import mcp.mobius.waila.api.IClientRegistrar;
import mcp.mobius.waila.api.IEntityAccessor;
import mcp.mobius.waila.api.IEntityComponentProvider;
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
        Stream.concat(Inspect.targets().stream().map(Inspect.Target::block),Inspect.extraBlocks().stream()).forEach(block->{
            registry.head(this,block,1000);
            registry.icon(this,block,0);
            registry.body(this,block,0);
        });
        if (!ModList.get().isLoaded("jade")) {
            registry.body(new Plant(),Block.class,0);
            registry.body(new Animal(),Entity.class,0);
        }
    }

    private static final class Plant implements IBlockComponentProvider {
        @Override public void appendBody(ITooltip tooltip,IBlockAccessor access,IPluginConfig config) {
            var line=InspectHarvest.Client.block(access.getPlayer(),access.getPosition(),access.getBlockState());
            if (line!=null) tooltip.addLine().with(line);
        }
    }

    private static final class Animal implements IEntityComponentProvider {
        @Override public void appendBody(ITooltip tooltip,IEntityAccessor access,IPluginConfig config) {
            var line=InspectHarvest.Client.entity(access.getPlayer(),access.getEntity(),access.getEntityHitResult());
            if (line!=null) tooltip.addLine().with(line);
        }
    }

    private static CompoundTag reading(IBlockAccessor access) {
        var pos=access.getPosition();
        var side=access.getSide();
        var level=access.getLevel();
        var tag=access.getBlockState().hasBlockEntity()?access.getData().raw()
                :InspectLook.Client.read(access.getPlayer(),pos,side);
        return tag!=null && Inspect.matches(tag,level,pos,side)?tag:null;
    }

    @Override public void appendHead(ITooltip tooltip,IBlockAccessor access,IPluginConfig config) {
        var tag=reading(access);
        if (tag==null) return;
        var title=Inspect.title(tag);
        if (title!=null) tooltip.setLine(WailaConstants.OBJECT_NAME_TAG,IWailaConfig.get().getFormatter().blockName(title));
    }

    @Override public ITooltipComponent getIcon(IBlockAccessor access,IPluginConfig config) {
        var tag=reading(access);
        if (tag==null) return null;
        var icon=Inspect.icon(tag);
        return icon.isEmpty()?null:new ItemComponent(icon);
    }

    @Override public void appendBody(ITooltip tooltip,IBlockAccessor access,IPluginConfig config) {
        var tag=reading(access);
        if (tag==null) return;
        var data=access.getData();
        var lines=reader.read(tag,Minecraft.getInstance().options.keyShift.isDown());
        if (lines.isEmpty()) return;
        // 仅在收到专用读数时先于内置提供器去掉同一设备的通用读数
        data.invalidate(ProgressData.TYPE);
        data.invalidate(ItemData.TYPE);
        data.invalidate(EnergyData.TYPE);
        data.invalidate(FluidData.TYPE);
        for (int i=0;i<lines.size();i++) {
            var row=tooltip.addLine();
            if (i==reader.materialsRow()) {
                row.with(lines.get(i));
                for (var v:reader.visuals()) if (v.input()) row.with(new Material(v));
                continue;
            }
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

    private static final class Material extends InspectMaterial implements ITooltipComponent {
        Material(Inspect.Visual visual) { super(visual); }
        @Override public void render(GuiGraphics g,int x,int y,DeltaTracker delta) { draw(g,x,y); }
    }

    private record FluidIcon(FluidStack stack) implements ITooltipComponent {
        @Override public int getWidth() { return 16; }
        @Override public int getHeight() { return 14; }
        @Override public void render(GuiGraphics g,int x,int y,DeltaTracker delta) {
            InspectMaterial.fluid(g,stack,x,y);
        }
    }
}
