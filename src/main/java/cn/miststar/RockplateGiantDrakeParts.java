package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import static cn.miststar.RockplateGiantDrakeGeometry.*;

/** Optional ordinary-lit draw helper; arguments are visual only. No collision, AI or registration. */
public final class RockplateGiantDrakeParts {
    private RockplateGiantDrakeParts(){}
    // Keep the expensive plate/limb construction off the frame loop for repeated poses.
    private static final java.util.Map<Integer,State> CACHE=new java.util.LinkedHashMap<>(24,.75f,true) {
        @Override protected boolean removeEldestEntry(java.util.Map.Entry<Integer,State> e) { return size()>22; }
    };
    static void draw(PoseStack stack,VertexConsumer into,float age,float stand,float sip,boolean walking,int light,int overlay) {
        int rise=Math.round(stand*20),jaw=Math.round(sip*10);
        boolean moving=walking && rise==20;
        int frame=moving?Math.floorMod(Math.round(age*.25f),16):0;
        int key=(rise*11+jaw)*17+(moving?frame+1:0);
        var model=CACHE.computeIfAbsent(key,k->sample(frame*4f,rise*.05f,jaw*.10f,moving));
        var pose=stack.last();
        for(var unit:model.parts())for(var q:unit.mesh())quad(pose,into,q,light,overlay);
    }
    private static void quad(PoseStack.Pose p,VertexConsumer into,Quad f,int l,int o) {
        var n=f.normal();
        emit(p,into,f.a(),n,f.u()+.5f,f.v()+.5f,l,o);
        emit(p,into,f.b(),n,f.u()+f.w()-.5f,f.v()+.5f,l,o);
        emit(p,into,f.c(),n,f.u()+f.w()-.5f,f.v()+f.h()-.5f,l,o);
        if(f.c().equals(f.d()))emit(p,into,f.c(),n,f.u()+f.w()-.5f,f.v()+f.h()-.5f,l,o);
        else emit(p,into,f.d(),n,f.u()+.5f,f.v()+f.h()-.5f,l,o);
    }
    private static void emit(PoseStack.Pose p,VertexConsumer into,Vec q,Vec n,float u,float v,int l,int o){

        into.addVertex(p,q.x(),q.y(),q.z()).setColor(255,255,255,255).setUv(u/ATLAS,v/ATLAS)
            .setOverlay(o).setLight(l).setNormal(p,n.x(),n.y(),n.z());
    }
}
