package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
final class VaporCloudRenderer implements BlockEntityRenderer<VaporCloud.Flight> {
    private static final float EDGE=1f/9;
    private static final float EPS=.0005f;
    private static final ResourceLocation SIDE=Cocoon.id("block/vapor_side"),END=Cocoon.id("block/vapor_surface");
    private static final Long2ObjectOpenHashMap<Cloud> clouds=new Long2ObjectOpenHashMap<>();

    VaporCloudRenderer() {
        VaporCloud.Flight.clientView=VaporCloudRenderer::track;
    }

    private static void track(VaporCloud.Flight flight) {
        var mc=Minecraft.getInstance();
        if (flight.getLevel()!=mc.level || !mc.isSameThread()) return;
        var pos=flight.getBlockPos();
        var previous=clouds.get(pos.asLong());
        if (previous!=null && previous.flight==flight) return;
        var cloud=new Cloud(flight);
        var from=clouds.get(pos.below().asLong());
        // 交接时沿用上一帧的世界高度，避免新格的同步包使画面突然回跳
        if (from!=null && from.flight.isRemoved() && from.gas==cloud.gas && from.lift>.75f) {
            cloud.lift=from.lift-1;
            cloud.sample=from.sample;
        }
        clouds.put(pos.asLong(),cloud);
    }

    @SubscribeEvent public static void unload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) clouds.clear();
    }

    // 区段重编译完成前原格的绘制列表已失效，新格又未入列，改由同一帧的气团快照统一派发
    @Override public boolean shouldRender(VaporCloud.Flight flight,Vec3 eye) { return false; }

    private static final class Cloud {
        final VaporCloud.Flight flight;
        final VaporCloud gas;
        final BlockPos pos;
        final AABB bounds;
        float lift;
        double sample=Double.NaN,expires=Double.NaN;

        Cloud(VaporCloud.Flight flight) {
            this.flight=flight;
            gas=(VaporCloud)flight.getBlockState().getBlock();
            pos=flight.getBlockPos();
            bounds=new AABB(pos).inflate(0,.25,0).expandTowards(0,.75,0);
        }

        boolean update(double now,float partial) {
            if (flight.isRemoved()) {
                // 只有跨区段的两次方块更新可能分包，至多等待两刻，遇到替换、卸载或到顶立即撤去
                var world=flight.getLevel();
                if ((pos.getY()&15)!=15 || lift<.75f || !VaporCloud.open(world,pos)
                        || !VaporCloud.open(world,pos.above())) return false;
                if (Double.isNaN(expires)) expires=now+2;
                if (now>=expires) return false;
                lift=1;
            } else {
                float target=flight.lift(partial);
                // 客户端时间校正不让气团倒退，遇到实际障碍仍立即停回原格
                if (Double.isNaN(sample) || now-sample>3 || target==0 && lift>0 && !VaporCloud.open(flight.getLevel(),pos.above()))
                    lift=target;
                else if (target>lift)
                    lift=Math.min(target,lift+(float)Math.max(0,now-sample)*1.5f/VaporCloud.INTERVAL);
            }
            sample=now;
            return true;
        }

        float bottom() {
            var below=at(pos,0,-1,0,gas);
            return lift+(below==null?EDGE:Math.min(EDGE,Math.max(0,lift-below.lift)));
        }

        int light() {
            var world=flight.getLevel();
            int here=LevelRenderer.getLightColor(world,flight.getBlockState(),pos);
            if (lift<=0) return here;
            int next=LevelRenderer.getLightColor(world,flight.getBlockState(),pos.above());
            return LightTexture.pack(Math.round(Mth.lerp(lift,LightTexture.block(here),LightTexture.block(next))),
                    Math.round(Mth.lerp(lift,LightTexture.sky(here),LightTexture.sky(next))));
        }
    }

    private static Cloud at(BlockPos pos,int dx,int dy,int dz,VaporCloud gas) {
        var cloud=clouds.get(BlockPos.asLong(pos.getX()+dx,pos.getY()+dy,pos.getZ()+dz));
        return cloud!=null && cloud.gas==gas?cloud:null;
    }

    @SubscribeEvent public static void world(RenderLevelStageEvent event) {
        if (event.getStage()!=RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || clouds.isEmpty()) return;
        var mc=Minecraft.getInstance();
        var eye=event.getCamera().getPosition();
        float partial=event.getPartialTick().getGameTimeDeltaPartialTick(false);
        double now=(mc.level.tickRateManager().isFrozen()?mc.level.getGameTime():mc.levelRenderer.getTicks())+(double)partial;
        for (var it=clouds.values().iterator();it.hasNext();) {
            var cloud=it.next();
            if (cloud.flight.getLevel()!=mc.level || !cloud.update(now,partial)) it.remove();
        }
        var stack=event.getPoseStack();
        var buffers=mc.renderBuffers().bufferSource();
        // 所有可见气团共用一次透明面排序，邻接裁剪也只读取本帧快照
        boolean drawn=false;
        for (var cloud:clouds.values()) {
            var pos=cloud.pos;
            if (pos.distToCenterSqr(eye)>64*64 || !event.getFrustum().isVisible(cloud.bounds)) continue;
            var renderer=mc.getBlockEntityRenderDispatcher().getRenderer(cloud.flight);
            stack.pushPose();
            stack.translate(pos.getX()-eye.x,pos.getY()-eye.y,pos.getZ()-eye.z);
            renderer.render(cloud.flight,partial,stack,buffers,cloud.light(),OverlayTexture.NO_OVERLAY);
            stack.popPose();
            drawn=true;
        }
        if (drawn) buffers.endBatch(RenderType.entityTranslucentCull(InventoryMenu.BLOCK_ATLAS));
    }

    @Override public void render(VaporCloud.Flight flight,float partial,PoseStack stack,MultiBufferSource buffers,
                                 int light,int overlay) {
        var pos=flight.getBlockPos();
        var cloud=clouds.get(pos.asLong());
        if (cloud==null || cloud.flight!=flight) return;
        var gas=cloud.gas;
        var below=at(pos,0,-1,0,gas);
        var above=at(pos,0,1,0,gas);
        float bottom=cloud.bottom(),top=cloud.lift+1;
        var out=buffers.getBuffer(RenderType.entityTranslucentCull(InventoryMenu.BLOCK_ATLAS));
        var atlas=Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        var side=atlas.apply(SIDE);
        var end=atlas.apply(END);
        var shell=new Shell(stack.last(),out,light,overlay,MaterialPhases.color(gas.material),cloud.lift);
        if (below==null || bottom>below.lift+EPS) shell.cap(end,bottom+EPS,false);
        if (above==null || above.bottom()>cloud.lift+EPS) shell.cap(end,top-EPS,true);
        for (var dir:Direction.Plane.HORIZONTAL) shell.flank(side,dir,pos,gas,bottom,top);
    }

    private record Shell(PoseStack.Pose pose,VertexConsumer out,int light,int overlay,int rgb,float lift) {
        private void flank(TextureAtlasSprite sprite,Direction dir,BlockPos pos,VaporCloud gas,float lo,float hi) {
            int dx=dir.getStepX(),dz=dir.getStepZ();
            // 列与列之间允许错相交接，新锚点的下缘可能尚未升至格内
            for (int y=-1;y<=2 && lo<hi-EPS;y++) {
                var other=at(pos,dx,y,dz,gas);
                if (other==null) continue;
                float start=y+other.bottom();
                if (start>lo+EPS) strip(sprite,dir,lo,Math.min(hi,start));
                lo=Math.max(lo,y+other.lift+1);
            }
            if (hi>lo+EPS) strip(sprite,dir,lo,hi);
        }

        private void strip(TextureAtlasSprite sprite,Direction dir,float lo,float hi) {
            int dx=dir.getStepX(),dz=dir.getStepZ();
            float x=.5f+dx*(.5f-EPS),z=.5f+dz*(.5f-EPS);
            for (int i=0;i<4;i++) {
                boolean right=i==1 || i==2;
                float u=right?.5f:-.5f;
                float h=i<2?lo:hi;
                vertex(x+u*dz,h,z-u*dx,dx,0,dz,sprite,right?1:0,lift+1-h,1);
            }
        }

        private void cap(TextureAtlasSprite sprite,float h,boolean up) {
            for (int i=0;i<4;i++) {
                float x=i==1 || i==2?1:0;
                float z=(i>=2)^up?1:0;
                vertex(x,h,z,0,up?1:-1,0,sprite,x,z,up?1.08f:.85f);
            }
        }

        private void vertex(float x,float y,float z,int nx,int ny,int nz,TextureAtlasSprite sprite,float u,float v,float shade) {
            out.addVertex(pose,x,y,z).setColor(Math.min(255,(int)((rgb>>16&255)*shade)),
                    Math.min(255,(int)((rgb>>8&255)*shade)),Math.min(255,(int)((rgb&255)*shade)),255)
                    .setUv(sprite.getU(u),sprite.getV(v)).setOverlay(overlay).setLight(light).setNormal(pose,nx,ny,nz);
        }
    }
}
