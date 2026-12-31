package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.model.pipeline.VertexConsumerWrapper;
import org.joml.Matrix4f;
import org.joml.Vector3f;

// 装配图只在指针进入预览时检查实际提交的四边面，沿用原来的批次、旋转和剪裁
final class PlanPick implements MultiBufferSource {
    private final float[] x=new float[4],y=new float[4],z=new float[4];
    private final Matrix4f inverse=new Matrix4f();
    private final Vector3f point=new Vector3f();
    private MultiBufferSource source;
    private VertexConsumer last,consumer;
    private int vertex;
    private float mx,my,depth;
    private ItemStack owner,hit;

    MultiBufferSource begin(MultiBufferSource source,int left,int top,int right,int mouseX,int mouseY,boolean dragging) {
        hit=owner=null;
        depth=Float.NEGATIVE_INFINITY;
        vertex=0;
        if (dragging || mouseX<8 || mouseX>=right || mouseY<54 || mouseY>=176) return source;
        this.source=source;
        mx=left+mouseX+.5f;
        my=top+mouseY+.5f;
        return this;
    }

    void piece(ItemStack stack) { owner=stack; }
    ItemStack piece() { return hit; }

    // 整机外壳跨格合并，命中点沿视线稍向内偏移后还原到该张图的方块坐标
    Vector3f finish(PoseStack pose) {
        source=null;
        last=consumer=null;
        if (depth==Float.NEGATIVE_INFINITY) return null;
        return inverse.set(pose.last().pose()).invertAffine().transformPosition(mx,my,depth-.01f,point);
    }

    static float distance(Vector3f point,int x,int y,int z) {
        float dx=Math.max(0,Math.abs(point.x-x-.5f)-.5f);
        float dy=Math.max(0,Math.abs(point.y-y-.5f)-.5f);
        float dz=Math.max(0,Math.abs(point.z+z-.5f)-.5f);
        return dx*dx+dy*dy+dz*dz;
    }

    @Override public VertexConsumer getBuffer(RenderType type) {
        var out=source.getBuffer(type);
        if (out!=last) {
            last=out;
            var watch=new Watch(out);
            consumer=ItemFaceBatch.supported(out)?new ItemFaceBatch(watch):watch;
        }
        return consumer;
    }

    private final class Watch extends VertexConsumerWrapper {
        Watch(VertexConsumer out) { super(out); }

        @Override public VertexConsumer addVertex(float x,float y,float z) {
            accept(x,y,z);
            return super.addVertex(x,y,z);
        }

        @Override public void addVertex(float x,float y,float z,int color,float u,float v,int overlay,int light,
                                        float nx,float ny,float nz) {
            accept(x,y,z);
            parent.addVertex(x,y,z,color,u,v,overlay,light,nx,ny,nz);
        }
    }

    private void accept(float a,float b,float c) {
        x[vertex]=a-mx;
        y[vertex]=b-my;
        z[vertex]=c;
        if (++vertex!=4) return;
        vertex=0;
        if (outside(x) || outside(y)) return;
        triangle(1,2);
        triangle(2,3);
    }

    private static boolean outside(float[] p) {
        return p[0]<0 && p[1]<0 && p[2]<0 && p[3]<0 || p[0]>0 && p[1]>0 && p[2]>0 && p[3]>0;
    }

    // 正交投影的深度可用三角形面积权重插值，屏幕中 Z 最大的面离玩家最近
    private void triangle(int i,int j) {
        float a=x[i]*y[j]-x[j]*y[i],b=x[j]*y[0]-x[0]*y[j],c=x[0]*y[i]-x[i]*y[0];
        if ((a<0 || b<0 || c<0) && (a>0 || b>0 || c>0) || a+b+c==0) return;
        float d=(a*z[0]+b*z[i]+c*z[j])/(a+b+c);
        if (d>=depth) {
            depth=d;
            hit=owner;
        }
    }
}
