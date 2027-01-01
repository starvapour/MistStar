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
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.data.ModelData;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
final class ConduitFittings {
    private static final List<String> CLAMPS=List.of("inlet","outlet","power");
    private static final String STOP="disconnected";
    private static Map<String,BakedQuad[][]> models=Map.of();
    private static BakedQuad[][] clamps,stops;

    private static List<String> names() {
        var names=new ArrayList<>(CLAMPS);
        names.add(STOP);
        for (int i=2;i<6;i++) {
            String key=MachineGuide.TIERS.get(i)+"_";
            for (var name:MachineGuide.TYPES) names.add(key+name);
            for (var name:MachineGuide.POWER) if (i>=3 || !name.equals(MachineGuide.ISOTOPE)) names.add(key+name);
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
            var ports=new BakedQuad[name.equals(STOP)?6:5][];
            for (int i=0;i<ports.length;i++) {
                int index=i;
                ports[i]=faces.stream().filter(face->face.getTintIndex()==index).toArray(BakedQuad[]::new);
            }
            result.put(name,ports);
        }
        // 每个管夹四个贴片，分给实际接通的功能，组合面只绘制一次金属底座
        clamps=new BakedQuad[16][];
        for (int bits=1;bits<clamps.length;bits++) {
            var parts=result.get(CLAMPS.getFirst());
            var frame=parts[0];
            var signs=parts[1];
            var faces=java.util.Arrays.copyOf(frame,frame.length+signs.length);
            int remaining=bits;
            for (int j=0;j<signs.length;j++) {
                if (remaining==0) remaining=bits;
                int style=Integer.numberOfTrailingZeros(remaining);
                remaining&=remaining-1;
                var sign=signs[j];
                var sprite=sign.getSprite();
                int[] vertices=sign.getVertices().clone();
                float du=style*(sprite.getU1()-sprite.getU0())/8;
                for (int v=0;v<vertices.length;v+=vertices.length/4)
                    vertices[v+4]=Float.floatToRawIntBits(Float.intBitsToFloat(vertices[v+4])+du);
                faces[frame.length+j]=new BakedQuad(vertices,-1,sign.getDirection(),sprite,sign.isShade(),sign.hasAmbientOcclusion());
            }
            clamps[bits]=faces;
        }
        for (var name:CLAMPS) result.remove(name);
        stops=result.remove(STOP);
        models=result;
    }

    static BakedQuad[][] sockets(String id) { return clamps==null || clamps[1].length==0?null:models.get(id); }
    static TextureAtlasSprite atlas() { return clamps[1][0].getSprite(); }

    static void draw(BakedQuad[] faces,PoseStack pose,VertexConsumer out,int light,int overlay) {
        for (var face:faces) out.putBulkData(pose.last(),face,1,1,1,1,light,overlay);
    }

    // 管夹留在管道格内，机身导套由对应机器绘制，拆管后仍保留打开的端口
    static BlockState render(ConduitEntity e,float partial,PoseStack pose,MultiBufferSource buffers,int light,int overlay) {
        var level=e.getLevel();
        int disconnected=e.disconnectedMask();
        VertexConsumer batch=null;
        for (int i=disconnected;i!=0;i&=i-1) {
            var side=Conduits.SIDES[Integer.numberOfTrailingZeros(i)];
            batch=drawSide(side,stops[e.pipe().tier],pose,buffers,batch,light,overlay);
        }
        if (e.mounts==0) return e.getBlockState();
        int mask=0;
        for (int i=0;i<6;i++) if (e.getBlockState().getValue(Conduits.LINKS[i])) mask|=1<<i;
        int drivers=DriverGrip.drivers(e,mask);
        for (var side:Conduits.SIDES) {
            int mode=(e.mounts>>(2*side.ordinal()))&3;
            if (mode==0 || (mask&~(drivers|disconnected)&(1<<side.ordinal()))==0) continue;
            var pos=e.getBlockPos().relative(side);
            if (!level.hasChunkAt(pos)) continue;
            var machine=level.getBlockEntity(pos);
            var face=side.getOpposite();
            int styles=0;
            var port=ConduitPorts.factory(level,pos,face,machine);
            if (machine instanceof RocketCore || machine==null && level.getBlockState(pos).is(Rocket.block("rocket_foundation"))) {
                var link=RocketPorts.port(level,pos,face);
                if (link==null) continue;
                machine=link.core();
                styles=MachinePortRenderer.channels(machine,link.mode());
            } else if (port!=null) {
                machine=port.core();
                styles=MachinePortRenderer.channels(machine,port.mode());
            } else {
                if (machine==null || machine instanceof Factories.Anchor || !machine.getBlockState().hasProperty(Machines.FACING)) continue;
                int index=MachinePorts.index(machine,face);
                if (index>=0) styles=MachinePortRenderer.mask(machine,index);
            }
            int channels=0;
            // 只有实际接上这个端口的子管才占用贴片
            for (var kind:BundleParts.KINDS) {
                var lane=e.lane(kind);
                if (lane==null || (lane.mounts>>(2*side.ordinal())&3)==0) continue;
                channels|=switch (kind) {
                    case COMPUTE -> 8;
                    case ENERGY -> machine instanceof GridPowerEntity grid && !grid.generator?3:4;
                    default -> 3;
                };
            }
            if ((styles&channels)!=0) batch=drawSide(side,clamps[styles&channels],pose,buffers,batch,light,overlay);
        }
        return drivers==0?e.getBlockState():DriverClamp.draw(e,mask,drivers,partial,pose,buffers,light,overlay);
    }

    private static VertexConsumer drawSide(Direction side,BakedQuad[] faces,PoseStack pose,
                                           MultiBufferSource buffers,VertexConsumer batch,int light,int overlay) {
        pose.pushPose();
        pose.translate(.5,.5,.5);
        pose.mulPose(side.getRotation());
        pose.mulPose(Axis.XP.rotationDegrees(90));
        pose.translate(-.5,-.5,-.5);
        // 同一管段的导套和封盖共用实体图层，自定义消费者仍逐面向原缓冲源取用
        if (!(batch instanceof ItemFaceBatch)) batch=ItemFaceBatch.forModel(buffers.getBuffer(Sheets.solidBlockSheet()));
        draw(faces,pose,batch,light,overlay);
        pose.popPose();
        return batch;
    }
}
