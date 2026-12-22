package cn.miststar;

import cn.miststar.client.model.QuartzEdgeButterflyGeometry;
import cn.miststar.client.model.QuartzEdgeButterflyModel;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import java.util.WeakHashMap;

final class QuartzEdgeButterflyRenderer extends EntityRenderer<QuartzEdgeButterfly> {
    private static final int[] COLORS={0x7ee9f7,0xb29dfa,0xffa0bd,0xffcd8f};
    private static final class History {
        final Vec3[][] samples=new Vec3[2][9];
        int time=-1;
    }
    // No references back to entities. Keep just eight past ticks for visible, moving individuals.
    private final WeakHashMap<QuartzEdgeButterfly,History> wakes=new WeakHashMap<>();
    QuartzEdgeButterflyRenderer(EntityRendererProvider.Context ctx) { super(ctx); }
    @Override public ResourceLocation getTextureLocation(QuartzEdgeButterfly e) { return QuartzEdgeButterflyModel.TEXTURE; }
    private static Vec3 vent(double tick,int side,float yaw,float scale) {
        var q=QuartzEdgeButterflyGeometry.gap(tick,side);
        return new Vec3(q.x(),q.y(),q.z()).scale(scale*QuartzEdgeButterfly.SPAN/18.7).yRot((float)Math.toRadians(180-yaw));
    }
    private void haze(QuartzEdgeButterfly e,float yaw,float partial,PoseStack.Pose p,MultiBufferSource buffers,int light,int overlay) {
        if (e.preview()!=-1 || e.laying() || e.isInWater() || !e.isAlive()
                || Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceToSqr(e.position())>32*32) {
            wakes.remove(e);
            return;
        }
        int tick=e.tickCount;
        var here=e.getPosition(partial);
        var h=wakes.computeIfAbsent(e,key->new History());
        if (h.time!=tick) {
            for(int i=0;i<2;i++){
                var a=h.samples[i];
                if (tick==h.time+1) System.arraycopy(a,0,a,1,a.length-1);
                else java.util.Arrays.fill(a,null);
                a[0]=here.add(vent(tick+partial+e.getId()%80,i*2-1,yaw,e.getScale()));
            }
            h.time=tick;
        }
        var out=buffers.getBuffer(RenderType.entityTranslucent(QuartzEdgeButterflyModel.TEXTURE));
        float u=(QuartzEdgeButterflyGeometry.u(440)+.02f)/256,v=(QuartzEdgeButterflyGeometry.v(440)+.02f)/256;
        for(int i=0;i<2;i++) {
            var a=h.samples[i];
            var start=vent(tick+partial+e.getId()%80,i*2-1,yaw,e.getScale());
            for(int j=1;j<a.length && a[j]!=null;j++) {
                var end=a[j].subtract(here).add(0,j*.003,0);
                var delta=end.subtract(start);
                if (delta.lengthSqr()>.36) break;
                var dir=delta.cross(new Vec3(.2,1,.16));
                if (dir.lengthSqr()>.00002) {
                    var edge=dir.normalize().scale(.006*e.getScale());
                    int tint=((184-21*j)<<24)|COLORS[Math.floorMod((tick-j)/3+i*2,4)];
                    for(int n=0;n<4;n++){
                        var q=(n==0 || n==3?start:end).add(edge.scale(n<2?1:-1));
                        out.addVertex(p,(float)q.x,(float)q.y,(float)q.z).setColor(tint)
                            .setUv(u+(n==1 || n==2?.0388f:0),v+(n>=2?.0388f:0))
                            .setOverlay(overlay).setLight(light).setNormal(p,0,1,0);
                    }
                }
                start=end;
            }
        }
    }
    @Override public void render(QuartzEdgeButterfly e,float yaw,float partial,PoseStack stack,MultiBufferSource buffers,int light) {
        if (e.isInvisible()) { wakes.remove(e);return; }
        float size=e.getScale();
        int overlay=LivingEntityRenderer.getOverlayCoords(e,0);
        double age=e.tickCount+partial+e.getId()%80;
        stack.pushPose();
        stack.translate(0,e.preview()==2?e.getBbHeight()*.5:QuartzEdgeButterfly.LIFT*size,0);
        haze(e,yaw,partial,stack.last(),buffers,light,overlay);
        stack.mulPose(Axis.YP.rotationDegrees(180-yaw));
        stack.scale(size,size,size);
        if (e.preview()!=2) QuartzEdgeButterflyModel.render(stack,buffers,light,overlay,age,QuartzEdgeButterfly.SPAN,e.laying());
        if (e.laying() || e.preview()==2) QuartzEdgeButterflyModel.egg(stack.last(),buffers,light,overlay,e.preview()==2);
        stack.popPose();
        super.render(e,yaw,partial,stack,buffers,light);
    }
}
