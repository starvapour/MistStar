package cn.miststar;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.QuadTransformers;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import net.neoforged.neoforge.common.util.ConcatenatedListView;

// 只包装世界里的粒子管，直段仍按原来的轴向模型和画质绘制
final class ParticleJoint extends BakedModelWrapper<BakedModel> {
    private static final ModelProperty<Integer> LINKS=new ModelProperty<>();
    private final Map<Direction.Axis,BakedModel> lines;
    private final Mesh[] fittings;

    private ParticleJoint(BakedModel model,Map<Direction.Axis,BakedModel> lines,Mesh[] fittings) {
        super(model);
        this.lines=lines;
        this.fittings=fittings;
    }

    private static ModelResourceLocation location(String id,boolean lit,int style) {
        String name=id+(lit?"_lit":"")+"_joint"+((style&1)!=0?"_simple":"")+((style&2)!=0?"_metal":"");
        return ModelResourceLocation.standalone(Cocoon.id("block/research/"+name));
    }

    private static int styles(String id) { return id.equals(Research.GRAVITY)?4:2; }

    static void register(String id,ModelEvent.RegisterAdditional event) {
        for (boolean lit:new boolean[]{false,true})
            for (int i=0;i<styles(id);i++) event.register(location(id,lit,i));
    }

    static void install(String id,Map<ModelResourceLocation,BakedModel> models) {
        for (boolean lit:new boolean[]{false,true}) {
            var state=Research.get(id).defaultBlockState().setValue(Research.LIT,lit);
            var fittings=new Mesh[styles(id)];
            for (int i=0;i<fittings.length;i++) fittings[i]=new Mesh(models.get(location(id,lit,i)),state);
            var lines=new EnumMap<Direction.Axis,BakedModel>(Direction.Axis.class);
            for (var axis:Direction.Axis.values()) {
                var key=BlockModelShaper.stateToModelLocation(state.setValue(Research.AXIS,axis));
                var line=models.get(key);
                lines.put(axis,line);
                models.put(key,new ParticleJoint(line,lines,fittings));
            }
        }
    }

    @Override public ModelData getModelData(BlockAndTintGetter world,BlockPos pos,BlockState state,ModelData data) {
        var base=super.getModelData(world,pos,state,data);
        int mask=Research.Pipe.connections(world,pos);
        return mask==0?base:base.derive().with(LINKS,mask).build();
    }

    @Override public List<BakedQuad> getQuads(BlockState state,Direction side,RandomSource random,ModelData data,RenderType type) {
        var mask=data.get(LINKS);
        if (mask==null) return super.getQuads(state,side,random,data,type);
        var axis=Research.Pipe.straight(mask,state);
        if (axis!=null) return lines.get(axis).getQuads(state,side,random,data,type);
        if (side!=null) return List.of();
        int style=ResearchVisual.simple(data)?1:0;
        if (fittings.length==4 && ModelPreferences.opaquePipes()) style+=2;
        return fittings[style].quads(mask,type);
    }

    // 接头与直管使用相同绘制层，沿六个方向旋转一次，各种连接组合共享顶点
    private static final class Mesh {
        private final List<List<BakedQuad>> body,glass;

        Mesh(BakedModel model,BlockState state) {
            var random=RandomSource.create(42L);
            body=assemble(model.getQuads(state,null,random,ModelData.EMPTY,RenderType.solid()));
            glass=model.getRenderTypes(state,random,ModelData.EMPTY).contains(RenderType.translucent())
                    ?assemble(model.getQuads(state,null,random,ModelData.EMPTY,RenderType.translucent())):null;
        }

        List<BakedQuad> quads(int mask,RenderType type) {
            if (type==RenderType.solid() || type==null && glass==null) return body.get(mask);
            if (glass==null) return List.of();
            if (type==null) return ConcatenatedListView.of(body.get(mask),glass.get(mask));
            return type==RenderType.translucent()?glass.get(mask):List.of();
        }

        private static List<List<BakedQuad>> assemble(List<BakedQuad> source) {
            var pieces=new ArrayList<List<BakedQuad>>(12);
            for (int i=0;i<12;i++) pieces.add(new ArrayList<>());
            for (var rotation:List.of(BlockModelRotation.X0_Y0,BlockModelRotation.X0_Y90,
                    BlockModelRotation.X0_Y180,BlockModelRotation.X0_Y270,BlockModelRotation.X90_Y0,BlockModelRotation.X270_Y0)) {
                var frame=rotation.getRotation().blockCenterToCorner();
                var rotate=QuadTransformers.applying(frame);
                for (var face:source) {
                    // 原稿北半是接臂，南半是封盖，两组的面均不穿过中心
                    boolean arm=Float.intBitsToFloat(face.getVertices()[2])<.5f;
                    var side=frame.rotateTransform(arm?Direction.NORTH:Direction.SOUTH);
                    var quad=new BakedQuad(face.getVertices().clone(),face.getTintIndex(),frame.rotateTransform(face.getDirection()),
                            face.getSprite(),face.isShade(),face.hasAmbientOcclusion());
                    rotate.processInPlace(quad);
                    pieces.get(side.ordinal()*2+(arm?1:0)).add(quad);
                }
            }
            var result=new ArrayList<List<BakedQuad>>(64);
            for (int mask=0;mask<64;mask++) {
                var sides=new ArrayList<List<BakedQuad>>(6);
                for (int i=0;i<6;i++) sides.add(pieces.get(2*i+((mask>>i)&1)));
                result.add(ConcatenatedListView.of(sides));
            }
            return result;
        }
    }
}
