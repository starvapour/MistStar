package cn.miststar;

import net.neoforged.neoforge.client.event.ClientTickEvent;
import java.util.Arrays;
import cn.miststar.weather.*;
import static cn.miststar.weather.WeatherKind.*;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.*;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FogType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import org.joml.Matrix4f;

/** Bounded camera-local precipitation, independent of the vanilla weather timer. */
@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class WeatherView {
    private static final float[] values=new float[WeatherSample.KINDS.length];
    private static final float[] targets=values.clone();
    private static final int R=11,SIDE=2*R+1;
    private static int[] roof=new int[SIDE*SIDE],spare=new int[SIDE*SIDE];
    private static long roofTick;
    private static double drift;
    private static float wind;
    private static final BlockPos[] mistBed=new BlockPos[49];
    private static BlockPos mistCenter;
    private static int centerX,centerZ,expires;
    private static java.lang.ref.WeakReference<ClientLevel> world=new java.lang.ref.WeakReference<>(null);

    private static WeatherSample ambient=new WeatherSample();
    static boolean rainingAt(net.minecraft.world.level.Level level,BlockPos top) {
        // 屋里仍能看见外面的雨。用未平滑的同步强度和当前柱顶判断本人是否淋雨。
        return world.get()==level && expires>0 && ambient.rain() && level.hasChunkAt(top)
                && level.getHeight(Heightmap.Types.MOTION_BLOCKING,top.getX(),top.getZ())<=top.getY();
    }
    static boolean visibleSky(net.minecraft.world.level.Level level,BlockPos pos) {
        return LocalWeather.precipitation(level,pos)==net.minecraft.world.level.biome.Biome.Precipitation.NONE
                && (world.get()!=level || !ambient.obscure());
    }
    static WeatherPhysics.Track track;
    static void receive(ResourceLocation dim,byte[] data,WeatherPhysics.Track route,boolean override) {
        var w=Minecraft.getInstance().level;
        if (w==null || !w.dimension().location().equals(dim) || data.length!=targets.length) return;
        if (w!=world.get()) reset(w);
        for (int i=0;i<data.length;i++) targets[i]=Mth.clamp(data[i]*.01f,0,1);
        ambient=new WeatherSample();
        for (var kind:WeatherSample.KINDS) ambient.add(kind,targets[kind.ordinal()]);
        WeatherControl.mask(override?w:null);
        track=route;
        if (track==null) GroundStorm.clear();
        expires=120;
    }
    private static void reset(ClientLevel w) {
        WeatherControl.mask(null);
        world=new java.lang.ref.WeakReference<>(w);
        Arrays.fill(values,0);
        Arrays.fill(targets,0); ambient=new WeatherSample();
        Arrays.fill(roof,Integer.MAX_VALUE);
        roofTick=Long.MIN_VALUE;
        drift=wind=0;
        mistCenter=null;
        centerX=centerZ=Integer.MIN_VALUE;
        track=null;
        GroundStorm.clear();
        expires=0;
    }
    static WeatherKind current() {
        if (world.get()!=Minecraft.getInstance().level) return null;
        WeatherKind best=null;
        for (var k:WeatherSample.KINDS) {
            if (targets[k.ordinal()]<=0) continue;
            if (best==null || priority(k)>priority(best) || priority(k)==priority(best)
                    && targets[k.ordinal()]>targets[best.ordinal()]) best=k;
        }
        return best;
    }
    private static int priority(WeatherKind k) {
        return switch(k) {
            case RADIATION, WARMTH -> 0;
            case SEA_FOG, DAWN_FOG, CLOUD_RAIN, CANOPY_RAIN -> 1;
            case STAR_THUNDER -> 2;
            default -> 3;
        };
    }
    static float strength(WeatherKind k) { return values[k.ordinal()]; }
    private static float lightning() { return Math.max(strength(VORTEX),Math.max(strength(THUNDERHEAD),strength(OCEAN_STORM))); }
    private static float rain() { return Math.max(Math.max(strength(TORNADO),strength(CANOPY_RAIN)),Math.max(lightning(),strength(CLOUD_RAIN))); }
    private static float veil() { return Math.max(strength(SANDSTORM),strength(BLIZZARD)); }
    static float pollenDrift() { return Math.min(.25f,wind*2); }
    static float clearSky() { return Math.max(0,1-Math.max(Math.max(veil(),rain()),strength(DAWN_FOG))*1.4f); }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        var mc=Minecraft.getInstance();
        var w=mc.level;
        if (w!=world.get()) reset(w);
        if (mc.player==null || w==null || mc.isPaused()) return;
        if (expires>0 && --expires==0) { Arrays.fill(targets,0); ambient=new WeatherSample(); track=null; GroundStorm.clear(); WeatherControl.mask(null); }
        for (int i=0;i<values.length;i++) values[i]=Mth.approach(values[i],targets[i],.065f);
        if (strength(DAWN_FOG)>0) mistTick(w,mc.gameRenderer.getMainCamera().getBlockPosition());
        else mistCenter=null;
        if (Math.max(Math.max(veil(),rain()),strength(FIRE_RAIN))<=0) return;
        var pos=mc.gameRenderer.getMainCamera().getBlockPosition();
        long now=w.getGameTime();
        drift+=wind;
        wind=strength(BLIZZARD)>0?.32f:strength(SANDSTORM)>0?.46f:strength(CANOPY_RAIN)>0?.009f:.045f+.09f*lightning();
        if (now%160==1 && lightning()>.22f)
            w.playLocalSound(pos,SoundEvents.LIGHTNING_BOLT_THUNDER,SoundSource.WEATHER,.65f*lightning(),.73f,false);
        if (now%14==0 && rain()>.08f)
            w.playLocalSound(pos,SoundEvents.WEATHER_RAIN,SoundSource.WEATHER,.28f*rain(),.9f,false);
        if (now%39==0 && veil()>.09f)
            w.playLocalSound(pos,SoundEvents.ELYTRA_FLYING,SoundSource.WEATHER,.38f*veil(),.62f,false);
        if (now%30==0 && strength(FIRE_RAIN)>.15f)
            w.playLocalSound(pos,SoundEvents.FIRE_AMBIENT,SoundSource.WEATHER,.5f*strength(FIRE_RAIN),1.1f,false);
    }
    // 以本帧相机为中心平移高度缓存，只查新进入视野的列，定期复查屋顶变化
    private static void updateRoof(ClientLevel w,BlockPos pos) {
        long now=w.getGameTime();
        boolean refresh=roofTick==Long.MIN_VALUE || now<roofTick || now!=roofTick;
        if (!refresh && centerX==pos.getX() && centerZ==pos.getZ()) return;
        var q=new BlockPos.MutableBlockPos();
        for (int i=0;i<roof.length;i++) {
            int x=pos.getX()+i%SIDE-R,z=pos.getZ()+i/SIDE-R;
            int oldX=x-centerX+R,oldZ=z-centerZ+R;
            if (!refresh && oldX>=0 && oldX<SIDE && oldZ>=0 && oldZ<SIDE) {
                spare[i]=roof[oldZ*SIDE+oldX];
            } else {
                spare[i]=w.hasChunkAt(q.set(x,pos.getY(),z))?w.getHeight(Heightmap.Types.MOTION_BLOCKING,x,z):Integer.MAX_VALUE;
            }
        }
        int[] swap=roof;
        roof=spare;
        spare=swap;
        centerX=pos.getX();
        centerZ=pos.getZ();
        if (refresh) roofTick=now;
    }
    @SubscribeEvent public static void fog(ViewportEvent.RenderFog e) {
        if (e.getType()!=FogType.NONE) return;
        float grove=strength(DAWN_FOG);
        float f=Math.max(strength(SEA_FOG),Math.max(veil(),rain()*.61f));
        if ((f<=0 && grove<=0) || e.getFarPlaneDistance()<=14) return;
        float end=Math.min(e.getFarPlaneDistance(),17+85*(1-f));
        float far=Mth.lerp(f,e.getFarPlaneDistance(),end);
        // Sparse groves leave long sight lines while dense ones close in between trunks
        if (grove>0) far=far/(1+far*grove*grove*.2f);
        e.setFarPlaneDistance(far);
        e.setNearPlaneDistance(Math.min(e.getNearPlaneDistance(),e.getFarPlaneDistance()*.12f));
        e.setCanceled(true);
    }
    @SubscribeEvent public static void tint(ViewportEvent.ComputeFogColor e) {
        if (e.getCamera().getFluidInCamera()!=FogType.NONE) return;
        float grove=strength(DAWN_FOG);
        float f=Math.max(Math.max(grove,strength(SEA_FOG)),Math.max(veil(),rain()*.72f));
        if (f==0) return;
        int tint=grove==f?0xd4e7d9:strength(SEA_FOG)>.05f?0xd6e4ea:strength(SANDSTORM)>.01f?0xc3864b:strength(BLIZZARD)>.01f?0xc1d3e1:0x52617c;
        float light=.37f+.63f*Minecraft.getInstance().level.getSkyDarken(1);
        e.setRed(Mth.lerp(f,e.getRed(),(tint>>16)*light/255));
        e.setGreen(Mth.lerp(f,e.getGreen(),((tint>>8)&255)*light/255));
        e.setBlue(Mth.lerp(f,e.getBlue(),(tint&255)*light/255));
    }

    // The client heightmap includes the canopy, so locate the forest floor from below the branches
    private static void mistTick(ClientLevel w,BlockPos p) {
        long t=w.getGameTime();
        if (mistCenter==null || !mistCenter.closerThan(p,2) || t%10==0) {
            mistCenter=p.immutable();
            var q=new BlockPos.MutableBlockPos();
            for (int i=0;i<mistBed.length;i++) {
                int x=(Math.floorDiv(p.getX(),3)+i%7-3)*3,z=(Math.floorDiv(p.getZ(),3)+i/7-3)*3;
                mistBed[i]=null;
                if (!w.hasChunkAt(q.set(x,p.getY(),z))) continue;
                for (int y=p.getY()+1;y>=p.getY()-6;y--) {
                    var state=w.getBlockState(q.setY(y));
                    if (!state.blocksMotion() && state.getFluidState().isEmpty()) continue;
                    if (!state.is(net.minecraft.tags.BlockTags.LEAVES)) mistBed[i]=q.above();
                    break;
                }
            }
        }
        if (t%27==0 && w.random.nextFloat()<strength(DAWN_FOG)) {
            var drip=mistBed[w.random.nextInt(mistBed.length)];
            if (drip!=null) w.playLocalSound(drip,SoundEvents.POINTED_DRIPSTONE_DRIP_WATER,
                    SoundSource.WEATHER,.36f,.85f+w.random.nextFloat()*.35f,false);
        }
    }

    // Low ribbons of condensation drift between tree trunks and thin at both edges
    private static void mist(RenderLevelStageEvent event,ClientLevel w) {
        var eye=event.getCamera().getPosition();
        float t=(w.getGameTime()%24000+event.getPartialTick().getGameTimeDeltaPartialTick(false))*Mth.TWO_PI/24000;
        float light=.37f+.63f*w.getSkyDarken(1);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        var b=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_COLOR);
        var m=new Matrix4f();
        for (var p:mistBed) {
            if (p==null) continue;
            float x=(float)(p.getX()+.5-eye.x),z=(float)(p.getZ()+.5-eye.z);
            float fade=1-(x*x+z*z)/64;
            if (fade<=0) continue;
            float phase=(p.hashCode()&1023)*.062f;
            float drift=phase+t*34;
            float opacity=strength(DAWN_FOG)*fade*(.095f+.059f*Mth.sin(phase+t*57));
            float y=(float)(p.getY()-eye.y)+.7f+.43f*Mth.cos(drift);
            float dx=Mth.cos(phase),dz=Mth.sin(phase);
            for (int i=0;i<6;i++) for (int side=-1;side<=1;side+=2) {
                for (int j=0;j<4;j++) {
                    float u=i+(j==1 || j==2?1:0)-3f;
                    float wave=.35f*Mth.sin(u+drift);
                    float h=y+wave+(j<2?0:side*(.9f-.06f*u*u));
                    float d=u+Mth.sin(drift);
                    b.addVertex(m,x+dx*d-dz*wave,h,z+dz*d+dx*wave)
                            .setColor(.87f*light,light,.94f*light,j<2?opacity*(1-u*u/9):0);
                }
            }
        }
        var mesh=b.build();
        if (mesh!=null) BufferUploader.drawWithShader(mesh);
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    private static float fract(float x) { return x-Mth.floor(x); }
    @SubscribeEvent public static void render(RenderLevelStageEvent e) {
        var level=world.get();
        if (e.getStage()==RenderLevelStageEvent.Stage.AFTER_SKY && level!=null && WeatherControl.masked(level)
                && level.dimension()==net.minecraft.world.level.Level.OVERWORLD && !Transit.home(level)
                && e.getCamera().getFluidInCamera()==FogType.NONE) {
            RenderSystem.enableBlend();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            var view=new Matrix4f().rotation(e.getCamera().rotation()).transpose();
            float partial=e.getPartialTick().getGameTimeDeltaPartialTick(false);
            WeatherSky.draw(view,level,partial,level.getSunAngle(partial),MistSky.NOISE);
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.disableBlend();
        }
        if (e.getStage()!=RenderLevelStageEvent.Stage.AFTER_PARTICLES || e.getCamera().getFluidInCamera()!=FogType.NONE
                || world.get()==null || world.get()!=Minecraft.getInstance().level) return;
        if (strength(DAWN_FOG)>0 && mistCenter!=null) mist(e,level);
        if (track!=null) GroundStorm.draw(e,track);
        float fire=strength(FIRE_RAIN),snow=strength(BLIZZARD),dust=strength(SANDSTORM);
        float power=Math.max(Math.max(fire,veil()),rain());
        if (power<=0) return;
        var w=world.get();
        if (w==null || Minecraft.getInstance().level!=w) return;
        var eye=e.getCamera().getPosition();
        updateRoof(w,e.getCamera().getBlockPosition());
        float partial=e.getPartialTick().getGameTimeDeltaPartialTick(false);
        float t=w.getGameTime()%24000+partial;
        // 在上风方向取样，让粒子种子和轨迹固定在世界中，不随相机跨格重新洗牌
        double offset=drift+wind*partial;
        int columns=(int)Math.round(offset);
        float fraction=(float)(offset-columns);
        int color=fire>0?0xff8b24:snow>0?0xe6f4ff:dust>0?0xfaaf60:0x9bc1f9;
        float light=fire>0?1:.42f+.58f*w.getSkyDarken(1);
        int limit=fire>0?1:snow>0?4:2;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        var b=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_COLOR);
        var m=new Matrix4f();
        for (int i=0;i<roof.length;i++) {
            int cx=centerX+i%SIDE-R,cz=centerZ+i/SIDE-R;
            int seed=((cx-columns)*73428767)^(cz*912931);
            float x=(float)(cx-eye.x),z=(float)(cz-eye.z);
            for (int layer=0;layer<limit;layer++) {
                int h=seed+layer*534751;
                h=(h^(h>>>16))*0x45d9f3b;
                float a=(h&1023)*.0009765625f,q=((h>>10)&1023)*.0009765625f;
                float phase=fract(a-t*(snow>0?.009f:dust>0?.004f:fire>0?.02f:.039f)-(float)eye.y/14);
                float y=phase*14-6;
                float xx=x+q+fraction+(snow>0?.16f*Mth.sin(t*.1f+a*32):0);
                float zz=z+fract(a*3);
                int ix=Mth.floor(xx+eye.x)-centerX+R;
                if (ix<0 || ix>=SIDE || y+eye.y<roof[i/SIDE*SIDE+ix]) continue;
                float r=xx*xx+zz*zz;
                if (r>109 || r<.4f) continue;
                float width=(fire>0?.029f:snow>0?.019f:.009f)*Mth.invSqrt(r);
                float alpha=power*(1-r/115)*(fire>0?.9f:snow>0?.79f:.46f);
                float dx=wind*(snow>0?.22f:dust>0?.83f:.55f);
                float height=snow>0?.052f:dust>0?.03f:fire>0?.34f:strength(CANOPY_RAIN)>0?.23f:.52f;
                // 风斜吹过屋檐时，整片粒子覆盖的列都必须在屋面以上
                int x0=Mth.floor(xx-dx-Math.abs(width*zz)+eye.x)-centerX+R;
                int x1=Mth.floor(xx+Math.abs(width*zz)+eye.x)-centerX+R;
                int z0=Mth.floor(zz-Math.abs(width*xx)+eye.z)-centerZ+R;
                int z1=Mth.floor(zz+Math.abs(width*xx)+eye.z)-centerZ+R;
                if (x0<0 || x1>=SIDE || z0<0 || z1>=SIDE) continue;
                boolean covered=false;
                for(int qz=z0;qz<=z1;qz++) for(int qx=x0;qx<=x1;qx++)
                    if (y+eye.y<roof[qz*SIDE+qx]) covered=true;
                if (covered) continue;
                float red=(color>>16)*light/255,green=((color>>8)&255)*light/255,blue=(color&255)*light/255;
                b.addVertex(m,xx+width*zz,y,zz-width*xx).setColor(red,green,blue,alpha);
                b.addVertex(m,xx-width*zz,y,zz+width*xx).setColor(red,green,blue,alpha);
                b.addVertex(m,xx-dx-width*zz,y+height,zz+width*xx).setColor(red,green,blue,alpha*.32f);
                b.addVertex(m,xx-dx+width*zz,y+height,zz-width*xx).setColor(red,green,blue,alpha*.32f);
            }
        }
        var mesh=b.build();
        if (mesh!=null) BufferUploader.drawWithShader(mesh);
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }
}
