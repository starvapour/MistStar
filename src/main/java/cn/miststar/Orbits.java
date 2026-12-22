package cn.miststar;

import net.minecraft.world.phys.Vec3;

enum Orbits {
    SHUANGLIN(3.719,.066,9,24,56,14,8),
    GANGLI(7.413,.13,23,146,195,9.5,123),
    QINGSHANG(13.857,.19,36,273,231,5.8,-24);

    static boolean obscured(Orbits site) {
        return site==GANGLI || site==QINGSHANG;
    }

    private static final double TAU = Math.PI*2;
    private final double period, eccentricity, inclination, node, epoch, radius;
    private final Track track;

    Orbits(double period,double eccentricity,double inclination,double node,double epoch,double radius,double heading) {
        this.period=period;
        this.eccentricity=eccentricity;
        this.inclination=Math.toRadians(inclination);
        this.node=Math.toRadians(node);
        this.epoch=Math.toRadians(epoch);
        this.radius=radius;
        track=new Track(heading);
    }

    // 沿天顶轴转动整个日行圈，保留地平线和中天高度，超过直角时东西分量反向
    record Track(double cos,double sin) {
        Track(double heading) { this(Math.cos(Math.toRadians(heading)),Math.sin(Math.toRadians(heading))); }
        Vec3 direction(double angle,double latitude) {
            double r=Math.cos(latitude),x=-Math.sin(angle)*r,z=-Math.sin(latitude);
            return new Vec3(x*cos+z*sin,Math.cos(angle)*r,z*cos-x*sin);
        }
    }

    record Position(float angle,float latitude,float size,int phase) {
        static Position from(Vec3 v,float size,int phase) {
            return new Position((float)Math.atan2(-v.x,v.y),(float)Math.atan2(-v.z,Math.hypot(v.x,v.y)),size,phase);
        }
        boolean hidden(float sun) {
            return phase==8 && Math.cos(angle-sun)*Math.cos(latitude)>=Math.cos(.20);
        }
        double elevation() { return Math.cos(angle)*Math.cos(latitude); }
    }

    Vec3 vector(Position pos) {
        return new Vec3(Survey.orbit(pos).transformDirection(new org.joml.Vector3f(0,1,0)))
                .scale(Planets.centerDistance(this)*radius/pos.size);
    }

    Position at(double days,double sun) {
        // 由平均近点角解偏近点角，近地点运动更快且视直径更大
        double mean=epoch+TAU*((days%period)/period);
        double e=mean;
        for (int i=0;i<4;i++) e-=(e-eccentricity*Math.sin(e)-mean)/(1-eccentricity*Math.cos(e));
        double x=Math.cos(e)-eccentricity;
        double y=Math.sqrt(1-eccentricity*eccentricity)*Math.sin(e);
        double distance=1-eccentricity*Math.cos(e);
        // 轨道面投影到日行坐标，交点缓慢退行
        double longitude=node-TAU*(days%(period*47))/(period*47)+Math.atan2(y*Math.cos(inclination),x);
        double latitude=Math.asin(y*Math.sin(inclination)/distance);
        double separation=Math.acos(Math.max(-1,Math.min(1,Math.cos(longitude)*Math.cos(latitude))));
        int phase=Math.floorMod((int)Math.round((Math.PI-separation)*Math.signum(Math.sin(longitude))*8/Math.PI),16);
        return Position.from(track.direction(sun-longitude,latitude),(float)(radius/distance),this==SHUANGLIN ? phase : 0);
    }
}
