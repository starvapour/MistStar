package cn.miststar;
import java.util.ArrayList;
import java.util.List;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Vector3f;
import static cn.miststar.DuskBarkFireflyGeometry.*;

/** 缓存原始虫体、触须姿态和腹部微光面，不改变世界光照 */
public final class DuskBarkFireflyParts {
    private DuskBarkFireflyParts(){}

    private record Panel(Face face,Vec normal) {}
    private static final Panel[] SHELL, GLOW, DISTANT, DISTANT_GLOW;
    private static final Panel[][] FEELERS=new Panel[7][];
    static {
        var full=mesh(.5f);
        SHELL=bake(full.stream().filter(f->!f.material().equals("antenna")).toList(),false);
        GLOW=bake(full,true);
        for(int i=0;i<FEELERS.length;i++){
            var tips=new ArrayList<Face>();
            antenna(tips,i/(float)(FEELERS.length-1));
            FEELERS[i]=bake(tips,false);
        }
        var far=silhouette(full);
        DISTANT=bake(far,false);
        DISTANT_GLOW=bake(far,true);
    }

    // 远景沿原虫体取六道截面，每圈隔点取样，保留头腹分界和腹端纹理
    private static List<Face> silhouette(List<Face> full){
        var far=new ArrayList<Face>();
        Vec[] previous=null;
        double start=0;
        for(int row:new int[]{0,3,6,8,9,11}){
            Vec[] ring=new Vec[AROUND/2];
            for(int j=0;j<ring.length;j++){
                var face=full.get(Math.min(row,10)*AROUND+j*2);
                ring[j]=(row==0?face.c():row==11?face.d():face.a()).p();
            }
            double end=8+152.*row/11;
            if(previous!=null)spool(far,"body",-1,previous,ring,start,end,8,69);
            previous=ring;
            start=end;
        }
        return far;
    }

    private static Panel[] bake(List<Face> input,boolean mask){
        var result=new ArrayList<Panel>();
        for(var f:input){
            // 腹部遮罩只在图集的 (115,41) 至 (154,67) 之间有颜色
            if(mask && (!f.material().equals("body") || f.c().u()*ATLAS<115 || f.c().v()*ATLAS<41))continue;
            var v=f.b().p().minus(f.a().p()).cross(f.c().p().minus(f.a().p()));
            if(v.len()>1e-8)result.add(new Panel(f,v.unit()));
        }
        return result.toArray(Panel[]::new);
    }

    static void draw(PoseStack pose,VertexConsumer out,int light,int overlay,boolean far,float feeler,float glow){
        var s=pose.last();
        var n=new Vector3f();
        if(glow>0){
            // The mask already carries an amber tint and translucency.
            int color=(Math.round(255*glow)<<24)|0xfff6e6;
            render(s,out,far?DISTANT_GLOW:GLOW,n,light,overlay,color,far?.095f:.024f);
        }else{
            render(s,out,far?DISTANT:SHELL,n,light,overlay,-1,0);
            if(!far)render(s,out,FEELERS[Math.round(feeler*(FEELERS.length-1))],n,light,overlay,-1,0);
        }
    }

    private static void render(PoseStack.Pose s,VertexConsumer out,Panel[] panels,Vector3f n,int light,int overlay,int color,float offset){
        for(var panel:panels){
            var v=panel.normal();
            s.normal().transform((float)v.x(),(float)v.y(),(float)v.z(),n).normalize();
            var f=panel.face();
            push(s,out,f.a(),n,v,light,overlay,color,offset);
            push(s,out,f.b(),n,v,light,overlay,color,offset);
            push(s,out,f.c(),n,v,light,overlay,color,offset);
            push(s,out,f.d(),n,v,light,overlay,color,offset);
        }
    }

    private static void push(PoseStack.Pose s,VertexConsumer out,Point p,Vector3f n,Vec v,int light,int overlay,int color,float offset){
        var q=p.p();
        float l=SCALE/16;
        out.addVertex(s.pose(),(float)(q.x()+offset*v.x())*l,(float)(q.y()+offset*v.y())*l,(float)(q.z()+offset*v.z())*l)
           .setColor(color).setUv(p.u(),p.v()).setOverlay(overlay).setLight(light).setNormal(n.x(),n.y(),n.z());
    }
}
