package cn.miststar;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

enum Planets {
    NIE("nie",.61,0,.73f,-69,22), CHI("chi",.61,Math.PI,.86f,-69,22),
    CANG("cang",1.68,1.2,1.65f,54,13), JIE("jie",2.35,3.8,1.02f,-154,17),
    QIONG("qiong",3.46,5.1,1.23f,83,23), YU("yu",5.2,2.6,.78f,-116,15);

    final String key;
    final ResourceLocation image;
    final float width;
    private final double radius,epoch,rate,tilt;
    private final Orbits.Track track;

    Planets(String key,double radius,double epoch,float width,double heading,double inclination) {
        this.key=key;
        this.radius=radius;
        this.epoch=epoch;
        this.width=width;
        rate=Math.PI*2/96*(Math.pow(radius,-1.5)-1);
        tilt=Math.toRadians(inclination);
        track=new Orbits.Track(heading);
        image=ResourceLocation.fromNamespaceAndPath("miststar","textures/gui/"+key+".png");
    }

    static boolean isPlanet(String key) {
        for (var planet:values()) if (planet.key.equals(key)) return true;
        return false;
    }

    // 以岚星轨道为单位，先在各自轨道面求日心矢量，涅、炽始终相隔半周
    Vec3 heliocentric(double days,float sun) {
        double a=epoch+days*rate;
        double longitude=Math.atan2(Math.sin(a)*Math.cos(tilt),Math.cos(a));
        double latitude=Math.asin(Math.sin(a)*Math.sin(tilt));
        return track.direction(sun+longitude,latitude).scale(-radius);
    }

    Orbits.Position at(double days,float sun) {
        var solar=new Vec3(-Math.sin(sun),Math.cos(sun),0);
        var line=solar.add(heliocentric(days,sun)).normalize();
        // 倾斜轨道上经度重合时仍可能相隔很远，按真实夹角避开日面
        if (line.y<=.015 || line.dot(solar)>Math.cos(.155)) return null;
        return Orbits.Position.from(line,width,0);
    }

    static Orbits observer(Level level) {
        if (!Transit.lunar(level)) return null;
        return Orbits.valueOf(level.dimension().location().getPath().toUpperCase(java.util.Locale.ROOT));
    }

    // 从卫星看母星与其余卫星，按周期推算相对轨道半径
    static Orbits.Position moon(Orbits body,Orbits site,double days,float sun) {
        if (site==null) return body.at(days,sun);
        var center=site.at(days,sun);
        Vec3 offset=site.vector(center).scale(-1);
        if (body==null) return Orbits.Position.from(offset,36/centerDistance(site),0);
        var target=body.at(days,sun);
        offset=offset.add(body.vector(target));
        return Orbits.Position.from(offset,(float)(target.size()*centerDistance(body)/offset.length()),0);
    }

    static float centerDistance(Orbits moon) {
        return switch(moon) { case SHUANGLIN -> 1; case GANGLI -> 1.58f; case QINGSHANG -> 2.4f; };
    }

    static boolean hit(Vec3 dir,Orbits.Position p,float size) {
        var local=Survey.orbit(p).invert().transformDirection(dir.toVector3f());
        return local.y>0 && Math.max(Math.abs(local.x),Math.abs(local.z))<=local.y*size*.01f;
    }
}
