package cn.miststar.client.model;

import org.joml.Matrix4f;
import net.minecraft.util.Mth;

// 同一帧共享扑翼节奏，外侧两段依次跟随肩部，后翼稍迟
public record StellarMigrantAvianDisplay(boolean young,float time,float phase,float drive,float rest,
                                         float bank,float stride,float walking) {
    private float awake() { return 1-rest; }
    private float breath() { return Mth.sin(time*.11f); }

    public void body(Matrix4f pose) {
        if (young) return;
        pose.translate(0,.28f*breath()-.48f*drive*Mth.sin(phase-.52f),0);
        pose.rotateZ((bank*13)*Mth.DEG_TO_RAD);
        pose.rotateX((2*breath()*awake()+drive*(3+2*Mth.sin(phase-.85f)))*Mth.DEG_TO_RAD);
    }

    private void wing(Matrix4f pose,int id) {
        int s=id%2==0?-1:1;
        boolean hind=(id-10)%4>=2;
        int segment=(id-10)/4;
        float y=young?.55f:hind?-.95f:1.2f;
        float z=young?-2:hind?3.3f:-6;
        float beat=phase-(hind?.72f:0);
        float f=young?.55f+.45f*Mth.sin(time*.138f):0;
        float effort=drive+(1-drive)*f*f;
        float lift=awake()*((young?3:4)*Mth.sin(time*.105f-(hind?.45f:0))
                +effort*((young?15:24)*Mth.sin(beat)+3*Mth.sin(2*beat-.5f)));
        float root=young?1.5f:3;
        hinge(pose,s,root,y,z,(young?28:5)+lift+bank*s*4,
                young?24-17*effort:3-3*effort);
        if (segment==0) return;
        float follow=awake()*effort*Mth.sin(beat-.88f);
        float elbow=young?6:-4;
        hinge(pose,s,hind?12:15,y,z,elbow+follow*12,young?18-14*effort:4*follow);
        if (segment==1) return;
        float tip=awake()*effort*Mth.sin(beat-1.54f);
        hinge(pose,s,hind?21:26,y,z+(young?0:hind?2:-2),
                (young?-12:-3)+tip*15+2*breath()*awake(),young?10:3+tip*4);
    }

    private static void hinge(Matrix4f pose,int s,float x,float y,float z,float lift,float sweep) {
        pose.translate(x*s,y,z);
        pose.rotateY((-s*sweep)*Mth.DEG_TO_RAD);
        pose.rotateZ((s*lift)*Mth.DEG_TO_RAD);
        pose.translate(-x*s,-y,-z);
    }

    public void animate(Matrix4f pose,int id) {
        if (id>=10 && id<=21) wing(pose,id);
        else if (id>=22 && id<=26) {
            int i=id-24;
            pose.translate(0,0,young?3:6);
            pose.rotateY((i*(2+drive*3)-bank*12+awake()*3*Mth.sin(time*.095f))*Mth.DEG_TO_RAD);
            pose.rotateX((awake()*(drive*6*Mth.sin(phase-1.25f)+2*breath()))*Mth.DEG_TO_RAD);
            pose.translate(0,0,young?-3:-6);
        } else if (id==1) {
            float z=young?-2.5f:-8.7f;
            float glance=Mth.sin(time*.078f)*Mth.sin(time*.043f);
            pose.translate(0,young?walking*.26f*Mth.sin(3*stride):0,z);
            pose.rotateY((awake()*glance*(young?22:12)-bank*14)*Mth.DEG_TO_RAD);
            pose.rotateX((awake()*(3*breath()-drive*4*Mth.sin(phase)) - rest*14)*Mth.DEG_TO_RAD);
            pose.translate(0,0,-z);
        } else if (id>=30 && id<=32) {
            if (young) {
                float t=stride+(id-30)*Mth.TWO_PI/3;
                pose.translate(0,walking*.73f*Math.max(0,Mth.sin(t)),walking*.92f*Mth.cos(t));
            } else {
                pose.translate(0,-3,4);
                pose.rotateX(((1-drive)*(3+2*Mth.sin(time*.14f+id)))*Mth.DEG_TO_RAD);
                pose.translate(0,3,-4);
            }
        } else if (id>=100 && !young) {
            pose.scale(1,.92f+.08f*rest-.22f*drive+.024f*breath(),1);
            pose.rotateZ(((id==100?1:-1)*1.7f*Mth.sin(time*.084f))*Mth.DEG_TO_RAD);
        }
    }
}
