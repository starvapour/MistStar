package cn.miststar;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

// 正二十四胞体的顶点恰有两个非零分量，内积为一的顶点相邻
final class CohesionCrystal {
    private static final List<Vector4f> POINTS=new ArrayList<>(24);
    private static final List<Edge> EDGES=new ArrayList<>(96);
    private static final List<Face> FACES=new ArrayList<>(96);
    private record Edge(int a,int b) {}
    private record Face(int a,int b,int c) {}

    static {
        for (int i=0;i<4;i++) for (int j=0;j<i;j++)
            for (int s:new int[]{-1,1}) for (int t:new int[]{-1,1})
                POINTS.add(new Vector4f(0).setComponent(i,s).setComponent(j,t));
        for (int i=0;i<POINTS.size();i++) for (int j=0;j<i;j++) {
            if (POINTS.get(i).dot(POINTS.get(j))!=1) continue;
            EDGES.add(new Edge(i,j));
            for (int k=0;k<j;k++)
                if (POINTS.get(k).dot(POINTS.get(i))==1 && POINTS.get(k).dot(POINTS.get(j))==1)
                    FACES.add(new Face(i,j,k));
        }
    }

    private static void rotate(Vector4f[] p,int a,int b,double angle) {
        float c=(float)Math.cos(angle),s=(float)Math.sin(angle);
        for (var v:p) {
            float x=v.get(a),y=v.get(b);
            v.setComponent(a,c*x-s*y);
            v.setComponent(b,s*x+c*y);
        }
    }

    static void draw(Matrix4f plane,float time,boolean gui) {
        var p=new Vector4f[POINTS.size()];
        for (int i=0;i<p.length;i++) p[i]=new Vector4f(POINTS.get(i));
        // 在含第四维的三个平面内转动，使内外晶胞交替穿过中心
        rotate(p,1,2,.71+.31*Math.sin(time));
        rotate(p,0,1,.3+time);
        rotate(p,0,3,time+.54);
        rotate(p,1,3,2*time+.15);
        rotate(p,2,3,.64*Math.cos(2*time));
        rotate(p,1,2,-.38+.46*Math.sin(2*time));
        var points=new Vector3f[p.length];
        for (int i=0;i<p.length;i++) {
            var v=p[i];
            float scale=.485f/(1-v.w/2.48f),depth=v.z*scale;
            scale/=1-depth/5;
            points[i]=new Vector3f(v.x*scale,v.y*scale,depth);
        }

        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        var mesh=Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES,DefaultVertexFormat.POSITION_COLOR);
        var n=new Vector3f();
        var edge=new Vector3f();
        for (var f:FACES) {
            var a=points[f.a];
            var b=points[f.b];
            var c=points[f.c];
            n.set(c).sub(a).cross(edge.set(b).sub(a));
            float glint=(float)Math.pow(Math.abs(n.dot(.37f,-.65f,.66f))/(n.length()+.0001f),6);
            int alpha=(int)(39+48*glint+12*(a.z+b.z+c.z));
            int color=alpha<<24|((int)(6+63*glint)<<16)|((int)(52+122*glint)<<8)|231;
            vertex(mesh,plane,a.x,a.y,color);
            vertex(mesh,plane,b.x,b.y,color);
            vertex(mesh,plane,c.x,c.y,color);
        }
        BufferUploader.drawWithShader(mesh.buildOrThrow());
        mesh=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_COLOR);
        for (var e:EDGES) {
            var a=points[e.a];
            var b=points[e.b];
            float depth=(a.z+b.z)*.5f;
            float dx=b.x-a.x,dy=b.y-a.y;
            float w=(gui?.024f:.005f)*(1+depth)/(float)Math.sqrt(dx*dx+dy*dy+1.e-6f);
            dx*=w;
            dy*=w;
            int color=(int)(130+119*depth)<<24|0x72ceff;
            vertex(mesh,plane,a.x-dy,a.y+dx,color);
            vertex(mesh,plane,b.x-dy,b.y+dx,color);
            vertex(mesh,plane,b.x+dy,b.y-dx,color);
            vertex(mesh,plane,a.x+dy,a.y-dx,color);
        }
        for (var v:points) {
            float w=(gui?.055f:.019f)*(1+.7f*v.z);
            int color=0xe1cbfaff;
            vertex(mesh,plane,v.x-w,v.y,color);
            vertex(mesh,plane,v.x,v.y+w,color);
            vertex(mesh,plane,v.x+w,v.y,color);
            vertex(mesh,plane,v.x,v.y-w,color);
        }
        BufferUploader.drawWithShader(mesh.buildOrThrow());
    }

    private static void vertex(BufferBuilder b,Matrix4f m,float x,float y,int color) {
        b.addVertex(m,x,y,0).setColor(color);
    }
}
