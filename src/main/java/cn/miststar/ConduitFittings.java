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
        // 发电和受电共用绿标。地热机的退桶口另带一道橙色标记。
        clamps=new BakedQuad[4][];
        for (int i=0;i<clamps.length;i++) {
            int source=Math.min(i,2);
            var parts=result.get(CLAMPS.get(source));
            var frame=parts[0];
            var signs=parts[1];
            var faces=java.util.Arrays.copyOf(frame,frame.length+signs.length);
            for (int j=0;j<signs.length;j++) {
                var sign=signs[j];
                var sprite=sign.getSprite();
                int[] vertices=sign.getVertices().clone();
                float du=(i-source*2)*(sprite.getU1()-sprite.getU0())/8;
                for (int v=0;v<vertices.length;v+=vertices.length/4)
                    vertices[v+4]=Float.floatToRawIntBits(Float.intBitsToFloat(vertices[v+4])+du);
                faces[frame.length+j]=new BakedQuad(vertices,-1,sign.getDirection(),sprite,sign.isShade(),sign.hasAmbientOcclusion());
            }
            clamps[i]=faces;
        }
        for (var name:CLAMPS) result.remove(name);
        stops=result.remove(STOP);
        models=result;
    }

    static BakedQuad[][] sockets(String id) { return clamps==null || clamps[0].length==0?null:models.get(id); }
    static TextureAtlasSprite atlas() { return clamps[0][0].getSprite(); }

    static void draw(BakedQuad[] faces,PoseStack pose,VertexConsumer out,int light,int overlay) {
        for (var face:faces) out.putBulkData(pose.last(),face,1,1,1,1,light,overlay);
    }

    // 管夹留在管道格内，机身导套由对应机器绘制，拆管后仍保留打开的端口
    static void render(ConduitEntity e,PoseStack pose,MultiBufferSource buffers,int light,int overlay) {
        var level=e.getLevel();
        int disconnected=e.disconnectedMask();
        for (int i=disconnected;i!=0;i&=i-1) {
            var side=Conduits.SIDES[Integer.numberOfTrailingZeros(i)];
            drawSide(side,stops[e.pipe().tier],pose,buffers,light,overlay);
        }
        if (e.mounts==0) return;
        for (var side:Conduits.SIDES) {
            int mode=(e.mounts>>(2*side.ordinal()))&3;
            if (mode==0 || (disconnected&(1<<side.ordinal()))!=0 || !e.getBlockState().getValue(Conduits.LINKS[side.ordinal()])) continue;
            var pos=e.getBlockPos().relative(side);
            if (!level.hasChunkAt(pos)) continue;
            var machine=level.getBlockEntity(pos);
            if (!(machine instanceof MachineEntity || machine instanceof GridPowerEntity)) continue;
            var front=machine.getBlockState().getValue(Machines.FACING);
            for (int i=0;i<5;i++) {
                if (MachinePorts.side(front,i)!=side.getOpposite()) continue;
                int style=MachinePortRenderer.style(machine,i);
                if (style<0) break;
                drawSide(side,clamps[style],pose,buffers,light,overlay);
                break;
            }
        }
    }

    private static void drawSide(Direction side,BakedQuad[] faces,PoseStack pose,
                                 MultiBufferSource buffers,int light,int overlay) {
        pose.pushPose();
        pose.translate(.5,.5,.5);
        pose.mulPose(side.getRotation());
        pose.mulPose(Axis.XP.rotationDegrees(90));
        pose.translate(-.5,-.5,-.5);
        draw(faces,pose,buffers.getBuffer(Sheets.solidBlockSheet()),light,overlay);
        pose.popPose();
    }
}
