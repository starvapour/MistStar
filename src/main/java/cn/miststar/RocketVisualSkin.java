package cn.miststar;

import java.util.List;
import java.util.stream.Stream;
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
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;

final class RocketVisualSkin extends BakedModelWrapper<BakedModel> {
    private static final ModelProperty<Boolean> DISTANT=new ModelProperty<>();
    private static final ModelData FAR=ModelData.builder().with(DISTANT,true).build();
    private final BakedModel compact;
    private final ItemOverrides selection;

    private static ModelResourceLocation location(String id,int side) {
        return ModelResourceLocation.standalone(Cocoon.id("block/orbit/"+id+"_"+side));
    }

    private static ModelResourceLocation simple(String folder,String id) {
        return ModelResourceLocation.standalone(Cocoon.id(folder+"/"+id+"_simple"));
    }

    static void register(IEventBus bus) {
        var creative=Stream.concat(CreativeSources.IDS.stream(),CreativeReservoir.IDS.stream()).toList();
        var ids=Stream.concat(RocketPlan.IDS.stream(),RocketRecipes.BLOCKS.stream())
                .filter(id->!id.equals("rocket_foundation")).toList();
        bus.addListener((ModelEvent.RegisterAdditional e)->{
            for (var id:creative) {
                e.register(simple("item",id));
                e.register(simple("block",id));
            }
            for (var id:ids) {
                int sides=Rocket.block(id) instanceof Rocket.Control?4:1;
                for (int i=0;i<sides;i++) e.register(location(id,i));
            }
        });
        bus.addListener((ModelEvent.ModifyBakingResult e)->{
            var models=e.getModels();
            for (var id:creative) {
                var item=models.get(simple("item",id));
                var frame=models.get(simple("block",id));
                var state=net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(Cocoon.id(id)).defaultBlockState();
                models.computeIfPresent(new ModelResourceLocation(Cocoon.id(id),"inventory"),
                        (key,base)->new RocketVisualSkin(base,item));
                models.computeIfPresent(BlockModelShaper.stateToModelLocation(state),
                        (key,base)->new RocketVisualSkin(base,frame));
            }
            for (var id:ids) {
                var item=models.get(location(id,0));
                models.computeIfPresent(new ModelResourceLocation(Cocoon.id(id),"inventory"),
                        (key,base)->new RocketVisualSkin(base,item));
                for (var state:Rocket.block(id).getStateDefinition().getPossibleStates()) {
                    int side=state.getOptionalValue(Machines.FACING).orElse(Direction.SOUTH).get2DDataValue();
                    var shell=models.get(location(id,side));
                    models.computeIfPresent(BlockModelShaper.stateToModelLocation(state),
                            (key,base)->id.equals(Rocket.LANDER)
                                    ?new RocketVisualSkin(deploy(base,state),deploy(shell,state))
                                    :new RocketVisualSkin(base,shell));
                }
            }
        });
    }

    // 手持与放置共用收纳尺寸原稿。只在资源重载时展开世界模型，避免写入共享物品顶点
    private static BakedModel deploy(BakedModel source,BlockState state) {
        if (source==null) return null;
        var faces=source.getQuads(state,null,RandomSource.create(0),ModelData.EMPTY,null).stream().map(face->{
            int[] points=face.getVertices().clone();
            for (int i=0;i<points.length;i+=points.length/4) for (int j=0;j<3;j++) {
                float v=Float.intBitsToFloat(points[i+j]);
                points[i+j]=Float.floatToRawIntBits((j==1?2f:.5f)+5*(v-.5f));
            }
            // 单格环境遮蔽在展开范围之外会外推至负亮度，保留朝向光照
            return new BakedQuad(points,face.getTintIndex(),face.getDirection(),face.getSprite(),face.isShade(),false);
        }).toList();
        return new BakedModelWrapper<BakedModel>(source) {
            @Override public List<BakedQuad> getQuads(BlockState state,Direction side,RandomSource random) {
                return side==null?faces:List.of();
            }
            @Override public List<BakedQuad> getQuads(BlockState state,Direction side,RandomSource random,ModelData data,RenderType type) {
                return side==null?faces:List.of();
            }
        };
    }

    private RocketVisualSkin(BakedModel base,BakedModel compact) {
        super(base);
        this.compact=compact;
        selection=new ItemOverrides() {
            @Override public BakedModel resolve(BakedModel model,ItemStack stack,ClientLevel level,LivingEntity owner,int seed) {
                return select(ModelData.EMPTY);
            }
        };
    }

    private BakedModel select(ModelData data) {
        return compact!=null && (ModelPreferences.simpleMachines() || data.has(DISTANT))?compact:originalModel;
    }

    @Override public ItemOverrides getOverrides() { return selection; }

    @Override public ModelData getModelData(BlockAndTintGetter world,BlockPos pos,BlockState state,ModelData data) {
        if (data.has(RocketCore.ASSEMBLED)) return data;
        return MachineDetail.distant(pos)?FAR:data;
    }

    @Override public ChunkRenderTypeSet getRenderTypes(BlockState state,RandomSource random,ModelData data) {
        return data.has(RocketCore.ASSEMBLED)?ChunkRenderTypeSet.none():select(data).getRenderTypes(state,random,data);
    }

    @Override public List<BakedQuad> getQuads(BlockState state,Direction side,RandomSource random) {
        return select(ModelData.EMPTY).getQuads(state,side,random);
    }

    @Override public List<BakedQuad> getQuads(BlockState state,Direction side,RandomSource random,ModelData data,RenderType type) {
        return data.has(RocketCore.ASSEMBLED)?List.of():select(data).getQuads(state,side,random,data,type);
    }
}
