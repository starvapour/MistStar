package cn.miststar;

import java.util.*;
import net.minecraft.world.phys.Vec3;

// Metres, positive Y up, north-facing. Proportionally compacted to ~59 blocks (30 body modules * 1.8m).
final class CanopyFanbackGiantMesh {
    static final float S=.60f, NAPE=4.15f;
    static final int COUNT=30;
    static final float STEP=3f*S, HEAD_Z=-26f, TAIL_Z=28.4f;
    static final int HIDE=0,SHOULDER=1,RIDGE=2,BELLY=3,LEG=4,CLAW=5,RIB=6,WEB=7,
            MANE=8,NOSE=9,CHEEK=10,EAR=11,IRIS=12,INK=13,TOOTH=14,MOUTH=15,
            BROW=16,SPOT=17,LINING=18,THROAT=19,TONGUE=20,MUZZLE=21,BRIDGE=22,CHIN=23;
    record Box(int tile,float x,float y,float z,float w,float h,float d) {
        // 头部细节共用原图集下半区，双眼的内眼角朝向鼻梁
        float u(){return tile%4*.25f;}
        float v(){return tile<16?tile/4*.25f:(tile-8)/4*.25f+.125f;}
        float du(int[] face){return tile==IRIS?16/512f:Math.min(.245f,(face[4]==0?w:d)/38f);}
        float dv(int[] face){return tile==IRIS?10/512f:Math.min(.245f,(face[5]==0?h:d)/38f);}
        boolean mirror(){return tile==IRIS && x>0;}
    }
    record Group(int kind,int side,float px,float py,float pz,List<Box> blocks) {}
    record Segment(float z,List<Group> full,List<Group> far) {}
    static final List<Segment> SEGMENTS=build();
    private static final class Plan {
        final List<Box> blocks=new ArrayList<>();
        final List<Group> groups=new ArrayList<>();
        void b(int t,float x,float y,float z,float w,float h,float d){
            blocks.add(new Box(t,x*S,y*S,z*S,w*S,h*S,d*S));
        }
        void s(int side,int t,float x,float y,float z,float w,float h,float d){
            b(t,side>0?x:-x-w,y,z,w,h,d);
        }
        void done(int kind,int side,float x,float y,float z){
            groups.add(new Group(kind,side,x*S,y*S,z*S,List.copyOf(blocks)));
            blocks.clear();
        }
    }
    private static List<Segment> build(){
        var all=new ArrayList<Segment>();
        var skull=head();
        all.add(new Segment(HEAD_Z,skull,skull));
        for(int i=0;i<COUNT;i++)all.add(new Segment(-25.1f+STEP*i,body(i,false),body(i,true)));
        var tail=new Plan();
        tail.b(HIDE,-.91f,3.16f,-.73f,1.82f,1.6f,1.83f);
        tail.b(SHOULDER,-.52f,3.59f,.96f,1.04f,.86f,.86f);
        tail.done(0,0,0,0,0);
        all.add(new Segment(TAIL_Z,tail.groups,tail.groups));
        return List.copyOf(all);
    }
    static List<Group> head(){
        var a=new Plan();
        // 后枕接入第一节背甲，额顶向前收窄
        a.b(HIDE,-2.12f,2.66f,-2.32f,4.24f,3.83f,3.42f);
        a.b(MANE,-2.46f,3.26f,-4.14f,4.92f,3.32f,3.68f);
        a.b(SHOULDER,-2.13f,6.10f,-3.48f,4.26f,1.06f,3.23f);
        a.b(HIDE,-1.65f,6.64f,-2.55f,3.30f,.84f,2.75f);
        a.b(RIDGE,-.48f,7.23f,-2.28f,.96f,.37f,2.73f);
        a.b(MANE,-1.43f,5.72f,-4.45f,2.86f,1.11f,2.55f);
        a.b(BRIDGE,-.79f,5.21f,-4.80f,1.58f,1.19f,1.26f);
        a.b(BRIDGE,-.68f,4.40f,-5.23f,1.36f,1.18f,1.38f);
        a.b(MANE,-.89f,4.16f,-5.48f,1.78f,.92f,1.44f);
        a.b(THROAT,-1.60f,3.30f,-5.22f,3.20f,.61f,2.77f);
        a.b(MOUTH,-1.39f,3.26f,-5.41f,2.78f,.43f,2.64f);
        for(int s:new int[]{-1,1}){
            // 耳根外张，深色卷边围住内耳，耳尖向后退
            a.s(s,EAR,1.50f,6.22f,-2.29f,1.39f,1.23f,1.52f);
            a.s(s,INK,1.99f,6.68f,-1.97f,1.38f,1.48f,1.04f);
            a.s(s,EAR,2.37f,7.79f,-1.70f,1.22f,.69f,.92f);
            a.s(s,MANE,2.72f,8.19f,-1.47f,.75f,.53f,.74f);
            a.s(s,LINING,2.14f,6.94f,-2.11f,.97f,.94f,.43f);
            a.s(s,LINING,2.43f,7.63f,-1.99f,.73f,.51f,.32f);
            a.s(s,INK,3.17f,7.39f,-1.76f,.46f,.79f,.83f);
            a.s(s,CHEEK,1.95f,6.82f,-2.38f,.57f,.48f,.46f);
            a.s(s,SPOT,2.34f,5.07f,-3.39f,.49f,1.75f,2.46f);
            a.s(s,HIDE,2.15f,4.44f,-1.81f,.86f,1.97f,1.79f);
            // 眉弓向外上扬，虹膜藏入眼眶，眼尾从侧面收束
            a.s(s,INK,.78f,4.83f,-4.57f,1.83f,1.38f,.98f);
            a.s(s,IRIS,.87f,4.84f,-4.66f,1.64f,1.16f,.14f);
            a.s(s,EAR,2.50f,5.23f,-4.45f,.21f,.96f,1.38f);
            a.s(s,INK,.69f,5.30f,-4.89f,.59f,.37f,.58f);
            a.s(s,INK,1.17f,5.46f,-4.80f,.61f,.38f,.61f);
            a.s(s,INK,1.77f,5.66f,-4.75f,.55f,.41f,.61f);
            a.s(s,INK,2.26f,5.85f,-4.72f,.41f,.30f,.53f);
            a.s(s,BROW,.56f,5.46f,-4.98f,.72f,.69f,.98f);
            a.s(s,BROW,1.18f,5.62f,-4.89f,.62f,.76f,1.14f);
            a.s(s,BROW,1.76f,5.85f,-4.81f,.55f,.71f,1.36f);
            a.s(s,BROW,2.27f,6.02f,-4.77f,.47f,.62f,1.52f);
            a.s(s,SPOT,2.36f,6.21f,-4.24f,.51f,.54f,1.83f);
            a.s(s,CHEEK,1.18f,4.54f,-4.67f,.81f,.37f,.65f);
            a.s(s,CHEEK,1.94f,4.72f,-4.68f,.62f,.35f,.97f);
            a.s(s,BROW,2.44f,4.86f,-4.52f,.31f,.51f,1.44f);
            // 颧骨向后展开，泪纹从内眦斜向嘴角
            a.s(s,MANE,1.35f,3.65f,-4.54f,1.32f,1.14f,1.85f);
            a.s(s,MANE,2.77f,5.56f,-3.29f,.34f,.74f,1.97f);
            a.s(s,BROW,2.68f,4.73f,-3.79f,.39f,.48f,1.61f);
            a.s(s,CHIN,2.83f,4.17f,-3.35f,.29f,.62f,1.27f);
            a.s(s,SPOT,2.34f,4.03f,-4.03f,.60f,.96f,1.95f);
            a.s(s,EAR,2.56f,3.66f,-3.41f,.47f,.62f,1.48f);
            a.s(s,CHEEK,1.71f,3.24f,-4.18f,.94f,.84f,1.88f);
            a.s(s,CHIN,2.08f,2.99f,-3.30f,.68f,.63f,1.93f);
            a.s(s,MANE,2.27f,2.89f,-2.51f,.51f,.88f,1.71f);
            a.s(s,INK,.74f,4.52f,-4.85f,.45f,.55f,.75f);
            a.s(s,INK,1.08f,4.16f,-4.81f,.46f,.45f,.80f);
            a.s(s,INK,1.46f,3.84f,-4.72f,.43f,.49f,.75f);
            a.s(s,EAR,1.83f,3.58f,-4.60f,.39f,.51f,1.28f);
            // 成对的吻垫压在宽齿列上，鼻翼内收
            a.s(s,CHIN,1.06f,3.42f,-5.05f,.75f,.79f,1.54f);
            a.s(s,MUZZLE,.05f,3.58f,-5.55f,1.32f,.88f,1.29f);
            a.s(s,CHEEK,.21f,4.22f,-5.38f,.87f,.42f,.82f);
            a.s(s,INK,.50f,4.41f,-5.80f,.33f,.26f,.38f);
            a.s(s,NOSE,.78f,4.50f,-5.64f,.19f,.32f,.41f);
            a.s(s,TOOTH,.88f,3.23f,-5.15f,.31f,.29f,.58f);
            a.s(s,TOOTH,1.24f,3.19f,-4.55f,.24f,.27f,.80f);
        }
        a.b(NOSE,-.81f,4.35f,-5.73f,1.62f,.57f,.51f);
        a.b(NOSE,-.44f,4.14f,-5.77f,.88f,.38f,.37f);
        a.b(INK,-.09f,3.55f,-5.58f,.18f,.65f,.46f);
        a.b(INK,-1.36f,3.43f,-5.49f,2.72f,.18f,.44f);
        a.b(TOOTH,-.83f,3.27f,-5.30f,1.66f,.25f,.46f);
        a.done(3,0,0,NAPE,0);
        // 下颌、舌面和下唇随同一个颌关节转动
        a.b(CHIN,-1.57f,2.54f,-5.04f,3.14f,.59f,3.19f);
        a.b(CHEEK,-1.11f,2.64f,-5.32f,2.22f,.52f,.69f);
        a.b(INK,-1.41f,3.09f,-5.36f,2.82f,.21f,2.83f);
        a.b(MOUTH,-1.29f,3.17f,-5.20f,2.58f,.17f,2.82f);
        a.b(TONGUE,-.95f,3.28f,-5.04f,1.90f,.13f,2.55f);
        for(int s:new int[]{-1,1}){
            a.s(s,BELLY,1.38f,2.69f,-4.43f,.45f,.64f,2.27f);
            a.s(s,EAR,1.39f,3.18f,-4.87f,.34f,.19f,1.83f);
        }
        a.done(4,0,0,3.35f,-2.30f);
        return List.copyOf(a.groups);
    }
    static float segmentTaper(int i){return Math.min(1,(COUNT-i+3)/9f);}
    static float segmentWidth(int i){
        float taper=segmentTaper(i);
        return (1.89f+.085f*(float)Math.sin(i*.47)+.21f*Math.max(0,1-i/4f))*taper;
    }
    static float segmentTop(int i){
        float taper=segmentTaper(i);
        return 4.61f+1.33f*taper+.11f*(float)Math.sin(i*.29);
    }
    static float wingRoot(int i){return segmentWidth(i)*.78f;}
    static float wingSpan(int i){
        float u=i/(float)(COUNT-1);
        float arch=(float)Math.sin(Math.pow(u,.72)*Math.PI);
        return (6.8f+11.2f*arch)*segmentTaper(i)-(i%3==0?.45f:0f);
    }
    static float wingAngle(int segIndex,int side,float age,float flying){
        return side*((.34f-.16f*flying)+(.22f+.56f*flying)*(float)Math.sin(age*(Math.PI/16)-segIndex*.42));
    }
    private static List<Group> body(int i,boolean far){
        var a=new Plan();
        float w=segmentWidth(i);
        float top=segmentTop(i);
        a.b(HIDE,-w,2.38f,-1.536f,w*2,top-2.38f,3.073f);
        a.b(SHOULDER,-w*.86f,top-.64f,-1.47f,1.72f*w,1.03f,2.70f);
        if(!far){
            a.b(BELLY,-w*.76f,1.90f,-1.46f,w*1.52f,.79f,2.86f);
            a.b(RIDGE,-w*.42f,top+.25f,-1.21f,.84f*w,.39f,1.93f);
        }
        for(int s:new int[]{-1,1}) if(!far){
            a.s(s,SHOULDER,w-.18f,3.08f,-1.32f,.36f,1.95f,1.74f);
            a.s(s,BELLY,w-.08f,2.64f,.09f,.21f,.55f,1.13f);
        }
        a.done(0,0,0,0,0);
        for(int s:new int[]{-1,1}){
            float h=w*.74f;
            a.s(s,LEG,h,1.54f,-.83f,1.05f,1.64f,1.35f);
            a.s(s,LEG,h+.66f,far?0:.28f,-.37f,.73f,far?2.13f:1.85f,.94f);
            if(!far){
                a.s(s,SHOULDER,h+.56f,1.45f,-.55f,.98f,.82f,1.27f);
                a.s(s,CLAW,h+.58f,0,-.83f,.94f,.46f,1.56f);
                a.s(s,BELLY,h+.72f,.05f,-1.1f,.58f,.24f,.48f);
            }
            a.done(2,s,s*h,2.52f,0);
            float root=wingRoot(i),dy=top-.55f,span=wingSpan(i),tip=root+span;
            // 翼根节与主前缘翅脉（带金脊高亮）
            a.s(s,RIB,root-.25f,dy-.28f,-1.30f,1.25f,.62f,2.52f);
            a.s(s,RIB,root-.10f,dy-.22f,-1.28f,span*.96f+.10f,.44f,.46f);
            a.s(s,RIDGE,root+.25f,dy+.12f,-1.22f,span*.58f,.20f,.28f);
            // 主宽幅半透青纹翼膜 + 后掠翼尖瓣
            a.s(s,WEB,root+.10f,dy-.10f,-.96f,span*.78f,.18f,2.38f);
            a.s(s,WEB,root+span*.72f,dy-.09f,-.92f,span*.28f,.16f,1.62f);
            if(!far){
                // 多级放射翼肋与后缘薄翼膜，增强大尺寸扇翼层次与飞行破风质感
                a.s(s,RIB,root+.45f,dy-.15f,-.06f,span*.84f,.28f,.24f);
                a.s(s,RIB,root+.55f,dy-.13f,.82f,span*.66f,.24f,.22f);
                a.s(s,WEB,root+.40f,dy-.08f,1.18f,span*.52f,.15f,.58f);
                a.s(s,RIB,tip-span*.22f,dy-.12f,-.84f,span*.20f,.22f,.22f);
            }
            a.done(1,s,s*root,dy,0);
        }
        return List.copyOf(a.groups);
    }
    // 先低头贴近树冠，下颌在咬合两端减速
    static float pitch(float feed){return -.09f*feed;}
    static float angle(int i,Group g,float age,float flying,float feed,float walking){
        return switch(g.kind){
            case 1 -> wingAngle(i,g.side,age,flying);
            case 2 -> -.21f*walking*(float)Math.sin(age*.29-i*.73+g.side*1.57);
            case 3 -> pitch(feed);
            case 4 -> -.37f*feed*feed*(3-2*feed);
            default -> 0;
        };
    }
    // 将线段逆变换回各部位的局部空间，按实时视觉模型精确判定命中（含全部 60 片扇翼）
    static Vec3 clip(CanopyFanbackGiant e,Vec3 from,Vec3 to,float padding){
        float age=e.hitAge(),flight=e.hitFlight(),feed=e.hitFeed(),walk=e.hitWalk();
        double ox=from.x-e.getX(),oy=from.y-e.getY(),oz=from.z-e.getZ();
        double dx=to.x-from.x,dy=to.y-from.y,dz=to.z-from.z;
        double zLo=Math.min(oz,oz+dz)-padding,zHi=Math.max(oz,oz+dz)+padding;
        double best=Double.POSITIVE_INFINITY;
        for(int i=0;i<SEGMENTS.size();i++){
            var seg=SEGMENTS.get(i);
            float zPad=i==0?4.2f:1.5f;
            if(zHi<seg.z()-zPad || zLo>seg.z()+zPad)continue;
            double sz=oz-seg.z();
            for(var g:seg.full()){
                float a=angle(i,g,age,flight,feed,walk);
                double px=ox,py=oy,pz=sz,vx=dx,vy=dy,vz=dz,padY=padding;
                switch(g.kind()){
                    case 1 -> {
                        double c=Math.cos(a),s=Math.sin(a),rx=ox-g.px(),ry=oy-g.py();
                        px=g.px()+rx*c+ry*s;py=g.py()-rx*s+ry*c;
                        vx=dx*c+dy*s;vy=-dx*s+dy*c;
                    }
                    case 2 -> {
                        double sy=1-.63*flight,tx=-g.side()*flight*.94*S,ty=(Math.abs(a)*1.24+flight*.33)*S;
                        double c=Math.cos(a),s=Math.sin(a),ry=oy-ty-g.py(),rz=sz-g.pz();
                        px=ox-tx;py=g.py()+(ry*c+rz*s)/sy;pz=g.pz()-ry*s+rz*c;
                        vy=(dy*c+dz*s)/sy;vz=-dy*s+dz*c;padY=padding/sy;
                    }
                    case 3 -> {
                        double c=Math.cos(a),s=Math.sin(a),ry=oy-g.py(),rz=sz-g.pz();
                        py=g.py()+ry*c+rz*s;pz=g.pz()-ry*s+rz*c;
                        vy=dy*c+dz*s;vz=-dy*s+dz*c;
                    }
                    case 4 -> {
                        double hy=NAPE*S,ah=pitch(feed),ch=Math.cos(ah),sh=Math.sin(ah);
                        double ry1=oy-hy,ly1=hy+ry1*ch+sz*sh,lz1=-ry1*sh+sz*ch;
                        double vy1=dy*ch+dz*sh,vz1=-dy*sh+dz*ch;
                        double c=Math.cos(a),s=Math.sin(a),ry2=ly1-g.py(),rz2=lz1-g.pz();
                        py=g.py()+ry2*c+rz2*s;pz=g.pz()-ry2*s+rz2*c;
                        vy=vy1*c+vz1*s;vz=-vy1*s+vz1*c;
                    }
                    default -> {}
                }
                for(var b:g.blocks()){
                    double hit=entry(b,px,py,pz,vx,vy,vz,padding,padY,padding,Math.min(1,best));
                    if(hit<best){
                        best=hit;
                        if(best==0)return from;
                    }
                }
            }
        }
        return best<=1?from.lerp(to,best):null;
    }
    // 按视觉模型所有构件计算到玩家眼部的真实最近距离，支持在远端翼尖与头尾处近战交互
    static boolean inReach(CanopyFanbackGiant e,Vec3 eye,double range){
        float age=e.hitAge(),flight=e.hitFlight(),feed=e.hitFeed(),walk=e.hitWalk();
        double rangeSq=range*range,ex=eye.x-e.getX(),ey=eye.y-e.getY(),ez=eye.z-e.getZ();
        for(int i=0;i<SEGMENTS.size();i++){
            var seg=SEGMENTS.get(i);
            double zPad=(i==0?4.2:1.5)+range;
            if(Math.abs(ez-seg.z())>zPad)continue;
            double sz=ez-seg.z();
            for(var g:seg.full()){
                float a=angle(i,g,age,flight,feed,walk);
                double px=ex,py=ey,pz=sz,sy=1;
                switch(g.kind()){
                    case 1 -> {
                        double c=Math.cos(a),s=Math.sin(a),rx=ex-g.px(),ry=ey-g.py();
                        px=g.px()+rx*c+ry*s;py=g.py()-rx*s+ry*c;
                    }
                    case 2 -> {
                        sy=1-.63*flight;
                        double tx=-g.side()*flight*.94*S,ty=(Math.abs(a)*1.24+flight*.33)*S;
                        double c=Math.cos(a),s=Math.sin(a),ry=ey-ty-g.py(),rz=sz-g.pz();
                        px=ex-tx;py=g.py()+(ry*c+rz*s)/sy;pz=g.pz()-ry*s+rz*c;
                    }
                    case 3 -> {
                        double c=Math.cos(a),s=Math.sin(a),ry=ey-g.py(),rz=sz-g.pz();
                        py=g.py()+ry*c+rz*s;pz=g.pz()-ry*s+rz*c;
                    }
                    case 4 -> {
                        double hy=NAPE*S,ah=pitch(feed),ch=Math.cos(ah),sh=Math.sin(ah);
                        double ry1=ey-hy,ly1=hy+ry1*ch+sz*sh,lz1=-ry1*sh+sz*ch;
                        double c=Math.cos(a),s=Math.sin(a),ry2=ly1-g.py(),rz2=lz1-g.pz();
                        py=g.py()+ry2*c+rz2*s;pz=g.pz()-ry2*s+rz2*c;
                    }
                    default -> {}
                }
                for(var b:g.blocks()){
                    double bx=Math.max(0,Math.max(b.x()-px,px-(b.x()+b.w())));
                    double by=Math.max(0,Math.max(b.y()-py,py-(b.y()+b.h())))*sy;
                    double bz=Math.max(0,Math.max(b.z()-pz,pz-(b.z()+b.d())));
                    if(bx*bx+by*by+bz*bz<rangeSq)return true;
                }
            }
        }
        return false;
    }
    private static double entry(Box b,double px,double py,double pz,double vx,double vy,double vz,
                                double padX,double padY,double padZ,double limit){
        double enter=0,leave=limit;
        for(int axis=0;axis<3;axis++){
            double at=axis==0?px:axis==1?py:pz;
            double step=axis==0?vx:axis==1?vy:vz;
            double lo=axis==0?b.x()-padX:axis==1?b.y()-padY:b.z()-padZ;
            double hi=axis==0?b.x()+b.w()+padX:axis==1?b.y()+b.h()+padY:b.z()+b.d()+padZ;
            if(Math.abs(step)<1e-8){
                if(at<lo || at>hi)return Double.POSITIVE_INFINITY;
                continue;
            }
            double t0=(lo-at)/step,t1=(hi-at)/step;
            enter=Math.max(enter,Math.min(t0,t1));
            leave=Math.min(leave,Math.max(t0,t1));
            if(enter>leave)return Double.POSITIVE_INFINITY;
        }
        return enter;
    }
}
