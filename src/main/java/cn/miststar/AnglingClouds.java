package cn.miststar;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
final class AnglingClouds {
    private static final Map<Integer,Drift> ACTIVE=new HashMap<>();
    private record Puff(float x,float z,float y,float size,float height,float phase,float density) {}

    private static final class Drift {
        final Vec3 center;
        final List<Puff> puffs=new ArrayList<>();
        long last,start;
        int fight,quarry;
        Drift(SpinningPackets.Bank data) {
            center=new Vec3(data.x(),data.y(),data.z());
            var random=new Random(data.hook());
            // 每簇共用一股气流，深层宽厚，表层云头向外逐渐抬高
            for (int layer=0;layer<3;layer++) {
                float scale=layer==0?6.7f:layer==1?3.8f:1.35f;
                for (int i=0;i<52;i++) {
                    float theta=i*2.39996f;
                    float radius=scale*1.04f*Mth.sqrt(i);
                    float x=Mth.sin(theta)*radius,z=Mth.cos(theta)*radius;
                    float y=layer==0?-6:layer==1?-2.4f:-.25f;
                    y+=(random.nextFloat()-.46f)*scale*.69f+radius*.066f;
                    float phase=random.nextFloat()*Mth.TWO_PI;
                    for (int k=0;k<4;k++) {
                        float size=scale*(k==0?1.78f:.45f+random.nextFloat()*.58f);
                        puffs.add(new Puff(x+(k==0?0:random.nextFloat()*2-1)*scale,
                                z+(k==0?0:random.nextFloat()*2-1)*scale,
                                y+(k==0?0:random.nextFloat()*.85f)*scale,size,
                                size*(.18f+random.nextFloat()*.26f),phase,k==0?.89f:.65f));
                    }
                }
            }
        }
    }

    static void receive(SpinningPackets.Bank data) {
        var level=Minecraft.getInstance().level;
        if (level==null) return;
        var field=ACTIVE.computeIfAbsent(data.hook(),key->new Drift(data));
        field.last=level.getGameTime();
        field.start=field.last-data.ticks()-Math.max(0,data.fight()-1);
        if (field.fight==0 && data.fight()==1) spray(level,field.center);
        field.fight=data.fight();
        field.quarry=data.quarry();
    }

    @SubscribeEvent static void tick(ClientTickEvent.Post event) {
        if (ACTIVE.isEmpty()) return;
        var level=Minecraft.getInstance().level;
        if (level==null) ACTIVE.clear();
        else if (!Minecraft.getInstance().isPaused()) {
            long now=level.getGameTime();
            ACTIVE.values().removeIf(field->now-field.last>=68);
            for (var field:ACTIVE.values()) {
                if (now-field.last>15 || now%2!=0 || Minecraft.getInstance().gameRenderer.getMainCamera()
                        .getPosition().distanceToSqr(field.center)>42*42) continue;
                // 近处细云丝随气流靠拢，偶尔有光点从云顶升起
                var r=level.random;
                double a=r.nextDouble()*Math.PI*2;
                double radius=1.1+r.nextDouble()*6;
                double x=Math.cos(a),z=Math.sin(a);
                var at=field.center.add(x*radius,.25+r.nextDouble()*.65,z*radius);
                level.addParticle(ParticleTypes.CLOUD,at.x,at.y,at.z,-x*.08-z*.04,.006,-z*.08+x*.04);
                if (now%6==0) level.addParticle(ParticleTypes.END_ROD,at.x,at.y+.2,at.z,
                        -z*.024,.021+r.nextFloat()*.026,x*.024);
            }
        }
    }

    private static void spray(ClientLevel level,Vec3 at) {
        var r=level.random;
        for (int i=0;i<36;i++) {
            double angle=r.nextDouble()*Math.PI*2;
            double speed=.06+r.nextDouble()*.34;
            double x=Math.cos(angle),z=Math.sin(angle);
            level.addParticle(i%3==0?ParticleTypes.END_ROD:ParticleTypes.CLOUD,
                    at.x+x*.45,at.y+.4,at.z+z*.45,x*speed,.065+r.nextDouble()*.28,z*speed);
        }
    }

    @SubscribeEvent static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ClientLevel) ACTIVE.clear();
    }

    private static float smooth(float t) {
        t=Mth.clamp(t,0,1);
        return t*t*(3-2*t);
    }

    @SubscribeEvent static void render(RenderLevelStageEvent event) {
        if (ACTIVE.isEmpty() || event.getStage()!=RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        var level=Minecraft.getInstance().level;
        if (level==null) return;
        var eye=event.getCamera().getPosition();
        float partial=event.getPartialTick().getGameTimeDeltaPartialTick(false);
        float sun=level.getSunAngle(partial);
        float light=smooth((Mth.cos(sun)+.3f)*1.55f);
        float sunset=1-smooth(Math.abs(Mth.cos(sun)-.05f)*3.8f);
        var buf=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_COLOR);
        for (var field:ACTIVE.values()) {
            if (!event.getFrustum().isVisible(new AABB(field.center,field.center).inflate(58,18,58))) continue;
            float elapsed=level.getGameTime()-field.last+partial;
            float fade=1-smooth((elapsed-12)/56);
            float age=level.getGameTime()-field.start+partial;
            float fight=field.fight==0?0:field.fight+elapsed;
            Vec3 target=field.center;
            if (field.quarry!=0 && level.getEntity(field.quarry) instanceof net.minecraft.world.entity.Mob mob)
                target=mob.getPosition(partial);
            var offset=field.center.subtract(eye);
            fade*=1-smooth(((float)offset.length()-60)/20);
            if (fade>0) draw(buf,field,offset,target.subtract(field.center),age,fade,fight,light,sunset);
        }
        var mesh=buf.build();
        if (mesh==null) return;
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferUploader.drawWithShader(mesh);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        RenderSystem.depthMask(true);
    }

    private static void draw(BufferBuilder buf,Drift field,Vec3 offset,Vec3 quarry,float age,float fade,
                             float fight,float light,float sunset) {
        float arrival=smooth(age/53);
        float burst=fight>0?1-smooth(fight/32):0;
        float swirl=fight>0?burst:field.quarry==0?0:smooth((age%80-55)/25);
        float red=91+157*light+33*sunset,green=110+141*light-18*sunset,blue=164+91*light-49*sunset;
        for (var p:field.puffs) {
            float d=Mth.sqrt(p.x*p.x+p.z*p.z);
            float phase=p.phase+age*.024f;
            float growth=smooth((age-Math.min(16,d*.4f)-p.phase*1.4f)/36);
            float spread=1+(1-arrival)*.65f+(1-fade)*.45f;
            float x=p.x*spread+Mth.sin(phase)*p.size*.26f;
            float z=p.z*spread+Mth.cos(phase*.83f)*p.size*.29f;
            float y=p.y+Mth.sin(phase)*p.height*.36f-(1-growth)*2;
            float local=1-smooth(d/9);
            if (local>0) {
                float turn=local*(.36f*swirl+burst*.62f);
                float cos=Mth.cos(turn),sin=Mth.sin(turn);
                float drift=1+local*burst*.9f;
                float oldX=x;
                x=(x*cos-z*sin)*drift;
                z=(z*cos+oldX*sin)*drift;
                y+=local*(swirl*.5f+Mth.sin(d*1.7f-age*.18f)*.19f);
            }
            float dx=x-(float)quarry.x,dz=z-(float)quarry.z;
            float hole=fight>0?1-smooth((Mth.sqrt(dx*dx+dz*dz)-1)/4):0;
            float swell=1-smooth(Mth.sqrt(dx*dx+dz*dz)/5);
            y+=fight>0?-hole*1.6f:swell*swirl*.82f;
            if (d<3 && fight==0) y+=.23f*(1-d/3);
            float size=p.size*(.57f+.43f*growth);
            float px=(float)offset.x+x,py=(float)offset.y+y,pz=(float)offset.z+z;
            float near=smooth((Mth.sqrt(px*px+py*py+pz*pz)-size)/3);
            float alpha=p.density*fade*growth*near*(1-hole*.76f)*(1-.45f*smooth((d-25)/18));
            if (alpha<.015f) continue;
            float shade=Mth.clamp(1+y*.039f+.028f*Mth.sin(p.phase),.64f,1.02f);
            if (fight==0) shade*=1-.17f*swell*swirl;
            box(buf,px,py,pz,size,p.height,size*.86f,red,green,blue,shade,alpha);
        }
        // 浮漂下方的云絮向心回旋，破云时沿气环扬起再散落
        for (int i=0;i<68;i++) {
            float phase=i*2.39996f;
            float seed=(i*73%101)/101f;
            float t=(seed+age*(.004f+.005f*(i%7)/7))%1;
            float distance=(1-t)*(2.6f+2.2f*seed);
            float lift=0;
            if (burst>0) {
                distance+=fight*(.06f+.13f*seed);
                lift=fight*(.11f+.23f*seed)-.012f*fight*fight;
            }
            float theta=phase+t*2+swirl+seed*.8f;
            float x=distance*Mth.sin(theta),z=distance*Mth.cos(theta);
            float y=.36f+.38f*Mth.sin(phase+age*.05f)+lift;
            float scale=(.055f+.135f*t)*(1+burst);
            float alpha=fade*smooth(age/12)*Mth.sin(t*Mth.PI)*(.31f+.46f*swirl);
            box(buf,(float)offset.x+x,(float)offset.y+y,(float)offset.z+z,
                    scale,scale*.42f,scale*.63f,red,green,blue,1.06f,alpha);
        }
    }

    private static int tint(float r,float g,float b,float shade,float alpha) {
        return ((int)(255*alpha)<<24)|(Math.min(255,(int)(r*shade))<<16)
                |(Math.min(255,(int)(g*shade))<<8)|Math.min(255,(int)(b*shade));
    }

    private static void box(BufferBuilder b,float x,float y,float z,float w,float h,float depth,
                            float r,float g,float blue,float shade,float alpha) {
        float l=x-w,u=x+w,n=z-depth,f=z+depth,top=y+h,base=y-h;
        float flat=y<0?top:base;
        int c=tint(r,g,blue,shade*(y<0?1:.68f),alpha);
        b.addVertex(l,flat,n).setColor(c);
        b.addVertex(u,flat,n).setColor(c);
        b.addVertex(u,flat,f).setColor(c);
        b.addVertex(l,flat,f).setColor(c);
        if (Math.abs(x)>w) side(b,x>0?l:u,n,x>0?l:u,f,top,base,r,g,blue,shade*.91f,alpha);
        if (Math.abs(z)>depth) side(b,l,z>0?n:f,u,z>0?n:f,top,base,r,g,blue,shade*.84f,alpha);
    }

    private static void side(BufferBuilder b,float x,float z,float x2,float z2,float top,float base,
                             float r,float g,float blue,float shade,float alpha) {
        int upper=tint(r,g,blue,shade,alpha),lower=tint(r,g,blue,shade*.81f,alpha*.75f);
        b.addVertex(x,top,z).setColor(upper);
        b.addVertex(x2,top,z2).setColor(upper);
        b.addVertex(x2,base,z2).setColor(lower);
        b.addVertex(x,base,z).setColor(lower);
    }
}
