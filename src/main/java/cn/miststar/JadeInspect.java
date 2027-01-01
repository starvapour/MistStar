package cn.miststar;

import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec2;
import snownee.jade.api.Accessor;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.EntityAccessor;
import snownee.jade.api.IEntityComponentProvider;
import snownee.jade.api.fluid.JadeFluidObject;
import snownee.jade.api.ui.BoxStyle;
import snownee.jade.api.ui.Element;
import snownee.jade.api.ui.IBoxElement;
import snownee.jade.api.ui.IElement;
import snownee.jade.api.ui.IElementHelper;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.JadeIds;
import snownee.jade.api.WailaPlugin;
import snownee.jade.api.config.IPluginConfig;
import snownee.jade.api.config.IWailaConfig;
import snownee.jade.api.theme.IThemeHelper;

@WailaPlugin
public final class JadeInspect implements IWailaPlugin,IServerDataProvider<BlockAccessor> {
    private static final ResourceLocation ID=Cocoon.id("inspection");

    @Override public ResourceLocation getUid() { return ID; }
    @Override public int getDefaultPriority() { return 1100; }

    private static Stream<Class<? extends Block>> blocks() {
        return Stream.concat(Inspect.targets().stream().map(Inspect.Target::block),Inspect.extraBlocks().stream());
    }

    @Override public void register(IWailaCommonRegistration registry) {
        blocks().forEach(block->registry.registerBlockDataProvider(this,block));
    }

    @Override public void appendServerData(CompoundTag data,BlockAccessor access) {
        Inspect.writeAt(data,access.getPlayer(),access.getPosition(),access.getSide());
    }

    @Override public void registerClient(IWailaClientRegistration registry) {
        var client=new Client();
        blocks().forEach(block->{
            registry.registerBlockComponent(client,block);
            registry.registerBlockIcon(client,block);
        });
        registry.addTooltipCollectedCallback(client::title);
        registry.registerBlockComponent(new Plant(),Block.class);
        registry.registerEntityComponent(new Animal(),Entity.class);
    }

    private static final class Plant implements IBlockComponentProvider {
        private static final ResourceLocation UID=Cocoon.id("harvest_plant");
        @Override public ResourceLocation getUid() { return UID; }
        @Override public void appendTooltip(ITooltip tooltip,BlockAccessor access,IPluginConfig config) {
            var line=InspectHarvest.Client.block(access.getPlayer(),access.getPosition(),access.getBlockState());
            if (line!=null) tooltip.add(line);
        }
    }

    private static final class Animal implements IEntityComponentProvider {
        private static final ResourceLocation UID=Cocoon.id("harvest_animal");
        @Override public ResourceLocation getUid() { return UID; }
        @Override public void appendTooltip(ITooltip tooltip,EntityAccessor access,IPluginConfig config) {
            var entity=access.getRawEntity() instanceof LongTube.Segment part?part:access.getEntity();
            var line=InspectHarvest.Client.entity(access.getPlayer(),entity,access.getHitResult());
            if (line!=null) tooltip.add(line);
        }
    }

    private static final class Material extends Element {
        private final InspectMaterial icon;

        Material(Inspect.Visual visual) { icon=new InspectMaterial(visual); }
        @Override public Vec2 getSize() { return new Vec2(icon.getWidth(),icon.getHeight()); }
        @Override public void render(GuiGraphics g,float x,float y,float width,float height) {
            icon.draw(g,Math.round(x),Math.round(y));
        }
    }

    private static final class Client implements IBlockComponentProvider {
        private final Inspect.Reader reader=new Inspect.Reader();

        @Override public ResourceLocation getUid() { return ID; }
        @Override public int getDefaultPriority() { return 1100; }

        private static boolean matches(BlockAccessor access) {
            return Inspect.matches(access.getServerData(),access.getLevel(),access.getPosition(),access.getSide());
        }

        // Jade 精简模式将正文放在另一个面板，等收集完成后在主面板替换标题
        private void title(IBoxElement box,Accessor<?> target) {
            if (!(target instanceof BlockAccessor access) || !matches(access) || !IWailaConfig.get().getPlugin().get(ID)) return;
            var title=Inspect.title(access.getServerData());
            if (title!=null) box.getTooltip().replace(JadeIds.CORE_OBJECT_NAME,IThemeHelper.get().title(title));
        }

        @Override public IElement getIcon(BlockAccessor access,IPluginConfig config,IElement current) {
            if (!matches(access)) return current;
            var icon=Inspect.icon(access.getServerData());
            return icon.isEmpty()?current:IElementHelper.get().item(icon);
        }

        @Override public void appendTooltip(ITooltip tooltip,BlockAccessor access,IPluginConfig config) {
            if (!matches(access)) return;
            var lines=reader.read(access.getServerData(),Minecraft.getInstance().options.keyShift.isDown());
            if (lines.isEmpty()) return;
            tooltip.remove(JadeIds.UNIVERSAL_PROGRESS);
            tooltip.remove(JadeIds.UNIVERSAL_ITEM_STORAGE);
            tooltip.remove(JadeIds.UNIVERSAL_ENERGY_STORAGE);
            tooltip.remove(JadeIds.UNIVERSAL_FLUID_STORAGE);
            var ui=IElementHelper.get();
            for (int i=0;i<lines.size();i++) {
                if (i==reader.materialsRow()) {
                    tooltip.add(lines.get(i));
                    tooltip.append(ui.spacer(3,0));
                    for (var v:reader.visuals()) if (v.input()) tooltip.append(new Material(v));
                    continue;
                }
                boolean icons=false;
                float progress=-1;
                for (var visual:reader.visuals()) {
                    if (visual.row()!=i) continue;
                    if (visual.progress()>=0) {
                        progress=visual.progress();
                        continue;
                    }
                    var fluid=visual.fluid();
                    if (fluid.isEmpty() && visual.item().isEmpty()) continue;
                    var icon=fluid.isEmpty()?ui.item(visual.item(),.8f,""):
                            ui.fluid(JadeFluidObject.of(fluid.getFluid(),fluid.getAmount()));
                    if (icons) tooltip.append(icon);
                    else tooltip.add(icon);
                    icons=true;
                }
                if (icons) {
                    tooltip.append(ui.spacer(3,0));
                    tooltip.append(lines.get(i));
                } else {
                    // Jade 不会把算力读数中的换行符拆成两行
                    var line=lines.get(i);
                    var text=line.getString();
                    if (text.indexOf('\n')<0) tooltip.add(line);
                    else for (var part:text.split("\n")) tooltip.add(Component.literal(part).withStyle(line.getStyle()));
                }
                if (progress>=0) tooltip.add(ui.progress(progress,null,
                        ui.progressStyle().color(0xff63ddbf),BoxStyle.getNestedBox(),false));
            }
        }
    }
}
