package cn.miststar;

import java.lang.ref.WeakReference;
import mcp.mobius.waila.api.IBlockAccessor;
import mcp.mobius.waila.api.ITooltipComponent;
import mcp.mobius.waila.api.component.ItemComponent;
import mcp.mobius.waila.api.component.ProgressBarComponent;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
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
    private WeakReference<Level> world=new WeakReference<>(null);
    private WeakReference<StorageCore> viewed=new WeakReference<>(null);
    private BlockPos lastHit;
    private long lastTick;
    private CompoundTag summary=new CompoundTag();

    @Override public void register(IClientRegistrar registry) {
        for (var target:Inspect.targets()) registry.body(this,target.block(),0);
        registry.body(this,Storage.Unit.class,0);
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

    @Override public void appendBody(ITooltip tooltip,IBlockAccessor access,IPluginConfig config) {
        if (access.getBlock() instanceof Factories.Module module && !(module instanceof Factories.Head)) {
            // 无方块实体的底座不会收到 WTHIT 服务端包，直接用已同步的端口外观。
            if (access.getPlayer().canInteractWithBlock(access.getPosition(),0))
                for (var line:Inspect.factory(access.getLevel(),access.getPosition(),access.getSide())) tooltip.addLine().with(line);
            return;
        }
        var data=access.getData();
        var tag=data.raw();
        if (access.getBlock() instanceof Storage.Unit unit && unit.part==Storage.Part.SHELL) {
            if (!access.getPlayer().canInteractWithBlock(access.getPosition(),0)) return;
            if (!access.getBlockState().getValue(Storage.FORMED)) {
                tooltip.addLine().with(StorageMenu.label("unformed"));
                return;
            }
            tag=shell(access.getLevel(),access.getPosition(),unit.tier);
        }
        var lines=reader.read(tag);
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

    // WTHIT 不为无方块实体的外壳请求服务端数据。只用客户端已收到的外观摘要。
    private CompoundTag shell(Level level,BlockPos hit,int tier) {
        long now=level.getGameTime();
        var core=viewed.get();
        if (world.get()==level && hit.equals(lastHit) && now>=lastTick && now-lastTick<4
                && (core==null || covers(core,level,hit,tier))) return summary;
        if (!covers(core,level,hit,tier)) core=nearby(level,hit,tier);
        world=new WeakReference<>(level);
        viewed=new WeakReference<>(core);
        lastHit=hit.immutable();
        lastTick=now;
        summary=new CompoundTag();
        if (core!=null) Inspect.encode(summary,Inspect.storageView(core,true));
        return summary;
    }

    private static StorageCore nearby(Level level,BlockPos hit,int tier) {
        // 最大宽深 11，内部单元距外壳的水平坐标差最多为 9。
        for (int x=(hit.getX()-9)>>4;x<=(hit.getX()+9)>>4;x++)
            for (int z=(hit.getZ()-9)>>4;z<=(hit.getZ()+9)>>4;z++) {
                var chunk=level.getChunkSource().getChunkNow(x,z);
                if (chunk==null) continue;
                for (var entity:chunk.getBlockEntities().values())
                    if (entity instanceof StorageCore core && covers(core,level,hit,tier)) return core;
            }
        return null;
    }

    private static boolean covers(StorageCore core,Level level,BlockPos hit,int tier) {
        return core!=null && core.formed && !core.isRemoved() && core.getLevel()==level && core.tier==tier
                && Inspect.onStorageWall(core,hit);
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
