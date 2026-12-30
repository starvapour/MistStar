package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Vector3f;

// 一个绘制批次共用一对临时向量。原版实体缓冲逐面变换法线，其他消费者仍接收局部坐标和姿态
final class EntityFaces {
    private final PoseStack.Pose pose;
    private final VertexConsumer out;
    private final int light,overlay,color;
    private final boolean direct,whiteChannels;
    private final Vector3f position=new Vector3f(),normal=new Vector3f();

    EntityFaces(PoseStack.Pose pose,VertexConsumer out,int light,int overlay,int color) {
        this(pose,out,light,overlay,color,false);
    }

    static EntityFaces white(PoseStack.Pose pose,VertexConsumer out,int light,int overlay) {
        return new EntityFaces(pose,out,light,overlay,-1,true);
    }

    private EntityFaces(PoseStack.Pose pose,VertexConsumer out,int light,int overlay,int color,boolean whiteChannels) {
        this.pose=pose;
        this.out=out;
        this.light=light;
        this.overlay=overlay;
        this.color=color;
        this.whiteChannels=whiteChannels;
        direct=ItemFaceBatch.supported(out);
    }

    void normal(float x,float y,float z) {
        if (direct) pose.transformNormal(x,y,z,normal);
        else normal.set(x,y,z);
    }

    void vertex(float x,float y,float z,float u,float v) {
        if (direct) {
            pose.pose().transformPosition(x,y,z,position);
            out.addVertex(position.x,position.y,position.z,color,u,v,overlay,light,normal.x,normal.y,normal.z);
        } else {
            var vertex=out.addVertex(pose,x,y,z);
            var tinted=whiteChannels?vertex.setColor(255,255,255,255):vertex.setColor(color);
            tinted.setUv(u,v).setOverlay(overlay).setLight(light).setNormal(pose,normal.x,normal.y,normal.z);
        }
    }
}
