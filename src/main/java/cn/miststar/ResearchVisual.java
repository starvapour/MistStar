package cn.miststar;

import java.util.List;
import java.util.Map;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;

// 散件按方块所在区段选择网格。成型后由机头一次性绘制，不再单独画支座
@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
final class ResearchVisual extends BakedModelWrapper<BakedModel> {
    private static final ModelProperty<Boolean> SIMPLE=new ModelProperty<>();
    private static final ModelData DISTANT=ModelData.builder().with(SIMPLE,true).build();
    private final BakedModel compact,opaque,opaqueCompact;
    private final ItemOverrides selection;

    private static ModelResourceLocation pipeModel(BlockState state,boolean simple,boolean metal) {
        String id=Research.id(state.getBlock())+(state.getValue(Research.LIT)?"_lit":"");
        var axis=state.getValue(Research.AXIS);
        String suffix=simple?"_simple_"+axis+(metal?"_metal":""):"_metal"+(axis==Direction.Axis.Z?"":"_"+axis);
        return ModelResourceLocation.standalone(Cocoon.id("block/research/"+id+suffix));
    }

    @SubscribeEvent public static void register(ModelEvent.RegisterAdditional event) {
        for (var id:List.of(Research.MAGNETIC,Research.GRAVITY)) {
            ParticleJoint.register(id,event);
            for (var state:Research.get(id).getStateDefinition().getPossibleStates()) {
                event.register(pipeModel(state,true,false));
                if (id.equals(Research.GRAVITY)) {
                    event.register(pipeModel(state,true,true));
                    event.register(pipeModel(state,false,true));
                }
            }
        }
    }

    @SubscribeEvent public static void bake(ModelEvent.ModifyBakingResult event) {
        var models=event.getModels();
        for (var id:Research.IDS) {
            var block=Research.get(id);
            boolean part=block instanceof Research.Part;
            for (var state:block.getStateDefinition().getPossibleStates()) {
                if (part && state.getValue(Research.FORMED)) continue;
                var key=BlockModelShaper.stateToModelLocation(state);
                var model=models.get(key);
                if (model!=null) models.put(key,new ResearchVisual(model,state,models,false));
            }
            if (!part) ParticleJoint.install(id,models);
            var key=new ModelResourceLocation(Cocoon.id(id),"inventory");
            var model=models.get(key);
            var state=part?block.defaultBlockState().setValue(Research.FACING,Direction.SOUTH):block.defaultBlockState();
            if (model!=null) models.put(key,new ResearchVisual(model,state,models,true));
        }
    }

    private ResearchVisual(BakedModel original,BlockState state,Map<ModelResourceLocation,BakedModel> models,boolean item) {
        super(original);
        if (state.getBlock() instanceof Research.Part) {
            // 成型态不绘制方块模型，复用该状态对应的烘焙朝向存放简化外壳
            compact=models.get(BlockModelShaper.stateToModelLocation(state.setValue(Research.FORMED,true)));
            opaque=opaqueCompact=null;
        } else {
            compact=models.get(pipeModel(state,true,false));
            boolean tube=Research.id(state.getBlock()).equals(Research.GRAVITY);
            opaque=tube?models.get(pipeModel(state,false,true)):null;
            opaqueCompact=tube?models.get(pipeModel(state,true,true)):null;
        }
        selection=item?new ItemOverrides() {
            @Override public BakedModel resolve(BakedModel model,ItemStack stack,ClientLevel level,LivingEntity owner,int seed) {
                return select(ModelData.EMPTY);
            }
        }:original.getOverrides();
    }

    static boolean simple(ModelData data) { return data.has(SIMPLE) || ModelPreferences.simpleMachines(); }

    private BakedModel select(ModelData data) {
        boolean simple=compact!=null && simple(data);
        if (opaque!=null && ModelPreferences.opaquePipes()) return simple && opaqueCompact!=null?opaqueCompact:opaque;
        return simple?compact:originalModel;
    }

    @Override public ItemOverrides getOverrides() { return selection; }

    @Override public ModelData getModelData(BlockAndTintGetter world,BlockPos pos,BlockState state,ModelData data) {
        return CompactModels.simple(pos)?DISTANT:super.getModelData(world,pos,state,data);
    }

    @Override public ChunkRenderTypeSet getRenderTypes(BlockState state,RandomSource random,ModelData data) {
        return select(data).getRenderTypes(state,random,data);
    }

    @Override public List<BakedQuad> getQuads(BlockState state,Direction side,RandomSource random) {
        return select(ModelData.EMPTY).getQuads(state,side,random);
    }

    @Override public List<BakedQuad> getQuads(BlockState state,Direction side,RandomSource random,ModelData data,RenderType type) {
        return select(data).getQuads(state,side,random,data,type);
    }
}
