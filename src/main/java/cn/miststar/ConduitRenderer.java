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
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

import static cn.miststar.Conduits.*;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
final class ConduitRenderer implements BlockEntityRenderer<ConduitEntity> {
    private record Motion(long start,Direction in,Direction out,ItemStack stack) {}
    private static final Map<ConduitEntity,List<Motion>> MOTIONS=new WeakHashMap<>();
    private static final int DURATION=3;
    private static final int MAX_MOTIONS=32;

    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(TYPE.get(),ctx->new ConduitRenderer());
    }

    static void receive(ConduitTrace trace) {
        var level=Minecraft.getInstance().level;
        if (level==null) return;
        long now=level.getGameTime();
        var path=trace.path();
        var pos=trace.start();
        for (int i=0;i<path.length-1;i++) {
            var in=SIDES[path[i]];
            pos=pos.relative(in);
            if (!level.hasChunkAt(pos) || !(level.getBlockEntity(pos) instanceof ConduitEntity e)
                    || e.pipe().kind!=Kind.ITEM) continue;
            var list=MOTIONS.computeIfAbsent(e,k->new ArrayList<>());
            list.removeIf(m->now>=m.start+DURATION);
            if (list.size()<MAX_MOTIONS)
                list.add(new Motion(now+(long)i*DURATION,in,SIDES[path[i+1]],trace.stack()));
        }
    }

    @Override public AABB getRenderBoundingBox(ConduitEntity e) {
        var bounds=new AABB(e.getBlockPos());
        return e.mounts==0?bounds:bounds.inflate(.25);
    }

    @Override public void render(ConduitEntity e,float partial,PoseStack pose,MultiBufferSource buffers,int light,int overlay) {
        if (e.mounts!=0) ConduitFittings.render(e,pose,buffers,light,overlay);
        if (e.pipe().tier==5) VeinEmission.pipe(e,pose,buffers,partial);
        if (e.pipe().kind!=Kind.ITEM) return;
        var list=MOTIONS.get(e);
        if (list==null) return;
        long now=e.getLevel().getGameTime();
        for (var m:list) {
            float age=now-m.start+partial;
            if (age<0 || age>=DURATION) continue;
            float t=age/DURATION-.5f;
            var d=t<0?m.in:m.out;
            pose.pushPose();
            pose.translate(.5+t*d.getStepX(),.5+t*d.getStepY(),.5+t*d.getStepZ());
            pose.mulPose(Axis.YP.rotationDegrees((now%60+partial)*6));
            pose.scale(.27f,.27f,.27f);
            Minecraft.getInstance().getItemRenderer().renderStatic(m.stack,ItemDisplayContext.NONE,light,overlay,
                    pose,buffers,e.getLevel(),0);
            pose.popPose();
        }
        if (list.stream().allMatch(m->now>=m.start+DURATION)) MOTIONS.remove(e);
    }
}
