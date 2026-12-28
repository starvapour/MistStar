package cn.miststar;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.JadeIds;
import snownee.jade.api.WailaPlugin;
import snownee.jade.api.config.IPluginConfig;

@WailaPlugin
public final class JadeInspect implements IWailaPlugin,IServerDataProvider<BlockAccessor> {
    private static final ResourceLocation ID=Cocoon.id("inspection");

    @Override public ResourceLocation getUid() { return ID; }
    @Override public int getDefaultPriority() { return 1100; }

    @Override public void register(IWailaCommonRegistration registry) {
        for (var target:Inspect.targets()) registry.registerBlockDataProvider(this,target.entity());
    }

    @Override public void appendServerData(CompoundTag data,BlockAccessor access) {
        Inspect.write(data,access.getPlayer(),access.getBlockEntity(),access.getSide());
    }

    @Override public void registerClient(IWailaClientRegistration registry) {
        var client=new Client();
        for (var target:Inspect.targets()) registry.registerBlockComponent(client,target.block());
    }

    private static final class Client implements IBlockComponentProvider {
        private final Inspect.Reader reader=new Inspect.Reader();

        @Override public ResourceLocation getUid() { return ID; }
        @Override public int getDefaultPriority() { return 1100; }

        @Override public void appendTooltip(ITooltip tooltip,BlockAccessor access,IPluginConfig config) {
            var lines=reader.read(access.getServerData());
            if (lines.isEmpty()) return;
            tooltip.remove(JadeIds.UNIVERSAL_PROGRESS);
            tooltip.remove(JadeIds.UNIVERSAL_ITEM_STORAGE);
            tooltip.remove(JadeIds.UNIVERSAL_ENERGY_STORAGE);
            tooltip.remove(JadeIds.UNIVERSAL_FLUID_STORAGE);
            lines.forEach(tooltip::add);
        }
    }
}
