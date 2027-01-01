package cn.miststar;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
final class MachineDetail {
    private static final int NEAR=24,FAR=56;
    private static volatile LongSet close=LongSet.of();
    private static Vec3 last;

    private MachineDetail() {}

    private static Vec3 camera() {
        return Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
    }

    private static double gap(double c,int a,int size) {
        return Math.max(0,Math.max(a-c,c-a-size));
    }

    private static double distance(Vec3 eye,int x,int y,int z,int size) {
        double dx=gap(eye.x,x,size),dy=gap(eye.y,y,size),dz=gap(eye.z,z,size);
        return dx*dx+dy*dy+dz*dz;
    }

    static int range(BlockPos pos) { return range(pos,NEAR,FAR); }

    static int range(BlockPos pos,int near,int far) {
        double d=distance(camera(),pos.getX(),pos.getY(),pos.getZ(),1);
        return d<near*near?0:d<far*far?1:2;
    }

    static int range(AABB bounds) {
        double d=bounds.distanceToSqr(camera());
        return d<NEAR*NEAR?0:d<FAR*FAR?1:2;
    }

    // 区块编译线程和运动部件共享同一份只读快照，不在后台读取相机或世界
    static boolean distant(BlockPos pos) {
        var sections=close;
        return !sections.contains(SectionPos.blockToSection(pos.asLong()));
    }

    @SubscribeEvent public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ClientLevel) {
            close=LongSet.of();
            last=null;
        }
    }

    // 以区段最近边界分级，退出时留六格缓冲，只重建跨过分界且含设备的区段
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        var mc=Minecraft.getInstance();
        if (mc.level==null || !mc.gameRenderer.getMainCamera().isInitialized()) return;
        if (ModelPreferences.simpleMachines()) {
            last=null;
            return;
        }
        var eye=camera();
        if (last!=null && last.distanceToSqr(eye)<4) return;
        last=eye;
        int cx=SectionPos.blockToSectionCoord(eye.x),cy=SectionPos.blockToSectionCoord(eye.y),
                cz=SectionPos.blockToSectionCoord(eye.z);
        var before=close;
        var next=new LongOpenHashSet(128);
        for (int x=cx-2;x<=cx+2;x++) for (int y=cy-2;y<=cy+2;y++) for (int z=cz-2;z<=cz+2;z++) {
            long key=SectionPos.asLong(x,y,z);
            int radius=before.contains(key)?NEAR+6:NEAR;
            if (distance(eye,x<<4,y<<4,z<<4,16)<=radius*radius) next.add(key);
        }
        close=next;
        changed(mc,before,next);
        changed(mc,next,before);
    }

    private static void changed(Minecraft mc,LongSet from,LongSet to) {
        var level=mc.level;
        var it=from.iterator();
        while (it.hasNext()) {
            long key=it.nextLong();
            if (to.contains(key)) continue;
            int x=SectionPos.x(key),y=SectionPos.y(key),z=SectionPos.z(key);
            int index=level.getSectionIndexFromSectionY(y);
            if (index<0 || index>=level.getSectionsCount()) continue;
            var chunk=level.getChunkSource().getChunkNow(x,z);
            if (chunk!=null && chunk.getSection(index).maybeHas(s->s.getBlock() instanceof Machines.Housing
                    || s.getBlock() instanceof Research.Part || s.getBlock() instanceof Research.Pipe
                    || s.getBlock() instanceof Rocket.Part
                    || s.getBlock() instanceof Storage.Unit || s.getBlock() instanceof MetalTable))
                mc.levelRenderer.setSectionDirty(x,y,z);
        }
    }
}
