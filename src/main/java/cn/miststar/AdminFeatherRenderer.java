package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;
import org.joml.Vector3f;

// 全视者之羽（超动子自旋 1/2 羽毛）3D 明亮天蓝细密柔羽渲染器
@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
final class AdminFeatherRenderer extends BlockEntityWithoutLevelRenderer {
    private static final ModelResourceLocation GUI_MODEL=new ModelResourceLocation(
            ResourceLocation.fromNamespaceAndPath("miststar","item/admin_feather_gui"),"standalone");
    private static final ResourceLocation VANE_TEX=Cocoon.id("textures/entity/admin_feather_vane.png");
    private static final float TWO_PI=Mth.TWO_PI;
    private static final float FOUR_PI=Mth.TWO_PI*2f;

    // 澄澈明亮的超动子天蓝-冰青-纯白色阶（自发光透明渲染，任意视角皆清亮不发灰）
    private static final int[] RAMP={
            0x1874e8,0x289aff,0x48c2ff,0x7ce0ff,0xb8f2ff,0xe4fbff,0xf4feff,0xffffff
    };

    @SubscribeEvent public static void registerModels(ModelEvent.RegisterAdditional event) {
        event.register(GUI_MODEL);
    }

    AdminFeatherRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(),Minecraft.getInstance().getEntityModels());
    }

    @Override public void renderByItem(ItemStack stack,ItemDisplayContext ctx,PoseStack pose,
                                       MultiBufferSource buffers,int light,int overlay) {
        if (ctx==ItemDisplayContext.GUI) {
            var mc=Minecraft.getInstance();
            var model=mc.getModelManager().getModel(GUI_MODEL);
            var out=buffers.getBuffer(Sheets.translucentItemSheet());
            mc.getItemRenderer().renderModelLists(model,stack,LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY,pose,out);
            return;
        }
        render3D(ctx,pose,buffers,overlay);
    }

    static void render3D(ItemDisplayContext ctx,PoseStack pose,MultiBufferSource buffers,int overlay) {
        // 连续 720°（4π）自旋 1/2 相位：360° 时弯向、宽窄与天蓝辉光极性完全反转，720° 复原
        float secs=(Util.getMillis()%120000L)*.001f;
        float theta=(secs*TWO_PI/6.0f)%FOUR_PI;
        float half=theta*.5f;
        float parity=Mth.cos(half);
        float quad=Mth.sin(half);

        pose.pushPose();
        pose.translate(.5,.5,.5);
        pose.mulPose(Axis.ZP.rotationDegrees(ctx==ItemDisplayContext.GROUND?-32f:-42f));
        pose.mulPose(Axis.YP.rotation(theta));

        var frame=pose.last();
        // 使用无方向暗化的自发光半透着色器，保持纯粹清澈的天蓝色泽与柔羽半透边缘
        var out=buffers.getBuffer(RenderType.entityTranslucentEmissive(VANE_TEX,false));
        drawShaft(out,frame,parity,overlay);
        drawVanes(out,frame,parity,quad,overlay);
        drawDownPlumules(out,frame,parity,overlay);
        pose.popPose();
    }

    private static Vector3f shaftPt(float s,float parity) {
        float y=(s-.47f)*.94f;
        float z=-.078f*Mth.sin(s*Mth.PI)+.028f*s*s;
        float x=.034f*Mth.sin((s-.10f)*Mth.PI*1.12f)*parity;
        return new Vector3f(x,y,z);
    }

    private static float envelope(float t,int side,float parity) {
        if (t<=0f || t>=1f) return 0f;
        float env=(float)(Math.pow(Math.sin(Math.pow(t,.70)*Math.PI),.88)*(1.0-.22*Math.pow(t,2.4)))*.138f;
        return env*(1f+.30f*side*parity);
    }

    private static void drawShaft(VertexConsumer out,PoseStack.Pose frame,float parity,int overlay) {
        int segs=18,sides=6;
        for (int i=0;i<segs;i++) {
            float s0=i/(float)segs*.96f,s1=(i+1)/(float)segs*.96f;
            var p0=shaftPt(s0,parity);
            var p1=shaftPt(s1,parity);
            float r0=.0092f*(1f-.68f*Math.max(0f,s0-.14f));
            float r1=.0092f*(1f-.68f*Math.max(0f,s1-.14f));
            int c0=rampColor(.72f+.28f*Math.min(1f,s0/.80f),255);
            int c1=rampColor(.72f+.28f*Math.min(1f,s1/.80f),255);
            for (int k=0;k<sides;k++) {
                float a0=k*TWO_PI/sides,a1=(k+1)*TWO_PI/sides;
                float cx0=Mth.cos(a0),cz0=Mth.sin(a0),cx1=Mth.cos(a1),cz1=Mth.sin(a1);
                putV(out,frame,p0.x+cx0*r0,p0.y,p0.z+cz0*r0,.04f,.45f,c0,overlay);
                putV(out,frame,p0.x+cx1*r0,p0.y,p0.z+cz1*r0,.08f,.45f,c0,overlay);
                putV(out,frame,p1.x+cx1*r1,p1.y,p1.z+cz1*r1,.08f,.42f,c1,overlay);
                putV(out,frame,p1.x+cx0*r1,p1.y,p1.z+cz0*r1,.04f,.42f,c1,overlay);
            }
        }
    }

    // 羽片只沿长度方向拼接相邻两行，保持原来的正反面顺序与 720° 连续姿势。
    private static final class Vanes {
        private static final int ROWS=24,COLS=4,PITCH=COLS+1;
        private static final float[] WIDTH=new float[ROWS+1];
        private static final float[] UP=new float[PITCH],CUP=new float[PITCH],TWIST=new float[PITCH];
        static {
            for (int i=0;i<=ROWS;i++) WIDTH[i]=envelope(i/(float)ROWS,1,0);
            for (int i=0;i<=COLS;i++) {
                float f=i/(float)COLS;
                UP[i]=(float)Math.pow(f,.92);
                CUP[i]=(float)Math.pow(f,1.35);
                TWIST[i]=(float)Math.pow(f,1.2);
            }
        }

        private final float[] x=new float[2*PITCH],y=new float[2*PITCH],z=new float[2*PITCH];
        private final int[] color=new int[2*PITCH];
        private final VertexConsumer out;
        private final PoseStack.Pose pose;
        private final int overlay;
        private final boolean direct;
        private final Vector3f position=new Vector3f(),normal=new Vector3f();

        Vanes(VertexConsumer out,PoseStack.Pose pose,int overlay) {
            this.out=out;
            this.pose=pose;
            this.overlay=overlay;
            direct=ItemFaceBatch.supported(out);
            if (direct) pose.transformNormal(0,1,0,normal);
        }

        private void emit(int i,float u,float v) {
            if (!direct) {
                putV(out,pose,x[i],y[i],z[i],u,v,color[i],overlay);
                return;
            }
            pose.pose().transformPosition(x[i],y[i],z[i],position);
            out.addVertex(position.x,position.y,position.z,color[i],u,v,overlay,LightTexture.FULL_BRIGHT,
                    normal.x,normal.y,normal.z);
        }

        void draw(float parity,float quad) {
            for (int side=-1;side<=1;side+=2) {
                for (int it=0;it<=ROWS;it++) {
                    int row=(it&1)*PITCH;
                    float t=it/(float)ROWS;
                    var ax=shaftPt(.16f+t*.81f,parity);
                    float wMax=WIDTH[it]*(1f+.30f*side*parity);
                    float lit=.5f+.5f*(side*parity*Mth.cos(t*1.85f-.35f)+.42f*quad*Mth.sin(t*2.8f));
                    float cup=.042f*Mth.sqrt(Math.max(0f,wMax));
                    float twist=.018f*side*quad*Mth.sin(t*Mth.PI);
                    int alpha=(int)(248*(.90f+.10f*lit));
                    for (int iu=0;iu<=COLS;iu++) {
                        float f=iu/(float)COLS,w=wMax*f;
                        x[row+iu]=ax.x+side*w;
                        y[row+iu]=ax.y+w*(.74f+.32f*t)*UP[iu];
                        z[row+iu]=ax.z+(cup*CUP[iu]+twist*TWIST[iu]);
                        float val=Mth.clamp(.12f+.58f*lit+(1f-f)*(1f-f)*.26f+t*t*.16f,0f,1f);
                        color[row+iu]=rampColor(val,alpha);
                    }
                    if (it==0) continue;
                    float v0=1f-(it-1)/(float)ROWS,v1=1f-t;
                    for (int iu=0;iu<COLS;iu++) {
                        int a=PITCH-row+iu,b=row+iu;
                        float u0=iu/(float)COLS,u1=(iu+1)/(float)COLS;
                        emit(a,u0,v0);
                        emit(b,u0,v1);
                        emit(b+1,u1,v1);
                        emit(a+1,u1,v0);
                        emit(a+1,u1,v0);
                        emit(b+1,u1,v1);
                        emit(b,u0,v1);
                        emit(a,u0,v0);
                    }
                }
            }
        }
    }

    private static void drawVanes(VertexConsumer out,PoseStack.Pose frame,float parity,float quad,int overlay) {
        new Vanes(out,frame,overlay).draw(parity,quad);
    }

    private static void drawDownPlumules(VertexConsumer out,PoseStack.Pose frame,float parity,int overlay) {
        var base0=shaftPt(.12f,parity);
        var base1=shaftPt(.29f,parity);
        for (int side=-1;side<=1;side+=2) {
            float lit=.5f+.5f*side*parity;
            int col=rampColor(.45f+.42f*lit,(int)(165+75*lit));
            float w=.082f+.022f*side*parity;
            for (int tilt=-1;tilt<=1;tilt+=2) {
                float dz=.048f*tilt;
                float x0=base0.x,y0=base0.y,z0=base0.z;
                float x1=base1.x,y1=base1.y,z1=base1.z;
                float xe0=x0+side*w*.75f,ye0=y0+.042f,ze0=z0+dz;
                float xe1=x1+side*w,ye1=y1+.068f,ze1=z1+dz*1.15f;
                putV(out,frame,x0,y0,z0,0f,.98f,col,overlay);
                putV(out,frame,x1,y1,z1,0f,.78f,col,overlay);
                putV(out,frame,xe1,ye1,ze1,.95f,.78f,col,overlay);
                putV(out,frame,xe0,ye0,ze0,.95f,.98f,col,overlay);

                putV(out,frame,xe0,ye0,ze0,.95f,.98f,col,overlay);
                putV(out,frame,xe1,ye1,ze1,.95f,.78f,col,overlay);
                putV(out,frame,x1,y1,z1,0f,.78f,col,overlay);
                putV(out,frame,x0,y0,z0,0f,.98f,col,overlay);
            }
        }
    }

    private static int rampColor(float v,int alpha) {
        float scaled=Mth.clamp(v,0f,1f)*(RAMP.length-1);
        int i0=Math.min(RAMP.length-2,(int)scaled);
        float f=scaled-i0;
        int a=RAMP[i0],b=RAMP[i0+1];
        int r=(int)Mth.lerp(f,(a>>16)&255,(b>>16)&255);
        int g=(int)Mth.lerp(f,(a>>8)&255,(b>>8)&255);
        int bl=(int)Mth.lerp(f,a&255,b&255);
        return ((alpha&255)<<24)|(r<<16)|(g<<8)|bl;
    }

    private static void putV(VertexConsumer out,PoseStack.Pose frame,float x,float y,float z,
                             float u,float v,int argb,int overlay) {
        out.addVertex(frame,x,y,z)
                .setColor((argb>>16)&255,(argb>>8)&255,argb&255,(argb>>>24)&255)
                .setUv(u,v).setOverlay(overlay).setLight(LightTexture.FULL_BRIGHT).setNormal(frame,0,1,0);
    }
}
