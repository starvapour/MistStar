package cn.miststar;

import java.util.ArrayList;
import java.util.List;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Hinged marine models, in local pixel coordinates. The same corners feed measurement and rendering. */
final class PelagicBoxes {
    record Vertex(Vector3f p,float u,float v) {}
    record Face(Vertex a,Vertex b,Vertex c,Vertex d,int surface) {}

    final List<Face> faces=new ArrayList<>();
    private final float pixel;

    PelagicBoxes(int atlas) {
        pixel=1f/atlas;
    }

    static Matrix4f joint(Matrix4f parent,float x,float y,float z,float pitch,float yaw,float roll) {
        return new Matrix4f(parent).translate(x,y,z).rotateXYZ(pitch,yaw,roll).translate(-x,-y,-z);
    }

    void quad(Vector3f a,Vector3f b,Vector3f c,Vector3f d,int u,int v,int w,int h,int surface) {
        float left=u*pixel,top=v*pixel,right=(u+w)*pixel,bottom=(v+h)*pixel;
        faces.add(new Face(new Vertex(a,left,top),new Vertex(b,right,top),
                new Vertex(c,right,bottom),new Vertex(d,left,bottom),surface));
    }

    void box(Matrix4f m,int x,int y,int z,int w,int h,int d,int u,int v) {
        var a=m.transformPosition(new Vector3f(x,y,z));
        var b=m.transformPosition(new Vector3f(x+w,y,z));
        var c=m.transformPosition(new Vector3f(x+w,y+h,z));
        var e=m.transformPosition(new Vector3f(x,y+h,z));
        var f=m.transformPosition(new Vector3f(x,y,z+d));
        var g=m.transformPosition(new Vector3f(x+w,y,z+d));
        var i=m.transformPosition(new Vector3f(x+w,y+h,z+d));
        var j=m.transformPosition(new Vector3f(x,y+h,z+d));
        quad(a,b,g,f,u+d,v,w,d,0);
        quad(j,i,c,e,u+d+w,v,w,d,0);
        quad(a,f,j,e,u,v+d,d,h,0);
        quad(b,a,e,c,u+d,v+d,w,h,0);
        quad(g,b,c,i,u+d+w,v+d,d,h,0);
        quad(f,g,i,j,u+d+w+d,v+d,w,h,0);
    }
}
