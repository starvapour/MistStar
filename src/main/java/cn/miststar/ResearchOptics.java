package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import org.joml.Matrix4f;

final class ResearchOptics {
    private static final ResourceLocation METAL=ResourceLocation.withDefaultNamespace("block/iron_block");
    private static final ResourceLocation WINDOW=ResourceLocation.withDefaultNamespace("block/light_blue_stained_glass");
    private static final Direction[] SIDES=Direction.values();

    private ResearchOptics() {}

    private static void plate(PoseStack pose,VertexConsumer out,TextureAtlasSprite metal,int light,int overlay,
                              int tint,float x,float y,float z,float w,float h,float d) {
        for (var side:SIDES)
            CompactDraw.face(pose.last(),out,metal,side,x,y,z,x+w,y+h,z+d,0,0,1,1,light,overlay,tint);
    }

    static void mount(PoseStack pose,MultiBufferSource buffers,int light,int overlay,boolean simple) {
        var metal=Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(METAL);
        var out=buffers.getBuffer(Sheets.solidBlockSheet());
        plate(pose,out,metal,light,overlay,0xff163247,.085f,.09f,.021f,.83f,.82f,.30f);
        if (!simple) for (float x:new float[]{.11f,.81f})
            plate(pose,out,metal,light,overlay,0xffa2bcca,x,.153f,.012f,.075f,.69f,.036f);
    }

    // 窗的上下压环接入低温夹套，立缝嵌在四根回磁轭内侧
    static void glass(PoseStack pose,MultiBufferSource buffers,int light,int overlay,boolean simple) {
        var atlas=Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        var metal=atlas.apply(METAL);
        var out=buffers.getBuffer(Sheets.solidBlockSheet());
        float radius=1.86f;
        float z=radius*(float)Math.cos(Math.PI/16);
        float w=radius*(float)Math.sin(Math.PI/16);
        for (int i=0;i<16;i++) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(i*22.5f+11.25f));
            for (int j=0;j<2;j++) {
                float y=j==0?2.08f:4.985f;
                plate(pose,out,metal,light,overlay,0xff315362,-w-.009f,y,z-.042f,2*w+.018f,.115f,.076f);
                if (!simple) plate(pose,out,metal,light,overlay,0xffa3c4cf,-w,y+.044f,z+.034f,2*w,.033f,.014f);
            }
            if ((i&1)==0) plate(pose,out,metal,light,overlay,0xff6f939f,-w-.015f,2.17f,z-.013f,.034f,2.84f,.039f);
            pose.popPose();
        }
        var glass=atlas.apply(WINDOW);
        out=buffers.getBuffer(RenderType.entityTranslucentCull(InventoryMenu.BLOCK_ATLAS));
        for (int i=0;i<16;i++) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(i*22.5f+11.25f));
            CompactDraw.face(pose.last(),out,glass,Direction.SOUTH,-w,2.18f,z,w,5f,z,0,0,1,1,light,overlay,0xc5d7f6ff);
            pose.popPose();
        }
    }

    // 观察缝与外侧指示带共用沿束管中心线的弧长，内外束团在弯段保持同步
    private record Point(float x,float z,float nx,float nz,float phase) {}
    private static final int STRAIGHT=60,ARC=16,COUNT=4*(STRAIGHT+ARC);
    private static final Point[] TRACK=track();

    private static Point[] track() {
        var points=new Point[COUNT+1];
        double quarter=15+2.5*Math.PI/2;
        for (int i=0;i<COUNT;i++) {
            int side=i/(STRAIGHT+ARC),k=i%(STRAIGHT+ARC);
            double angle=Math.max(0,k-STRAIGHT)*Math.PI/(2*ARC);
            float nx=(float)Math.sin(angle),nz=(float)Math.cos(angle);
            float x=Math.min(15,k*.25f)-7.5f+2.5f*nx,z=7.5f+2.5f*nz;
            for (int j=0;j<side;j++) {
                float old=x;
                x=z;
                z=-old;
                old=nx;
                nx=nz;
                nz=-old;
            }
            double s=(side*quarter+Math.min(15,k*.25)+2.5*angle-7.5)/(4*quarter);
            points[i]=new Point(x,z,nx,nz,(float)s);
        }
        points[COUNT]=points[0];
        return points;
    }

    static void beams(PoseStack pose,MultiBufferSource buffers,float progress,boolean simple,boolean animated) {
        float charge=Math.min(1,progress/ResearchCore.CHARGE_TICKS);
        float beam=Math.max(0,(progress-ResearchCore.CHARGE_TICKS)/ResearchCore.BEAM_TICKS);
        // 充能时沿诊断带扫描，注入后从对面两路加速，在最后一圈汇入前方的对撞室
        float turns=beam==0?charge*4.5f:.5f+beam*(2+2.5f*beam);
        if (!animated) turns=.18f;
        var out=buffers.getBuffer(RenderType.lightning());
        var matrix=pose.last().pose();
        for (int sign=-1;sign<=1;sign+=2) {
            int color=sign>0?0x28efff:0x939fff;
            float base=.34f+.23f*charge;
            float gain=beam>0?1:.76f+charge*.24f;
            float side=sign*(simple?1.32f:1.25f);
            float prev=intensity(TRACK[0],sign,turns,beam);
            for (int i=1;i<=COUNT;i++) {
                var a=TRACK[i-1];
                var b=TRACK[i];
                float next=intensity(b,sign,turns,beam);
                float u=prev*gain,v=next*gain;
                strip(out,matrix,a,b,sign*.415f,3.425f,.095f,0,color,base+u,base+v);
                strip(out,matrix,a,b,side,1.94f,0,.091f,color,base+u,base+v);
                if (u+v>.01f) {
                    strip(out,matrix,a,b,sign*.415f,3.435f,.052f,0,0xf5feff,u,v);
                    strip(out,matrix,a,b,side,1.94f,0,.054f,0xe1faff,u,v);
                    if (!simple) {
                        strip(out,matrix,a,b,sign*.415f,3.445f,.23f,0,color,u*.36f,v*.36f);
                        strip(out,matrix,a,b,side,1.94f,0,.19f,color,u*.37f,v*.37f);
                    }
                }
                prev=next;
            }
        }
    }

    private static float intensity(Point p,int sign,float turns,float beam) {
        float phase=(turns-sign*p.phase)*(beam>0?3:4);
        float d=phase-Math.round(phase);
        float f=Math.max(0,1-Math.abs(d)*(d<0?28:beam>0?3:4));
        return f*f;
    }

    private static void strip(VertexConsumer out,Matrix4f m,Point a,Point b,float offset,float y,float w,float h,
                              int color,float start,float end) {
        // 顶带朝上，内外侧带分别朝向中庭和机外，避免背面剔除吞掉光束。
        w=-w;
        if (offset<0) h=-h;
        int c=color|Math.min(255,(int)(255*start))<<24;
        int d=color|Math.min(255,(int)(255*end))<<24;
        out.addVertex(m,a.x+a.nx*(offset-w),y-h,a.z+a.nz*(offset-w)).setColor(c);
        out.addVertex(m,b.x+b.nx*(offset-w),y-h,b.z+b.nz*(offset-w)).setColor(d);
        out.addVertex(m,b.x+b.nx*(offset+w),y+h,b.z+b.nz*(offset+w)).setColor(d);
        out.addVertex(m,a.x+a.nx*(offset+w),y+h,a.z+a.nz*(offset+w)).setColor(c);
    }
}
