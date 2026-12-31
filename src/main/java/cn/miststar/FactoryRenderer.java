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
import org.joml.Quaternionf;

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
                parts[i]=Part.bake(joint,faces.toArray(BakedQuad[]::new),Tool.of(rig.id,joint.name));
            }
            next.put(rig.id,parts);
        }
        var lines=new IdentityHashMap<Factories.Plan,Assembly>();
        var first=new HashSet<String>();
        var compact=CompactFactory.load();
        for (var plan:Factories.PLANS) {
            String id="line_"+plan.id()+(first.add(plan.id())?"":"_alt");
            // 密闭介质走管汇，不能再把工艺流体装在开放机床的输送托盘上。
            boolean tray=switch (plan.id()) {
                case "distillation","cracking","polymerization","compression","liquefaction","drilling" -> false;
                default -> !plan.power();
            };
            lines.put(plan,new Assembly(next.get(id),next.get("ice_"+id),new CompactFactory(id,compact.get(id)),tray));
        }
        models=next;
        assemblies=lines;
    }

    private record Assembly(Part[] machine,Part[] sculpture,CompactFactory compact,boolean tray) {}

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
        long lightTick=Long.MIN_VALUE;
        boolean sunlight;

        boolean lit(Factories.Anchor anchor,BlockPos origin,Direction face) {
            var level=anchor.getLevel();
            if (lightTick!=level.getGameTime()) {
                lightTick=level.getGameTime();
                sunlight=PowerStation.mirrors(level,origin,face).available();
            }
            return sunlight;
        }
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

    // 烘焙时只标出真正装在核心上的机构。空槽不画工作件，固定轴座、套筒和机壳仍在。
    private enum Tool {
        WIND(0xf9f2e3,0xc398ff), WATER(0xa7de60,0x4af497), STEAM(0x658dff,0x61eee4),
        GENERATOR(0x658dff,0xc898ff), GRINDER(0xf45773,0x61eee4), SIEVE(0x658dff,0xc398ff),
        DIE(0xf45773,0x61eee4), ROLLER(0x658dff,0x61eee4), DRAW(0x658dff,0x61eee4), CHUCK(0xc398ff,0x51c79b),
        IMPELLER(0xa7de60,0x4af497), BIT(0x61eee4,0x61eee4);

        final int coat,film;
        Tool(int coat,int film) { this.coat=coat; this.film=film; }

        static Tool of(String id,String name) {
            return switch (id) {
                case "line_wind" -> name.equals("windwheel") || name.startsWith("power_face")?WIND:null;
                case "line_hydro" -> name.equals("waterwheel") || name.startsWith("power_face")?WATER:null;
                case "line_turbine","line_combined_cycle","line_biomass" ->
                        name.startsWith("power_face") || name.startsWith("rotor") || name.startsWith("return")
                                ?(id.equals("line_biomass")?GENERATOR:STEAM):null;
                case "line_fission","line_fusion" -> name.startsWith("pump_") || name.startsWith("return_")?GENERATOR:null;
                case "line_wash","line_wash_alt","line_flotation","line_flotation_alt","line_micronizer" ->
                        name.startsWith("rotor") || name.startsWith("mill") || name.startsWith("roller")?GRINDER:null;
                case "line_sorting","line_fraction" -> name.startsWith("sieve")?SIEVE:null;
                case "line_etch","line_coating","line_deposition","line_distillation" -> name.equals("plunge")?DIE:null;
                case "line_polymerization" -> name.startsWith("impeller")?IMPELLER:null;
                case "line_compression","line_gas_turbine" -> name.startsWith("rotor") || name.startsWith("power_face")?GENERATOR:null;
                case "line_drilling" -> name.equals("motor")?GENERATOR:name.equals("drill")?BIT:null;
                case "line_lathe" -> name.equals("spindle")?ROLLER:null;
                case "line_optics" -> name.equals("draw")?DRAW:null;
                case "line_lithography" -> name.equals("objective")?CHUCK:null;
                default -> null;
            };
        }

        int tint(int grade,int style,int sample) {
            // 迎风边和水斗的包边与腹板分色，保留铆钉、轴承及凹部明暗。
            if (style==13 && this==WIND && grade>=4) return grade==4?0xbadff6:0xbca6ef;
            if (style==13 && this==GENERATOR) {
                if (grade==3) return 0x99d6bc;
                if (grade>=4) return grade==4?0x91b8fa:0xb6a2eb;
            }
            if (grade>=4 && (style==16 || style==17 || style==15 && this!=WATER)) return grade==4?coat:film;
            return FactoryShell.tint(grade,style,sample);
        }
    }

    private record View(VertexConsumer out,Vec3 eye,int overlay,boolean active,boolean ice,float brightness,int grade,int sample,
                        int installed,int bit) {
        int gradeOf(Tool tool) { return tool==Tool.BIT?bit:installed; }
    }

    private record Part(Joint joint,BakedQuad[] faces,float[] planes,Quaternionf mirror,Tool tool) {
        static Part bake(Joint joint,BakedQuad[] faces,Tool tool) {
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
            Quaternionf tilt=null;
            if (joint.name.startsWith("heliostat_")) {
                var ray=PowerStation.reflection(joint.dx+1,-joint.dz);
                // 直射天光和指向塔冠的出射光平分线即法线。模型沿负 Z 向后延伸。
                var normal=ray.receiver().subtract(ray.mirror()).normalize().add(0,1,0).normalize();
                tilt=new Quaternionf().rotationTo(0,1,0,(float)normal.x,(float)normal.y,(float)-normal.z);
            }
            return new Part(joint,faces,planes,tilt,tool);
        }

        void draw(PoseStack pose,View view,int light,double time,String slot) {
            boolean sign=joint.name.equals("parallel") || joint.name.equals("series");
            if (sign && !joint.name.equals(slot)) return;
            if (joint.name.startsWith("grade") && joint.name.length()==6 &&
                    joint.name.charAt(5)-'0'!=(view.ice?2:view.grade)) return;
            pose.pushPose();
            if (joint.dx!=0 || joint.dy!=0 || joint.dz!=0) pose.translate(joint.dx,joint.dy,joint.dz);
            if (mirror!=null) {
                pose.translate(joint.x,joint.y,joint.z);
                pose.mulPose(mirror);
                pose.translate(-joint.x,-joint.y,-joint.z);
            } else if (!view.ice) joint.move(pose,time);
            var frame=pose.last();
            int installed=view.gradeOf(tool);
            boolean fitted=tool!=null && installed>=2;
            float x=0,y=0,z=0;
            if (view.eye!=null) {
                // 单件仅有刚体变换，转置旋转矩阵即可将观察点还原到当前关节的局部坐标
                var m=frame.pose();
                float dx=(float)view.eye.x-m.m30(),dy=(float)view.eye.y-m.m31(),dz=(float)view.eye.z-m.m32();
                x=m.m00()*dx+m.m01()*dy+m.m02()*dz;
                y=m.m10()*dx+m.m11()*dy+m.m12()*dz;
                z=m.m20()*dx+m.m21()*dy+m.m22()*dz;
            }
            if (fitted && installed<5 && joint.mode.equals("spin")) {
                // 各分片共用同一个世界轴心。只改变叶径，轴端与机座贴合，轴对齐面的法线方向不变。
                float radius=1-(5-installed)*.04f;
                float sx=joint.axis.equals("x")?1:radius,sy=joint.axis.equals("y")?1:radius,sz=joint.axis.equals("z")?1:radius;
                frame.pose().translate(joint.x,joint.y,joint.z).scale(sx,sy,sz).translate(-joint.x,-joint.y,-joint.z);
                if (view.eye!=null) {
                    x=joint.x+(x-joint.x)/sx;
                    y=joint.y+(y-joint.y)/sy;
                    z=joint.z+(z-joint.z)/sz;
                }
            }
            for (int i=0;i<faces.length;i++) {
                var face=faces[i];
                if (view.eye!=null) {
                    float side=switch (face.getDirection()) {
                        case EAST->x; case WEST->-x; case UP->y; case DOWN->-y; case SOUTH->z; case NORTH->-z;
                    };
                    if (side<planes[i]) continue;
                }
                int style=face.getTintIndex();
                boolean lamp=!view.ice && style>0 && style<4;
                boolean sample=style==6 && view.active && view.sample>=0 && !view.ice;
                float shade=lamp && !sign?view.brightness:1;
                int rgb=view.ice?0xffffff:fitted?tool.tint(installed,style,view.sample):FactoryShell.tint(view.grade,style,view.sample);
                // 吸热管、观察窗和反应腔中相邻各段依次亮起，光色来自这一批真正使用的材料
                if (sample) {
                    int[] data=face.getVertices();
                    float offset=joint.dx+Float.intBitsToFloat(data[0])+joint.dy+Float.intBitsToFloat(data[1])
                            -joint.dz-Float.intBitsToFloat(data[2]);
                    shade=.82f+.18f*(float)Math.cos(TURN*(time*2-offset*.42));
                }
                view.out.putBulkData(frame,face,shade*(rgb>>16&255)/255f,shade*(rgb>>8&255)/255f,shade*(rgb&255)/255f,
                        1,sample || lamp && (view.active || sign)?LightTexture.FULL_BRIGHT:light,view.overlay);
            }
            pose.popPose();
        }
    }

    @Override public int getViewDistance() { return 512; }

    // 成型整机在专件锚点一次画完，物品页仅另画已选插件
    static void preview(PoseStack pose,MultiBufferSource buffers,Factories.Plan plan,boolean ice) {
        preview(pose,buffers,plan,ice,ice?6:plan.tier());
    }

    static void preview(PoseStack pose,MultiBufferSource buffers,Factories.Plan plan,boolean ice,int tier) {
        preview(pose,buffers,plan,ice,tier,null);
    }

    static void preview(PoseStack pose,MultiBufferSource buffers,Factories.Plan plan,boolean ice,int tier,int[] options) {
        var solid=buffers.getBuffer(Sheets.solidBlockSheet());
        boolean compact=ModelPreferences.simpleMachines();
        var view=new View(compact?solid:ItemFaceBatch.forModel(solid),null,OverlayTexture.NO_OVERLAY,false,ice,.34f,ice?6:tier,-1,-1,-1);
        connect(pose,view,Direction.SOUTH,plan,LightTexture.FULL_BRIGHT,0,true,null,compact);
        for (int i=0;i<plan.unlocked(tier);i++) {
            if (options!=null && i<options.length && options[i]>0) continue;
            socket(pose,view,Direction.SOUTH,plan.sockets().get(i),LightTexture.FULL_BRIGHT,compact);
        }
        if (compact && !ice && tier>=plan.tier())
            CompactDraw.activity(pose,buffers,Direction.SOUTH,LightTexture.FULL_BRIGHT,view.overlay,false,0);
    }

    @Override public boolean shouldRenderOffScreen(Factories.Anchor anchor) {
        return anchor.getBlockState().getBlock() instanceof Factories.Head head && head.part.equals("solar");
    }

    @Override public boolean shouldRender(Factories.Anchor anchor,Vec3 camera) {
        return shouldRenderOffScreen(anchor)
                ?getRenderBoundingBox(anchor).distanceToSqr(camera)<(double)getViewDistance()*getViewDistance()
                :BlockEntityRenderer.super.shouldRender(anchor,camera);
    }

    @Override public AABB getRenderBoundingBox(Factories.Anchor anchor) {
        var bounds=new AABB(anchor.getBlockPos());
        if (anchor.getBlockState().getBlock() instanceof Factories.Head head) {
            if (head.part.equals("wind")) return bounds.inflate(2,0,2).expandTowards(0,7,0);
            if (head.part.equals("distillation") || head.part.equals("drilling"))
                return bounds.inflate(3,0,3).expandTowards(0,4,0);
            if (head.part.equals("solar")) {
                var face=anchor.getBlockState().getValue(Machines.FACING);
                var right=face.getCounterClockWise();
                return bounds.expandTowards(-5*right.getStepX(),0,-5*right.getStepZ())
                        .expandTowards(3*right.getStepX(),0,3*right.getStepZ())
                        .expandTowards(-9*face.getStepX(),4,-9*face.getStepZ()).inflate(.25,0,.25);
            }
        }
        return bounds.inflate(4,0,4).expandTowards(0,3.65,0);
    }

    private static void draw(PoseStack pose,View view,Direction face,String part,int light,double time,String slot) {
        pose.pushPose();
        pose.translate(.5,0,.5);
        pose.mulPose(Axis.YP.rotationDegrees(-face.toYRot()));
        pose.translate(-.5,0,-.5);
        var pieces=models.get(part);
        if (pieces!=null) for (var piece:pieces) piece.draw(pose,view,light,time,slot);
        pose.popPose();
    }

    private static void socket(PoseStack pose,View view,Direction face,Factories.Cell slot,int light,boolean compact) {
        pose.pushPose();
        pose.translate(.5,0,.5);
        pose.mulPose(Axis.YP.rotationDegrees(-face.toYRot()));
        pose.translate(slot.x()-1.5,slot.y()-1+(compact?2.25:2.04)/32,-slot.z()-.5);
        String mark=slot.part().equals("+")?"parallel":"series";
        for (var piece:models.get("bed")) if (piece.joint.name.equals(mark)) {
            // 简模底座只需露出顶面的串并联标记
            if (!compact) piece.draw(pose,view,light,0,mark);
            else for (var quad:piece.faces) if (quad.getDirection()==Direction.UP)
                view.out.putBulkData(pose.last(),quad,1,1,1,1,LightTexture.FULL_BRIGHT,view.overlay);
        }
        pose.popPose();
    }

    private static void connect(PoseStack pose,View view,Direction face,Factories.Plan plan,int light,double time,boolean clear,
                                Factories.Anchor anchor,boolean compact) {
        pose.pushPose();
        pose.translate(.5,0,.5);
        pose.mulPose(Axis.YP.rotationDegrees(-face.toYRot()));
        pose.translate(-.5,0,-.5);
        var line=assemblies.get(plan);
        if (compact) {
            line.compact.draw(pose.last(),view.out,view.eye,anchor,face,view.grade,light,view.overlay,clear,
                    view.bit>=0?view.bit:view.installed);
            if (view.bit>=0 && (view.eye==null || view.eye.z>1))
                CompactFittings.scale(pose.last(),view.out,1,27,view.installed,light,view.overlay);
            pose.popPose();
            return;
        }
        var cursor=new BlockPos.MutableBlockPos();
        int prev=-1,lit=light;
        for (var piece:view.ice?line.sculpture:line.machine) {
            if (piece.tool!=null && view.gradeOf(piece.tool)==0) continue;
            // 轮叶和机头外支架只提交到真实空出的方格，受阻时保留机座与各实物
            var p=piece.joint;
            if (!clear && (plan.id().equals("wind")?p.dz>0 || p.dy>=5:p.dx>=1)) continue;
            int cell=((p.dx+8)*16+p.dy)*16+p.dz;
            if (anchor!=null && cell!=prev) {
                cursor.set(anchor.getBlockPos()).move(face.getCounterClockWise(),p.dx).move(face,p.dz).move(Direction.UP,p.dy);
                var state=Factories.loaded(anchor.getLevel(),cursor);
                lit=state==null?light:LevelRenderer.getLightColor(anchor.getLevel(),state,cursor);
                prev=cell;
            }
            piece.draw(pose,view,lit,time,"");
        }
        pose.popPose();
    }

    // 反光束的近边紧贴镜面，远端收束至塔冠。起止点与发电时逐格检查的光路相同。
    private static void reflect(PoseStack pose,MultiBufferSource buffers,Direction face,double time) {
        pose.pushPose();
        pose.translate(.5,0,.5);
        pose.mulPose(Axis.YP.rotationDegrees(-face.toYRot()));
        pose.translate(-.5,0,-.5);
        pose.scale(1/32f,1/32f,1/32f);
        var frame=pose.last();
        var out=buffers.getBuffer(VeinEmission.FILAMENTS);
        for (var ray:PowerStation.RAYS) {
            var from=ray.mirror();
            var to=ray.receiver();
            float x=(float)(from.x-1)*32,y=(float)from.y*32,z=(float)(1-from.z)*32;
            float tx=(float)(to.x-1)*32,ty=(float)to.y*32,tz=(float)(1-to.z)*32;
            float radius=(float)Math.hypot(tx-x,tz-z);
            float ux=(tx-x)/radius,uz=(tz-z)/radius;
            float slope=radius/(float)(Math.hypot(radius,ty-y)+ty-y);
            float u=.75f+.012f*(float)Math.sin(TURN*time+from.x+2*from.z);
            for (int side=0;side<2;side++) {
                float dx=side==0?-uz:ux,dy=side==0?0:-slope,dz=side==0?ux:uz;
                float ex=side==0?-uz*2:0,ey=side==0?0:-2,ez=side==0?ux*2:0;
                out.addVertex(frame,x-dx*6,y-dy*6,z-dz*6).setUv(u,.5f).setColor(0xff604825);
                out.addVertex(frame,x+dx*6,y+dy*6,z+dz*6).setUv(u,1).setColor(0xff604825);
                out.addVertex(frame,tx+ex,ty+ey,tz+ez).setUv(u,1).setColor(0xffba924c);
                out.addVertex(frame,tx-ex,ty-ey,tz-ez).setUv(u,.5f).setColor(0xffba924c);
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
        if (plan==null && CompactModels.active(state,start)) return;
        int range=plan==null?0:assemblies.get(plan).compact.range(start,face);
        boolean compact=plan!=null && (ModelPreferences.simpleMachines() || range>0);
        boolean wheel=plan!=null && (plan.id().equals("wind") || plan.id().equals("hydro"));
        // 远景仅风轮、水轮仍会改变整机剪影。-1 表示无此槽，沿用原模型（含冰雕、摆件和预览）。
        var core=(range<2 || wheel) && !head.ice && plan!=null && head.tier>=plan.tier()?level.getBlockEntity(origin):null;
        var parts=core instanceof GridPowerEntity e?e.parts:core instanceof MachineEntity m?m.parts:null;
        int installed=parts==null || parts.getContainerSize()==0?-1:parts.visual(plan.id(),0);
        int bit=installed>=0 && plan.id().equals("drilling")?parts.visual(plan.id(),1):-1;
        boolean active=false;
        double time=0;
        if (plan!=null && plan.power()) {
            if (core instanceof GridPowerEntity generator && generator.generator) {
                active=generator.active();
            }
        } else if (plan!=null && core instanceof MachineEntity machine) {
            var display=machine.display;
            boolean instant=display.instant() && display.finished(partial) && plan.id().equals(display.lastLineId());
            boolean working=display.working() && plan.id().equals(display.lineId());
            active=instant || machine.active && working;
            if (!compact) time=instant?1-display.flash(partial):working?display.progress(partial):0;
        }
        boolean clear=!wheel || PowerStation.clearance(level,origin,face,plan.id());
        active&=clear && installed!=0 && bit!=0;
        if (compact) clocks.remove(anchor);
        else if (core instanceof GridPowerEntity)
            time=clocks.computeIfAbsent(anchor,a->new Clock()).advance(active,level.getGameTime()+(double)partial);
        var solid=buffers.getBuffer(Sheets.solidBlockSheet());
        var view=new View(compact?solid:ItemFaceBatch.forModel(solid),viewpoint(anchor,pose),overlay,active,head.ice,
                active && !compact?.94f+.06f*(float)Math.sin(3*TURN*time):.34f,head.tier,core==null || compact?-1:FactoryTint.color(core),installed,bit);
        if (plan==null) {
            if (!head.ice) draw(pose,view,face,Factories.id(head.part,head.tier).replace("factory_",""),light,0,"");
            if (head.tier==5) VeinEmission.factory(anchor,pose,buffers,partial,null,false);
            return;
        }
        connect(pose,view,face,plan,light,time,clear,anchor,compact);
        if (range>=2) return;
        var pos=new BlockPos.MutableBlockPos();
        int count=plan.unlocked(head.tier);
        if (compact) {
            // 插件实体方块已经进入区块网格，只给真正空着的槽位画标记
            for (int i=0;i<count;i++) {
                var slot=plan.sockets().get(i);
                var block=Factories.loaded(level,slot.locate(pos,origin,face));
                if (block!=null && block.isAir()) socket(pose,view,face,slot,light,true);
            }
            if (core!=null) {
                FactoryShell.ports(anchor,head,plan,core,face,pose,buffers,light,overlay,true);
                CompactDraw.activity(pose,buffers,face,light,overlay,active,level.getGameTime()%3600+partial);
            }
            return;
        }
        var idle=new View(view.out,view.eye,overlay,false,false,.34f,head.tier,-1,-1,-1);
        var upgrades=head.ice?null:plan.evaluate(head.tier,plan.modules(level,origin,face));
        for (int i=0;i<plan.sockets().size();i++) {
            var slot=plan.sockets().get(i);
            var block=Factories.loaded(level,slot.locate(pos,origin,face));
            if (block==null) continue;
            var module=upgrades==null?null:upgrades.parts()[i];
            if (module==null) {
                if (i<count && block.isAir()) socket(pose,view,face,slot,light,false);
            } else if (!CompactModels.active(block,pos)) {
                pose.pushPose();
                pose.translate(pos.getX()-start.getX(),slot.y(),pos.getZ()-start.getZ());
                boolean open=upgrades.state(i)==Factories.ModuleState.ACTIVE;
                draw(pose,open?view:idle,block.getValue(Machines.FACING),Factories.id(module.part,module.tier).replace("factory_",""),
                        LevelRenderer.getLightColor(level,pos),open?time:0,"");
                pose.popPose();
            }
        }
        if (head.ice) {
            if (plan.id().equals("fusion")) FusionGlass.draw(pose,buffers,face,true);
            return;
        }
        if (core!=null) FactoryShell.ports(anchor,head,plan,core,face,pose,buffers,light,overlay,false);
        // 切换物品和液体渲染缓冲区之前，先完成所有共享方块纹理的提交
        if (core instanceof MachineEntity machine && assemblies.get(plan).tray)
            FactoryTransfer.draw(anchor,plan,machine,face,partial,pose,buffers,light,overlay);
        if (active && plan.id().equals("fusion") && core instanceof GridPowerEntity generator && generator.fusionStart()>=0)
            FusionLight.draw(pose,buffers,face,level.getGameTime()-generator.fusionStart()+(double)partial);
        if (plan.id().equals("fusion")) FusionGlass.draw(pose,buffers,face,false);
        if (active && plan.id().equals("solar") && clocks.get(anchor).lit(anchor,origin,face))
            reflect(pose,buffers,face,time);
        if (head.tier==5) VeinEmission.factory(anchor,pose,buffers,partial,plan,active);
    }
}
