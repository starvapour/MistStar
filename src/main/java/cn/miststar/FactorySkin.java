package cn.miststar;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import net.neoforged.neoforge.event.level.LevelEvent;

// 只替换区块网格中的散件。物品、投影与图鉴仍可直接绘制原模型。
@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
final class FactorySkin extends BakedModelWrapper<BakedModel> {
    private static final ModelProperty<Boolean> HIDDEN=new ModelProperty<>();
    private static final ModelData COVERED=ModelData.builder().with(HIDDEN,true).build();
    private static final Map<Factories.Anchor,Site> heads=new IdentityHashMap<>();
    private static final Mask EMPTY=new Mask(null,LongSet.of());
    private static volatile Mask mask=EMPTY;

    private FactorySkin(BakedModel original) { super(original); }

    @SubscribeEvent public static void install(ModelEvent.ModifyBakingResult event) {
        for (var block:BuiltInRegistries.BLOCK) {
            if (!(block instanceof Machines.Housing)) continue;
            if (block instanceof Factories.Module module && Factories.PLANS.stream()
                    .noneMatch(plan->plan.members().stream().anyMatch(cell->cell.part().equals(module.part)))) continue;
            for (var state:block.getStateDefinition().getPossibleStates())
                event.getModels().computeIfPresent(BlockModelShaper.stateToModelLocation(state),
                        (key,model)->new FactorySkin(model));
        }
    }

    @SubscribeEvent public static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(()->{
            Factories.Anchor.track=anchor->{
                if (anchor.getLevel()==Minecraft.getInstance().level) heads.putIfAbsent(anchor,new Site());
            };
        });
    }

    // 仅主线程查看已加载的专件。即使越过区块边界，也与整机渲染使用同一次序的成型判定。
    private static final class Site {
        private BlockPos origin;
        private Direction face;
        private Factories.Plan plan;

        boolean update(ClientLevel level,BlockPos pos,BlockState state,Factories.Head head) {
            var facing=state.getValue(Machines.FACING);
            boolean rotated=face!=facing;
            if (rotated) {
                face=facing;
                origin=pos.relative(face.getClockWise());
            }
            var next=Factories.formed(level,origin,face,head);
            boolean changed=next!=plan || rotated && next!=null;
            plan=next;
            return changed;
        }

        void collect(LongSet covered,BlockPos.MutableBlockPos cursor) {
            if (plan==null) return;
            covered.add(origin.asLong());
            for (var cell:plan.members()) covered.add(cell.locate(cursor,origin,face).asLong());
        }
    }

    // 区块编译线程只读已发布的位置集合，不访问区块、方块实体或正在更新的装配关系。
    private record Mask(ClientLevel level,LongSet positions) {
        void changes(LongSet other,LongSet sections) {
            var it=positions.iterator();
            while (it.hasNext()) {
                long pos=it.nextLong();
                if (!other.contains(pos)) sections.add(SectionPos.blockToSection(pos));
            }
        }
    }

    @SubscribeEvent public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ClientLevel level) {
            heads.keySet().removeIf(anchor->anchor.getLevel()==level);
            if (mask.level==level) mask=EMPTY;
        }
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        var mc=Minecraft.getInstance();
        var level=mc.level;
        if (mask.level!=level) mask=EMPTY;
        if (level==null) {
            heads.clear();
            return;
        }
        boolean changed=false;
        var entries=heads.entrySet().iterator();
        while (entries.hasNext()) {
            var entry=entries.next();
            var anchor=entry.getKey();
            var site=entry.getValue();
            var pos=anchor.getBlockPos();
            var state=Factories.loaded(level,pos);
            if (anchor.isRemoved() || anchor.getLevel()!=level || state==null || !(state.getBlock() instanceof Factories.Head head)) {
                changed|=site.plan!=null;
                entries.remove();
            } else changed|=site.update(level,pos,state,head);
        }
        if (!changed) return;
        var positions=new LongOpenHashSet();
        var cursor=new BlockPos.MutableBlockPos();
        for (var site:heads.values()) site.collect(positions,cursor);
        var next=new Mask(level,positions);
        var sections=new LongOpenHashSet();
        mask.changes(next.positions,sections);
        next.changes(mask.positions,sections);
        mask=next;
        var it=sections.iterator();
        while (it.hasNext()) {
            long section=it.nextLong();
            int x=SectionPos.x(section),z=SectionPos.z(section);
            if (level.getChunkSource().getChunkNow(x,z)!=null)
                mc.levelRenderer.setSectionDirty(x,SectionPos.y(section),z);
        }
    }

    static boolean hidden(Level level,BlockPos pos) {
        var current=mask;
        return current.level==level && current.positions.contains(pos.asLong());
    }

    @Override public ModelData getModelData(BlockAndTintGetter world,BlockPos pos,BlockState state,ModelData data) {
        var current=mask;
        if (current.positions.contains(pos.asLong()) && (!(world instanceof Level) || world==current.level)) return COVERED;
        return super.getModelData(world,pos,state,data);
    }

    @Override public ChunkRenderTypeSet getRenderTypes(BlockState state,RandomSource random,ModelData data) {
        return data.has(HIDDEN)?ChunkRenderTypeSet.none():super.getRenderTypes(state,random,data);
    }

    @Override public List<BakedQuad> getQuads(BlockState state,Direction side,RandomSource random,ModelData data,RenderType type) {
        return data.has(HIDDEN)?List.of():super.getQuads(state,side,random,data,type);
    }
}
