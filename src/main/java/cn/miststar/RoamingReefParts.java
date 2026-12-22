package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.EnumMap;
import net.minecraft.client.Minecraft;
import static cn.miststar.RoamingReefGeometry.*;

public final class RoamingReefParts {
    private RoamingReefParts(){}
    private static final int[] COLONY={0x429897,0x69b997,0xe6ba62,0xe57b54,0xc15669,0x985983,0x556e92};
    private static final EnumMap<RoamingReef.Form,Mesh> MESHES=new EnumMap<>(RoamingReef.Form.class);
    private record Vertex(float x,float y,float z,float u,float v,int color){}
    private record Quad(Vertex a,Vertex b,Vertex c,Vertex d,Vec normal){}
    private record Mesh(Quad[] near,Quad[] far){}

    // 从同一三维色场取样，连片的虫群跨过礁体棱角时保持相同的颜色
    private static int colony(Vec p,int variant){
        double band=.23*p.x()+.34*p.y()+.27*p.z()+variant*1.61
                +.96*Math.sin(p.z()*.51-p.y()*.28)+.8*Math.cos(p.x()*.57+p.y()*.33);
        int floor=(int)Math.floor(band);
        float t=(float)(band-floor);
        t=t*t*(3-2*t);
        int a=COLONY[Math.floorMod(floor,COLONY.length)],b=COLONY[Math.floorMod(floor+1,COLONY.length)];
        int color=0xff000000;
        for(int shift=0;shift<=16;shift+=8)
            color|=Math.round(((a>>shift)&255)*(1-t)+((b>>shift)&255)*t)<<shift;
        return color;
    }

    private static Vertex vertex(Vec p,Vec n,Face f){
        int tile=f.tag().ordinal();
        float u=n.x()==0?p.x():p.z();
        float v=n.y()==0?p.y():p.z();
        int color=f.tag()==Shade.SKIN?colony(p,f.tint()):-1;
        float k=SCALE/16;
        return new Vertex(p.x()*k,p.y()*k,p.z()*k,((tile%2)*128+64+5*u)/ATLAS,
                ((tile/2)*128+64+5*v)/ATLAS,color);
    }

    private static Quad[] bake(java.util.List<Face> faces){
        Quad[] out=new Quad[faces.size()];
        for(int i=0;i<out.length;i++){
            var f=faces.get(i);
            var n=f.normal();
            out[i]=new Quad(vertex(f.a(),n,f),vertex(f.b(),n,f),vertex(f.c(),n,f),vertex(f.d(),n,f),n);
        }
        return out;
    }

    private static Mesh bake(RoamingReef.Form form){
        var model=model(form);
        return new Mesh(bake(model.faces()),bake(model.distant()));
    }

    public static void draw(PoseStack stack,VertexConsumer into,RoamingReef reef,float age,int light,int overlay){
        var model=model(reef.form());
        var mesh=MESHES.computeIfAbsent(reef.form(),RoamingReefParts::bake);
        float width=reef.getBbWidth();
        float height=reef.getBbHeight();
        boolean tremor=reef.stage()==RoamingReef.DIVIDING;
        boolean still=reef.stage()==RoamingReef.SETTLED;
        var p=pose(age/(1+width),still?0:reef.stage()==RoamingReef.ARRIVING?.1f:.3f);
        float k=SCALE/16;
        stack.pushPose();
        if(tremor && reef.isAddedToLevel()){
            float jolt=.004f+.015f*reef.vibration(age);
            stack.translate(jolt*width*Math.sin(age*1.49),.008*height*Math.sin(age*1.12),0);
            stack.mulPose(Axis.ZP.rotation(jolt*(float)Math.sin(age*1.9)));
        }
        stack.translate(k*p.shift().x(),k*p.shift().y(),k*p.shift().z());
        stack.mulPose(Axis.ZP.rotation(p.roll()));
        stack.mulPose(Axis.YP.rotation(p.yaw()));
        stack.mulPose(Axis.XP.rotation(p.pitch()));
        float span=width/model.diameter();
        stack.scale(span,height/model.height(),span);
        stack.translate(0,-model.center(),0);
        boolean near=!reef.isAddedToLevel() || width>1 && Minecraft.getInstance().getEntityRenderDispatcher().distanceToSqr(reef)<24*24;
        for(var f:near?mesh.near:mesh.far){
            put(stack.last(),into,f.a,f.normal,light,overlay);
            put(stack.last(),into,f.b,f.normal,light,overlay);
            put(stack.last(),into,f.c,f.normal,light,overlay);
            put(stack.last(),into,f.d,f.normal,light,overlay);
        }
        stack.popPose();
    }
    private static void put(PoseStack.Pose p,VertexConsumer into,Vertex v,Vec n,int l,int o){
        into.addVertex(p,v.x,v.y,v.z).setColor(v.color).setUv(v.u,v.v)
            .setOverlay(o).setLight(l).setNormal(p,n.x(),n.y(),n.z());
    }
}
