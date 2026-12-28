package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.core.Direction;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.TextureAtlasStitchedEvent;

import static cn.miststar.Conduits.*;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
final class ConduitRenderer implements BlockEntityRenderer<ConduitEntity> {
    private record Motion(long start,Direction in,Direction out,ItemStack stack) {}
    private static final Map<ConduitEntity,List<Motion>> MOTIONS=new WeakHashMap<>();
    private static final Map<ConduitEntity,ConduitStream> STREAMS=new WeakHashMap<>();
    private static final Map<ConduitEntity,ConduitPulse> PULSES=new WeakHashMap<>();
    private static final int DURATION=3;
    private static final int MAX_MOTIONS=32;

    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(TYPE.get(),ctx->new ConduitRenderer());
    }

    @SubscribeEvent public static void stitched(TextureAtlasStitchedEvent event) {
        var atlas=event.getAtlas();
        if (InventoryMenu.BLOCK_ATLAS.equals(atlas.location())) ConduitGlass.bake(atlas.getSprite(Cocoon.id("block/conduit_glass")));
    }

    static void clear(ConduitEntity e) {
        MOTIONS.remove(e);
        STREAMS.remove(e);
        PULSES.remove(e);
    }

    static void receive(ConduitTrace trace) {
        var level=Minecraft.getInstance().level;
        if (level==null) return;
        long now=level.getGameTime();
        var path=trace.path();
        var pos=trace.start();
        boolean power=trace.pulse()>0;
        var style=!power && trace.stack().isEmpty()?ConduitStream.Style.of(trace):null;
        var kind=power?Kind.ENERGY:style==null?Kind.ITEM:style.gas()?Kind.GAS:Kind.LIQUID;
        double step=Math.min(2,12.0/(path.length-1));
        for (int i=0;i<path.length-1;i++) {
            var in=SIDES[path[i]];
            pos=pos.relative(in);
            if (!level.hasChunkAt(pos) || !(level.getBlockEntity(pos) instanceof ConduitEntity e)
                    || e.opaque() || e.pipe().kind!=kind) continue;
            if (power) {
                PULSES.computeIfAbsent(e,k->new ConduitPulse()).receive(in,SIDES[path[i+1]],now,i,trace.pulse());
                continue;
            }
            if (style!=null) {
                STREAMS.computeIfAbsent(e,k->new ConduitStream()).receive(in,SIDES[path[i+1]],style,now+i*step,step);
                continue;
            }
            var list=MOTIONS.computeIfAbsent(e,k->new ArrayList<>());
            long start=now+(long)i*DURATION;
            var out=SIDES[path[i+1]];
            boolean repeated=false;
            // 同刻汇入同一段的相同外观只画一次，原物品和各自组件仍由服务端逐笔结算
            for (int j=list.size()-1;j>=0;j--) {
                var m=list.get(j);
                if (now>=m.start+DURATION) list.remove(j);
                else if (m.start==start && m.in==in && m.out==out && ItemStack.isSameItemSameComponents(m.stack,trace.stack()))
                    repeated=true;
            }
            if (!repeated && list.size()<MAX_MOTIONS) list.add(new Motion(start,in,out,trace.stack()));
        }
    }

    static boolean flowing(ConduitEntity e) {
        if (e.opaque()) return false;
        long now=e.getLevel().getGameTime();
        if (e.pipe().kind==Kind.ENERGY) {
            var pulse=PULSES.get(e);
            return pulse!=null && pulse.active(e,now);
        }
        var stream=STREAMS.get(e);
        if (stream!=null && stream.active(now)) return true;
        var list=MOTIONS.get(e);
        if (list!=null) for (var m:list) if (now>=m.start && now<m.start+DURATION) return true;
        return false;
    }

    @Override public AABB getRenderBoundingBox(ConduitEntity e) {
        var bounds=new AABB(e.getBlockPos());
        return e.mounts==0?bounds:bounds.inflate(.25);
    }

    @Override public void render(ConduitEntity e,float partial,PoseStack pose,MultiBufferSource buffers,int light,int overlay) {
        if ((e.mounts|e.disconnectedMask())!=0) ConduitFittings.render(e,pose,buffers,light,overlay);
        if (e.pipe().tier==5) VeinEmission.pipe(e,pose,buffers,partial);
        if (e.opaque()) return;
        ConduitGlass.render(e.getBlockState(),pose.last(),buffers,light,overlay);
        if (e.pipe().kind==Kind.ENERGY) {
            var pulse=PULSES.get(e);
            if (pulse!=null && !pulse.render(e,partial,pose.last(),buffers,overlay)) PULSES.remove(e);
            return;
        }
        if (e.pipe().kind!=Kind.ITEM) {
            var stream=STREAMS.get(e);
            if (stream!=null && !stream.render(e,partial,pose.last(),buffers,light,overlay)) STREAMS.remove(e);
            return;
        }
        var list=MOTIONS.get(e);
        if (list==null) return;
        long now=e.getLevel().getGameTime();
        boolean pending=false;
        for (var m:list) {
            float age=now-m.start+partial;
            if (age>=DURATION) continue;
            pending=true;
            if (age<0) continue;
            float t=age/DURATION-.5f;
            var d=t<0?m.in:m.out;
            pose.pushPose();
            pose.translate(.5+t*d.getStepX(),.5+t*d.getStepY(),.5+t*d.getStepZ());
            var renderer=Minecraft.getInstance().getItemRenderer();
            var model=renderer.getModel(m.stack,e.getLevel(),null,0);
            // 朝向固定在世界坐标中，跨过弯头和管段接缝时保持不变。
            pose.mulPose(Axis.YP.rotationDegrees(30f));
            float size=model.isGui3d()?.1875f:.35f;
            pose.scale(size,size,size);
            renderer.render(m.stack,ItemDisplayContext.NONE,false,pose,buffers,light,overlay,model);
            pose.popPose();
        }
        if (!pending) MOTIONS.remove(e);
    }
}
