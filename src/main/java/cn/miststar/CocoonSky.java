package cn.miststar;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.material.FogType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RegisterDimensionSpecialEffectsEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import org.joml.Matrix4f;

@EventBusSubscriber(modid="miststar", value=Dist.CLIENT)
public final class CocoonSky extends DimensionSpecialEffects.OverworldEffects {
    private static ShaderInstance memory,lattice;

    @SubscribeEvent public static void register(RegisterDimensionSpecialEffectsEvent event) {
        event.register(Cocoon.KEY.location(),new CocoonSky());
    }

    @SubscribeEvent public static void shaders(RegisterShadersEvent event) throws java.io.IOException {
        var name=ResourceLocation.fromNamespaceAndPath("miststar","cocoon_sky/memory");
        event.registerShader(new ShaderInstance(event.getResourceProvider(),name,DefaultVertexFormat.POSITION),s->memory=s);
        event.registerShader(new ShaderInstance(event.getResourceProvider(),Cocoon.id("cocoon_sky/lattice"),
                DefaultVertexFormat.POSITION),s->lattice=s);
    }

    @Override public float getCloudHeight() { return Float.NaN; }
    @Override public float[] getSunriseColor(float time,float partial) { return null; }

    @Override public boolean renderSky(ClientLevel level,int ticks,float partial,Matrix4f view,Camera camera,Matrix4f projection,boolean fog,Runnable setupFog) {
        setupFog.run();
        if (fog || memory==null || lattice==null || camera.getFluidInCamera()!=FogType.NONE || camera.getEntity() instanceof LivingEntity living
                && (living.hasEffect(MobEffects.BLINDNESS) || living.hasEffect(MobEffects.DARKNESS))) return true;

        var eye=camera.getPosition();
        var tide=CocoonTide.view;
        int day=tide.day(level.getGameTime(),level.getDayTime());
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.disableCull();
        RenderSystem.setShaderTexture(0,MistSky.NOISE);
        RenderSystem.setShader(()->lattice);
        lattice.safeGetUniform("SkyView").set(view);
        lattice.safeGetUniform("Clock").set((level.getGameTime()%1728000+partial)*.05f);
        lattice.safeGetUniform("Eye").set((float)eye.x,(float)(eye.y-63.89),(float)eye.z);
        CocoonShell.draw(level,eye);
        RenderSystem.setShaderTexture(0,MistSky.NOISE);
        RenderSystem.setShader(()->memory);
        memory.safeGetUniform("SkyView").set(view);
        memory.safeGetUniform("Surge").set(tide.progress(level.getGameTime(),partial));
        memory.safeGetUniform("Clock").set((level.getGameTime()%1728000+partial)*.05f,day/6000,(day%6000+partial)/6000);
        memory.safeGetUniform("Eye").set((float)eye.x,(float)(eye.y-63.89),(float)eye.z);
        memory.safeGetUniform("Menu").set(0f);
        RenderSystem.depthMask(false);
        drawMemory(day/6000,day%6000>=5600);
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        return true;
    }

    public static int randomScene() {
        return java.util.concurrent.ThreadLocalRandom.current().nextInt(CocoonTide.SCENES.length);
    }

    private static int menuScene=-1;

    public static boolean panorama(net.minecraft.client.gui.GuiGraphics g,int scene,float fade) {
        menuScene=scene;
        return drawMenu(g,scene,fade,true);
    }

    public static boolean submenu(net.minecraft.client.gui.GuiGraphics g) {
        return menuScene>=0 && net.minecraft.client.Minecraft.getInstance().level==null
                && drawMenu(g,menuScene,1,false);
    }

    private static boolean drawMenu(net.minecraft.client.gui.GuiGraphics g,int scene,float fade,boolean heading) {
        return drawMenuFrame(g,scene,fade,heading,net.minecraft.Util.getMillis()%172_800_000L*.001f);
    }

    static boolean drawMenuFrame(net.minecraft.client.gui.GuiGraphics g,int scene,float fade,boolean heading,float seconds) {
        if (memory==null) return false;
        int width=g.guiWidth(),height=g.guiHeight();
        float aspect=(float)width/height;
        float yaw=-Math.min(.62f,aspect*.299f)+.021f*(float)Math.sin(seconds*.041);
        var camera=new Matrix4f().rotateY(yaw).rotateX(-.36f).scale(-aspect*.91f,.91f,1);
        // memory.vsh uses the upper 3x3. Offset the centre ray, keeping the horizon level.
        if (WatermoonOrbit.SCENE.equals(CocoonTide.SCENES[scene])) {
            // Keep the orbit left of the central menu controls.
            float shift=Math.clamp(.50f+100f/width,.56f,.82f)+.004f*(float)Math.sin(seconds*.041);
            float lens=Math.max(.94f,.62f/(aspect*(1-shift)));
            camera.identity().rotateX(-.7330383f).scale(-aspect*lens,lens,1).mul(new Matrix4f().m20(shift).m21(.10f));
        } else if (TerminalCosmos.RINGS.equals(CocoonTide.SCENES[scene]) || TerminalCosmos.SCENE.equals(CocoonTide.SCENES[scene])) {
            // Keep the core left of the title buttons without inclining the rings or the horizon.
            float shift=Math.clamp(.50f+100f/width,.56f,.82f)+.004f*(float)Math.sin(seconds*.041);
            float lens=Math.max(.94f,.515f/(aspect*(1-shift)));
            camera.identity().rotateX(-.7330383f).scale(-aspect*lens,lens,1).mul(new Matrix4f().m20(shift).m21(-.025f));
        } else if (DarkVoice.SCENE.equals(CocoonTide.SCENES[scene])) {
            camera.identity().rotateY(-.13f+.018f*(float)Math.sin(seconds*.041)).rotateX(-.58f).scale(-aspect*.83f,.83f,1);
        } else if (scene==FAST_LANE || scene==SPINDLE || scene==SENTINEL_FIELD) {
            float shift=Math.clamp(.57f-.28f/aspect,.13f,.46f);
            if (scene==SPINDLE) shift=Math.max(0,shift-.12f);
            camera.mul(new Matrix4f().m20(shift).m21(scene==SENTINEL_FIELD?.275f:.105f));
        }
        g.flush();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShaderTexture(0,MistSky.NOISE);
        RenderSystem.setShader(()->memory);
        memory.safeGetUniform("SkyView").set(camera);
        memory.safeGetUniform("Clock").set(seconds,scene,0f);
        memory.safeGetUniform("Eye").set(0f,4.7f,0f);
        memory.safeGetUniform("Surge").set(0f);
        memory.safeGetUniform("Menu").set(1f);
        drawMemory(scene,false);
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        if (!heading) return true;
        g.fillGradient(0,0,width,48,0x9f03091c,0x0003091c);
        g.fillGradient(0,height-58,width,height,0x00030b1a,0xcb030b1a);
        var font=net.minecraft.client.Minecraft.getInstance().font;
        var title=net.minecraft.network.chat.Component.translatable("menu.miststar.cocoon",
                net.minecraft.network.chat.Component.translatable(CocoonTide.name(scene)));
        g.drawCenteredString(font,title,width/2,8,0xffc5f5ff);
        if (WatermoonOrbit.SCENE.equals(CocoonTide.SCENES[scene]) && width>font.width(title)+48)
            g.blit(Cocoon.id("textures/gui/watermoon_orbit.png"),(width-font.width(title))/2-20,4,0,0,16,16,16,16);
        if (TerminalCosmos.SCENE.equals(CocoonTide.SCENES[scene]) && width>font.width(title)+48)
            g.blit(Cocoon.id("textures/gui/terminal_cosmos.png"),(width-font.width(title))/2-20,4,0,0,16,16,16,16);
        if (fade<1) g.fill(0,0,width,height,(int)((1-fade)*255)<<24);
        return true;
    }

    private static final int FAST_LANE=java.util.Arrays.asList(CocoonTide.SCENES).indexOf(VelocityFold.SCENE);
    private static final int SPINDLE=java.util.Arrays.asList(CocoonTide.SCENES).indexOf(FalseStar.SCENE);
    private static final int SENTINEL_FIELD=java.util.Arrays.asList(CocoonTide.SCENES).indexOf(DormantSentinel.SCENE);
    private record Layer(int slot,ResourceLocation texture) {
        void draw(Layer next) {
            int previous=RenderSystem.getShaderTexture(slot);
            try {
                RenderSystem.setShaderTexture(slot,texture);
                if (next==null) drawSky();
                else next.draw(null);
            } finally {
                RenderSystem.setShaderTexture(slot,previous);
            }
        }
    }
    private static final Layer[] LAYERS=new Layer[CocoonTide.SCENES.length];
    static {
        layer(CanopyPassage.SCENE,1,"canopy_passage");
        layer(VelocityFold.SCENE,2,"velocity_fold_web");
        layer(FalseStar.SCENE,3,"spindle_bloom");
        layer(DormantSentinel.SCENE,4,"fourth_dream");
        layer(TianyuanNexus.SCENE,5,"tianyuan_nexus");
        layer(DarkVoice.SCENE,6,"silent_positions");
        layer(TerminalCosmos.SCENE,7,"terminal_cosmos");
        layer(WatermoonOrbit.SCENE,8,"watermoon_orbit");
    }
    private static void layer(String name,int slot,String path) {
        int scene=java.util.Arrays.asList(CocoonTide.SCENES).indexOf(name);
        if (scene<0 || LAYERS[scene]!=null) throw new IllegalStateException(name);
        LAYERS[scene]=new Layer(slot,Cocoon.id("textures/environment/"+path+".png"));
    }

    // Only the visible pair participates in a crossfade. Restore both bindings even on failure.
    private static void drawMemory(int scene,boolean blending) {
        Layer current=LAYERS[scene],next=blending?LAYERS[(scene+1)%LAYERS.length]:null;
        if (current!=null) current.draw(next);
        else if (next!=null) next.draw(null);
        else drawSky();
    }

    private static void drawSky() {
        var b=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION);
        b.addVertex(-1,-1,0);
        b.addVertex(1,-1,0);
        b.addVertex(1,1,0);
        b.addVertex(-1,1,0);
        BufferUploader.drawWithShader(b.buildOrThrow());
    }
}
