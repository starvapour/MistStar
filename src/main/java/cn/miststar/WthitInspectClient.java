package cn.miststar;

import mcp.mobius.waila.api.IBlockAccessor;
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
        lines.forEach(tooltip::addLine);
    }
}
