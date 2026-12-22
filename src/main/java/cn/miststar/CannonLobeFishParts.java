package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import static cn.miststar.CannonLobeFishGeometry.*;

public final class CannonLobeFishParts {
    private CannonLobeFishParts(){}
    public static void draw(PoseStack stack,VertexConsumer into,Pose mesh,int age,int fired,int light,int overlay) {
        var pose=stack.last();
        for (var f:mesh.faces()) {
            // 长方体的收缩轴垂直于侧面，侧鳍与其余五枚肉瘤不随动
            boolean retract=fired!=0 && f.lobe()==fired;
            var tile=f.uv();
            float u=tile.u()+.01f,end=tile.u()+tile.w()-.01f;
            float left=f.flip()?end:u,right=f.flip()?u:end;
            float top=tile.v()+.01f,bottom=tile.v()+tile.h()-.01f;
            emit(pose,into,f.a(),f.normal(),left,top,light,overlay,retract,fired);
            emit(pose,into,f.b(),f.normal(),right,top,light,overlay,retract,fired);
            emit(pose,into,f.c(),f.normal(),right,bottom,light,overlay,retract,fired);
            emit(pose,into,f.d(),f.normal(),left,bottom,light,overlay,retract,fired);
        }
    }
    private static void emit(PoseStack.Pose pose,VertexConsumer out,V point,V normal,float u,float v,
                             int light,int overlay,boolean retract,int fired) {
        float x=retract?recoil(point.x(),fired):point.x();
        out.addVertex(pose,x*BLOCK_PER_UNIT,point.y()*BLOCK_PER_UNIT,point.z()*BLOCK_PER_UNIT)
                .setColor(255,255,255,255).setUv(u/ATLAS_W,v/ATLAS_H).setOverlay(overlay).setLight(light)
                .setNormal(pose,normal.x(),normal.y(),normal.z());
    }
}
