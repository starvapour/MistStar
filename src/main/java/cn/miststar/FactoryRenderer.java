package cn.miststar;

import com.google.gson.Gson;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
final class FactoryRenderer implements BlockEntityRenderer<Factories.Anchor> {
    private static final double TURN=Math.PI*2;
    private static final boolean CUSTOM_PASSES=ModList.get().isLoaded("iris") || ModList.get().isLoaded("oculus");
    private static volatile Rig[] pending;
    private static Map<String,Part[]> models=Map.of();
    private static Map<Factories.Plan,Assembly> assemblies=Map.of();
    private final Map<Factories.Anchor,Clock> clocks=new WeakHashMap<>();

    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(Factories.TYPE.get(),context->new FactoryRenderer());
    }

    @SubscribeEvent public static void additional(ModelEvent.RegisterAdditional event) {
        try (var file=Minecraft.getInstance().getResourceManager().openAsReader(Cocoon.id("factory_motion.json"))) {
            pending=new Gson().fromJson(file,Rig[].class);
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
        for (var rig:pending) for (var joint:rig.joints) event.register(rig.location(joint));
    }

    @SubscribeEvent public static void baked(ModelEvent.BakingCompleted event) {
        var next=new HashMap<String,Part[]>();
        var random=RandomSource.create(42L);
        for (var rig:pending) {
            var parts=new Part[rig.joints.length];
            for (int i=0;i<parts.length;i++) {
                var joint=rig.joints[i];
                var model=event.getModels().get(rig.location(joint));
                var faces=model.getQuads(null,null,random,ModelData.EMPTY,null);
                parts[i]=Part.bake(joint,faces.toArray(BakedQuad[]::new));
            }
            next.put(rig.id,parts);
        }
        var lines=new IdentityHashMap<Factories.Plan,Assembly>();
        var first=new HashSet<String>();
        for (var plan:Factories.PLANS) {
            String id="line_"+plan.id()+(first.add(plan.id())?"":"_alt");
            lines.put(plan,new Assembly(next.get(id),next.get("ice_"+id)));
        }
        models=next;
        assemblies=lines;
    }

    private record Assembly(Part[] machine,Part[] sculpture) {}

    private record Rig(String id,Joint[] joints) {
        ModelResourceLocation location(Joint joint) {
            return ModelResourceLocation.standalone(Cocoon.id("block/factory/factory_"+id+"_"+joint.index));
        }
    }

    private record Joint(int index,String name,String axis,float x,float y,float z,
                         String mode,float value,float phase,float rate,int dx,int dy,int dz) {
        void move(PoseStack pose,double time) {
            if (index==0 || mode.equals("fixed")) return;
            double step=value*Math.sin(TURN*(time*rate+phase));
            if (mode.equals("slide")) {
                pose.translate(axis.equals("x")?step:0,axis.equals("y")?step:0,axis.equals("z")?step:0);
                return;
            }
            double angle=mode.equals("spin")?TURN*(time*value+phase):Math.toRadians(step);
            Axis spin=switch (axis) {case "x"->Axis.XP; case "y"->Axis.YP; default->Axis.ZP;};
            pose.translate(x,y,z);
            pose.mulPose(spin.rotation((float)angle));
            pose.translate(-x,-y,-z);
        }
    }

    // 发电站连续运转，拆走部件或停机时不追赶停机时间。加工线直接读取本批工单相位
    private static final class Clock {
        double last=Double.NaN,time;
        double advance(boolean active,double now) {
            if (active) {
                if (now>last) time=(time+(now-last)/80)%1;
                last=now;
            } else last=Double.NaN;
            return time;
        }
    }

    // 仅对世界主视图中的平移机座启用剔除。正交预览、额外阴影通道和其他自定义变换仍交给图形管线
    private static Vec3 viewpoint(Factories.Anchor anchor,PoseStack pose) {
        var mc=Minecraft.getInstance();
        if (CUSTOM_PASSES || mc.level==null || anchor.getLevel()!=mc.level) return null;
        var m=pose.last().pose();
        if ((m.properties()&Matrix4fc.PROPERTY_TRANSLATION)==0) return null;
        var camera=mc.gameRenderer.getMainCamera().getPosition();
        var pos=anchor.getBlockPos();
        if (Math.abs(m.m30()+camera.x-pos.getX())>.001 || Math.abs(m.m31()+camera.y-pos.getY())>.001
                || Math.abs(m.m32()+camera.z-pos.getZ())>.001) return null;
        var projection=RenderSystem.getProjectionMatrix();
        if (!(projection.m00()>0 && projection.m11()>0 && Math.abs(projection.m23()+1)<.01)) return null;
        // 透视投影中心满足裁剪空间 X、Y、W 均为零，反投影时保留走动引起的镜头偏移
        var inverse=new Matrix4f(projection).mul(RenderSystem.getModelViewMatrix()).invert();
        double x=inverse.m20()/inverse.m23(),y=inverse.m21()/inverse.m23(),z=inverse.m22()/inverse.m23();
        return x*x+y*y+z*z<1?new Vec3(x,y,z):null;
    }

    private record View(VertexConsumer out,Vec3 eye,int overlay,boolean active,boolean ice,float brightness) {}

    private record Part(Joint joint,BakedQuad[] faces,float[] planes) {
        static Part bake(Joint joint,BakedQuad[] faces) {
            var planes=new float[faces.length];
            for (int i=0;i<faces.length;i++) {
                var face=faces[i];
                var normal=face.getDirection();
                int axis=switch (normal.getAxis()) {case X->0; case Y->1; case Z->2;};
                var data=face.getVertices();
                int stride=data.length/4;
                // 资源包可能提供斜面，仅记录轴向共面的四边形
                boolean flat=data[axis]==data[stride+axis] && data[axis]==data[2*stride+axis] && data[axis]==data[3*stride+axis];
                planes[i]=flat?Float.intBitsToFloat(data[axis])*normal.getAxisDirection().getStep()-.00025f:Float.NEGATIVE_INFINITY;
            }
            return new Part(joint,faces,planes);
        }

        void draw(PoseStack pose,View view,int light,double time,String slot) {
            boolean sign=joint.name.equals("parallel") || joint.name.equals("series");
            if (sign && !joint.name.equals(slot)) return;
            pose.pushPose();
            if (joint.dx!=0 || joint.dy!=0 || joint.dz!=0) pose.translate(joint.dx,joint.dy,joint.dz);
            if (!view.ice) joint.move(pose,time);
            var frame=pose.last();
            float x=0,y=0,z=0;
            if (view.eye!=null) {
                // 单件仅有刚体变换，转置旋转矩阵即可将观察点还原到当前关节的局部坐标
                var m=frame.pose();
                float dx=(float)view.eye.x-m.m30(),dy=(float)view.eye.y-m.m31(),dz=(float)view.eye.z-m.m32();
                x=m.m00()*dx+m.m01()*dy+m.m02()*dz;
                y=m.m10()*dx+m.m11()*dy+m.m12()*dz;
                z=m.m20()*dx+m.m21()*dy+m.m22()*dz;
            }
            for (int i=0;i<faces.length;i++) {
                var face=faces[i];
                if (view.eye!=null) {
                    float side=switch (face.getDirection()) {
                        case EAST->x; case WEST->-x; case UP->y; case DOWN->-y; case SOUTH->z; case NORTH->-z;
                    };
                    if (side<planes[i]) continue;
                }
                boolean lamp=!view.ice && face.getTintIndex()>0;
                float shade=lamp && !sign?view.brightness:1;
                view.out.putBulkData(frame,face,shade,shade,shade,1,lamp && (view.active || sign)?LightTexture.FULL_BRIGHT:light,view.overlay);
            }
            pose.popPose();
        }
    }

    @Override public int getViewDistance() { return 48; }

    // 装配预览已绘制各块的整机模型，在专件原点补上成形后才出现的连接与总成
    static void preview(PoseStack pose,MultiBufferSource buffers,Factories.Plan plan,boolean ice) {
        var view=new View(buffers.getBuffer(Sheets.solidBlockSheet()),null,OverlayTexture.NO_OVERLAY,false,ice,.34f);
        connect(pose,view,Direction.SOUTH,plan,LightTexture.FULL_BRIGHT,0,true);
    }

    @Override public AABB getRenderBoundingBox(Factories.Anchor anchor) {
        var bounds=new AABB(anchor.getBlockPos());
        if (anchor.getBlockState().getBlock() instanceof Factories.Head head) {
            if (head.part.equals("wind")) return bounds.inflate(2,0,2).expandTowards(0,7,0);
            if (head.part.equals("solar")) return bounds.inflate(5,0,5).expandTowards(0,4,0);
        }
        return bounds.inflate(4,0,4).expandTowards(0,3.65,0);
    }

    private static void draw(PoseStack pose,View view,Direction face,String part,int light,double time,String slot) {
        pose.pushPose();
        pose.translate(.5,0,.5);
        pose.mulPose(Axis.YP.rotationDegrees(-face.toYRot()));
        pose.translate(-.5,0,-.5);
        for (var piece:models.get(part)) piece.draw(pose,view,light,time,slot);
        pose.popPose();
    }

    private static void connect(PoseStack pose,View view,Direction face,Factories.Plan plan,int light,double time,boolean clear) {
        pose.pushPose();
        pose.translate(.5,0,.5);
        pose.mulPose(Axis.YP.rotationDegrees(-face.toYRot()));
        pose.translate(-.5,0,-.5);
        for (var link:plan.links()) {
            if (link.y()>0) continue;
            pose.pushPose();
            pose.translate(link.x()-1+(link.cross()?0:.5),link.y()+link.rise(),-link.z()-(link.cross()?.5:0));
            draw(pose,view,link.cross()?Direction.EAST:Direction.SOUTH,view.ice?"ice_"+link.kind():link.kind(),light,time,"");
            pose.popPose();
        }
        var line=assemblies.get(plan);
        for (var piece:view.ice?line.sculpture:line.machine) {
            // 轮叶和机头外支架只提交到真实空出的方格，受阻时保留机座与各实物
            if (!clear && (plan.id().equals("wind")?piece.joint.dz>0 || piece.joint.dy>=5:piece.joint.dx>=3)) continue;
            piece.draw(pose,view,light,time,"");
        }
        pose.popPose();
    }

    // 每面定日镜的中心对准塔冠相应的一面。只在真正进水发电时画反光，挡住光路就略过该束
    private static void reflect(Factories.Anchor anchor,PoseStack pose,MultiBufferSource buffers,Direction face,double time) {
        var level=anchor.getLevel();
        var right=face.getCounterClockWise();
        var probe=new BlockPos.MutableBlockPos();
        pose.pushPose();
        pose.translate(.5,0,.5);
        pose.mulPose(Axis.YP.rotationDegrees(-face.toYRot()));
        pose.translate(-.5,0,-.5);
        pose.scale(1/32f,1/32f,1/32f);
        var frame=pose.last();
        var out=buffers.getBuffer(VeinEmission.FILAMENTS);
        for (int i=-1;i<=1;i++) for (int j=-1;j<=1;j++) {
            if (i==0 && j==0) continue;
            probe.set(anchor.getBlockPos()).move(right,2+i).move(face,-3-j).move(Direction.UP,2);
            var chunk=level.getChunkSource().getChunkNow(probe.getX()>>4,probe.getZ()>>4);
            if (chunk==null || !chunk.getBlockState(probe).isAir() || !chunk.getBlockState(probe.move(Direction.UP)).isAir()) continue;
            float x=80+i*64,z=-80-j*64;
            float tx=80+i*(j==0?9:4),tz=-80-j*9;
            float u=.75f+.012f*(float)Math.sin(TURN*time+i+2*j);
            for (int side=0;side<2;side++) {
                float dx=side==0?1:0,dz=1-dx;
                out.addVertex(frame,x-dx*5,55,z-dz*5).setUv(u,.5f).setColor(0xff604825);
                out.addVertex(frame,x+dx*5,55,z+dz*5).setUv(u,1).setColor(0xff604825);
                out.addVertex(frame,tx+dx*2,148,tz+dz*2).setUv(u,1).setColor(0xffba924c);
                out.addVertex(frame,tx-dx*2,148,tz-dz*2).setUv(u,.5f).setColor(0xffba924c);
            }
        }
        pose.popPose();
    }

    @Override public void render(Factories.Anchor anchor,float partial,PoseStack pose,MultiBufferSource buffers,
                                 int light,int overlay) {
        var state=anchor.getBlockState();
        var head=(Factories.Head)state.getBlock();
        var level=anchor.getLevel();
        var face=state.getValue(Machines.FACING);
        var start=anchor.getBlockPos();
        var origin=start.relative(face.getClockWise());
        var plan=level==null?null:Factories.formed(level,origin,face,head);
        var core=!head.ice && plan!=null?level.getBlockEntity(origin):null;
        int count=0;
        boolean active=false;
        double time=0;
        if (plan!=null && plan.power()) {
            if (core instanceof GridPowerEntity generator && generator.generator) {
                active=generator.active();
                count=plan.unlocked(generator.tier);
            }
        } else if (plan!=null && core instanceof MachineEntity machine) {
            var display=machine.display;
            boolean instant=display.instant() && display.finished(partial) && plan.id().equals(display.lastLineId());
            boolean working=display.working() && plan.id().equals(display.lineId());
            active=instant || machine.active && working;
            time=instant?1-display.flash(partial):working?display.progress(partial):0;
            count=plan.unlocked(machine.tier);
        }
        boolean clear=plan==null || !(plan.id().equals("wind") || plan.id().equals("hydro"))
                || PowerStation.clearance(level,origin,face,plan.id());
        active&=clear;
        if (core instanceof GridPowerEntity)
            time=clocks.computeIfAbsent(anchor,a->new Clock()).advance(active,level.getGameTime()+(double)partial);
        var view=new View(buffers.getBuffer(Sheets.solidBlockSheet()),viewpoint(anchor,pose),overlay,active,head.ice,
                active?.94f+.06f*(float)Math.sin(3*TURN*time):.34f);
        if (!head.ice) draw(pose,view,face,head.part,light,time,"");
        if (plan==null) {
            if (!head.ice && head.plan.tier()==5) VeinEmission.factory(anchor,pose,buffers,partial,null,false);
            return;
        }
        connect(pose,view,face,plan,light,time,clear);
        if (head.ice) return;
        var pos=new BlockPos.MutableBlockPos();
        // 固定外壳留在各自区块里，只由专件提交活动机构和接通后露出的插座标记
        for (var cell:plan.members()) if (!cell.part().equals(head.part)) {
            cell.locate(pos,origin,face);
            pose.pushPose();
            pose.translate(pos.getX()-start.getX(),cell.y(),pos.getZ()-start.getZ());
            draw(pose,view,level.getBlockState(pos).getValue(Machines.FACING),cell.part(),LevelRenderer.getLightColor(level,pos),time,"");
            pose.popPose();
        }
        // 锁定位置上的插件保留完整机构，停在初始姿态且不点亮空槽
        var idle=count==plan.sockets().size()?view:new View(view.out,view.eye,overlay,false,false,.34f);
        for (int i=0;i<plan.sockets().size();i++) {
            var slot=plan.sockets().get(i);
            var part=plan.plugin(level,origin,face,false,slot,pos);
            if (i>=count && part.isEmpty()) continue;
            pose.pushPose();
            if (part.isEmpty()) {
                pose.translate(pos.getX()-start.getX(),0,pos.getZ()-start.getZ());
                pose.translate(.5,0,.5);
                pose.mulPose(Axis.YP.rotationDegrees(-face.toYRot()));
                pose.translate(-.5,0,-.5);
                String mark=slot.part().equals("+")?"parallel":"series";
                for (var piece:models.get("bed")) if (piece.joint.name.equals(mark))
                    piece.draw(pose,view,light,time,mark);
            } else {
                pose.translate(pos.getX()-start.getX(),slot.y(),pos.getZ()-start.getZ());
                draw(pose,i<count?view:idle,level.getBlockState(pos).getValue(Machines.FACING),part,
                        LevelRenderer.getLightColor(level,pos),i<count?time:0,"");
            }
            pose.popPose();
        }
        // 切换物品和液体渲染缓冲区之前，先完成所有共享方块纹理的提交
        if (core instanceof MachineEntity machine)
            FactoryTransfer.draw(anchor,plan,machine,face,partial,pose,buffers,light,overlay);
        if (active && plan.id().equals("solar")) reflect(anchor,pose,buffers,face,time);
        if (plan.tier()==5) VeinEmission.factory(anchor,pose,buffers,partial,plan,active);
    }
}
