package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class CityFerryRenderer extends EntityRenderer<CityFerry> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/city_ferry.png");
    private static final int[][] FACE={{6,4,5,7,0,0,1},{3,1,0,2,0,0,-1},{7,5,1,3,1,0,0},
            {2,0,4,6,-1,0,0},{2,6,7,3,0,1,0},{4,0,1,5,0,-1,0}};
    private static final int KEEL=0,BOARD=1,TIMBER=2,BRASS=3,CLOTH=4,HEM=5,ROPE=6,SEAT=7;
    private static final int SHELL=8,SEAL=9,STEEL=10,GLASS=11,CYAN=12,LAMP=13,HATCH=14,GAUGE=15;
    private record Box(float x,float y,float z,float a,float b,float c,int tile) {}
    private static final class Model extends ArrayList<Box> {
        void part(float x,float y,float z,float a,float b,float c,int tile) { add(new Box(x,y,z,a,b,c,tile)); }
        void pair(float x,float y,float z,float a,float b,float c,int tile) {
            part(x,y,z,a,b,c,tile);
            part(-a,y,z,-x,b,c,tile);
        }
    }
    private static final List<Box> LAUNCH=launch(),DIVER=diver();
    private static Model launch() {
        var m=new Model();
        // 浅吃水的重叠船板，船首逐层收窄并向上翘起
        m.part(-9,-3,-27,9,0,24,KEEL);
        m.part(-9,0,-26,9,1,22,BOARD);
        m.part(-11,0,-28,11,9,-26,TIMBER);
        m.part(-12,9,-29,12,11,-26,BOARD);
        m.part(-1,-2,-33,1,10,-28,KEEL);
        m.part(-1.5f,10,-31,1.5f,12,-20,BRASS);
        m.part(-6,-2,22,6,4,28,TIMBER);
        m.part(-3,1,28,3,8,32,KEEL);
        m.part(-2,8,30,2,15,34,BOARD);
        m.part(-2.5f,15,30,2.5f,17,35,BRASS);
        for(int i=0;i<3;i++) {
            int y=i*3;
            m.pair(9+i,y-2,-26,11+i,y+1,22,TIMBER);
            m.pair(6+i,y,22,8+i,y+3,28,TIMBER);
            m.pair(3+i,y+3,28,5+i,y+6,31,TIMBER);
        }
        m.pair(11,7,-27,14,10,22,BOARD);
        m.pair(8,9,22,11,12,28,BOARD);
        m.pair(5,12,28,8,14,31,BOARD);
        m.pair(13,5,-23,13.5f,6,19,BRASS);
        for(int z:new int[]{-23,-13,0,13,19}) m.pair(9,1,z,10,7,z+2,KEEL);
        m.part(-9,1,-5,9,3,5,TIMBER);
        m.part(-7,3,-4,7,5,4,SEAT);
        m.part(-9,1,-6,9,11,-5,BOARD);
        m.part(-9,5,16,9,7,22,BOARD);
        m.part(-2,7,18,2,12,21,KEEL);
        m.part(-4,9,17,4,11,22,ROPE);
        // 双侧篷架与分段折顶，留足第一人称视野
        for(int z:new int[]{-15,11}) {
            m.pair(10,10,z,12,31,z+2,KEEL);
            m.pair(9.5f,11,z-.5f,12.5f,14,z+2.5f,ROPE);
            m.pair(9.5f,27,z-.5f,12.5f,30,z+2.5f,BRASS);
            m.part(-12,31,z,12,33,z+2,TIMBER);
        }
        m.pair(12,28,-17,14.5f,33,15,HEM);
        m.pair(8,33,-17,14.5f,35,15,CLOTH);
        m.pair(4,35,-17,9,37,15,CLOTH);
        m.part(-5,37,-17,5,38,15,CLOTH);
        m.part(-1,38,-17,1,38.5f,15,HEM);
        m.part(-2,26,11,2,31,14,BRASS);
        m.part(-1.5f,27,14,1.5f,30,14.5f,LAMP);
        return m;
    }
    private static Model diver() {
        var m=new Model();
        // 黑色潜艇的流线腹壳、受压舱环和前向灯组
        m.part(-7,-3,-22,7,0,24,SEAL);
        m.part(-11,0,-26,11,4,27,SHELL);
        m.part(-13,4,-24,13,5,25,STEEL);
        m.pair(10,5,-24,14,14,24,SHELL);
        m.pair(14,9,-20,14.5f,10,21,CYAN);
        m.part(-10,5,14,10,14,26,SHELL);
        m.part(-10,5,26,10,13,30,SEAL);
        m.part(-8,6,30,8,12,33,SHELL);
        m.part(-5,8,33,5,11,34,STEEL);
        m.pair(8,9,30,10,12,31,LAMP);
        m.part(-8,14,15,8,17,24,STEEL);
        m.part(-5,14,12,5,18,15,GAUGE);
        m.part(-7,5,-5,7,5.5f,5,SEAT);
        m.part(-7,5,-7,7,16,-5,SEAL);
        m.part(-6,16,-7,6,19,-5,SEAT);
        m.part(-10,5,-23,10,22,-13,SHELL);
        m.part(-8,22,-20,8,27,-13,STEEL);
        m.part(-11,17,15,11,28,17,GLASS);
        m.pair(9,14,14,12,28,15,SEAL);
        m.pair(8,14,15,11,17,17,SEAL);
        m.part(-9,28,12,9,31,15,STEEL);
        for(int z:new int[]{-14,11}) {
            m.pair(10,14,z,13,28,z+3,SEAL);
            m.pair(9,28,z,11,32,z+3,STEEL);
            m.part(-9,31,z,9,34,z+3,SEAL);
        }
        m.pair(11,14,-11,12,28,11,GLASS);
        m.pair(11,28,-11,13,30,11,STEEL);
        m.pair(8,30,-11,11,33,11,SHELL);
        m.part(-8,33,-11,8,35,11,SHELL);
        m.part(-5,35,-8,5,37,1,HATCH);
        m.part(-2,37,-6,2,38,-3,CYAN);
        m.pair(13,14,-21,13.5f,22,-13,HATCH);
        m.pair(13.5f,17,-16,14,19,-14,STEEL);
        // 尾端双通道磁流体喷口，灯带与环形护套内外错层
        m.part(-9,3,-29,9,17,-24,SHELL);
        m.part(-7,17,-26,7,19,-23,SEAL);
        m.part(-1,19,-29,1,25,-24,STEEL);
        m.pair(3,4,-32,13,15,-25,STEEL);
        m.pair(4,5,-34,12,14,-32,SEAL);
        m.pair(5,6,-34.5f,11,13,-34,CYAN);
        m.pair(6,7,-35,10,12,-34.5f,SHELL);
        return m;
    }

    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers e) {
        e.registerEntityRenderer(CityFerry.TYPE.get(),CityFerryRenderer::new);
    }
    private CityFerryRenderer(EntityRendererProvider.Context ctx) { super(ctx); }
    @Override public ResourceLocation getTextureLocation(CityFerry boat) { return SKIN; }
    @Override public void render(CityFerry boat,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if(boat.waiting() || boat.isInvisible()) return;
        var mc=Minecraft.getInstance();
        boolean inside=mc.player!=null && mc.player.getVehicle()==boat && mc.options.getCameraType().isFirstPerson();
        var out=buffers.getBuffer(RenderType.entityCutout(SKIN));
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-yaw));
        pose.scale(1/16f,1/16f,1/16f);
        var frame=pose.last();
        for(var q:boat.deep()?DIVER:LAUNCH) {
            if(inside && q.tile==GLASS) continue;
            int brightness=q.tile==CYAN || q.tile==LAMP?LightTexture.FULL_BRIGHT:light;
            for(var face:FACE) {
                float w=Math.clamp(face[4]==0?q.a-q.x:q.c-q.z,1f,16f);
                float h=Math.clamp(face[5]==0?q.b-q.y:q.c-q.z,1f,16f);
                for(int j=0;j<4;j++) {
                    int bits=face[j];
                    float u=(q.tile%8*16+(j>=2?w:0))/128f,v=(q.tile/8*16+(j==1||j==2?h:0))/32f;
                    out.addVertex(frame,(bits&1)==0?q.x:q.a,(bits&2)==0?q.y:q.b,(bits&4)==0?q.z:q.c)
                            .setColor(-1).setUv(u,v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(brightness)
                            .setNormal(frame,face[4],face[5],face[6]);
                }
            }
        }
        pose.popPose();
        super.render(boat,yaw,partial,pose,buffers,light);
    }
}
