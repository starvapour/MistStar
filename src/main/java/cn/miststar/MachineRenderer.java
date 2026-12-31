package cn.miststar;

import com.google.gson.Gson;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.client.resources.model.SimpleBakedModel;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.data.ModelData;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
final class MachineRenderer implements BlockEntityRenderer<MachineEntity> {
    private static final double TURN=2*Math.PI;
    private static final int[] FIRE_X={12,13,13,19,16,16};
    private static volatile Rig[] pending;
    private static volatile Map<String,Part[][]> prepared;
    private static Map<String,Part[][]> models=Map.of();
    private final Map<BlockEntity,Clock> clocks=new WeakHashMap<>();

    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(Machines.TYPE.get(),context->new MachineRenderer());
        event.registerBlockEntityRenderer(GridPower.TYPE.get(),context->new MachineRenderer()::renderPower);
        event.registerBlockEntityRenderer(LogisticsDriver.TYPE.get(),context->new MachineRenderer()::renderDriver);
        event.registerBlockEntityRenderer(PipeAssembler.TYPE.get(),context->new MachineRenderer()::renderAssembler);
        event.registerBlockEntityRenderer(ComputeServer.TYPE.get(),context->new MachineRenderer()::renderServer);
        event.registerBlockEntityRenderer(IdleCrank.TYPE.get(),context->new MachineRenderer()::renderCrank);
    }

    @SubscribeEvent public static void items(FMLClientSetupEvent event) {
        event.enqueueWork(()->{
            for (String kind:MachineGuide.TYPES) if (Machines.operational(kind,0))
                ItemProperties.register(Machines.item("wood_"+kind),Cocoon.id("machine_wear"),
                        (stack,world,holder,seed)->Machines.wear(stack)/8f);
        });
    }

    // 只给运动部件和受开关控制的发光件另行烘焙，固定外壳留在区块网格里
    @SubscribeEvent public static void additional(ModelEvent.RegisterAdditional event) {
        var rigs=new ArrayList<Rig>();
        for (var name:List.of("machine_motion.json","grid_motion.json","driver_motion.json","digital_motion.json")) {
            try (var reader=Minecraft.getInstance().getResourceManager().openAsReader(Cocoon.id(name))) {
                rigs.addAll(List.of(new Gson().fromJson(reader,Rig[].class)));
            } catch (IOException error) {
                throw new UncheckedIOException(error);
            }
        }
        pending=rigs.toArray(Rig[]::new);
        for (var rig:pending) for (var skin:rig.stages) for (var joint:rig.joints)
            event.register(joint.location(skin));
    }

    // 先装入实际工作座，再由 CompactModels 和 InventoryPose 接管简化模型与物品栏位移
    @SubscribeEvent(priority=EventPriority.HIGH)
    public static void prepare(ModelEvent.ModifyBakingResult event) {
        var result=new HashMap<String,Part[][]>();
        var random=RandomSource.create(42L);
        var fittings=new WorkingPartRenderer(event.getModels());
        for (var rig:pending) {
            var stages=new Part[rig.stages.length][rig.joints.length];
            for (int i=0;i<stages.length;i++) for (int j=0;j<rig.joints.length;j++) {
                var joint=rig.joints[j];
                var model=event.getModels().get(joint.location(rig.stages[i]));
                var faces=model.getQuads(null,null,random,ModelData.EMPTY,null);
                // 5 是背包原稿里的示范坯。工作中的实体另以真实库存绘制工件。
                var body=faces.stream().filter(q->q.getTintIndex()!=5).toArray(BakedQuad[]::new);
                stages[i][j]=new Part(joint,body,fittings.mount(rig.id,joint.index,body));
            }
            for (var part:stages[0]) if (part.mount!=null) {
                emptyMachine(event.getModels(),rig.id,stages[0],random);
                break;
            }
            result.put(rig.id,stages);
        }
        prepared=result;
    }

    @SubscribeEvent public static void baked(ModelEvent.BakingCompleted event) {
        models=prepared;
        prepared=null;
    }

    // 机器拆下时零件独立退回，图标沿用朝南机壳、静止关节和空夹座
    private static void emptyMachine(Map<ModelResourceLocation,BakedModel> baked,String id,Part[] parts,RandomSource random) {
        var name=Cocoon.id(id);
        var state=BuiltInRegistries.BLOCK.get(name).defaultBlockState().setValue(Machines.FACING,Direction.SOUTH);
        var shell=baked.get(BlockModelShaper.stateToModelLocation(state));
        if (shell==null) return;
        baked.computeIfPresent(new ModelResourceLocation(name,"inventory"),(key,item)->{
            var builder=new SimpleBakedModel.Builder(false,true,true,item.getTransforms(),item.getOverrides())
                    .particle(item.getParticleIcon());
            for (var face:shell.getQuads(state,null,random,ModelData.EMPTY,null)) builder.addUnculledFace(face);
            // 世界里的状态标记仅供动画用，物品着色器按材质原色显示
            Consumer<BakedQuad> add=q->builder.addUnculledFace(q.isTinted()
                    ?new BakedQuad(q.getVertices(),-1,q.getDirection(),q.getSprite(),q.isShade(),q.hasAmbientOcclusion()):q);
            for (var part:parts) {
                if (part.mount!=null) part.mount.empty(add);
                else for (var face:part.faces) add.accept(face);
            }
            return builder.build();
        });
    }

    private record Rig(String id,String[] stages,Joint[] joints) {}

    private record Joint(int index,String axis,float x,float y,float z,String mode,
                         float value,float phase,float rate,boolean glass) {
        private ModelResourceLocation location(String skin) {
            return ModelResourceLocation.standalone(Cocoon.id("block/machine/"+skin+"_"+index));
        }

        private void apply(PoseStack pose,double time,MachineWorkpiece.Frame work) {
            if (index==0) return;
            double amount=value*Math.sin(TURN*(time*rate+phase));
            if (work!=null && work.stroke(index)) {
                // 模具和夹具随工单进退，电解机的指针跟随各自气仓的实际压力
                amount=value*(1-2*work.travel(index))*(phase>.5f?-1:1);
            }
            if (mode.equals("slide")) {
                pose.translate(axis.equals("x")?amount:0,axis.equals("y")?amount:0,axis.equals("z")?amount:0);
                return;
            }
            double angle=mode.equals("spin")?TURN*(time*value+phase):Math.toRadians(amount);
            Axis spin=switch (axis) {case "x"->Axis.XP; case "y"->Axis.YP; default->Axis.ZP;};
            pose.translate(x,y,z);
            pose.mulPose(spin.rotation((float)angle));
            pose.translate(-x,-y,-z);
        }
    }

    // 连续发电、储能没有批次，单独累计带电时间。
    private static final class Clock {
        private double last=Double.NaN;
        private double time;

        double advance(BlockEntity machine,boolean active,float partial) {
            if (active) {
                double now=machine.getLevel().getGameTime()+(double)partial;
                if (now>last) time=(time+(now-last)/80)%1;
                last=now;
            } else last=Double.NaN;
            return time;
        }
    }

    @Override public void render(MachineEntity machine,float partial,PoseStack pose,MultiBufferSource buffers,
                                 int light,int overlay) {
        draw(machine,machine.id,machine.turning(),partial,pose,buffers,light,overlay);
    }

    private void renderPower(GridPowerEntity machine,float partial,PoseStack pose,MultiBufferSource buffers,
                             int light,int overlay) {
        var id=BuiltInRegistries.BLOCK.getKey(machine.getBlockState().getBlock()).getPath();
        draw(machine,id,machine.turning(),partial,pose,buffers,light,overlay);
    }

    private void renderDriver(LogisticsDriver.Entity machine,float partial,PoseStack pose,MultiBufferSource buffers,
                              int light,int overlay) {
        var id=BuiltInRegistries.BLOCK.getKey(machine.getBlockState().getBlock()).getPath();
        draw(machine,id,machine.turning(),partial,pose,buffers,light,overlay);
    }

    private void renderAssembler(PipeAssembler.Entity machine,float partial,PoseStack pose,MultiBufferSource buffers,
                                 int light,int overlay) {
        var id=BuiltInRegistries.BLOCK.getKey(machine.getBlockState().getBlock()).getPath();
        draw(machine,id,machine.turning(),partial,pose,buffers,light,overlay);
    }

    private void renderServer(ComputeServer.Entity machine,float partial,PoseStack pose,MultiBufferSource buffers,
                              int light,int overlay) {
        if (!machine.getBlockState().getValue(ComputeServer.FORMED)) {
            draw(machine,machine.id(),machine.turning() || machine.running(),partial,pose,buffers,light,overlay);
            ComputeServerRenderer.indicators(machine,pose,buffers,light,overlay);
            return;
        }
        // 拼合后的柜体和端口由阵列统一选择细节等级
        clocks.remove(machine);
        ComputeServerRenderer.render(machine,partial,pose,buffers,light,overlay);
    }

    static void orient(BlockEntity machine,PoseStack pose) {
        pose.translate(.5,0,.5);
        pose.mulPose(Axis.YP.rotationDegrees(-machine.getBlockState().getValue(Machines.FACING).toYRot()));
        pose.translate(-.5,0,-.5);
    }

    private void renderCrank(IdleCrank crank,float partial,PoseStack pose,MultiBufferSource buffers,
                             int light,int overlay) {
        draw(crank,crank.id,crank.turning(),partial,pose,buffers,light,overlay);
    }

    // 六面外壳已在区块网格中，近中景只补表面的指示灯和端口
    private static void compact(BlockEntity machine,float partial,PoseStack pose,MultiBufferSource buffers,
                                int light,int overlay) {
        if (machine instanceof MachineEntity e) e.impactPending=false;
        if (MachineDetail.range(machine.getBlockPos())>=2 || machine instanceof IdleCrank) return;
        if (machine instanceof ComputeServer.Entity e && (!e.server() || !ComputeServer.usable(e.tier))) return;
        // 空摇、余转和待料不算实际加工，工作灯使用服务端同步的运行状态
        boolean active=switch (machine) {
            case MachineEntity e -> e.active;
            case GridPowerEntity e -> e.active();
            case LogisticsDriver.Entity e -> e.active();
            case PipeAssembler.Entity e -> e.active();
            case ComputeServer.Entity e -> e.running();
            default -> false;
        };
        pose.pushPose();
        orient(machine,pose);
        if (((Machines.Housing)machine.getBlockState().getBlock()).tier>=2)
            CompactDraw.ports(machine,pose,buffers,light,overlay);
        float time=machine.getLevel().getGameTime()%3600+partial;
        CompactFittings.draw(machine,pose,buffers,light,overlay);
        CompactDraw.activity(pose,buffers,Direction.SOUTH,light,overlay,active,time);
        pose.popPose();
    }

    private void draw(BlockEntity machine,String id,boolean turning,float partial,PoseStack pose,
                      MultiBufferSource buffers,int light,int overlay) {
        if (FactorySkin.hidden(machine.getLevel(),machine.getBlockPos())) {
            clocks.remove(machine);
            return;
        }
        var state=machine.getBlockState();
        if (CompactModels.active(state,machine.getBlockPos())) {
            clocks.remove(machine);
            compact(machine,partial,pose,buffers,light,overlay);
            return;
        }
        var stages=models.get(id);
        if (stages==null) return;
        boolean idleCrank=machine instanceof IdleCrank;
        var parts=stages[idleCrank || stages.length==1?0:state.getValue(Machines.DAMAGE)];
        var work=machine instanceof MachineEntity e?MachineWorkpiece.frame(e,partial):null;
        boolean manual=machine instanceof MachineEntity e && e.tier<2
                || machine instanceof PipeAssembler.Entity press && press.tier<2;
        // 空摇只推进曲柄角度，不触发工作灯或加工机构
        boolean active=switch (machine) {
            case LogisticsDriver.Entity driver -> driver.tier>=2 && driver.active();
            case PipeAssembler.Entity press -> press.tier>=2 && press.active();
            case ComputeServer.Entity server -> server.running();
            default -> turning && !idleCrank;
        };
        double rotation=manual || work==null?clocks.computeIfAbsent(machine,key->new Clock()).advance(machine,turning,partial):0;
        double time=machine instanceof PipeAssembler.Entity press?press.phase(partial):work!=null?work.phase():rotation;
        RunningParts fittings=switch (machine) {
            case MachineEntity e -> e.parts;
            case GridPowerEntity e -> e.parts;
            default -> null;
        };
        if (fittings!=null && (fittings.getContainerSize()==0 || MachineDetail.range(machine.getBlockPos())!=0))
            fittings=null;
        pose.pushPose();
        orient(machine,pose);
        var solid=ItemFaceBatch.forModel(buffers.getBuffer(Sheets.solidBlockSheet()));
        boolean ice=false;
        for (var part:parts) {
            part.draw(pose,solid,light,overlay,manual && part.joint.axis.equals("y") && !part.joint.mode.equals("slide")
                    ?rotation:time,active,false,work,fittings);
            ice|=part.joint.glass;
        }
        if (ice) {
            var glass=ItemFaceBatch.forModel(buffers.getBuffer(Sheets.translucentCullBlockSheet()));
            for (var part:parts) if (part.joint.glass)
                part.draw(pose,glass,light,overlay,time,active,true,work,null);
        }
        if (machine instanceof MachineEntity e) {
            MachineWorkpiece.render(work,pose,buffers,light,overlay,partial);
            MachinePortRenderer.render(e,pose,buffers,light,overlay);
        } else if (machine instanceof GridPowerEntity || machine instanceof LogisticsDriver.Entity driver && driver.tier>=2
                || machine instanceof PipeAssembler.Entity press && press.tier>=2
                || machine instanceof ComputeServer.Entity server && ComputeServer.usable(server.tier)) {
            MachinePortRenderer.render(machine,pose,buffers,light,overlay);
        }
        if (id.startsWith("vein_"))
            VeinEmission.machine(pose,buffers,machine.getBlockPos(),VeinEmission.ticks(machine,partial),id,active);
        else if (active && machine instanceof MachineEntity e && (e.tier==4 || e.kind.equals("kiln")))
            glow(e,pose,buffers,time);
        pose.popPose();
    }

    private record Part(Joint joint,BakedQuad[] faces,WorkingPartRenderer.Mount mount) {
        private void draw(PoseStack pose,VertexConsumer out,int light,int overlay,double time,
                          boolean active,boolean glass,MachineWorkpiece.Frame work,RunningParts fittings) {
            boolean fitted=mount!=null && fittings!=null;
            if (!fitted && faces.length==0) return;
            pose.pushPose();
            joint.apply(pose,time,work);
            var frame=pose.last();
            for (var face:fitted?mount.base():faces) {
                int effect=face.getTintIndex();
                if (glass!=(effect==4)) continue;
                boolean lamp=effect>0 && effect<4;
                float brightness=1;
                if (lamp) {
                    if (!active) brightness=effect==1?.15f:.33f;
                    else if (effect==3) brightness=.95f+.05f*(float)Math.sin(TURN*time);
                    else {
                        float x=Float.intBitsToFloat(face.getVertices()[0]);
                        brightness=.92f+.08f*(float)Math.sin(6*TURN*time+Math.floor(32*x)*.44);
                    }
                }
                out.putBulkData(frame,face,brightness,brightness,brightness,1,
                        active && lamp?LightTexture.FULL_BRIGHT:light,overlay);
            }
            if (fitted) mount.draw(pose,out,light,overlay,time,fittings);
            pose.popPose();
        }
    }

    private static void glow(MachineEntity machine,PoseStack pose,MultiBufferSource buffers,double time) {
        var p=pose.last().pose();
        if (p.m30()*p.m30()+p.m31()*p.m31()+p.m32()*p.m32()>144) return;
        pose.scale(1f/32,1f/32,1f/32);
        var light=new TankLight(pose.last(),buffers);
        double pulse=.93+.07*Math.cos(3*TURN*time);
        int tier=machine.tier;
        if (machine.kind.equals("kiln"))
            light.halo(new Vec3(FIRE_X[tier],13,30),10,10,0xff560f,(int)(55*pulse),12);
        if (tier==4) {
            for (int side=-1;side<=1;side+=2)
                light.halo(new Vec3(16+side*10,15,30),6,6,0x299dff,(int)(51*pulse),8);
        }
    }
}
