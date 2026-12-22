package cn.miststar;

import net.minecraft.util.RandomSource;

// 以实际方块为尺度选址，避免河流噪声在缓变处把整片平原拉成同一座谷
record ValleyShape(int x,int z,double length,double width,double angle,boolean wet,double phase) {
    interface Field { double at(int i,int x,int z); }

    static ValleyShape pick(int cx,int cz,Field field) {
        int u=cx*384+192,v=cz*384+192;
        long salt=Double.doubleToLongBits(field.at(3,u,v));
        var random=RandomSource.create(salt ^ (long)cx*341873128712L ^ (long)cz*132897987541L);
        int x=u+random.nextInt(125)-62,z=v+random.nextInt(125)-62;
        var p=Geography.sample(x,z,field.at(0,x,z),field.at(1,x,z),field.at(2,x,z),field.at(3,x,z),
                field.at(4,x,z),field.at(5,x,z),field.at(6,x,z),field.at(7,x,z));
        if (p.x()>=-500 || p.x()<=-6800 || p.z()<500 || p.z()>5400 || p.continentalness()<.55
                || p.temperature()<-.19 || p.temperature()>.30 || Math.abs(p.humidity())>.42 || p.weight()>0) return null;
        return new ValleyShape(x,z,60+random.nextInt(35),28+random.nextInt(15),
                random.nextDouble()*Math.PI,random.nextBoolean(),random.nextDouble()*2*Math.PI);
    }

    private static double ease(double a,double b,double x) {
        double t=Math.clamp((x-a)/(b-a),0,1);
        return t*t*(3-2*t);
    }

    Geography.Sample apply(int px,int pz,Geography.Sample p,double detail) {
        int dx=px-x,dz=pz-z;
        if (Math.abs(dx)>124 || Math.abs(dz)>124) return p;
        double c=Math.cos(angle),s=Math.sin(angle);
        double u=dx*c+dz*s,v=dz*c-dx*s;
        double along=u/length;
        double bend=5*(Math.sin(phase+along*3)-Math.sin(phase))+2*Math.sin(u/12);
        double lateral=v-bend;
        double span=width*(1+.095*Math.sin(phase+u/15)+.07*detail);
        double edge=Math.hypot(along,lateral/span);
        if (edge>=1.22) return p;
        // 两壁高低错落，谷口沿纵向开放，外缘回落到普通地形
        double blend=1-ease(1,1.22,edge);
        double bank=Math.abs(lateral)/span;
        double rock=ease(.36,.67,bank)*(1-ease(.76,1.18,bank));
        double cliff=(33+7*Math.sin(phase+u/26+Math.signum(lateral))+9*detail)*rock;
        double floor=67.5+1.6*detail+1.1*Math.sin(phase+u/21);
        double y=floor+cliff;
        if (wet) {
            double stream=Math.abs(lateral-2*Math.sin(u/10));
            double channel=(1-ease(1.85,4.25+.4*Math.sin(phase+u/13),stream))*(1-ease(.72,.90,Math.abs(along)));
            y+=(59.8-y)*channel;
        }
        // 气候只标记谷内，外围渐变带保留原群系。沿岸位置供万象仪挑选落点
        double marker=edge<=1?1.18-.11*edge:p.continentalness();
        double distance=edge<=1?Math.max(.12*bank,.10*ease(.60,.99,Math.abs(along))):p.ridges();
        return new Geography.Sample(p.x(),p.z(),p.temperature(),p.humidity(),marker,p.erosion(),distance,
                blend,y,p.ice(),p.crater());
    }
}
