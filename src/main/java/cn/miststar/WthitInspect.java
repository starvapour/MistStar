package cn.miststar;

import mcp.mobius.waila.api.ICommonRegistrar;
import mcp.mobius.waila.api.IDataProvider;
import mcp.mobius.waila.api.IDataWriter;
import mcp.mobius.waila.api.IPluginConfig;
import mcp.mobius.waila.api.IServerAccessor;
import mcp.mobius.waila.api.IWailaCommonPlugin;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;

public final class WthitInspect implements IWailaCommonPlugin,IDataProvider<BlockEntity> {
    @Override public void register(ICommonRegistrar registry) {
        for (var target:Inspect.targets()) registry.blockData(this,target.entity());
        registry.blockData(this,ResearchNode.class);
        registry.blockData(this,StoragePort.class);
        registry.blockData(this,StorageCore.class);
    }

    @Override public void appendData(IDataWriter data,IServerAccessor<BlockEntity> access,IPluginConfig config) {
        BlockHitResult hit=access.getHitResult();
        Inspect.write(data.raw(),access.getPlayer(),access.getTarget(),hit.getDirection());
    }
}
