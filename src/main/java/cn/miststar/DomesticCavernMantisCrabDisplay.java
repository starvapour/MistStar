package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

/** 1.21.1 client-only adapter. Caller supplies a Y-up ground anchor and a textured quad buffer. */
public final class DomesticCavernMantisCrabDisplay {
    private DomesticCavernMantisCrabDisplay(){}
    public static final String TEXTURE="miststar:textures/entity/domestic_cavern_mantis_crab.png";

    public static void draw(PoseStack.Pose pose,VertexConsumer dst,int light,int overlay,double phase,double walk,double bow){
        int slot=0;
        for(var b:DomesticCavernMantisCrabGeometry.pose(phase,walk,bow)){
            for(int f=0;f<6;f++){
                var axis=(f<2?b.x():f<4?b.y():b.z()).unit().mul((f&1)==0?1:-1);
                for(int q=0;q<4;q++){
                    var v=b.corner(DomesticCavernMantisCrabGeometry.index(f,q)).mul(1.0/16);
                    float u=(DomesticCavernMantisCrabGeometry.u(slot,f)+(q>=2?7.96f:.04f))/512;
                    float w=(DomesticCavernMantisCrabGeometry.v(slot,f)+(q==1||q==2?.04f:7.96f))/256;
                    dst.addVertex(pose,(float)v.x(),(float)v.y(),(float)v.z()).setColor(0xffffffff)
                        .setUv(u,w).setOverlay(overlay).setLight(light)
                        .setNormal(pose,(float)axis.x(),(float)axis.y(),(float)axis.z());
                }
            }
            slot++;
        }
    }
}
