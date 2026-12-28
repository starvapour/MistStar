package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor.ARGB32;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.fluids.FluidStack;

/** 单机与机组共用。坐标在当前局部变换内，物件以承托面中心定位，液槽以最小角定位。 */
final class MachineMaterials {
    private static final ResourceLocation WHITE=ResourceLocation.withDefaultNamespace("block/snow");
    private static final Map<BakedModel,Bounds> BOUNDS=new WeakHashMap<>();

    private MachineMaterials() {}

    static void item(ItemStack stack,PoseStack pose,MultiBufferSource buffers,int light,int overlay,
                     float x,float y,float z,float size) {
        item(stack,pose,buffers,light,overlay,x,y,z,size,size,size);
    }

    static void item(ItemStack stack,PoseStack pose,MultiBufferSource buffers,int light,int overlay,
                     float x,float y,float z,float width,float height,float depth) {
        item(stack,pose,buffers,light,overlay,x,y,z,width,height,depth,height);
    }

    static void item(ItemStack stack,PoseStack pose,MultiBufferSource buffers,int light,int overlay,
                     float x,float y,float z,float width,float height,float depth,float open) {
        if (stack.isEmpty() || Math.min(width,Math.min(height,depth))<=.01f) return;
        var mc=Minecraft.getInstance();
        var items=mc.getItemRenderer();
        var model=items.getModel(stack,mc.level,null,0);
        BlockState state=null;
        // 有些方块的背包图是平面，工作台上优先展示其实际方块。
        if (!model.isGui3d() && stack.getItem() instanceof BlockItem block) {
            var candidate=block.getBlock().defaultBlockState();
            if (candidate.getRenderShape()==RenderShape.MODEL) {
                state=candidate;
                model=mc.getBlockRenderer().getBlockModel(state);
            }
        }
        var bounds=BOUNDS.get(model);
        if (bounds==null) {
            bounds=Bounds.measure(model,state);
            BOUNDS.put(model,bounds);
        }
        boolean flat=state==null && !model.isGui3d();
        // 薄片在深度不足的出料架上斜靠，进入窄辊缝时平放。
        float tilt=flat?(float)Math.atan2(Math.max(0,height-.45f),depth):0;
        float sin=(float)Math.sin(tilt),cos=(float)Math.cos(tilt);
        float along=flat?bounds.h*cos+bounds.d*sin:bounds.d;
        float tall=flat?bounds.h*sin+bounds.d*cos:bounds.h;
        float scale=Math.min(width/bounds.w,depth/along);
        // 方块在压头接触前保持原比例，压头继续下行时才缩短受压方向。
        if (!flat) scale=Math.min(scale,open/tall);
        float vertical=Math.min(scale,height/tall);
        pose.pushPose();
        pose.translate(x,y+vertical*tall/2,z);
        pose.scale(scale,vertical,scale);
        if (flat) pose.mulPose(Axis.XP.rotation(tilt-(float)Math.PI/2));
        float origin=state==null?.5f:0;
        pose.translate(origin-bounds.x,origin-bounds.y,origin-bounds.z);
        if (state==null) items.render(stack,ItemDisplayContext.NONE,false,pose,buffers,light,overlay,model);
        else mc.getBlockRenderer().renderSingleBlock(state,pose,buffers,light,overlay,ModelData.EMPTY,null);
        pose.popPose();
    }

    // 用模型自身的最低顶点贴合承台。半砖、模具与小型零件不能按满方块中心悬放。
    private record Bounds(float x,float y,float z,float w,float h,float d) {
        static Bounds measure(BakedModel model,BlockState state) {
            float[] lo={Float.MAX_VALUE,Float.MAX_VALUE,Float.MAX_VALUE};
            float[] hi={-Float.MAX_VALUE,-Float.MAX_VALUE,-Float.MAX_VALUE};
            var random=RandomSource.create(42);
            for (int i=-1;i<6;i++) {
                random.setSeed(42);
                var side=i<0?null:Direction.from3DDataValue(i);
                for (var quad:model.getQuads(state,side,random,ModelData.EMPTY,null)) {
                    var data=quad.getVertices();
                    for (int v=0;v<4;v++) for (int axis=0;axis<3;axis++) {
                        float p=Float.intBitsToFloat(data[v*(data.length/4)+axis]);
                        lo[axis]=Math.min(lo[axis],p);
                        hi[axis]=Math.max(hi[axis],p);
                    }
                }
            }
            if (lo[0]>hi[0]) return new Bounds(.5f,.5f,.5f,1,1,1);
            return new Bounds((hi[0]+lo[0])/2,(hi[1]+lo[1])/2,(hi[2]+lo[2])/2,
                    Math.max(.0625f,hi[0]-lo[0]),Math.max(.0625f,hi[1]-lo[1]),Math.max(.0625f,hi[2]-lo[2]));
        }
    }

    static void fluid(FluidStack sample,float level,PoseStack pose,MultiBufferSource buffers,int light,int overlay,
                      float x,float y,float z,float width,float height,float depth) {
        if (sample.isEmpty() || level<=0 || width<=0 || height<=0 || depth<=0) return;
        var style=IClientFluidTypeExtensions.of(sample.getFluid());
        var id=style.getStillTexture(sample);
        if (id==null) id=style.getFlowingTexture(sample);
        var sprite=Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(id==null?WHITE:id);
        int color=style.getTintColor(sample);
        int lit=LightTexture.pack(Math.max(LightTexture.block(light),sample.getFluidType().getLightLevel(sample)),
                LightTexture.sky(light));
        var out=buffers.getBuffer(RenderType.entityTranslucentCull(InventoryMenu.BLOCK_ATLAS));
        var mesh=new Liquid(pose.last(),out,lit,overlay,sprite);
        float top=y+Math.min(1,level)*height;
        float right=x+width,front=z+depth;
        int deep=ARGB32.multiply(color,0xffc4c4c4);
        mesh.wall(x,front,right,front,y,top,deep,color,0,1);
        mesh.wall(right,front,right,z,y,top,deep,color,1,0);
        mesh.wall(right,z,x,z,y,top,deep,color,0,-1);
        mesh.wall(x,z,x,front,y,top,deep,color,-1,0);
        mesh.point(x,top,front,0,1,color,0,1,0);
        mesh.point(right,top,front,1,1,color,0,1,0);
        mesh.point(right,top,z,1,0,color,0,1,0);
        mesh.point(x,top,z,0,0,color,0,1,0);
    }

    private record Liquid(PoseStack.Pose pose,VertexConsumer out,int light,int overlay,TextureAtlasSprite sprite) {
        void wall(float x,float z,float endX,float endZ,float y,float top,int low,int high,int nx,int nz) {
            float v=Math.max(0,1-(top-y)/16);
            point(x,y,z,0,1,low,nx,0,nz);
            point(endX,y,endZ,1,1,low,nx,0,nz);
            point(endX,top,endZ,1,v,high,nx,0,nz);
            point(x,top,z,0,v,high,nx,0,nz);
        }

        void point(float x,float y,float z,float u,float v,int color,int nx,int ny,int nz) {
            out.addVertex(pose,x,y,z).setColor(color).setUv(sprite.getU(u),sprite.getV(v))
                    .setOverlay(overlay).setLight(light).setNormal(pose,nx,ny,nz);
        }
    }
}
