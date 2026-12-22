package cn.miststar;

import net.neoforged.neoforge.client.event.ClientTickEvent;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayDeque;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class PinnacleBirdTrail {
    private static final int LIFE=112;
    private record Sample(int tick,Vec3 center,Vec3 wing) {}
    private static final WeakHashMap<PinnacleBird,ArrayDeque<Sample>> trails=new WeakHashMap<>();

    @SubscribeEvent public static void join(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() && event.getEntity() instanceof PinnacleBird bird)
            trails.put(bird,new ArrayDeque<>());
    }
    @SubscribeEvent public static void leave(EntityLeaveLevelEvent event) {
        if (event.getLevel().isClientSide() && event.getEntity() instanceof PinnacleBird bird) trails.remove(bird);
    }

    // 逐刻记录翼后喷口的世界坐标，转动视角或鸟暂时飞出屏幕都不打断轨迹
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        var mc=Minecraft.getInstance();
        if (mc.isPaused() || trails.isEmpty()) return;
        trails.keySet().removeIf(bird->bird.isRemoved() || bird.level()!=mc.level);
        trails.forEach((bird,path)->{
            int tick=bird.tickCount;
            while (!path.isEmpty() && tick-path.getLast().tick>=LIFE) path.removeLast();
            if (bird.isInvisible() || !bird.isAlive()) {
                path.clear();
                return;
            }
            if (!bird.jetting() || !path.isEmpty() && path.getFirst().tick==tick) return;
            Vec3 center=bird.nozzleCenter(0,bird.yRotO);
            if (!path.isEmpty() && center.distanceToSqr(path.getFirst().center)>36) path.clear();
            path.addFirst(new Sample(tick,center,Vec3.directionFromRotation(0,bird.yRotO+90).scale(PinnacleBird.JET_SIDE)));
        });
    }

    static void render(PinnacleBird bird,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,Vec3 camera) {
        var path=trails.get(bird);
        if (path==null || path.size()<2) return;
        var out=buffers.getBuffer(RenderType.debugQuads());
        var origin=bird.getPosition(partial);
        for (int side=-1;side<=1;side+=2) {
            Vec3 last=bird.nozzleCenter(partial,yaw).add(Vec3.directionFromRotation(0,yaw+90).scale(PinnacleBird.JET_SIDE*side));
            Vec3 edge=null;
            int previous=bird.tickCount,opacity=172;
            for (var point:path) {
                float age=(bird.tickCount+partial-point.tick)/LIFE;
                var center=point.center.add(point.wing.scale(side)).add(0,.85*age*age,0);
                var tangent=center.subtract(last);
                int alpha=(int)(172*(1-age)*(1-age));
                // 横向按镜头朝向展开，中心至两边透明渐变，停喷期间保留空档
                if (previous-point.tick<=1 && tangent.lengthSqr()>.00001) {
                    var offset=tangent.cross(camera.subtract(center)).normalize().scale(.72+age*2.4);
                    if (edge==null) edge=offset;
                    if (edge.dot(offset)<0) offset=offset.reverse();
                    var a=last.subtract(origin);
                    var b=center.subtract(origin);
                    for (int sign=-1;sign<=1;sign+=2) {
                        vertex(out,pose,a,opacity);
                        vertex(out,pose,b,alpha);
                        vertex(out,pose,b.add(offset.scale(sign)),0);
                        vertex(out,pose,a.add(edge.scale(sign)),0);
                    }
                    edge=offset;
                } else edge=null;
                previous=point.tick;
                opacity=alpha;
                last=center;
            }
        }
    }

    private static void vertex(VertexConsumer out,PoseStack pose,Vec3 v,int alpha) {
        out.addVertex(pose.last().pose(),(float)v.x,(float)v.y,(float)v.z).setColor(237,246,255,alpha);
    }
}
