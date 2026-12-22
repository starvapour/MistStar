package cn.miststar;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.pipeline.QuadBakingVertexConsumer;
import net.neoforged.neoforge.client.model.*;
import net.neoforged.neoforge.client.model.data.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import org.joml.Vector3f;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
final class StarplateSurface extends BakedModelWrapper<BakedModel> {
    private static final ResourceLocation SKY=ResourceLocation.parse("miststar:block/starplate_firmament");
    private static final ResourceLocation BACK=ResourceLocation.parse("miststar:block/starplate_back");
    private static final ModelProperty<List<BakedQuad>> SURFACE=new ModelProperty<>();
    private static final ResourceLocation LEAF=ResourceLocation.parse("miststar:block/starplate_vein");
    private static final float H=1.82f/16, MARGIN=2.25f/16;
    private final Direction normal,u,v;
    private ModelData specimen;

    private StarplateSurface(BakedModel model,Direction face) {
        super(model);
        normal=face;
        u=face.getAxis().isVertical()?Direction.EAST:face.getCounterClockWise();
        v=face.getAxis().isVertical()?(face==Direction.UP?Direction.NORTH:Direction.SOUTH):Direction.UP;
    }

    @SubscribeEvent
    public static void install(ModelEvent.ModifyBakingResult e) {
        for (var state:Shore.block(Starplate.ID).getStateDefinition().getPossibleStates()) {
            e.getModels().computeIfPresent(BlockModelShaper.stateToModelLocation(state),
                    (key,model)->new StarplateSurface(model,state.getValue(Starplate.FACE)));
        }
    }

    private static boolean lit(BlockAndTintGetter world,BlockPos p,Direction d) {
        var s=world.getBlockState(p);
        return s.getBlock() instanceof Starplate && s.getValue(Starplate.FACE)==d;
    }

    // 同面共享边，内角补齐到相邻叶的表面，外角在共同支撑块外会合
    private float edge(BlockAndTintGetter world,BlockPos p,Direction d) {
        var side=p.relative(d);
        if (lit(world,side,normal)) return 0;
        if (lit(world,side,d.getOpposite())) return 1-H;
        if (lit(world,p.relative(normal),d.getOpposite())) return -H;
        if (lit(world,side.relative(normal.getOpposite()),d)) return H;
        return -MARGIN;
    }

    @Override public ModelData getModelData(BlockAndTintGetter world,BlockPos p,BlockState state,ModelData data) {
        float x=-edge(world,p,u.getOpposite()),X=1+edge(world,p,u);
        float y=-edge(world,p,v.getOpposite()),Y=1+edge(world,p,v);
        return surface(p,state,data,x,X,y,Y);
    }

    // 图鉴取四边裸露的单叶，固定星区并随模型重载刷新缓存
    ModelData specimen(BlockState state) {
        if (specimen==null) specimen=surface(new BlockPos(14,0,5),state,ModelData.EMPTY,MARGIN,1-MARGIN,MARGIN,1-MARGIN);
        return specimen;
    }

    private ModelData surface(BlockPos p,BlockState state,ModelData data,float x,float X,float y,float Y) {
        var atlas=Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        var sprite=atlas.apply(SKY);
        var back=atlas.apply(BACK);
        var quads=new ArrayList<BakedQuad>(6);
        boolean left=x==MARGIN,right=X==1-MARGIN,near=y==MARGIN,far=Y==1-MARGIN;
        // 仅裸露的周缘保留原叶片、硬壳和附着器。连片内部不烘焙数百个看不见的面。
        if (left || right || near || far) {
            quads.addAll(super.getQuads(state,null,RandomSource.create(0),data,null));
            var leaf=atlas.apply(LEAF);
            int seed=Math.floorMod(p.getX()+3*p.getZ()-p.getY(),4);
            if (near) roots(quads,leaf,0,seed);
            if (right) roots(quads,leaf,1,(seed+1)%4);
            if (far) roots(quads,leaf,2,(seed+2)%4);
            if (left) roots(quads,leaf,3,(seed+3)%4);
        }
        float low=near && (left||right)?y+.14f:y, high=far && (left||right)?Y-.14f:Y;
        sheet(quads,p,sprite,back,x,X,low,high);
        if (low>y) {
            sheet(quads,p,sprite,back,x+(left?.15f:0),X-(right?.09f:0),y,y+.065f);
            sheet(quads,p,sprite,back,x+(left?.07f:0),X-(right?.04f:0),y+.065f,low);
        }
        if (high<Y) {
            sheet(quads,p,sprite,back,x+(left?.04f:0),X-(right?.07f:0),high,Y-.065f);
            sheet(quads,p,sprite,back,x+(left?.09f:0),X-(right?.15f:0),Y-.065f,Y);
        }
        return data.derive().with(SURFACE,quads).build();
    }

    private void sheet(List<BakedQuad> list,BlockPos p,TextureAtlasSprite sprite,TextureAtlasSprite back,float x,float X,float y,float Y) {
        quad(list,p,sprite,normal,point(x,y,H),point(X,y,H),point(X,Y,H),point(x,Y,H),255);
        // 黑底反向绕序并略向内收，避免双面渲染时与星图争深度
        float h=H-1f/1024;
        quad(list,null,back,normal.getOpposite(),point(x,Y,h),point(X,Y,h),point(X,y,h),point(x,y,h),0);
    }

    // 每条裸边有贴岩的分叉扁脉、一片托住硬壳的厚叶瓣和两段亮起的叶脉。
    private void roots(List<BakedQuad> list,TextureAtlasSprite leaf,int side,int seed) {
        float k=5+seed*1.6f;
        rib(list,leaf,side,3.5f,1.69f,12.6f,3.7f,.23f,1.55f+.03f*side,191);
        rib(list,leaf,side,4.8f,1.36f,10.5f,2.6f,.26f,1.71f,232);
        rib(list,leaf,side,k, .63f,k+1.28f,4, .02f,.64f,188);
        rib(list,leaf,side,k-2.3f,.54f,k+.05f,1.19f, .03f,.51f,161);
        rib(list,leaf,side,k-2.7f,.13f,k-1.93f,.85f, .04f,.43f,210);
        rib(list,leaf,side,k+1.1f,1.1f,k+2.7f,1.86f,.05f,.49f,168);
        rib(list,leaf,side,k+2.34f,.31f,k+3,1.25f,.02f,.37f,200);
        rib(list,leaf,side,k-.62f,1.27f,k+1.76f,2.86f,.47f,1.47f,234);
        rib(list,leaf,side,k+.16f,.99f,k+1.13f,2.45f,1.43f,2.12f,255);
        rib(list,leaf,side,k+.41f,2.43f,k+1.06f,3.87f,1.78f,2.03f,230);
    }

    private Vector3f edgePoint(int side,float a,float b,float h) {
        return switch(side) {
            case 0 -> point(a/16,b/16,h/16);
            case 1 -> point(1-b/16,a/16,h/16);
            case 2 -> point(1-a/16,1-b/16,h/16);
            default -> point(b/16,1-a/16,h/16);
        };
    }

    private void rib(List<BakedQuad> list,TextureAtlasSprite leaf,int side,float x,float y,float X,float Y,float h,float top,int shade) {
        var a=edgePoint(side,x,y,top);
        var b=edgePoint(side,X,y,top);
        var c=edgePoint(side,X,Y,top);
        var d=edgePoint(side,x,Y,top);
        var A=edgePoint(side,x,y,h);
        var B=edgePoint(side,X,y,h);
        var C=edgePoint(side,X,Y,h);
        var D=edgePoint(side,x,Y,h);
        var along=switch(side) { case 0->u; case 1->v; case 2->u.getOpposite(); default->v.getOpposite(); };
        var inward=switch(side) { case 0->v; case 1->u.getOpposite(); case 2->v.getOpposite(); default->u; };
        quad(list,null,leaf,normal,a,b,c,d,shade);
        quad(list,null,leaf,along.getOpposite(),D,A,a,d,shade-41);
        quad(list,null,leaf,along,B,C,c,b,shade-35);
        quad(list,null,leaf,inward.getOpposite(),A,B,b,a,shade-27);
        quad(list,null,leaf,inward,C,D,d,c,shade-36);
    }

    private Vector3f point(float x,float y,float height) {
        return new Vector3f(.5f).fma(height-.5f,normal.step()).fma(x-.5f,u.step()).fma(y-.5f,v.step());
    }

    // 整数部分先取模，避免远坐标丢精度。任意两面共享的顶点都使用同一组天空坐标
    private static void quad(List<BakedQuad> quads,BlockPos p,TextureAtlasSprite s,Direction face,
                             Vector3f a,Vector3f b,Vector3f c,Vector3f d,int value) {
        var out=new QuadBakingVertexConsumer();
        out.setSprite(s);
        out.setDirection(face);
        out.setShade(false);
        out.setHasAmbientOcclusion(false);
        int x=p==null?0:Math.floorMod(p.getX()+p.getY()-4,16)+4;
        int z=p==null?0:Math.floorMod(p.getZ()-p.getY()-4,16)+4;
        int i=0;
        for (var q:List.of(a,b,c,d)) {
            float u=p==null?((i==0 || i==3)?1:15)/16f:(x+q.x+q.y)/32f;
            float v=p==null?(i<2?1:15)/16f:(z+q.z-q.y)/32f;
            i++;
            out.addVertex(q.x,q.y,q.z).setColor(value,value,value,255)
                    .setUv(s.getU(u),s.getV(v))
                    .setUv2(p==null?176:224,p==null?176:224).setNormal(face.getStepX(),face.getStepY(),face.getStepZ());
        }
        quads.add(out.bakeQuad());
    }

    @Override public List<BakedQuad> getQuads(BlockState state,Direction side,RandomSource rand,ModelData data,RenderType renderType) {
        var surface=data.get(SURFACE);
        if (surface==null) return super.getQuads(state,side,rand,data,renderType);
        return side==null?surface:List.of();
    }
}
