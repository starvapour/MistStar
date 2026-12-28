package cn.miststar;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;

// 在机身坐标系中画出尖晶、蓝色外焰和渐隐的游离光粒。三角面保留深度测试，仅加色。
final class VeinEmission {
    private static final double TURN=2*Math.PI;
    private static final float UNIT=1f/32;
    private final PoseStack.Pose pose;
    private final VertexConsumer out;
    private final double phase;
    private final float brightness,detail;
    private int index;

    private VeinEmission(PoseStack stack,MultiBufferSource buffers,BlockPos pos,double ticks,
                         float power,float fade,boolean gui) {
        pose=stack.last();
        out=buffers.getBuffer(RenderType.dragonRays());
        phase=ticks/40+((pos.getX()*73+pos.getY()*37+pos.getZ()*109)&255)/256.;
        brightness=power*fade;
        detail=gui?0:Math.max(0,2*fade-1);
    }

    static double ticks(BlockEntity block,float partial) {
        var level=block.getLevel();
        return level==null?0:level.getGameTime()%2400L+(double)partial;
    }

    // 远处只保留晶尖。距离不参与位置、方向或动画时钟。
    private static float fade(PoseStack pose,float near,float far) {
        // 正交物品预览的平移是界面像素，不能当成世界距离。
        if (RenderSystem.getProjectionMatrix().m33()==1) return 1;
        var m=pose.last().pose();
        float d=m.m30()*m.m30()+m.m31()*m.m31()+m.m32()*m.m32();
        return Math.clamp((far*far-d)/(far*far-near*near),0f,1f);
    }

    // 原稿转为朝南后的固定发光嵌条。由不同机型的侧极、前端、顶盖和背部接点引出。
    static void machine(PoseStack pose,MultiBufferSource buffers,BlockPos pos,double ticks,String id,boolean active) {
        float fade=fade(pose,9,20);
        if (fade<=0) return;
        pose.pushPose();
        pose.scale(UNIT,UNIT,UNIT);
        var light=new VeinEmission(pose,buffers,pos,ticks,active?1:.82f,fade,false);
        switch (id) {
            case "vein_mill" -> light.pairs(3,12,13.5f,4,12,29,10.5f,27,25.5f,8,16,2);
            case "vein_kiln" -> light.pairs(1,14,18,16,21,32,10.5f,27,25.5f,8,11,2);
            case "vein_alloy" -> light.pairs(1,16,12,6,17,22,16,21,9.5f,1.5f,15.5f,10);
            case "vein_sifter" -> light.pairs(0,16,12,5,7.5f,27,16,28,25.5f,6.5f,15.5f,16);
            case "vein_press" -> light.pairs(5,16,17,6,4.5f,29,10,29,8,2.5f,16,9);
            case "vein_freezer" -> light.pairs(0,17,13,6,4.5f,29,10,29,7,7,17,10);
            case "vein_sawmill" -> light.pairs(2,3.5f,16,5,9,30,5,26,16,9.5f,30.5f,13);
            case "vein_squeezer" -> light.pairs(3,27,19,4,14,28,9.5f,31,18,9.5f,30.5f,13);
            case "vein_roller" -> light.pairs(2,3.5f,16,3,18,29,5.5f,23,27.5f,9.5f,30.5f,13);
            case "vein_wiremill" -> light.pairs(2,3.5f,16,4,5.5f,27,4,28,14,4.5f,27.5f,9);
            case "vein_melter" -> light.pairs(2,23,17,4,14,29,4,24,17.5f,9.5f,30.5f,13);
            case "vein_caster" -> light.pairs(2,3.5f,17,4.5f,15,27,9.5f,31,18.5f,9.5f,30.5f,13);
            case "vein_filler" -> light.pairs(3,3.5f,14,5.5f,14,27,5,29,16,5,28,14);
            case "vein_pump" -> {
                light.jet(2,14,26,-1,0,0);
                light.jet(28,14,26,1,0,0);
                light.jet(4,15,28,0,0,1);
                light.jet(22,15,28,0,0,1);
                light.ends(9.5f,31,18,9.5f,30.5f,13);
            }
            case "vein_rock_former" -> light.pairs(2,27.5f,18,3,13,29,9.5f,31,18.5f,9.5f,30.5f,13);
            case "vein_assembler" -> light.pairs(2,3.5f,16,3.5f,16,27,3.5f,28,18,3.5f,27.5f,13);
            case "vein_generator" -> light.pairs(.5f,15,16,3.5f,16,26,6,30,22,6,29,9);
            case "vein_cell" -> light.pairs(.5f,15,16,3.5f,15,29,.75f,17,18.5f,.75f,15,14);
        }
        pose.popPose();
    }

    private void pairs(float x,float y,float z,float fx,float fy,float fz,float tx,float ty,float tz,
                       float bx,float by,float bz) {
        jet(x,y,z,-1,0,0);
        jet(32-x,y,z,1,0,0);
        jet(fx,fy,fz,0,0,1);
        if (fx!=16) jet(32-fx,fy,fz,0,0,1);
        ends(tx,ty,tz,bx,by,bz);
    }

    private void ends(float tx,float ty,float tz,float bx,float by,float bz) {
        jet(tx,ty,tz,0,1,0);
        if (tx!=16) jet(32-tx,ty,tz,0,1,0);
        jet(bx,by,bz,0,0,-1);
        if (bx!=16) jet(32-bx,by,bz,0,0,-1);
    }

    // 罐体传入的是底面中心，已按半纹素缩放。避开前方量管、罐口和上下的模式标记。
    static void tank(PoseStack pose,MultiBufferSource buffers,BlockPos pos,double ticks,boolean gas,boolean gui) {
        float fade=gui?1:fade(pose,9,20);
        if (fade<=0) return;
        var light=new VeinEmission(pose,buffers,pos,ticks,gui?.7f:.9f,fade,gui);
        for (int sign=-1;sign<=1;sign+=2) {
            if (gas) {
                light.jet(sign*12,2.5f,0,sign,0,0);
                light.jet(0,2.5f,sign*12,0,0,sign);
                light.jet(sign*2,30.5f,0,sign,0,0);
            } else {
                light.jet(sign*10,3.5f,-5,sign,0,0);
                light.jet(sign*6.5f,3.5f,12,0,0,1);
                light.jet(sign*3,28.5f,1,sign,0,0);
                light.jet(sign*6,3.5f,-10,0,0,-1);
            }
        }
    }

    static void factory(Factories.Anchor anchor,PoseStack pose,MultiBufferSource buffers,float partial,
                        Factories.Plan plan,boolean active) {
        float fade=fade(pose,12,26);
        if (fade<=0) return;
        var state=anchor.getBlockState();
        pose.pushPose();
        pose.translate(.5,0,.5);
        pose.mulPose(Axis.YP.rotationDegrees(-state.getValue(Machines.FACING).toYRot()));
        pose.scale(UNIT,UNIT,UNIT);
        var light=new VeinEmission(pose,buffers,anchor.getBlockPos(),ticks(anchor,partial),active?1:.8f,fade,false);
        if (((Factories.Head)state.getBlock()).part.equals("fusion")) {
            light.jet(-4,31,7,0,1,0);
            light.jet(4,31,-7,0,1,0);
            light.jet(-11,18,14,0,0,1);
            light.jet(11,18,-14,0,0,-1);
        } else {
            light.jet(-9,29,6,0,1,0);
            light.jet(9,29,-6,0,1,0);
            light.jet(-13.5f,15,13,0,0,1);
            light.jet(13.5f,15,-13,0,0,-1);
        }
        if (plan!=null) for (var cell:plan.members()) if (cell.part().equals("prism")) {
            float x=32*(cell.x()-1),y=32*cell.y(),z=-32*cell.z();
            light.jet(x,y+32,z,0,1,0);
            light.jet(x,y+13,z+15,0,0,1);
            light.jet(x,y+13,z-15,0,0,-1);
        }
        pose.popPose();
    }

    static void pipe(ConduitEntity pipe,PoseStack pose,MultiBufferSource buffers,float partial) {
        float fade=fade(pose,5,12);
        if (fade<=0) return;
        pose.pushPose();
        pose.translate(.5,.5,.5);
        pose.scale(UNIT,UNIT,UNIT);
        var light=new VeinEmission(pose,buffers,pipe.getBlockPos(),ticks(pipe,partial),.64f,fade,false);
        // 导管的支路从面心延伸，光粒从不同介质的方环外角出发。
        switch (pipe.pipe().kind) {
            case ITEM -> light.jet(-5.5f,9,8.5f,0,1,0);
            case LIQUID -> light.jet(8.5f,5.5f,9,0,0,1);
            case GAS -> light.jet(8.5f,9,-5.5f,0,1,0);
            case ENERGY -> light.jet(9,8.5f,5.5f,1,0,0);
        }
        pose.popPose();
    }

    private void jet(float x,float y,float z,int dx,int dy,int dz) {
        double t=phase+index++*.381966;
        float pulse=brightness*(.91f+.09f*(float)Math.sin(TURN*t));
        x+=dx*.24f;
        y+=dy*.24f;
        z+=dz*.24f;
        crystal(x,y,z,1.65f,2.15f,0x185dff,(int)(78*pulse));
        crystal(x,y,z,.66f,1.25f,0xa6ecff,(int)(208*pulse));
        if (detail<=0) return;
        // 贴着电极的淡蓝晕光，沿出射方向拧成两道逐渐散开的余辉。
        // 两束光使用机壳的切线和法线，观察者移动时不会翻面。
        crystal(x,y,z,2.8f,3.15f,0x144bff,(int)(48*pulse*detail));
        float wave=(float)Math.sin(TURN*t);
        float length=5.7f+wave*.8f;
        float ex=x+dx*length,ey=y+dy*length+(dy==0?2.75f:0),ez=z+dz*length;
        for (int side=-1;side<=1;side+=2) {
            float curl=side*(1.2f+.48f*wave);
            float sx=x+dx*length*.38f+(dz+dy)*curl;
            float sy=y+dy*length*.38f+(dy==0?.92f+.44f*side:0);
            float sz=z+dz*length*.38f+(dx-dy)*curl;
            int edge=0x1b64ff,center=((int)(128*pulse*detail)<<24)|0x59caff;
            int root=((int)(170*pulse*detail)<<24)|0xbbf8ff;
            float ax=dz+dy,ay=1-dy,az=dx-dy;
            out.addVertex(pose,x,y,z).setColor(root);
            out.addVertex(pose,sx,sy,sz).setColor(center);
            out.addVertex(pose,sx+ax*side,sy+ay*side,sz-az*side).setColor(edge);
            out.addVertex(pose,ex+(sz-z)*.12f,ey,ez-(sx-x)*.12f).setColor(edge);
            out.addVertex(pose,sx+ax*side,sy+ay*side,sz-az*side).setColor(edge);
            out.addVertex(pose,sx,sy,sz).setColor(center);
        }
        for (int i=0;i<2;i++) {
            double age=t+i*.5;
            float u=(float)(age-Math.floor(age));
            float envelope=4*u*(1-u);
            float alpha=detail*brightness*envelope;
            float reach=6.5f*u;
            float twist=(float)Math.sin(TURN*(u+.25*i)+index)*1.22f*u;
            float sx=x+dx*reach+(dz+dy)*twist;
            float sy=y+dy*reach+(dy==0?u*u*5:0);
            float sz=z+dz*reach+(dx-dy)*twist;
            float w=.38f+.29f*envelope;
            crystal(sx,sy,sz,w,w*1.58f,i==0?0x78dfff:0xccf8ff,(int)(227*alpha));
        }
    }

    // 每粒八个绕序朝外的三角面，全角度都能看见，顶尖柔和收光，不写深度。
    private void crystal(float x,float y,float z,float r,float h,int rgb,int alpha) {
        if (alpha<=0) return;
        int color=alpha<<24|rgb,tip=0x155cff;
        float a=r,b=0;
        for (int i=0;i<4;i++) {
            out.addVertex(pose,x,y+h,z).setColor(tip);
            out.addVertex(pose,x-b,y,z+a).setColor(color);
            out.addVertex(pose,x+a,y,z+b).setColor(color);
            out.addVertex(pose,x,y-h,z).setColor(tip);
            out.addVertex(pose,x+a,y,z+b).setColor(color);
            out.addVertex(pose,x-b,y,z+a).setColor(color);
            float next=-b;
            b=a;
            a=next;
        }
    }
}
