package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.item.ItemColor;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterRenderBuffersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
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
    private final ConduitSignal signals=new ConduitSignal();

    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(TYPE.get(),ctx->new ConduitRenderer());
    }

    @SubscribeEvent public static void buffers(RegisterRenderBuffersEvent event) {
        event.registerRenderBuffer(ConduitSignal.CORE);
        event.registerRenderBuffer(ConduitSignal.GLOW);
    }

    // 透明观察窗写入深度前批量绘制光芯与光晕，避免隔着玻璃看不见信号。
    @SubscribeEvent public static void signals(RenderLevelStageEvent event) {
        if (event.getStage()!=RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) return;
        var buffers=Minecraft.getInstance().renderBuffers().bufferSource();
        buffers.endBatch(ConduitSignal.CORE);
        buffers.endBatch(ConduitSignal.GLOW);
    }

    @SubscribeEvent public static void stitched(TextureAtlasStitchedEvent event) {
        var atlas=event.getAtlas();
        if (InventoryMenu.BLOCK_ATLAS.equals(atlas.location())) {
            ConduitGlass.bake(atlas.getSprite(Cocoon.id("block/conduit_glass")));
            ConduitGlass.bakeTracks(atlas.getSprite(Cocoon.id("block/conduit_rib")));
        }
    }

    @SubscribeEvent public static void colors(RegisterColorHandlersEvent.Item event) {
        var tint=new BundleTint();
        for (int tier=0;tier<=6;tier++) event.register(tint,pipe(Kind.BUNDLE,tier));
    }

    // 同一件物品的二十个着色面只读取一次通道，不逐面复制各子管保存的设置
    private static final class BundleTint implements ItemColor {
        private CustomData last=CustomData.EMPTY;
        private int channels;

        @Override public int getColor(ItemStack stack,int index) {
            var data=stack.getOrDefault(DataComponents.BLOCK_ENTITY_DATA,CustomData.EMPTY);
            if (data!=last) {
                channels=BundleParts.mask(stack);
                last=data;
            }
            return ConduitGlass.trackColor(channels,index);
        }
    }

    static void clearAnimations() {
        MOTIONS.clear();
        STREAMS.clear();
        PULSES.clear();
    }

    static void clear(ConduitEntity e) {
        MOTIONS.remove(e);
        STREAMS.remove(e);
        PULSES.remove(e);
    }

    static void receive(ConduitTrace trace) {
        if (ModelPreferences.opaquePipes()) return;
        var level=Minecraft.getInstance().level;
        if (level==null) return;
        long now=level.getGameTime();
        var path=trace.path();
        var pos=trace.start();
        boolean signal=trace.pulse()!=0;
        var style=!signal && trace.stack().isEmpty()?ConduitStream.Style.of(trace):null;
        var kind=trace.pulse()<0?Kind.COMPUTE:signal?Kind.ENERGY:style==null?Kind.ITEM:style.gas()?Kind.GAS:Kind.LIQUID;
        double step=Math.min(2,12.0/(path.length-1));
        ConduitPulse previous=null;
        for (int i=0;i<path.length-1;i++) {
            var before=previous;
            previous=null;
            var in=SIDES[path[i]];
            pos=pos.relative(in);
            if (!level.hasChunkAt(pos) || !(level.getBlockEntity(pos) instanceof ConduitEntity shell) || shell.opaque()) continue;
            var e=shell.lane(kind);
            if (e==null) continue;
            int rate=e.rate();
            if (rate==0) continue;
            if (signal) {
                previous=PULSES.computeIfAbsent(e,ConduitPulse::new);
                previous.receive(in,SIDES[path[i+1]],now,trace.pulse(),rate,before);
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
        if (e.opaque() || ModelPreferences.opaquePipes()) return false;
        if (e.pipe().kind==Kind.BUNDLE) {
            for (var kind:BundleParts.KINDS) {
                var lane=e.lane(kind);
                if (lane!=null && flowing(lane)) return true;
            }
            return false;
        }
        long now=e.getLevel().getGameTime();
        if (e.pipe().kind.signal()) {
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
        var body=e.getBlockState();
        if ((e.mounts|e.disconnectedMask())!=0) body=ConduitFittings.render(e,partial,pose,buffers,light,overlay);
        if (e.pipe().tier==5) VeinEmission.pipe(e,pose,buffers,partial);
        boolean bundle=e.pipe().kind==Kind.BUNDLE;
        if (bundle) ConduitGlass.tracks(body,e.mask(),pose.last(),buffers,light,overlay);
        if (e.opaque() || ModelPreferences.opaquePipes()) return;
        // 每路取自己的传输记录，共用一层管壁
        for (int bits=e.mask()&~1;bits!=0;bits&=bits-1) {
            var kind=BundleParts.KINDS[Integer.numberOfTrailingZeros(bits)];
            var lane=e.lane(kind);
            if (kind.signal()) {
                var pulse=PULSES.get(lane);
                if (pulse!=null && !signals.render(pulse,lane,body,partial,pose.last(),buffers)) PULSES.remove(lane);
            } else {
                var stream=STREAMS.get(lane);
                if (stream!=null && !stream.render(lane,body,partial,pose.last(),buffers,light,overlay)) STREAMS.remove(lane);
            }
        }
        ConduitGlass.render(body,pose.last(),buffers,light,overlay);
        var items=e.lane(Kind.ITEM);
        if (items==null) return;
        var list=MOTIONS.get(items);
        if (list==null) return;
        long now=e.getLevel().getGameTime();
        boolean pending=false;
        for (var m:list) {
            // 旧轨迹排队期间有一端换成驱动器时，不把旧货物画进新装的夹臂。
            if (body!=e.getBlockState() && (!body.getValue(LINKS[m.in.getOpposite().ordinal()])
                    || !body.getValue(LINKS[m.out.ordinal()]))) continue;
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
            if (bundle) size*=.53f;
            pose.scale(size,size,size);
            renderer.render(m.stack,ItemDisplayContext.NONE,false,pose,buffers,light,overlay,model);
            pose.popPose();
        }
        if (!pending) MOTIONS.remove(items);
    }
}
