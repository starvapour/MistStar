package cn.miststar;

import net.minecraft.util.Mth;
import org.joml.Matrix4f;

final class HunterBody {
    private HunterBody() {}

    private static Matrix4f facing(float yaw,float unit) {
        return new Matrix4f().rotationY((180-yaw)*Mth.DEG_TO_RAD).scale(unit);
    }

    // 沿两关节之间的局部 Y 轴安放。刃肢两端按模型留出接缝，须尖不延长。
    private static void link(BodyBoxes out,Matrix4f basis,Matrix4f work,
                             double x,double y,double z,double X,double Y,double Z,
                             double width,double depth,double overlap) {
        double dx=X-x,dy=Y-y,dz=Z-z,flat=dx*dx+dz*dz;
        work.set(basis).translate((float)x,(float)y,(float)z)
                .rotateY((float)Math.atan2(dx,dz)).rotateX((float)Math.atan2(Math.sqrt(flat),dy));
        out.box(work,-width*.5,-overlap,-depth*.5,width*.5,Math.sqrt(flat+dy*dy)+overlap,depth*.5);
    }

    // 平原追猎者以固定像素比例绘制，只有背甲和刃肢随上身升降。
    private static final class Hunter {
        static final SteppeCarapaceRunnerGeometry.Track[] FEET={
                SteppeCarapaceRunnerGeometry.foot(-1,0,0,0),SteppeCarapaceRunnerGeometry.foot(-1,2,0,0),
                SteppeCarapaceRunnerGeometry.foot(1,0,0,0),SteppeCarapaceRunnerGeometry.foot(1,2,0,0)
        };
        static final float[] PLATES=new float[11*5];
        static {
            var shell=SteppeCarapaceRunnerGeometry.frame(0,0).positions();
            for(int i=0;i<11;i++) {
                int p=i*10,b=i*5;
                PLATES[b]=(float)shell.get(p+4).z();
                PLATES[b+1]=(float)shell.get(p+14).z();
                PLATES[b+2]=Math.round(-shell.get(p+1).x());
                PLATES[b+3]=Math.round(shell.get(p+3).y());
                PLATES[b+4]=Math.round(shell.get(p+4).y());
            }
        }
    }

    static void build(PlainsHunter mob,BodyBoxes out) {
        float t=mob.tickCount+1;
        boolean run=mob.mode()==PlainsHunter.RUN;
        float speed=run?1:Math.min(1,mob.walkAnimation.speed(1)*1.7f);
        float walk=run?t*.71f:mob.walkAnimation.position(1)*.53f;
        float lift=mob.mode()==PlainsHunter.DAZED?-6:mob.mode()==PlainsHunter.BRACE?-1.75f:speed*.51f*Mth.sin(walk*2);
        float cut=mob.mode()==PlainsHunter.SLASH?Mth.sin(Mth.clamp((mob.age()+1)/12f,0,1)*Mth.PI):0;
        float breath=mob.hurtSacs()?.08f:.55f+.32f*Mth.sin(t*(run?.73f:.15f));
        var root=facing(mob.getYRot(),SteppeCarapaceRunnerGeometry.SCALE);
        var body=new Matrix4f(root).translate(0,lift,0);
        var work=new Matrix4f();
        float[] plates=Hunter.PLATES;
        out.box(body,-5,8,-16,5,15,14);
        for(int i=0;i<11;i++) {
            int b=i*5;
            float z=plates[b],end=plates[b+1],w=plates[b+2],high=plates[b+3];
            out.box(body,-w,9,z-.175,w,high+1.5,end+.175);
            if(!mob.saddled() || i<3 || i>7)
                out.box(body,-w*.5,high+1,z,w*.5,plates[b+4]+.7,end);
        }
        if(mob.saddled())out.box(body,-6.5,18,-7.5,6.5,22.5,6.5);
        out.box(body,-4.9,9,-26.5,4.9,16,-19.5);
        out.box(body,-2.5,8.5,-28,2.5,11.5,-24);
        for(int s=-1;s<=1;s+=2) {
            double x=s*(10-cut*4),y=10+cut*4;
            link(out,body,work,s*3,10,-25,s*5,8,-28,1.55,1.55,.34);
            link(out,body,work,s*5,8,-28,s*(3-cut),7+cut,-31,1.05,1.05,.23);
            link(out,body,work,s*4,12,-16,s*8,15,-19,3.7,3.7,.82);
            link(out,body,work,s*8,15,-19,x,y,-22-cut*4,2.7,2.7,.6);
            link(out,body,work,x,y,-22-cut*4,x,6+cut*4,-28-cut*4,1.95,1.95,.43);
            link(out,body,work,x,6+cut*4,-28-cut*4,x-s*2,5+cut*4,-32-cut*4,1.12,1.12,.25);
            for(int pair=0;pair<=2;pair+=2) {
                double sac=(pair-1)*7-1;
                double edge=8.01+breath;
                out.box(body,s<0?-edge:5.05,12,sac-3.4,s<0?-5.05:edge,17.3,sac+3.4);
                var foot=Hunter.FEET[s+1+pair/2];
                float swing=Mth.sin(walk)*s*(pair-1)*speed;
                double rise=3*Math.max(0,Mth.cos(walk)*s*(pair-1))*speed;
                double knee=foot.knee().z()+swing*2.7,ky=9+rise+lift*.6;
                double toe=foot.toe().x(),z=foot.toe().z()+swing*5.6;
                link(out,root,work,foot.root().x(),12+lift,foot.root().z(),toe,ky,knee,4.1,4.1,.91);
                out.box(root,toe-2.25,ky-2,knee-2.2,toe+2.25,ky+2.6,knee+2.2);
                link(out,root,work,toe,ky,knee,toe,1.65+rise,z,2.65,2.65,.59);
                out.box(root,toe-1.83,rise,z-3.75,toe+1.83,rise+2.6,z+2.23);
            }
        }
    }

    // 白澜的颈、头和四肢沿父骨骼依次变换，腹下与四足间保持可穿过。
    static void build(PorcelainFurBeast mob,BodyBoxes out) {
        float t=mob.tickCount+1;
        float speed=mob.isAddedToLevel()?Mth.clamp(mob.walkAnimation.speed(1)*3.5f,0,1):0;
        float phase=mob.isAddedToLevel()?mob.walkAnimation.position(1)*8.3f+t*.16f:t*.48f;
        var body=facing(mob.yBodyRot,mob.getScale()*PorcelainFurBeastGeometry.SCALE/16).scale(-1,-1,1);
        var limb=new Matrix4f();
        for(var section:PorcelainFurBeastGeometry.SECTIONS) {
            int k=section.kind();
            var p=PorcelainFurBeastGeometry.pose(section,phase,speed,mob.sunning(1),mob.calm(1),mob.caution(1));
            if(k==1 || k==3)limb.set(body);
            var m=k==0?body:limb;
            m.translate(p.x(),p.y(),p.z()).rotateZYX(p.roll(),p.yaw(),p.pitch());
            switch(k) {
                case 0 -> {
                    out.box(m,-10.6,-11.7,-17.2,10.6,7.2,10.4);
                    out.box(m,-9.6,-11.4,10.4,9.6,6.7,22.9);
                    out.box(m,-7,-10.6,22.8,7,4.4,24.4);
                    out.box(m,-10,-15.25,-17.4,10,-11.6,-7.5);
                    out.box(m,-9,-14,-6.6,9,-11.3,12.4);
                    out.box(m,-8,-13,13.4,8,-11.3,22.4);
                    for(int s=-1;s<=1;s+=2) {
                        out.box(m,s*10.63-1.5,-8,-15.7,s*10.63+1.5,.1,-8.7);
                        out.box(m,s*7.9-1.5,6,-16.3,s*7.9+1.5,10.7,20.5);
                        out.box(m,s*7.7-1.45,7.1,-17,s*7.7+1.45,13.5,-11.4);
                        out.box(m,s*9.44-1.78,-7.15,-6.7,s*9.44+1.78,.5,11.2);
                        out.box(m,s*9.12-1.53,-6.15,14,s*9.12+1.53,1,21.1);
                        out.box(m,s*7.45-1,4.3,20.9,s*7.45+1,8.4,23.45);
                    }
                }
                case 1 -> {
                    out.box(m,-9.1,-12,-9.75,9.1,3.7,3.3);
                    for(int s=-1;s<=1;s+=2)
                        out.box(m,s*8.32-1.37,2.5,-8.7,s*8.32+1.37,7.32,-5.65);
                }
                case 2 -> {
                    out.box(m,-7.6,-9.32,-11.9,7.6,5.75,1.2);
                    out.box(m,-9.2,-6.7,-13.8,9.2,-2,-8);
                    out.box(m,-6.5,-4.9,-17,6.5,3.45,-10);
                    out.box(m,-5.5,-4.4,-19.5,5.5,1,-16);
                    out.box(m,-7.1,2.5,-17.96,7.1,9.1,-5.4);
                }
                case 3 -> {
                    double half=section.leg()<2?4.5:5;
                    out.box(m,-half,-4.6,-5.2,half,10.8,4.9);
                }
                case 4 -> out.box(m,-3.65,-2.5,-3.25,3.65,9.2,3.8);
                case 5 -> out.box(m,-3.55,-1.5,-6.51,3.4,2.36,1.9);
            }
        }
    }

    static void build(CavernMantisCrab mob,BodyBoxes out) {
        float age=mob.tickCount+1;
        float slash=(float)Math.sin(Math.max(0,mob.stroke()-1)*Math.PI/14);
        var v=mob.getDeltaMovement();
        float climb=Math.min(1,(float)(v.horizontalDistance()+Math.max(0,v.y))*8);
        var root=facing(mob.getYRot(),mob.getScale());
        if(mob.isBaby()) {
            juvenile(out,root.scale(.1875f),age,climb,slash);
        } else if(mob.domestic()) {
            domestic(out,root.scale(.0625f),age/32,climb,Math.max(mob.bow(1),slash*.7));
        } else {
            float unit=CavernMantisCrabGeometry.SCALE/16;
            root.translate(0,CavernMantisCrabGeometry.FLOOR*unit,CavernMantisCrabGeometry.CENTER*unit)
                    .scale(-unit,-unit,unit);
            wild(out,root,age/29,climb,slash);
        }
    }

    private static void wild(BodyBoxes out,Matrix4f root,float phase,float climb,float slash) {
        var body=new Matrix4f(root);
        var limb=new Matrix4f();
        for(var section:CavernMantisCrabGeometry.SECTIONS) {
            int k=section.kind(),pair=section.pair();
            if(k==0 && !section.id().startsWith("cheek_"))continue;
            var p=CavernMantisCrabGeometry.pose(section,phase,climb,slash);
            if(k>=6)limb.set(root);
            else if(k==0 || k==3 || (k==2 || k==5) && pair==0)limb.set(body);
            var m=k==1?body:limb;
            m.translate(p.x(),p.y(),p.z()).rotateZYX(p.roll(),p.yaw(),p.pitch()).scale(p.sx(),p.sy(),p.sz());
            switch(k) {
                case 0 -> out.box(m,-3,-3,-7,3,6,16.8);
                case 1 -> {
                    out.box(m,-9,-8,-23,9,6,5);
                    out.box(m,-12,-8.1,-10,12,1,5);
                    out.box(m,-8.9,-11.6,-21.8,8.9,-7.9,3);
                    out.box(m,-8,1,2,8,6,12);
                    out.box(m,-7,-5,-27.9,7,6,-19);
                }
                case 2 -> {
                    double half=pair==5?5:10.4-1.5*pair;
                    out.box(m,-half,pair==5?-4:-7.8+pair*.25,0,half,pair==5?2:5,pair==5?5:8);
                }
                case 3 -> out.box(m,-2,-6,-6,2,2,1);
                case 4 -> out.box(m,-2.5,-3,-3.15,2.5,2.5,2.5);
                case 5 -> {
                    var b=section.boxes().getFirst();
                    out.box(m,b.x(),b.y(),b.z(),b.x()+b.w(),b.y()+b.h(),b.z()+b.d());
                }
                case 6 -> {
                    double w=2.5-pair*.5;
                    out.box(m,-w,-.8,-2,w,11,2);
                }
                case 7 -> {
                    if(pair==0)out.box(m,-3.1,-1,-3.2,2.9,11,2.3);
                    else out.box(m,-1.9,-1,-2.95,1.9,10,2.2);
                }
                case 8 -> out.box(m,-1.5,-2.9,-4.4,1.5,0,1.8);
            }
        }
        // 成体头冠还独立绘制了两束弯须，不能把两束之间的水域算进头部。
        for(int s=-1;s<=1;s+=2) {
            out.box(body,s*11-3.6,-11,-26.2,s*11+3.6,-3.9,-18.5);
            out.box(body,s*12.6-2.9,-15.6,-25.4,s*12.6+2.9,-10.5,-20.4);
            out.box(body,s*16-2.1,-10.5,-26.8,s*16+2.1,-6,-22.7);
            link(out,body,limb,s*1.4,-4.6,-25,s*2.9,-7.4,-39,1.72,1.7,.25);
            link(out,body,limb,s*2.9,-7.4,-39,s*4,-6.7,-50,1.75,1.6,.25);
            link(out,body,limb,s*4,-6.7,-50,s*9.2,-4.1,-60.45,1.8,1.55,.22);
            link(out,body,limb,s*9.6,-5.28,-25.5,s*12.65,-5.7,-31.75,2.28,2,.3);
            link(out,body,limb,s*12.65,-5.7,-31.75,s*24,-2.7,-39,2.45,2.16,.3);
            link(out,body,limb,s*24,-2.7,-39,s*32,1.62,-44,2.1,1.84,.35);
            link(out,body,limb,s*32,1.62,-44,s*32.6,-1,-52.5,2.55,1.77,.3);
        }
    }

    // 驯养体用正 Y 向上坐标。只求颈轴、足端与关节，避免逐片生成美术用甲褶。
    private static void domestic(BodyBoxes out,Matrix4f root,double phase,double climb,double bow) {
        double t=2*Math.PI*(phase-Math.floor(phase));
        double b=bow*bow*(3-2*bow),w=climb*(1-b);
        double h=84+.46*Math.sin(t)+w*.41*Math.cos(2*t)-2.5*b;
        out.box(root,-15.5,h-8.5,-18.5,15.5,h+8.5,20.5);
        out.box(root,-10,h-7,-22,10,h+7,-12);
        out.box(root,-8.5,h-5.5,19.5,8.5,h+3.5,32.3);
        for(int j=0;j<5;j++) {
            double z=-14+j*9,y=h+9-Math.abs(j-1.25)*2,r=18-Math.abs(j-1.25)*2.5;
            out.box(root,-r-1.8,y-5.4,z-5,r+1.8,y+5.4,z+5.5);
        }
        var head=new Matrix4f(root).translate(0,(float)h,-17).rotateX((float)-(.045+.018*Math.sin(t-.6)+.565*b));
        var work=new Matrix4f();
        out.box(head,-13,-9,-17,13,9.5,-1);
        out.box(head,-15.6,-6,-20.6,15.6,8.3,-13.2);
        for(int s=-1;s<=1;s+=2)for(int j=0;j<3;j++) {
            double wave=Math.sin(t+.8*j)*1.1;
            double bend=s*(19+2*j),by=11-j*7+wave,bz=-23+j*3;
            double turn=s*(24+3.3*j),ty=12-j*8+wave,tz=-35+j*5;
            link(out,head,work,s*(9.3+j),5.6-j*4.3,-11,bend,by,bz,1.68,1.62,0);
            link(out,head,work,bend,by,bz,turn,ty,tz,1.28,1.24,0);
            link(out,head,work,turn,ty,tz,s*(25+j*3.7),7-j*9+2*wave,-44+j*6.4,.86,.88,0);

            double a=t+(((s<0?1:0)+j)%2)*Math.PI;
            double lift=w*5.6*Math.pow(Math.max(0,Math.sin(a)),2);
            double z=(j-1)*13;
            double x=s*(j==1?45:j==0?40:35),y=h+3-j*2+lift*.37,k=z*2.21+2*w*Math.cos(a);
            double dx=s*(j==1?41:j==0?36:32)-x,dy=lift+2.3-y,dz=z*3.07+w*6*Math.cos(a)-k;
            link(out,root,work,14*s,h-4,z,x,y,k,8,9.2,1.3);
            out.box(root,x-3.35,y-3.5,k-3.3,x+3.35,y+3.5,k+3.3);
            // 甲片横轴固定在 XY 平面内，足端分两段收窄。
            work.set(root).translate((float)x,(float)y,(float)k).rotateZ((float)Math.atan2(-dx,dy))
                    .rotateX((float)Math.atan2(dz,Math.sqrt(dx*dx+dy*dy)));
            double len=Math.sqrt(dx*dx+dy*dy+dz*dz);
            out.box(work,-1.64,0,-3.9,1.64,.416*len,5.1);
            out.box(work,-1.25,.416*len,-3.3,1.25,.72*len,3.8);
            out.box(work,-.92,.72*len,-2.2,.92,len+2.3,1.4);
        }
    }

    private static void juvenile(BodyBoxes out,Matrix4f root,float age,float walk,float bite) {
        float stride=(float)Math.sin(age*.31f)*walk,brush=(float)Math.sin(age*.25f+.9f);
        out.box(root,-3,2.5,-3.25,3,4.5,3.75);
        out.box(root,-2,1.5,-2.25,2,3,5.25);
        out.box(root,-2.85,4.5,-2.75,2.85,6,3.75);
        out.box(root,-2.3,2.5,3.75,2.3,4.5,5.25);
        out.box(root,-2,3-bite,-4.25,2,5.5,-2.25);
        out.box(root,-.82,Math.max(0,1.12-bite),-4.7,.82,3.3,-3.2);
        var work=new Matrix4f();
        for(int s=-1;s<=1;s+=2) {
            out.box(root,2*s-1,4.5,-4.25,2*s+1,6.92,-2.25);
            out.box(root,2.9*s-.6,4.5,-2.4,2.9*s+.6,5.8,.22);
            double feel=Math.sin(s<0?age*.16f:age*.19f+1.8f);
            double raise=(.38*feel+.17*brush)*.8;
            link(out,root,work,1.1*s,3.55,-3.53,(1.46+.18*feel)*s,2.4+raise-bite,-6.24,.56,.57,.1);
            link(out,root,work,1.4*s,4.2,-3.75,(1.78+.24*feel)*s,3.7+raise-.3*bite,-6.8,.58,.62,.1);
            link(out,root,work,2.6*s,4.4,-4,(3.6+.15*feel)*s,4.4+raise,-6.26,.56,.62,.1);
            for(int j=0;j<3;j++) {
                float phase=stride*s*(j==1?-1:1);
                double z=j==0?-2.75:j==1?1.25:4.12;
                double x=s*(j==1?5:4.5),lift=Math.max(0,phase);
                link(out,root,work,2.5*s,3.25,z*.7,x,2.1,z-.2,1.55,1.37,.35);
                out.box(root,x-.62,.48*lift,z-1-.3*phase,x+.62,2.5,z+.85-.3*phase);
            }
        }
    }
}
