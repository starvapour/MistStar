package cn.miststar;

import com.google.gson.Gson;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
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
    private static Map<String,Part[][]> models=Map.of();
    private final Map<MachineEntity,Clock> clocks=new WeakHashMap<>();

    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(Machines.TYPE.get(),context->new MachineRenderer());
    }

    @SubscribeEvent public static void items(FMLClientSetupEvent event) {
        event.enqueueWork(()->{
            for (String kind:MachineGuide.TYPES) if (!kind.equals("freezer"))
                ItemProperties.register(Machines.item("wood_"+kind),Cocoon.id("machine_wear"),
                        (stack,world,holder,seed)->Machines.wear(stack)/8f);
        });
    }

    // 只给运动部件和受开关控制的发光件另行烘焙，固定外壳留在区块网格里
    @SubscribeEvent public static void additional(ModelEvent.RegisterAdditional event) {
        try (var reader=Minecraft.getInstance().getResourceManager().openAsReader(Cocoon.id("machine_motion.json"))) {
            pending=new Gson().fromJson(reader,Rig[].class);
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
        for (var rig:pending) for (var skin:rig.stages) for (var joint:rig.joints)
            event.register(joint.location(skin));
    }

    @SubscribeEvent public static void baked(ModelEvent.BakingCompleted event) {
        var result=new HashMap<String,Part[][]>();
        var random=RandomSource.create(42L);
        for (var rig:pending) {
            var stages=new Part[rig.stages.length][rig.joints.length];
            for (int i=0;i<stages.length;i++) for (int j=0;j<rig.joints.length;j++) {
                var joint=rig.joints[j];
                var model=event.getModels().get(joint.location(rig.stages[i]));
                var faces=model.getQuads(null,null,random,ModelData.EMPTY,null);
                stages[i][j]=new Part(joint,faces.toArray(BakedQuad[]::new));
            }
            result.put(rig.id,stages);
        }
        models=result;
    }

    private record Rig(String id,String[] stages,Joint[] joints) {}

    private record Joint(int index,String axis,float x,float y,float z,String mode,
                         float value,float phase,float rate,boolean glass) {
        private ModelResourceLocation location(String skin) {
            return ModelResourceLocation.standalone(Cocoon.id("block/machine/"+skin+"_"+index));
        }

        private void apply(PoseStack pose,double time) {
            if (index==0) return;
            double amount=value*Math.sin(TURN*(time*rate+phase));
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

    // 每轮四秒，松开手柄和断电都停在当前相位，重新驱动时从原处继续
    private static final class Clock {
        private double last=Double.NaN;
        private double time;

        double advance(MachineEntity machine,float partial) {
            if (machine.active) {
                double now=machine.getLevel().getGameTime()+(double)partial;
                if (now>last) time=(time+(now-last)/80)%1;
                last=now;
            } else last=Double.NaN;
            return time;
        }
    }

    @Override public void render(MachineEntity machine,float partial,PoseStack pose,MultiBufferSource buffers,
                                 int light,int overlay) {
        var state=machine.getBlockState();
        var stages=models.get(machine.id);
        var parts=stages[stages.length==1?0:state.getValue(Machines.DAMAGE)];
        double time=clocks.computeIfAbsent(machine,key->new Clock()).advance(machine,partial);
        pose.pushPose();
        pose.translate(.5,0,.5);
        pose.mulPose(Axis.YP.rotationDegrees(-state.getValue(Machines.FACING).toYRot()));
        pose.translate(-.5,0,-.5);
        var solid=buffers.getBuffer(Sheets.solidBlockSheet());
        boolean ice=false;
        for (var part:parts) {
            part.draw(pose,solid,light,overlay,time,machine.active,false);
            ice|=part.joint.glass;
        }
        if (ice) {
            var glass=buffers.getBuffer(Sheets.translucentCullBlockSheet());
            for (var part:parts) if (part.joint.glass)
                part.draw(pose,glass,light,overlay,time,machine.active,true);
        }
        if (machine.active && (machine.tier>=4 || machine.kind.equals("kiln")))
            glow(machine,pose,buffers,time);
        pose.popPose();
    }

    private record Part(Joint joint,BakedQuad[] faces) {
        private void draw(PoseStack pose,VertexConsumer out,int light,int overlay,double time,
                          boolean active,boolean glass) {
            pose.pushPose();
            joint.apply(pose,time);
            var frame=pose.last();
            for (var face:faces) {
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
        if (tier==4 || tier==5) {
            int x=tier==4?6:3;
            for (int side=-1;side<=1;side+=2)
                light.halo(new Vec3(16+side*(16-x),15,30),6,6,0x299dff,(int)(51*pulse),8);
        }
        if (tier==5) for (int i=0;i<24;i++) {
            double v=i/24.0,step=(time*(1+i%2)+v)%1;
            double x=16+(i%2==0?-1:1)*(12+Math.sin(TURN*(step+i*.139))*2.6);
            double r=.12+.25*Math.pow(Math.sin(i*5.3),2);
            light.halo(new Vec3(x,6+20*step,22-7*Math.sin(TURN*v)),r,r,0xa1e1ff,
                    (int)(178*Math.sin(Math.PI*step)),4);
        }
    }
}
