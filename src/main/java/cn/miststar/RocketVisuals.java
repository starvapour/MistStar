package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;

// 作业面和箭体共用同一份分组网格，非接触面在导出阶段按材质合并
final class RocketVisuals implements BlockEntityRenderer<RocketCore> {
    private static final RenderType FINISH=RenderType.entitySolid(Cocoon.id("textures/block/rocket_plating.png"));
    private static final boolean CUSTOM_PASSES=net.neoforged.fml.ModList.get().isLoaded("iris")
            || net.neoforged.fml.ModList.get().isLoaded("oculus");
    private static final Arm[] ARMS={
            new Arm("boom5","joint5",80,3),new Arm("boom16","joint16",34,4),
            new Arm("boom24","joint24",33,4),new Arm("boom31","joint31",33,7),
            new Arm("boom38","joint38",22,7)};
    private static volatile Map<String,Part> parts=Map.of();

    static void register(IEventBus bus) {
        RocketVisualSkin.register(bus);
        RocketVisualFlight.register(bus);
        bus.addListener((EntityRenderersEvent.RegisterRenderers event)->
                event.registerBlockEntityRenderer(Rocket.TYPE.get(),context->new RocketVisuals()));
        bus.addListener((ModelEvent.BakingCompleted event)->load());
    }

    static void flight(int tick,String route) { RocketVisualFlight.start(tick,route); }

    private static void load() {
        var file=Minecraft.getInstance().getResourceManager().getResource(Cocoon.id("geometry/rocket.bin")).orElseThrow();
        try (var in=new DataInputStream(new BufferedInputStream(file.open()))) {
            if (in.readInt()!=0x4d535231) throw new IOException("Invalid launch assembly");
            var next=new HashMap<String,Part>();
            int count=in.readUnsignedShort();
            for (int i=0;i<count;i++) next.put(in.readUTF(),new Part(mesh(in),mesh(in)));
            parts=Map.copyOf(next);
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    private record Part(Face[] detail,Face[] simple) {}

    private record Arm(String boom,String joint,int reach,int stage) {
        void draw(Frame f,float release) {
            float travel=(81-reach)*release;
            var p=f.pose;
            p.pushPose();
            p.translate(5.5,0,0);
            p.scale(1-travel/(84-reach),1,1);
            p.translate(-5.5,0,0);
            f.part(boom);
            p.popPose();
            p.pushPose();
            p.translate(travel/16,0,0);
            f.part(joint);
            p.popPose();
        }
    }

    private static Face[] mesh(DataInputStream in) throws IOException {
        var faces=new Face[in.readUnsignedShort()];
        for (int i=0;i<faces.length;i++) {
            int mat=in.readUnsignedByte(),side=in.readUnsignedByte();
            float x=in.readShort()/16f,y=in.readShort()/16f,z=in.readShort()/16f;
            float w=in.readUnsignedShort()/16f,h=in.readUnsignedShort()/16f;
            faces[i]=new Face(x,y,z,w,h,side,(mat&7)/8f,(mat>>3)/8f,mat==19 || mat==30 || mat==31 || mat==41);
        }
        return faces;
    }

    private record Face(float x,float y,float z,float width,float height,int side,float u,float v,boolean lamp) {
        void draw(PoseStack.Pose pose,VertexConsumer out,int light,int overlay) {
            boolean front=(side&1)!=0;
            int use=lamp?LightTexture.FULL_BRIGHT:light;
            point(pose,out,0,0,use,overlay);
            point(pose,out,front?width:0,front?0:height,use,overlay);
            point(pose,out,width,height,use,overlay);
            point(pose,out,front?0:width,front?height:0,use,overlay);
        }

        private void point(PoseStack.Pose pose,VertexConsumer out,float a,float b,int light,int overlay) {
            float dx=side<2?0:side<4?b:a,dy=side<2?a:side<4?0:b,dz=side<2?b:side<4?a:0;
            float tx=(side<4?b:a)==0?.001f:.124f,ty=(side<4?a:b)==0?.124f:.001f;
            if (side==1 || side==4) tx=.125f-tx;
            int sign=(side&1)*2-1;
            out.addVertex(pose,x+dx,y+dy,z+dz).setColor(-1).setUv(u+tx,v+ty).setOverlay(overlay).setLight(light)
                    .setNormal(pose,side<2?sign:0,side>=2 && side<4?sign:0,side>=4?sign:0);
        }
    }

    record Frame(PoseStack pose,VertexConsumer out,boolean simple,int light,int overlay,boolean world) {
        Frame(PoseStack pose,MultiBufferSource buffers,boolean simple,int light,int overlay) {
            this(pose,buffers.getBuffer(FINISH),simple,light,overlay,false);
        }

        void part(String id) {
            var part=parts.get(id);
            if (part==null) return;
            var transform=pose.last();
            var mesh=simple?part.simple:part.detail;
            var m=transform.pose();
            // 只对主视角下的刚体变换做背面剔除。阴影、飞行演出、装配图和伸缩臂的非等比变换保留原路径。
            if (!world || CUSTOM_PASSES || (m.properties()&org.joml.Matrix4fc.PROPERTY_ORTHONORMAL)==0) {
                for (var face:mesh) face.draw(transform,out,light,overlay);
                return;
            }
            float x=-(m.m00()*m.m30()+m.m01()*m.m31()+m.m02()*m.m32());
            float y=-(m.m10()*m.m30()+m.m11()*m.m31()+m.m12()*m.m32());
            float z=-(m.m20()*m.m30()+m.m21()*m.m31()+m.m22()*m.m32());
            for (var face:mesh) {
                float distance=face.side<2?x-face.x:face.side<4?y-face.y:z-face.z;
                if (((face.side&1)==0?-distance:distance)>=-.4f) face.draw(transform,out,light,overlay);
            }
        }

        void plume(float x,float y,float size,float time) {
            pose.pushPose();
            pose.translate(x,y,0);
            pose.scale(size,size*(1+.08f*(float)Math.sin(2*time)),size);
            part("plume");
            pose.popPose();
        }
    }

    @Override public boolean shouldRenderOffScreen(RocketCore core) { return !core.lander; }
    @Override public int getViewDistance() { return 208; }
    @Override public boolean shouldRender(RocketCore core,Vec3 eye) {
        return !core.isRemoved() && !core.lander && core.formed()
                && getRenderBoundingBox(core).distanceToSqr(eye)<(double)getViewDistance()*getViewDistance();
    }

    private static int depth(String name) {
        return switch (name) {
            case "rocket_welder" -> 3;
            case "rocket_shipyard" -> 4;
            case RocketPlan.PAD -> 8;
            default -> 2;
        };
    }

    @Override public AABB getRenderBoundingBox(RocketCore core) {
        if (core.lander || !core.formed()) return new AABB(core.getBlockPos());
        int d=depth(core.id()),r=core.pad?8:4;
        return new AABB(core.getBlockPos().relative(core.facing().getOpposite(),d))
                .inflate(r,0,r).expandTowards(0,core.pad?(core.flightTime()>=100?182:44):8,0);
    }

    @Override public void render(RocketCore core,float partial,PoseStack pose,MultiBufferSource buffers,int light,int overlay) {
        var level=core.getLevel();
        if (!core.formed() || level==null || core.lander) return;
        var front=core.facing();
        int d=depth(core.id()),range=MachineDetail.range(getRenderBoundingBox(core));
        boolean reduced=ModelPreferences.simpleMachines() || range>0;
        int flight=core.flightTime();
        var sample=core.getBlockPos().relative(front.getOpposite(),d).above(core.pad?9:2);
        if (level.hasChunkAt(sample)) light=LevelRenderer.getLightColor(level,sample);
        var frame=new Frame(pose,buffers.getBuffer(FINISH),reduced,light,overlay,true);
        pose.pushPose();
        pose.translate(.5-d*front.getStepX(),0,.5-d*front.getStepZ());
        if (front!=Direction.SOUTH) pose.mulPose(Axis.YP.rotationDegrees(-front.toYRot()));
        float progress=core.active() && ModelPreferences.animated() && !reduced?core.visualProgress(partial):0;
        if (core.pad) pad(frame,core.stages(),flight<0?-1:flight+partial,progress);
        else machine(frame,core.id(),progress);
        pose.popPose();
    }

    static void preview(String key,PoseStack pose,MultiBufferSource buffers,int light) {
        var frame=new Frame(pose,buffers,ModelPreferences.simpleMachines(),light,OverlayTexture.NO_OVERLAY);
        if (key.equals(RocketPlan.PAD)) pad(frame,7,-1,0);
        else machine(frame,key,0);
    }

    private static void machine(Frame f,String id,float progress) {
        var p=f.pose;
        f.part(id);
        float cycle=(float)Math.sin(Math.PI*progress);
        p.pushPose();
        switch (id) {
            case "rocket_former" -> {
                p.translate(0,2.58-.16*cycle,0);
                p.mulPose(Axis.XP.rotationDegrees(-1080*progress));
                f.part("roller");
            }
            case "rocket_welder" -> {
                p.translate(0,2.43,0);
                p.mulPose(Axis.XP.rotationDegrees(360*progress));
                f.part("weldment");
            }
            case "rocket_engine_assembler" -> {
                p.translate(0,3.1,0);
                p.mulPose(Axis.YP.rotationDegrees(360*progress));
                f.part("motor");
            }
            case "rocket_shipyard" -> {
                p.translate(0,-1.5*cycle,0);
                f.part("hoist");
            }
        }
        p.popPose();
    }

    private static void pad(Frame f,int stages,float t,float progress) {
        var p=f.pose;
        f.part("tower");
        for (int i=0;i<ARMS.length;i++) {
            var arm=ARMS[i];
            float v=stages<arm.stage?1:Math.clamp((t-42+i*8)/40,0f,1f);
            arm.draw(f,v*v*(3-2*v));
        }
        if (stages==0 && progress<=0) return;
        p.pushPose();
        float q=Math.clamp((t-100)/200,0f,1f);
        p.translate(0,140*q*q,0);
        for (int i=0;i<stages;i++) stage(f,i);
        if (progress>0 && stages<7 && t<0) {
            p.pushPose();
            p.translate(0,(1-progress)*(stages==0?20:5),0);
            stage(f,stages);
            p.popPose();
        }
        if (t>=94) {
            float size=Math.clamp((t-94)/12,.1f,1f);
            f.plume(0,1.4f,1.7f*size,t);
            f.plume(-3.8f,1.6f,.8f*size,t+1);
            f.plume(3.8f,1.6f,.8f*size,t-1);
        }
        p.popPose();
    }

    static void stage(Frame f,int number) {
        switch (number) {
            case 0 -> f.part("first");
            case 1,2 -> {
                f.pose.pushPose();
                if (number==2) f.pose.mulPose(Axis.YP.rotationDegrees(180));
                f.part("booster");
                f.pose.popPose();
            }
            case 3 -> f.part("second");
            case 4 -> f.part("transfer");
            case 5 -> f.part("crew");
            case 6 -> {
                f.part("fairing");
                f.pose.pushPose();
                f.pose.mulPose(Axis.YP.rotationDegrees(180));
                f.part("fairing");
                f.pose.popPose();
            }
        }
    }
}
