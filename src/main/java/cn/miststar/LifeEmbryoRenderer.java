package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class LifeEmbryoRenderer implements BlockEntityRenderer<LifeEmbryo.Hatch> {
    private static final RenderType SILK=RenderType.entityTranslucentEmissive(
            ResourceLocation.parse("miststar:textures/entity/life_embryo.png"),false);
    private static final float SECTOR=Mth.TWO_PI/8;
    private static final float[] RADII={.26f,.44f,.55f,.59f,.57f,.48f,.35f,.21f,.018f};

    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(LifeEmbryo.TYPE.get(),ctx->new LifeEmbryoRenderer());
    }

    @Override public int getViewDistance() { return 40; }

    @Override public AABB getRenderBoundingBox(LifeEmbryo.Hatch hatch) {
        return new AABB(hatch.getBlockPos()).inflate(1.4,1.15,1.4);
    }

    private static float ramp(float from,float to,float tick) {
        float f=Mth.clamp((tick-from)/(to-from),0f,1f);
        return f*f*(3-2*f);
    }

    @Override public void render(LifeEmbryo.Hatch hatch,float partial,PoseStack stack,MultiBufferSource buffers,
                                 int light,int overlay) {
        float t=hatch.elapsedTicks()+partial;
        if(t>=LifeEmbryo.DURATION)return;
        var out=buffers.getBuffer(SILK);
        float pulse=.5f+.5f*Mth.sin(.24f*t+.001f*t*t);
        float seed=(Mth.getSeed(hatch.getBlockPos())&63)*.1f;
        stack.pushPose();
        stack.translate(.5,0,.5);
        // 与方块四面的核孔对齐，核心仍由烘焙模型提供遮挡
        for(int i=0;i<4;i++) {
            stack.pushPose();
            stack.mulPose(Axis.YP.rotation(i*SECTOR*2));
            stack.translate(0,.397,(i&1)==0?.337:.384);
            float size=((i&1)==0?.36f:.28f)+.23f*pulse;
            sprite(out,stack.last(),overlay,0,0,16,size,.39f+.60f*pulse);
            stack.popPose();
        }
        for(int i=0;i<8;i++) {
            strand(out,stack.last(),overlay,i,t,seed);
            if(t>60)petal(out,stack.last(),overlay,i,t,seed,pulse);
        }
        dust(out,stack,overlay,t,seed);
        stack.popPose();
    }

    // 白丝先贴地铺开，之后从根部沿螺线提起，环抱成茧
    private static void strand(VertexConsumer out,PoseStack.Pose pose,int overlay,int i,float t,float seed) {
        float shift=(i*5%8)*1.5f;
        float reach=ramp(shift,48+shift,t);
        float lift=ramp(60+shift,144+shift,t);
        float release=ramp(168+shift,198,t);
        float opacity=reach*(1-ramp(182,200,t));
        if(opacity<=0)return;
        float angle=seed+i*SECTOR;
        float radius=.27f,y=.025f,width=.027f;
        for(int j=1;j<=16;j++) {
            float f=j/16f;
            float tilt=seed+SECTOR*i+f*(1.24f+lift*2.6f)+.12f*Mth.sin(7*f+shift+t*.056f);
            float ground=.27f+f*reach*(.63f+.17f*Mth.sin(shift+seed));
            float upright=.30f+.35f*Mth.sin(f*3.15f)-.12f*f+.68f*f*release;
            float r=Mth.lerp(lift,ground,upright);
            float h=.025f+.012f*Mth.sin(8*f+shift)+f*lift*(1.23f-.77f*release*f);
            float w=(.072f-.03f*lift)*(1-.68f*f);
            strip(out,pose,overlay,angle,radius,y,width,tilt,r,h,w,0,4,15+j,16+j,opacity);
            angle=tilt;
            radius=r;
            y=h;
            width=w;
        }
    }

    // 孢膜沿八条棱从下向上交织，亮纹由茧顶向下开裂，裂开的各瓣再向外翻开
    private static void petal(VertexConsumer out,PoseStack.Pose pose,int overlay,int i,float t,float seed,float pulse) {
        float rotation=seed+i*SECTOR+.28f*Mth.sin(.036f*t);
        float delay=(i*3%8)*.65f;
        float fade=1-ramp(185,200,t);
        float angle=rotation,radius=RADII[0],y=.025f,width=radius*.4142f;
        float seam=0;
        for(int j=1;j<RADII.length;j++) {
            float f=j/8f;
            float opacity=ramp(60+10*(j-1)+delay,80+10*(j-1)+delay,t);
            if(opacity<=0)break;
            float split=ramp(165+delay+13*(1-f),196+delay,t);
            float tilt=rotation+.58f*f+split*(i%2==0?-.085f:.085f);
            float r=RADII[j]*(1+.035f*pulse)+split*f*f*(1.16f-.12f*Mth.sin(i));
            float h=.025f+1.27f*f-.93f*f*f*split;
            float w=r*.4142f*(1-.83f*split);
            int u=16+(i%2)*8;
            strip(out,pose,overlay,angle,radius,y,width,tilt,r,h,w,u,u+8,27-3*j,24-3*j,
                    opacity*fade*(.65f+.22f*pulse));
            float glint=ramp(160+delay+15*(1-f),168+delay+15*(1-f),t);
            float edge=.038f*glint;
            if(glint>0) {
                strip(out,pose,overlay,angle-SECTOR*.5f,radius*1.09f,y,seam,tilt-SECTOR*.5f,r*1.09f,h,edge,
                        4,8,14+2*j,16+2*j,glint*fade);
            }
            angle=tilt;
            radius=r;
            y=h;
            width=w;
            seam=edge;
        }
    }

    // 同一条带的相邻段共用截面，避免镜头转动时产生缝隙
    private static void strip(VertexConsumer out,PoseStack.Pose pose,int overlay,
                              float a,float r,float y,float w,float b,float s,float h,float d,
                              float u0,float u1,float v0,float v1,float alpha) {
        float su=Mth.sin(a),cu=Mth.cos(a),sv=Mth.sin(b),cv=Mth.cos(b);
        int color=0xffffff|((int)(alpha*255)<<24);
        vertex(out,pose,overlay,cu*r+su*w,y,su*r-cu*w,u0,v0,color);
        vertex(out,pose,overlay,cu*r-su*w,y,su*r+cu*w,u1,v0,color);
        vertex(out,pose,overlay,cv*s-sv*d,h,sv*s+cv*d,u1,v1,color);
        vertex(out,pose,overlay,cv*s+sv*d,h,sv*s-cv*d,u0,v1,color);
    }

    private static void dust(VertexConsumer out,PoseStack stack,int overlay,float t,float seed) {
        var camera=Minecraft.getInstance().gameRenderer.getMainCamera().rotation();
        float ascent=ramp(50,149,t);
        // 茧顶凝结的星光在最后两秒和各片孢膜同步分离
        if(t>=134) {
            float spark=ramp(134,162,t);
            float burst=ramp(164,199,t);
            float fade=1-ramp(184,200,t);
            stack.pushPose();
            stack.translate(0,1.25-.41*burst,0);
            stack.mulPose(camera);
            sprite(out,stack.last(),overlay,0,0,16,.36f+burst*.60f,spark*fade);
            sprite(out,stack.last(),overlay,8,16,8,.16f+.16f*burst,spark*fade);
            stack.popPose();
        }
        for(int i=0;i<20;i++) {
            float burst=ramp(166+i%6*3,200,t);
            float f=(t*.013f+i*.61803f)%1f;
            float a=seed+i*2.4f+t*.042f;
            float r=.47f+(.46f-.33f*ascent)*(1-f)+burst*(.65f+.38f*Mth.sin(i*2));
            float y=.05f+(.22f+1.19f*ascent)*f+burst*(.3f+.13f*Mth.sin(i));
            float alpha=Mth.sin(f*Mth.PI)*ramp(0,38,t)*(1-ramp(195,200,t));
            stack.pushPose();
            stack.translate(Mth.cos(a)*r,y,Mth.sin(a)*r);
            stack.mulPose(camera);
            sprite(out,stack.last(),overlay,8,i%4==0?16:24,8,.063f+.04f*ascent+.025f*burst,alpha);
            stack.popPose();
        }
    }

    private static void sprite(VertexConsumer out,PoseStack.Pose pose,int overlay,int u,int v,int side,float size,float alpha) {
        int color=0xffffff|((int)(alpha*255)<<24);
        vertex(out,pose,overlay,-size,-size,0,u,v+side,color);
        vertex(out,pose,overlay,size,-size,0,u+side,v+side,color);
        vertex(out,pose,overlay,size,size,0,u+side,v,color);
        vertex(out,pose,overlay,-size,size,0,u,v,color);
    }

    private static void vertex(VertexConsumer out,PoseStack.Pose pose,int overlay,float x,float y,float z,
                               float u,float v,int color) {
        out.addVertex(pose,x,y,z).setColor(color).setUv(u/32,v/32).setOverlay(overlay)
                .setLight(LightTexture.FULL_BRIGHT).setNormal(pose,0,1,0);
    }
}
