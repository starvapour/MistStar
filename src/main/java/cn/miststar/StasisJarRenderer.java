package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import org.joml.Vector3f;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class StasisJarRenderer implements BlockEntityRenderer<StasisDisplay> {
    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(StasisJar.DISPLAY.get(),context->new StasisJarRenderer());
    }

    static final IClientItemExtensions EXTENSIONS=new IClientItemExtensions() {
        private BlockEntityWithoutLevelRenderer renderer;
        @Override public BlockEntityWithoutLevelRenderer getCustomRenderer() {
            if(renderer==null)renderer=new InHand();
            return renderer;
        }
    };

    private static final class InHand extends BlockEntityWithoutLevelRenderer {
        InHand() {
            super(Minecraft.getInstance().getBlockEntityRenderDispatcher(),Minecraft.getInstance().getEntityModels());
        }

        @Override public void renderByItem(ItemStack stack,ItemDisplayContext context,PoseStack pose,
                                           MultiBufferSource buffers,int light,int overlay) {
            pose.pushPose();
            pose.translate(.5,.5,.5);
            renderJar(stack,StasisJar.metal(stack),pose,buffers,light,overlay);
            pose.popPose();
        }
    }

    @Override public int getViewDistance() { return 32; }

    @Override public void render(StasisDisplay display,float partial,PoseStack pose,MultiBufferSource buffers,
                                 int light,int overlay) {
        var state=display.getBlockState();
        if(!(state.getBlock() instanceof StasisDisplayBlock))return;
        pose.pushPose();
        pose.translate(.5,.5,.5);
        pose.mulPose(Axis.YP.rotationDegrees(-state.getValue(BlockStateProperties.HORIZONTAL_FACING).toYRot()));
        renderJar(display.jar(),StasisJar.metal(state.getBlock()),pose,buffers,light,overlay);
        pose.popPose();
    }

    private record Finish(ResourceLocation ready,ResourceLocation spent,ResourceLocation filled) {
        Finish(StasisJar.Metal metal) {
            this(atlas(metal.id),atlas(metal.spentId),atlas(metal.filledId));
        }
        private static ResourceLocation atlas(String id) {
            return ResourceLocation.parse("miststar:textures/entity/"+id+".png");
        }
    }
    private static final Finish[] FINISHES=Arrays.stream(StasisJar.Metal.values()).map(Finish::new).toArray(Finish[]::new);

    private static void renderJar(ItemStack stack,StasisJar.Metal metal,PoseStack pose,MultiBufferSource buffers,
                                  int light,int overlay) {
        Finish finish=FINISHES[metal.ordinal()];
        var atlas=stack.is(metal.spent.get())?finish.spent:stack.is(metal.ready.get())?finish.ready:finish.filled;
        draw(SHELL,pose,buffers.getBuffer(RenderType.entityCutoutNoCull(atlas)),light,overlay,atlas!=finish.spent);
        if(atlas==finish.filled && !stack.isEmpty()) {
            var data=StasisJar.preview(stack);
            if(!data.isEmpty())StasisPreview.draw(data,pose,buffers,light);
        }
        draw(GLASS,pose,buffers.getBuffer(RenderType.entityTranslucent(atlas)),light,overlay,false);
    }

    // 静态网格仅在客户端加载时展开一次。原点为罐心，正面朝 +Z
    private record Vertex(float x,float y,float z,float u,float v,float nx,float ny,float nz,boolean lit) {}
    private static final Vertex[] SHELL=bake(false),GLASS=bake(true);

    private static void draw(Vertex[] mesh,PoseStack pose,VertexConsumer out,int light,int overlay,boolean active) {
        var transform=pose.last();
        for(Vertex p:mesh) {
            out.addVertex(transform,p.x,p.y,p.z).setColor(-1).setUv(p.u,p.v).setOverlay(overlay)
                    .setLight(active && p.lit?LightTexture.FULL_BRIGHT:light).setNormal(transform,p.nx,p.ny,p.nz);
        }
    }

    private static void put(List<Vertex> mesh,Vector3f point,Vector3f normal,float u,float v,boolean lit) {
        mesh.add(new Vertex(point.x/16,(point.y-8)/16,point.z/16,u/64,v/64,normal.x,normal.y,normal.z,lit));
    }

    private static void quad(List<Vertex> mesh,Vector3f a,Vector3f b,Vector3f c,Vector3f d,
                             float u,float v,float width,float height,boolean lit) {
        var n=new Vector3f(b).sub(a).cross(new Vector3f(d).sub(a)).normalize();
        put(mesh,a,n,u,v+height,lit);
        put(mesh,b,n,u+width,v+height,lit);
        put(mesh,c,n,u+width,v,lit);
        put(mesh,d,n,u,v,lit);
    }

    // 半径取各面的内切半径，玻璃净空包住宽深各 ±.247 格的预览盒
    private static Vector3f rim(int corner,float radius,float y) {
        double a=(corner-.5)*Math.PI/6,r=radius/Math.cos(Math.PI/12);
        return new Vector3f((float)(r*Math.sin(a)),y,(float)(r*Math.cos(a)));
    }

    private static void disk(List<Vertex> mesh,int i,float radius,float y,boolean up,boolean pearl) {
        var normal=new Vector3f(0,up?1:-1,0);
        var center=new Vector3f(0,y,0);
        float u=pearl?12:36;
        put(mesh,center,normal,u,12,false);
        for(int j=0;j<2;j++) {
            var edge=rim(i+(up?j:1-j),radius,y);
            float scale=11.4f/radius;
            put(mesh,edge,normal,u+edge.x*scale,12+edge.z*scale,false);
        }
        put(mesh,center,normal,u,12,false);
    }

    private static void box(List<Vertex> mesh,float x0,float y0,float z0,float x1,float y1,float z1,
                            int u,int v,int width,int height) {
        var lo=new Vector3f(x0,y0,z0);
        var hi=new Vector3f(x1,y1,z1);
        for(int axis=0;axis<3;axis++) {
            int horizontal=(axis+1)%3,vertical=(axis+2)%3;
            var b=new Vector3f(lo).setComponent(horizontal,hi.get(horizontal));
            var d=new Vector3f(lo).setComponent(vertical,hi.get(vertical));
            var c=new Vector3f(hi).setComponent(axis,lo.get(axis));
            var offset=new Vector3f(hi).sub(c);
            if(axis==0) {
                quad(mesh,lo,d,c,b,u,v,width,height,false);
                quad(mesh,d.add(offset),new Vector3f(lo).add(offset),b.add(offset),hi,u,v,width,height,false);
            } else {
                quad(mesh,b,lo,d,c,u,v,width,height,false);
                quad(mesh,new Vector3f(lo).add(offset),b.add(offset),hi,d.add(offset),u,v,width,height,false);
            }
        }
    }

    private static Vertex[] bake(boolean glass) {
        var mesh=new ArrayList<Vertex>();
        // 外缘倒角、铜箍、托架、密封槽、内唇
        float[] r={5.1f,6,6,5.72f,5.72f,5.55f};
        float[] y={0,.36f,1.44f,1.72f,2.25f,2.5f};
        int[] v={24,25,28,29,31,32};
        for(int i=0;i<12;i++) {
            if(glass) {
                quad(mesh,rim(i,5.55f,2.5f),rim(i+1,5.55f,2.5f),rim(i+1,5.55f,13.5f),
                        rim(i,5.55f,13.5f),i*4,32,4,22,false);
                continue;
            }
            disk(mesh,i,5.1f,0,false,false);
            disk(mesh,i,5.55f,2.5f,true,false);
            disk(mesh,i,5.55f,13.5f,false,false);
            disk(mesh,i,5.1f,16,true,true);
            for(int j=0;j<r.length-1;j++) {
                int k=j+1;
                quad(mesh,rim(i,r[j],y[j]),rim(i+1,r[j],y[j]),rim(i+1,r[k],y[k]),rim(i,r[k],y[k]),
                        i*4,v[k],4,v[j]-v[k],j==3);
                quad(mesh,rim(i,r[k],16-y[k]),rim(i+1,r[k],16-y[k]),rim(i+1,r[j],16-y[j]),rim(i,r[j],16-y[j]),
                        i*4,v[j],4,v[k]-v[j],j==3);
            }
        }
        if(!glass) {
            for(int side:new int[]{-1,1}) {
                float x=side*5.68f;
                box(mesh,x-.21f,2.6f,-.42f,x+.21f,13.4f,.42f,48,32,4,22);
                box(mesh,x-.3f,1.77f,-.92f,x+.3f,3.3f,.92f,52,32,4,4);
                box(mesh,x-.3f,12.7f,-.92f,x+.3f,14.23f,.92f,52,32,4,4);
            }
            box(mesh,-1.45f,13.3f,5.4f,1.45f,14.4f,6,56,32,6,4);
            box(mesh,-1.45f,1.6f,5.4f,1.45f,2.7f,6,56,36,6,4);
        }
        return mesh.toArray(Vertex[]::new);
    }
}
