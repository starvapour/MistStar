package cn.miststar;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.material.FogType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RegisterDimensionSpecialEffectsEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import org.joml.Matrix4f;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class MistSky extends DimensionSpecialEffects.OverworldEffects {
    static boolean framed;
    private final boolean lunar;

    private MistSky(boolean lunar) { this.lunar=lunar; }

    @Override public float getCloudHeight() { return lunar ? Float.NaN : super.getCloudHeight(); }

    @Override public boolean renderClouds(ClientLevel level,int ticks,float partial,PoseStack pose,double x,double y,double z,Matrix4f view,Matrix4f projection) {
        return !lunar && WeatherSky.overcast();
    }

    @Override public float[] getSunriseColor(float time,float partial) {
        return lunar ? null : super.getSunriseColor(time,partial);
    }
    private static final ResourceLocation EYE=texture("eye"), STARS=texture("stars");
    private static final float[] EYE_GRID=eyeGrid();
    private static final ResourceLocation SUN=ResourceLocation.withDefaultNamespace("textures/environment/sun.png");
    static final ResourceLocation PLANET=Cocoon.id("textures/gui/planet.png");
    private static final ResourceLocation[] MOONS={texture("shuanglin"),texture("gangli"),texture("qingshang")};
    private static final Orbits[] ORDER={Orbits.QINGSHANG,Orbits.GANGLI,Orbits.SHUANGLIN};

    static ResourceLocation moonTexture(Orbits site) { return MOONS[site.ordinal()]; }

    private static ResourceLocation texture(String id) {
        return ResourceLocation.fromNamespaceAndPath("miststar","textures/environment/"+id+".png");
    }

    @SubscribeEvent
    public static void register(RegisterDimensionSpecialEffectsEvent event) {
        event.register(Transit.ID,new MistSky(false));
        for (var key:Transit.MOONS.values()) event.register(key.location(),new MistSky(true));
    }

    @Override
    public boolean renderSky(ClientLevel level,int ticks,float partial,Matrix4f view,Camera camera,Matrix4f projection,boolean fog,Runnable setupFog) {
        framed=false;
        setupFog.run();
        if (fog || camera.getFluidInCamera()!=FogType.NONE || camera.getEntity() instanceof LivingEntity living
                && (living.hasEffect(MobEffects.BLINDNESS) || living.hasEffect(MobEffects.DARKNESS))) return true;
        float sun=level.getSunAngle(partial);
        var site=Planets.observer(level);
        boolean ice=site==Orbits.SHUANGLIN,fire=site==Orbits.GANGLI;
        float clear=lunar ? (ice?1:1-level.getRainLevel(partial))
                :WeatherView.visibleSky(level,camera.getBlockPosition())?WeatherView.clearSky():0;
        float night=Mth.clamp(level.getStarBrightness(partial)*2,0,1);
        if (lunar) night=ice ? 1 : 0;
        double days=(level.getDayTime()+(double)partial)/24000;
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1,1,1,1);
        dome(view,level,camera,partial,sun);
        if (!lunar) SkyLightFilterSurvey.draw(view,level,camera,partial,sun,clear);
        FogRenderer.setupNoFog();
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.blendFunc(770,1);
        // 星场随天球流转，星眸靠近天极，在整夜都能看到
        if (!Orbits.obscured(site) && night>0) {
            var pole=new Matrix4f(view).rotateX(.85f).rotateY((float)(days%1)*Mth.TWO_PI);
            for (int i=0;i<4;i++)
                face(new Matrix4f(pole).rotateY(i*Mth.HALF_PI).rotateX(Mth.HALF_PI),STARS,100,100,night*clear*.74f,-1);
            face(pole,STARS,100,100,night*clear*.74f,-1);
            face(new Matrix4f(pole).rotateX(Mth.PI),STARS,100,100,night*clear*.74f,-1);
            sparks(pole,view,level.getGameTime()+ (double)partial,night*clear);
            eye(new Matrix4f(view).mul(Survey.eye(sun)),night*clear);
        }
        if (Orbits.obscured(site)) atmosphere(view,ticks,partial,fire,level.getSkyFlashTime());
        else {
            if (clear>0) bodies(view,level,camera,partial,days,sun,clear,night,site);
            if (!lunar) WeatherSky.draw(view,level,partial,sun,NOISE);
        }
        RenderSystem.setShaderColor(1,1,1,1);
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        RenderSystem.depthMask(true);
        setupFog.run();
        return true;
    }

    private static void bodies(Matrix4f view,ClientLevel level,Camera camera,float partial,double days,
                               float sun,float clear,float night,Orbits site) {
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.defaultBlendFunc();
        for (var planet:Planets.values()) {
            var p=planet.at(days,sun);
            if (p!=null) face(new Matrix4f(view).mul(Survey.orbit(p)),planet.image,p.size(),p.size(),clear*Mth.lerp(night,.19f,1f),-1);
        }
        if (site!=null) {
            var parent=Planets.moon(null,site,days,sun);
            if (parent.elevation()>0) face(new Matrix4f(view).mul(Survey.orbit(parent)),
                    PLANET,
                    parent.size(),parent.size(),clear,-1);
        }
        RenderSystem.blendFunc(770,1);
        var plane=new Matrix4f(view).rotateY(-Mth.HALF_PI);
        face(new Matrix4f(plane).rotateX(sun),SUN,30,30,clear,-1);
        int inFrame=0;
        for (var moon : ORDER) {
            if (moon==site) continue;
            var p=Planets.moon(moon,site,days,sun);
            float visible=Mth.clamp((float)p.elevation()*9,0,1);
            if (visible==0 || p.hidden(sun)) continue;
            var orbit=new Matrix4f(view).mul(Survey.orbit(p));
            // 接近合日时淡出霜霖的背光面
            float separation=(float)Math.acos(Mth.clamp(Math.cos(p.angle()-sun)*Math.cos(p.latitude()),-1.,1.));
            if (site==null && moon==Orbits.SHUANGLIN) visible*=Mth.clamp((separation-.20f)*5,0,1);
            float daylight=moon==Orbits.SHUANGLIN ? .30f : .25f;
            // 先用当前天空底色遮掉整个月面背后的星空，再叠加月相与光晕
            if (visible<=0) continue;
            if (site==null && clear>.05f && p.phase()!=8 && ScannerView.active()) {
                var clip=RenderSystem.getProjectionMatrix().transform(orbit.transform(new org.joml.Vector4f(0,100,0,1)));
                if (Math.abs(clip.x)<clip.w && Math.abs(clip.y)<clip.w) inFrame++;
            }
            var sky=level.getSkyColor(camera.getPosition(),partial);
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            RenderSystem.setShaderColor(1,1,1,1);
            var mask=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_COLOR);
            float r=p.size()*.75f;
            // 擎殇上两行缺两格，第三行缺一格，缺口后方保留真实星空
            if (moon==Orbits.QINGSHANG) {
                conceal(mask,orbit,sky,-r,-r,.5f*r,-.5f*r);
                conceal(mask,orbit,sky,-r,-.5f*r,.75f*r,-.25f*r);
                conceal(mask,orbit,sky,-r,-.25f*r,r,r);
            } else conceal(mask,orbit,sky,-r,-r,r,r);
            BufferUploader.drawWithShader(mask.buildOrThrow());
            RenderSystem.setShader(GameRenderer::getPositionTexShader);
            RenderSystem.defaultBlendFunc();
            float light=visible*clear*Mth.lerp(night,daylight,1);
            face(orbit,moonTexture(moon),p.size()*3,p.size()*3,light,p.phase());
            if (moon==Orbits.QINGSHANG) fragments(orbit,r,days,light);
        }
        framed=inFrame==3;
    }

    private static net.minecraft.client.renderer.ShaderInstance stormShader;
    static final ResourceLocation NOISE=texture("storm_noise");

    @SubscribeEvent
    public static void shaders(net.neoforged.neoforge.client.event.RegisterShadersEvent event) throws java.io.IOException {
        WeatherSky.register(event);
        var id=ResourceLocation.fromNamespaceAndPath("miststar","moon_storm");
        event.registerShader(new net.minecraft.client.renderer.ShaderInstance(event.getResourceProvider(),id,
                DefaultVertexFormat.POSITION),loaded->stormShader=loaded);
    }

    private static void atmosphere(Matrix4f view,int ticks,float partial,boolean fire,int flashTicks) {
        var shader=stormShader;
        if (shader==null) return;
        RenderSystem.setShaderColor(1,1,1,1);
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderTexture(0,NOISE);
        RenderSystem.setShader(()->shader);
        shader.safeGetUniform("SkyView").set(view);
        boolean quiet=net.minecraft.client.Minecraft.getInstance().options.hideLightningFlash().get();
        shader.safeGetUniform("Weather").set((ticks+partial)*.05f,fire ? 1f : 0f,
                quiet || !fire && WeatherView.strength(cn.miststar.weather.WeatherKind.MOON_STORM)==0 ? -1f : Mth.clamp((flashTicks-partial)*.5f,0,1));
        var b=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION);
        b.addVertex(-1,-1,0);
        b.addVertex(1,-1,0);
        b.addVertex(1,1,0);
        b.addVertex(-1,1,0);
        BufferUploader.drawWithShader(b.buildOrThrow());
    }

    private static void conceal(BufferBuilder b,Matrix4f m,net.minecraft.world.phys.Vec3 sky,
                                float left,float top,float right,float bottom) {
        for (int k=0;k<4;k++)
            b.addVertex(m,k==0 || k==3 ? left : right,100,k<2 ? top : bottom)
                    .setColor((float)sky.x,(float)sky.y,(float)sky.z,1f);
    }

    private static void fragments(Matrix4f orbit,float radius,double days,float light) {
        RenderSystem.setShaderColor(1,1,1,1);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.defaultBlendFunc();
        var b=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_COLOR);
        // 保持碎块在月面外缘，近轨碎块略快，日夜更替时相位连续
        for (int i=0;i<7;i++) {
            float distance=1.48f+.08f*(i%4);
            double period=.23*Math.pow(distance/1.48,1.5);
            double angle=(days%period/period)*Math.PI*2+i*2.4;
            float x=radius*distance*(float)Math.cos(angle);
            float z=radius*distance*(float)Math.sin(angle);
            float size=radius*(i%3==0 ? .113f : i%3==1 ? .075f : .052f);
            for (int k=0;k<4;k++) {
                float shade=k<2 ? 1 : .58f;
                b.addVertex(orbit,x+(k==0 || k==3 ? -size : size),100,z+(k<2 ? -size : size))
                        .setColor(.77f*shade,.69f*shade,shade,light);
            }
        }
        BufferUploader.drawWithShader(b.buildOrThrow());
        RenderSystem.blendFunc(770,1);
    }

    // 恒星锁定天球，卫星沿各自倾斜的大圆运动，以游戏刻控制闪光
    private static void sparks(Matrix4f pole,Matrix4f view,double ticks,float alpha) {
        RenderSystem.setShaderColor(1,1,1,1);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        var b=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_COLOR);
        var m=new Matrix4f();
        for (int i=0;i<256;i++) {
            float tilt=(float)Math.acos(1-(i+.5)/128);
            m.set(pole).rotateY(i*2.399963f).rotateX(tilt);
            float pulse=(float)Math.sin(i*13+ticks*(.041+.003*(i%29)));
            float light=.48f+.32f*pulse+.19f*(float)Math.sin(ticks*.17+i);
            point(b,m,.095f+.025f*(i%4),alpha*light);
        }
        for (int i=0;i<3;i++) {
            double phase=ticks/(1711+593*i)+i*.37;
            float angle=(float)(phase%1)*Mth.TWO_PI;
            m.set(view).rotateY(i*2.14f).rotateZ(.21f+i*.34f).rotateX(angle);
            float light=alpha*Mth.clamp(Mth.cos(angle)*5,0,1);
            float flash=(float)Math.pow(.5+.5*Math.cos(ticks*Mth.TWO_PI/(31+i*9)),12);
            point(b,m,.56f,light*flash*.28f);
            point(b,m,.24f,light*(.36f+.64f*flash));
        }
        BufferUploader.drawWithShader(b.buildOrThrow());
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
    }

    private static void point(BufferBuilder b,Matrix4f m,float r,float light) {
        int color=((int)(light*255)<<24)|0xd7edff;
        b.addVertex(m,-r,100,-r).setColor(color);
        b.addVertex(m,r,100,-r).setColor(color);
        b.addVertex(m,r,100,r).setColor(color);
        b.addVertex(m,-r,100,r).setColor(color);
    }

    // 第 23、43 章的星弧横跨天穹，贴图中心左右各 112 像素处相交
    private static void eye(Matrix4f view,float alpha) {
        RenderSystem.setShaderTexture(0,EYE);
        RenderSystem.setShaderColor(1,1,1,alpha);
        var b=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX);
        eyeMesh(b,view);
        BufferUploader.drawWithShader(b.buildOrThrow());
    }

    private static void eyeMesh(BufferBuilder b,Matrix4f view) {
        for (int y=0;y<128;y+=8) for (int x=0;x<256;x+=8) {
            starVertex(b,view,x,y);
            starVertex(b,view,x+8,y);
            starVertex(b,view,x+8,y+8);
            starVertex(b,view,x,y+8);
        }
    }

    // 等角度采样保持中央星团近圆，远端星弧贴近东西地平线
    // 四边形共享格点的天球坐标和 UV，视角与日周运动仍逐帧变换
    private static float[] eyeGrid() {
        var grid=new float[33*17*5];
        float radiansPerPixel=82*Mth.DEG_TO_RAD/112;
        int i=0;
        for (int y=0;y<=128;y+=8) for (int x=0;x<=256;x+=8) {
            float lon=(x-128)*radiansPerPixel,lat=(y-64)*radiansPerPixel;
            float r=100*Mth.cos(lat);
            grid[i++]=r*Mth.sin(lon);
            grid[i++]=r*Mth.cos(lon);
            grid[i++]=100*Mth.sin(lat);
            grid[i++]=x/256f;
            grid[i++]=y/128f;
        }
        return grid;
    }

    private static void starVertex(BufferBuilder b,Matrix4f view,int x,int y) {
        int i=((y>>3)*33+(x>>3))*5;
        b.addVertex(view,EYE_GRID[i],EYE_GRID[i+1],EYE_GRID[i+2]).setUv(EYE_GRID[i+3],EYE_GRID[i+4]);
    }

    private static void dome(Matrix4f view,ClientLevel level,Camera camera,float partial,float sun) {
        var sky=level.getSkyColor(camera.getPosition(),partial);
        float[] horizon=RenderSystem.getShaderFogColor();
        float[] dusk=level.effects().getSunriseColor(level.getTimeOfDay(partial),partial);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        var b=Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_FAN,DefaultVertexFormat.POSITION_COLOR);
        b.addVertex(view,0,36,0).setColor((float)sky.x,(float)sky.y,(float)sky.z,1f);
        for (int i=0;i<=64;i++) {
            float a=i*Mth.TWO_PI/64,x=Mth.cos(a);
            float t=dusk==null ? 0 : dusk[3]*Math.max(0,-x*Mth.sin(sun));
            float r=horizon[0],g=horizon[1],blue=horizon[2];
            if (dusk!=null) {
                r=Mth.lerp(t,r,dusk[0]);
                g=Mth.lerp(t,g,dusk[1]);
                blue=Mth.lerp(t,blue,dusk[2]);
            }
            b.addVertex(view,90*x,-2,90*Mth.sin(a)).setColor(r,g,blue,1f);
        }
        BufferUploader.drawWithShader(b.buildOrThrow());
    }

    private static void face(Matrix4f m,ResourceLocation texture,float w,float h,float alpha,int phase) {
        float step=phase<0 ? 1 : .25f;
        float u=phase<0 ? 0 : phase%4*step,v=phase<0 ? 0 : phase/4*step;
        RenderSystem.setShaderTexture(0,texture);
        RenderSystem.setShaderColor(1,1,1,alpha);
        var b=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX);
        b.addVertex(m,-w,100,-h).setUv(u,v);
        b.addVertex(m,w,100,-h).setUv(u+step,v);
        b.addVertex(m,w,100,h).setUv(u+step,v+step);
        b.addVertex(m,-w,100,h).setUv(u,v+step);
        BufferUploader.drawWithShader(b.buildOrThrow());
    }
}
