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

    private static void drawVanes(VertexConsumer out,PoseStack.Pose frame,float parity,float quad,int overlay) {
        int nt=24,nu=4;
        var gx=new float[nt+1][nu+1];
        var gy=new float[nt+1][nu+1];
        var gz=new float[nt+1][nu+1];
        var gc=new int[nt+1][nu+1];

        for (int side=-1;side<=1;side+=2) {
            for (int it=0;it<=nt;it++) {
                float t=it/(float)nt;
                float sBase=.16f+t*.81f;
                var ax=shaftPt(sBase,parity);
                float wMax=envelope(t,side,parity);
                float lit=.5f+.5f*(side*parity*Mth.cos(t*1.85f-.35f)+.42f*quad*Mth.sin(t*2.8f));
                for (int iu=0;iu<=nu;iu++) {
                    float f=iu/(float)nu;
                    float w=wMax*f;
                    float upSweep=w*(.74f+.32f*t)*(float)Math.pow(f,.92);
                    float cup=.042f*Mth.sqrt(Math.max(0f,wMax))*(float)Math.pow(f,1.35)
                            +.018f*side*quad*Mth.sin(t*Mth.PI)*(float)Math.pow(f,1.2);
                    gx[it][iu]=ax.x+side*w;
                    gy[it][iu]=ax.y+upSweep;
                    gz[it][iu]=ax.z+cup;
                    float val=Mth.clamp(.12f+.58f*lit+(1f-f)*(1f-f)*.26f+t*t*.16f,0f,1f);
                    int alpha=(int)(248*(.90f+.10f*lit));
                    gc[it][iu]=rampColor(val,alpha);
                }
            }
            for (int it=0;it<nt;it++) {
                float v0=1f-it/(float)nt,v1=1f-(it+1)/(float)nt;
                for (int iu=0;iu<nu;iu++) {
                    float u0=iu/(float)nu,u1=(iu+1)/(float)nu;
                    putV(out,frame,gx[it][iu],gy[it][iu],gz[it][iu],u0,v0,gc[it][iu],overlay);
                    putV(out,frame,gx[it+1][iu],gy[it+1][iu],gz[it+1][iu],u0,v1,gc[it+1][iu],overlay);
                    putV(out,frame,gx[it+1][iu+1],gy[it+1][iu+1],gz[it+1][iu+1],u1,v1,gc[it+1][iu+1],overlay);
                    putV(out,frame,gx[it][iu+1],gy[it][iu+1],gz[it][iu+1],u1,v0,gc[it][iu+1],overlay);

                    putV(out,frame,gx[it][iu+1],gy[it][iu+1],gz[it][iu+1],u1,v0,gc[it][iu+1],overlay);
                    putV(out,frame,gx[it+1][iu+1],gy[it+1][iu+1],gz[it+1][iu+1],u1,v1,gc[it+1][iu+1],overlay);
                    putV(out,frame,gx[it+1][iu],gy[it+1][iu],gz[it+1][iu],u0,v1,gc[it+1][iu],overlay);
                    putV(out,frame,gx[it][iu],gy[it][iu],gz[it][iu],u0,v0,gc[it][iu],overlay);
                }
            }
        }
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
