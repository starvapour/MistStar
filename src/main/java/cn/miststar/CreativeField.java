package cn.miststar;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.io.IOException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterRenderBuffersEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
final class CreativeField {
    private static ShaderInstance gravity,medium;
    private static final RenderType LENS=layer(false),FLOW=layer(true);
    private static boolean backgroundLens=true;
    private static int left=Integer.MAX_VALUE,bottom=Integer.MAX_VALUE,right,top;

    private static RenderType layer(boolean fluid) {
        var state=RenderType.CompositeState.builder()
                .setShaderState(new RenderStateShard.ShaderStateShard(()->fluid?medium:gravity))
                .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY);
        if (fluid) state.setTextureState(new RenderStateShard.TextureStateShard(InventoryMenu.BLOCK_ATLAS,false,true));
        else state.setCullState(RenderStateShard.NO_CULL);
        // 透镜从远到近混合并写入深度，让随后绘制的玻璃只在前景叠加反光
        return RenderType.create(fluid?"miststar_creative_medium":"miststar_creative_gravity",
                DefaultVertexFormat.NEW_ENTITY,VertexFormat.Mode.QUADS,16384,false,!fluid,state.createCompositeState(false));
    }

    @SubscribeEvent static void shaders(RegisterShadersEvent event) throws IOException {
        event.registerShader(new ShaderInstance(event.getResourceProvider(),Cocoon.id("creative_gravity"),
                DefaultVertexFormat.NEW_ENTITY),value->gravity=value);
        event.registerShader(new ShaderInstance(event.getResourceProvider(),Cocoon.id("creative_medium"),
                DefaultVertexFormat.NEW_ENTITY),value->medium=value);
    }

    @SubscribeEvent static void buffers(RegisterRenderBuffersEvent event) {
        event.registerRenderBuffer(LENS);
        event.registerRenderBuffer(FLOW);
    }

    // 先绘制舱内介质，再由区块的半透明玻璃叠上反光，避免玻璃提前写入深度挡住内部
    @SubscribeEvent static void inside(RenderLevelStageEvent event) {
        if (event.getStage()!=RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) return;
        var buffers=Minecraft.getInstance().renderBuffers().bufferSource();
        if (right>left && top>bottom && gravity!=null) {
            // 可见近景黑洞共用一次场景快照，避免相邻机组互相重复折射
            int previous=RenderSystem.getShaderTexture(0);
            try {
                TransitView.Lens.capture(left,bottom,right,top);
                gravity.safeGetUniform("Capture").set(1);
                buffers.endBatch(LENS);
            } finally {
                left=bottom=Integer.MAX_VALUE;
                right=top=0;
                gravity.safeGetUniform("Capture").set(0);
                RenderSystem.setShaderTexture(0,previous);
            }
        } else buffers.endBatch(LENS);
        buffers.endBatch(FLOW);
    }

    // 投影到主帧缓冲，折射的落点限制在当前观察窗范围内
    private static void bounds(Matrix4f clip) {
        var target=Minecraft.getInstance().getMainRenderTarget();
        float w=target.width*.5f,h=target.height*.5f;
        float x0=target.width,y0=target.height,x1=0,y1=0;
        for (int i=0;i<4;i++) {
            float s=(i&1)==0?-.77f:.77f,t=i<2?-.77f:.77f;
            float z=clip.m33()+clip.m03()*s+clip.m13()*t;
            if (z<=.01f) return;
            float x=w*(1+(clip.m30()+clip.m00()*s+clip.m10()*t)/z);
            float y=h*(1+(clip.m31()+clip.m01()*s+clip.m11()*t)/z);
            x0=Math.min(x0,x);
            x1=Math.max(x1,x);
            y0=Math.min(y0,y);
            y1=Math.max(y1,y);
        }
        if (x1<=x0 || y1<=y0) return;
        left=Math.min(left,(int)x0-2);
        bottom=Math.min(bottom,(int)y0-2);
        right=Math.max(right,(int)x1+3);
        top=Math.max(top,(int)y1+3);
    }

    // 局部视点和时钟随顶点提交，同类设备共用批次
    static boolean draw(PoseStack pose,MultiBufferSource buffers,BlockPos pos,int kind,float ticks,float activity,
                        int tint,TextureAtlasSprite sprite) {
        boolean fluid=sprite!=null;
        if ((fluid?medium:gravity)==null) return false;
        var camera=Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        int x=(int)Math.round((camera.x-pos.getX()-.5)*512);
        int y=(int)Math.round((camera.y-pos.getY()-.5)*512);
        int z=(int)Math.round((camera.z-pos.getZ()-.5)*512);
        if (x==0 && y==0 && z==0) return false;
        int xy=(x&65535) | y<<16;
        int zt=(z&65535) | (int)(ticks*10)<<16;
        // 颜色的高字节存三位设备类型和五位负载余辉，同一批次里的设备可以独立明暗
        int color=(tint&0xffffff) | (kind | Math.round(31*activity)<<3)<<24;
        if (fluid) {
            var walls=new Walls(pose.last().pose(),buffers.getBuffer(FLOW),color,xy,zt,sprite.getU(.5f),sprite.getV(.5f),
                    (Mth.log2(sprite.contents().width())+1)/16f);
            walls.draw(kind==3);
            return true;
        }
        boolean vertical=x==0 && z==0;
        var transform=new Matrix4f(pose.last().pose()).translate(.5f,.5f,.5f)
                .rotateTowards(x,y,z,0,vertical?0:1,vertical?1:0).scale(.5f);
        float u=0,v=0;
        if (kind<4 && backgroundLens) {
            var clip=new Matrix4f(RenderSystem.getProjectionMatrix()).mul(RenderSystem.getModelViewMatrix()).mul(transform);
            if (clip.m33()>.65f) {
                u=.5f+.5f*clip.m30()/clip.m33();
                v=.5f+.5f*clip.m31()/clip.m33();
                bounds(clip);
            } else u=-10;
        }
        var out=buffers.getBuffer(LENS);
        for (int i=0;i<4;i++) {
            float s=i==0 || i==3?-1:1,t=i<2?-1:1;
            out.addVertex(transform.m30()+transform.m00()*s+transform.m10()*t,
                    transform.m31()+transform.m01()*s+transform.m11()*t,
                    transform.m32()+transform.m02()*s+transform.m12()*t,
                    color,u,v,xy,zt,s,t,0);
        }
        return true;
    }

    // 沿用普通罐的方形和八角内胆，壁面写入实际深度，上下端面由罐体的金属端板封闭
    private record Walls(Matrix4f pose,VertexConsumer out,int color,int xy,int zt,float u,float v,float tile) {
        private static final float R=4.46f;

        void draw(boolean gas) {
            float c=gas?R-2:R,top=gas?2.5f:4f;
            for (var dir:Direction.Plane.HORIZONTAL) {
                int dx=dir.getStepX(),dz=dir.getStepZ();
                float x=dx*R-dz*c,z=dz*R+dx*c;
                float a=dx*R+dz*c,b=dz*R-dx*c;
                wall(x,z,a,b,top);
                if (gas) wall(a,b,z,-x,top);
            }
        }

        private void wall(float x,float z,float a,float b,float top) {
            vertex(x,-5,z);
            vertex(a,-5,b);
            vertex(a,top,b);
            vertex(x,top,z);
        }

        private void vertex(float x,float y,float z) {
            out.addVertex(pose,.5f+x/16,.5f+y/16,.5f+z/16).setColor(color).setUv(u,v)
                    .setOverlay(xy).setLight(zt).setNormal(x/R,z/R,y>0?tile:-tile);
        }
    }
}
