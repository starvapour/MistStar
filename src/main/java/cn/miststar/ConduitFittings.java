package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.data.ModelData;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
final class ConduitFittings {
    private static final List<String> CLAMPS=List.of("inlet","outlet","power");
    private static Map<String,BakedQuad[][]> models=Map.of();

    private static List<String> names() {
        var names=new ArrayList<>(CLAMPS);
        for (int i=2;i<6;i++) {
            String key=MachineGuide.TIERS.get(i)+"_";
            for (var name:MachineGuide.TYPES) names.add(key+name);
            for (var name:MachineGuide.POWER) names.add(key+name);
        }
        return names;
    }

    private static ModelResourceLocation location(String name) {
        return ModelResourceLocation.standalone(Cocoon.id("block/conduit_socket/"+name));
    }

    @SubscribeEvent public static void additional(ModelEvent.RegisterAdditional event) {
        for (var name:names()) event.register(location(name));
    }

    @SubscribeEvent public static void baked(ModelEvent.BakingCompleted event) {
        var result=new HashMap<String,BakedQuad[][]>();
        var random=RandomSource.create(42L);
        for (var name:names()) {
            var model=event.getModels().get(location(name));
            var faces=model.getQuads(null,null,random,ModelData.EMPTY,null);
            var ports=new BakedQuad[5][];
            for (int i=0;i<ports.length;i++) {
                int index=i;
                ports[i]=faces.stream().filter(face->face.getTintIndex()==index).toArray(BakedQuad[]::new);
            }
            result.put(name,ports);
        }
        models=result;
    }

    private static void draw(BakedQuad[] faces,PoseStack pose,VertexConsumer out,int light,int overlay) {
        for (var face:faces) out.putBulkData(pose.last(),face,1,1,1,1,light,overlay);
    }

    // 短法兰在管道格内，导套按各台设备的固定外壳和转轴行程切形，落在机身格内
    static void render(ConduitEntity e,PoseStack pose,MultiBufferSource buffers,int light,int overlay) {
        var level=e.getLevel();
        for (var side:Conduits.SIDES) {
            int mode=(e.mounts>>(2*side.ordinal()))&3;
            if (mode==0 || !e.getBlockState().getValue(Conduits.LINKS[side.ordinal()])) continue;
            var pos=e.getBlockPos().relative(side);
            if (!level.hasChunkAt(pos)) continue;
            var state=level.getBlockState(pos);
            if (!state.hasProperty(Machines.FACING)) continue;
            var sockets=models.get(BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath());
            if (sockets==null) continue;
            var front=state.getValue(Machines.FACING);
            var out=buffers.getBuffer(Sheets.solidBlockSheet());
            for (int i=0;i<sockets.length;i++) {
                if (MachinePorts.side(front,i)!=side.getOpposite()) continue;
                pose.pushPose();
                pose.translate(.5,.5,.5);
                pose.mulPose(side.getRotation());
                pose.mulPose(Axis.XP.rotationDegrees(90));
                pose.translate(-.5,-.5,-.5);
                draw(models.get(CLAMPS.get(mode-1))[0],pose,out,light,overlay);
                pose.popPose();
                pose.pushPose();
                pose.translate(.5+side.getStepX(),side.getStepY(),.5+side.getStepZ());
                pose.mulPose(Axis.YP.rotationDegrees(-front.toYRot()));
                pose.translate(-.5,0,-.5);
                draw(sockets[i],pose,out,light,overlay);
                pose.popPose();
                break;
            }
        }
    }
}
