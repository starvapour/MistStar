package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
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
            new Arm("boom5","joint5",80,3,5),new Arm("boom16","joint16",34,4,16),
            new Arm("boom24","joint24",33,4,24),new Arm("boom31","joint31",33,7,31),
            new Arm("boom38","joint38",22,7,38)};
    private static volatile Map<String,Part> parts=Map.of();

    static void register(IEventBus bus) {
        RocketVisualSkin.register(bus);
        RocketLaunchView.register();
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
            for (int i=0;i<count;i++) {
                String id=in.readUTF();
                boolean console=id.startsWith("console_");
                var part=new Part(mesh(in,console),mesh(in,console));
                if (id.equals("tower")) {
                    next.put("cradle",tower(part,true));
                    part=tower(part,false);
                }
                next.put(id,part);
            }
            parts=Map.copyOf(next);
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    private record Part(Face[] detail,Face[] simple) {}

    // 固定塔架与收纳式箭体托座之间留有空隙，加载时拆分，两档沿用同一边界
    private static Part tower(Part part,boolean cradle) {
        return new Part(Arrays.stream(part.detail).filter(f->(f.x<5)==cradle).toArray(Face[]::new),
                Arrays.stream(part.simple).filter(f->(f.x<5)==cradle).toArray(Face[]::new));
    }

    private record Arm(String boom,String joint,int reach,int stage,int height) {
        void draw(Frame f,float unlock,float release) {
            float travel=(81-reach)*release;
            var p=f.pose;
            p.pushPose();
            p.translate(5.5,0,0);
            p.scale(1-travel/(84-reach),1,1);
            p.translate(-5.5,0,0);
            f.part(boom);
            p.popPose();
            p.pushPose();
            p.translate(travel/16,height+.5625,0);
            p.mulPose(Axis.XP.rotationDegrees(90*unlock));
            p.translate(0,-height-.5625,0);
            f.part(joint);
            p.popPose();
        }
    }

    // 线槽、夹扣及立面的公共端点一起避开每层积雪的顶面，基座接缝保持原位
    private static float deckHeight(float y) {
        return y>1 && y<2 && y*8==Math.floor(y*8)?y+1f/64:y;
    }

    private static Face[] mesh(DataInputStream in,boolean console) throws IOException {
        var faces=new Face[in.readUnsignedShort()];
        for (int i=0;i<faces.length;i++) {
            int mat=in.readUnsignedByte(),side=in.readUnsignedByte();
            float x=in.readShort()/16f,y=in.readShort()/16f,z=in.readShort()/16f;
            float w=in.readUnsignedShort()/16f,h=in.readUnsignedShort()/16f;
            if (console) {
                float base=deckHeight(y);
                if (side<2) w=deckHeight(y+w)-base;
                if (side>=4) h=deckHeight(y+h)-base;
                y=base;
            }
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
        double height=core.pad?44:8;
        if (core.pad && core.getLevel()!=null) {
            float tick=RocketLaunchView.time(core,1);
            if (tick>=Spaceflight.IGNITION)
                height=Math.max(height,41+Spaceflight.lift(tick,core.getBlockPos().getY()-1,core.getLevel().getMaxBuildHeight()));
        }
        return new AABB(core.getBlockPos().below().relative(core.facing().getOpposite(),d))
                .inflate(r,0,r).expandTowards(0,height,0);
    }

    @Override public void render(RocketCore core,float partial,PoseStack pose,MultiBufferSource buffers,int light,int overlay) {
        var level=core.getLevel();
        if (!core.formed() || level==null || core.lander) return;
        var front=core.facing();
        int d=depth(core.id()),range=MachineDetail.range(getRenderBoundingBox(core));
        float tick=core.pad?RocketLaunchView.time(core,partial):-1;
        boolean reduced=ModelPreferences.simpleMachines() || range>0 && !(tick>=0 && range==1);
        if (range<2) ports(core,front,pose,buffers,light,overlay,reduced);
        var sample=core.getBlockPos().below().relative(front.getOpposite(),d).above(core.pad?9:2);
        if (level.hasChunkAt(sample)) light=LevelRenderer.getLightColor(level,sample);
        var frame=new Frame(pose,buffers.getBuffer(FINISH),reduced,light,overlay,true);
        pose.pushPose();
        pose.translate(.5-d*front.getStepX(),-1,.5-d*front.getStepZ());
        if (front!=Direction.SOUTH) pose.mulPose(Axis.YP.rotationDegrees(-front.toYRot()));
        float progress=core.active() && ModelPreferences.animated() && !reduced?core.visualProgress(partial):0;
        if (core.pad) {
            double lift=Spaceflight.lift(tick,core.getBlockPos().getY()-1,level.getMaxBuildHeight());
            pad(frame,tick>=Spaceflight.IGNITION?RocketPlan.STAGES.size():core.stages(),tick,progress,lift);
            if (tick>=Spaceflight.EXHAUST) {
                RocketExhaust.launch(pose,buffers,tick,lift,reduced);
                RocketExhaust.embers(core,level,core.center().getBottomCenter().add(0,lift,0),front,
                        false,RocketExhaust.thrust(tick),lift+.3);
            }
        } else machine(frame,core.id(),progress);
        pose.popPose();
    }

    // 在整机旋转、平移之前从主控定位各接口，箭体升空时包围盒很高，基座端口仍按自身距离分级
    private static void ports(RocketCore core,Direction front,PoseStack pose,MultiBufferSource buffers,
                              int light,int overlay,boolean reduced) {
        var ports=core.ports;
        int count=ports.activeCount();
        if (count==0) return;
        var level=core.getLevel();
        var origin=core.getBlockPos();
        var outside=new BlockPos.MutableBlockPos();
        for (int i=0;i<count;i++) {
            int channels=MachinePortRenderer.channels(core,ports.activeMode(i));
            if (channels==0) continue;
            var face=ports.activeFace(i);
            var pos=face.locate(origin,front);
            int range=MachineDetail.range(pos);
            if (range>=2 || !level.hasChunkAt(pos)) continue;
            var side=face.direction(front);
            outside.setWithOffset(pos,side);
            int local=level.hasChunkAt(outside)?LevelRenderer.getLightColor(level,outside):light;
            pose.pushPose();
            pose.translate(pos.getX()-origin.getX(),pos.getY()-origin.getY(),pos.getZ()-origin.getZ());
            // 航天五种主控都以超导底座为基础，沿用超导加工线的金属承座、密封环和通道配色
            FactoryShell.port(pose,buffers,side,channels,4,false,local,overlay,reduced || range>0);
            pose.popPose();
        }
    }

    static void preview(String key,PoseStack pose,MultiBufferSource buffers,int light) {
        var frame=new Frame(pose,buffers,ModelPreferences.simpleMachines(),light,OverlayTexture.NO_OVERLAY);
        if (key.equals(RocketPlan.PAD)) pad(frame,7,-1,0,0);
        else machine(frame,key,0);
    }

    private static void machine(Frame f,String id,float progress) {
        var p=f.pose;
        f.part(id);
        f.part("console_"+id);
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

    private static float smooth(float t) {
        float u=Math.clamp(t,0f,1f);
        return u*u*(3-2*u);
    }

    private static void pad(Frame f,int stages,float t,float progress,double lift) {
        var p=f.pose;
        f.part("tower");
        if (stages>0) f.part("cradle");
        f.part("console_rocket_launchpad");
        for (int i=0;i<ARMS.length;i++) {
            var arm=ARMS[i];
            // 由上至下拔锁转位，再沿导轨回收，最后一节在离地前收好
            float age=stages<arm.stage?50:t-34-(ARMS.length-1-i)*27;
            arm.draw(f,smooth(age/10),smooth((age-10)/38));
        }
        if (stages==0 && progress<=0) return;
        p.pushPose();
        p.translate(0,lift,0);
        if (t>=Spaceflight.EXHAUST) RocketExhaust.shake(p,t);
        for (int i=0;i<stages;i++) stage(f,i);
        if (progress>0 && stages<7 && t<0) {
            p.pushPose();
            p.translate(0,(1-progress)*(stages==0?20:5),0);
            stage(f,stages);
            p.popPose();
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
