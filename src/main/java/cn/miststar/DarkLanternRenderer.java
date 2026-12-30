package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class DarkLanternRenderer extends EntityRenderer<DarkLantern> {
    private static final ResourceLocation SKIN=Cocoon.id("textures/entity/dark_lantern.png");
    private static final int CORE=2614, FACES=CORE+600+864;
    private final Body body;

    DarkLanternRenderer(EntityRendererProvider.Context context) {
        super(context);
        try { body=new Body(); }
        catch (IOException e) { throw new UncheckedIOException("Cannot read dark lantern mesh",e); }
    }
    @Override public ResourceLocation getTextureLocation(DarkLantern mob) { return SKIN; }

    @Override public void render(DarkLantern mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        float breath=mob.breath(partial),flash=mob.flash(partial);
        body.animate(mob.age(partial));
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partial,mob.yBodyRotO,mob.yBodyRot)));
        pose.scale(mob.getScale(),mob.getScale(),mob.getScale());
        pose.translate(0,.40625,0);
        int glow=7+Math.round(4*breath+4*flash);
        int packed=(light&~240)|Math.max(light&240,glow<<4);
        body.draw(pose.last(),buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),0,CORE,
                255,255,255,255,packed,LivingEntityRenderer.getOverlayCoords(mob,0));
        // 第883章的电致显色只作用在呼出的气体上
        body.draw(pose.last(),buffers.getBuffer(RenderType.entityTranslucentEmissive(SKIN,false)),CORE,FACES,
                218+Math.round(37*flash),226+Math.round(29*flash),255,155+Math.round(48*breath+52*flash),
                LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY);
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }

    private static final class Body {
        private final short[][] frames=new short[16][FACES*12];
        private final float[] uv=new float[FACES*8],points=new float[FACES*12],normals=new float[CORE*3];
        private final float[] side=new float[CORE];
        private float previous=Float.NaN;
        private final float duration;

        // 手办首帧依次为胶核、内雾和外雾，余下的底座与支杆不参与实体绘制
        Body() throws IOException { this(FigurineMotion.open("dark_lantern.bin")); }

        Body(DataInputStream in) throws IOException {
            try (in) {
                int count=in.readInt();
                if (count<FACES) throw new IOException("Missing dark lantern faces");
                int header=in.readInt();
                int moving=FigurineMotion.check(count,header,true);
                var clock=new FigurineRenderer.Clock(in,moving>0);
                duration=moving==0?1:clock.seconds*20;
                var base=new float[count*12];
                for (int v=0;v<count*4;v++) {
                    for (int c=0;c<3;c++) {
                        short coord=in.readShort();
                        base[v*3+c]=coord/65536f;
                        if (v<FACES*4) frames[0][v*3+c]=coord;
                    }
                    // 原手办图集右半仅供底座使用
                    if (v<FACES*4) {
                        uv[2*v]=2f*in.readUnsignedShort()/65535f;
                        uv[2*v+1]=in.readUnsignedShort()/65535f;
                    } else in.skipNBytes(4);
                }
                for (int i=1;i<16;i++) System.arraycopy(frames[0],0,frames[i],0,FACES*12);
                FigurineMotion.read(in,header,base,true).copyTo(frames);
                if (in.read()!=-1) throw new IOException("Unexpected dark lantern motion data");
            }
            // 原手办是双面网格，按全周期的平均朝向统一受光面，避免褶沟翻转时忽明忽暗
            for (int i=0;i<CORE;i++) {
                int p=i*12;
                double facing=0;
                for (short[] a:frames) {
                    double x=a[p+3]-a[p],y=a[p+4]-a[p+1],z=a[p+5]-a[p+2];
                    double u=a[p+6]-a[p],v=a[p+7]-a[p+1],w=a[p+8]-a[p+2];
                    facing+=(y*w-z*v)*(a[p]-1468)+(z*u-x*w)*(a[p+1]-10200)+(x*v-y*u)*(a[p+2]-368);
                }
                side[i]=facing<0?-1:1;
            }
        }

        // 32 个原始体素折一格，去掉手办安装时为偏移的风雾预留的偏心量
        void animate(float age) {
            float frame=age%duration*16/duration;
            if (previous==frame) return;
            previous=frame;
            int base=Mth.floor(frame);
            float mix=frame-base;
            short[] a=frames[base&15],b=frames[(base+1)&15];
            for (int p=0;p<points.length;p+=3) {
                points[p]=(Mth.lerp(mix,a[p],b[p])-1468)/10088f;
                points[p+1]=(Mth.lerp(mix,a[p+1],b[p+1])-10200)/10088f;
                points[p+2]=(Mth.lerp(mix,a[p+2],b[p+2])-368)/10088f;
            }
            for (int i=0;i<CORE;i++) {
                int p=i*12;
                float x=points[p+3]-points[p],y=points[p+4]-points[p+1],z=points[p+5]-points[p+2];
                float u=points[p+6]-points[p],v=points[p+7]-points[p+1],w=points[p+8]-points[p+2];
                float nx=y*w-z*v,ny=z*u-x*w,nz=x*v-y*u;
                float lengthSqr=nx*nx+ny*ny+nz*nz;
                if (lengthSqr==0) {
                    normals[3*i]=normals[3*i+2]=0;
                    normals[3*i+1]=1;
                    continue;
                }
                float inv=side[i]*Mth.invSqrt(lengthSqr);
                normals[3*i]=nx*inv;
                normals[3*i+1]=ny*inv;
                normals[3*i+2]=nz*inv;
            }
        }

        void draw(PoseStack.Pose pose,VertexConsumer out,int from,int to,int r,int g,int b,int alpha,int light,int overlay) {
            for (int f=from;f<to;f++) {
                float x=0,y=1,z=0;
                if (f<CORE) { x=normals[f*3]; y=normals[f*3+1]; z=normals[f*3+2]; }
                for (int v=f*4;v<f*4+4;v++)
                    out.addVertex(pose,points[v*3],points[v*3+1],points[v*3+2]).setColor(r,g,b,alpha)
                            .setUv(uv[v*2],uv[v*2+1]).setOverlay(overlay).setLight(light).setNormal(pose,x,y,z);
            }
        }
    }
}
