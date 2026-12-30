package cn.miststar;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;

final class SilkSpiderRenderer extends EntityRenderer<SilkSpider> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/silk_spider.png");
    private static final int COUNT=SilkSpiderGeometry.FRAMES;
    private static final BoxFrames FRAMES=bake();

    private static BoxFrames bake() {
        var out=new BoxFrames.Baker(COUNT*3);
        for (int i=0;i<COUNT*3;i++) {
            var faces=SilkSpiderGeometry.bake(i);
            out.begin(faces.length);
            for (var face:faces) {
                var n=face.normal();
                out.normal(n.x(),n.y(),n.z());
                for (int k=0;k<4;k++) {
                    var p=face.corners()[k];
                    out.vertex(p.x(),p.y(),p.z(),(face.u()+(k>=2?7.96f:.04f))/256,
                            (face.v()+(k==1||k==2?.04f:7.96f))/256);
                }
            }
        }
        return out.finish();
    }

    SilkSpiderRenderer(EntityRendererProvider.Context ctx){super(ctx);shadowRadius=.13f;}
    @Override public ResourceLocation getTextureLocation(SilkSpider m){return SKIN;}
    @Override public void render(SilkSpider m,float yaw,float partial,PoseStack stack,MultiBufferSource buffers,int light){
        if(m.isInvisible())return;
        int stance=m.stance(partial);
        int index=stance*COUNT+(m.tickCount/(stance==1?1:3))%COUNT;
        var surface=buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN));
        int overlay=LivingEntityRenderer.getOverlayCoords(m,0);
        stack.pushPose();
        stack.mulPose(Axis.YP.rotationDegrees(180-yaw));
        float k=m.getScale();
        stack.scale(k,k,k);
        FRAMES.draw(index,new EntityFaces(stack.last(),surface,light,overlay,-1));
        stack.popPose();
        if(m.strung() && m.isAlive())silk(m,partial,stack.last(),buffers.getBuffer(RenderType.entityTranslucent(SKIN)));
        super.render(m,yaw,partial,stack,buffers,light);
    }
    private static void corner(VertexConsumer out,PoseStack.Pose pose,Vec3 p,int color,int light){
        out.addVertex(pose,(float)p.x,(float)p.y,(float)p.z).setColor(color).setUv(.984375f,.984375f)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose,0,1,0);
    }
    // 按线段所在方块逐段采光，湿丝沿两端之间的弧线下垂
    private void silk(SilkSpider m,float partial,PoseStack.Pose pose,VertexConsumer out){
        Vec3 origin=m.getPosition(partial);
        var camera=entityRenderDispatcher.camera.getPosition();
        var level=m.level();
        boolean wet=m.falling()>0;
        double fall=wet?(SilkSpider.FADE-m.falling()+partial)/SilkSpider.FADE:0;
        for(int strand=0;strand<2;strand++){
            var line=SilkSpider.strand(m.first(),m.last(),strand);
            int steps=2*(m.first().distManhattan(m.last())-1);
            for(int j=0;j<steps;j++){
                Vec3 a=line.point((double)j/steps,fall);
                Vec3 b=line.point((double)(j+1)/steps,fall);
                Vec3 mid=a.lerp(b,.5);
                var p=BlockPos.containing(mid);
                int brightness=level.getMaxLocalRawBrightness(p);
                if(!wet && brightness<12)continue;
                int light=LightTexture.pack(level.getBrightness(LightLayer.BLOCK,p),level.getBrightness(LightLayer.SKY,p));
                int color=wet?0xe616131a:((75+25*(brightness-12))<<24)|0xeaf5eb;
                var edge=b.subtract(a).cross(camera.subtract(mid)).normalize().scale(wet?.012:.0055);
                var x=a.subtract(origin);
                var y=b.subtract(origin);
                corner(out,pose,x.add(edge),color,light);
                corner(out,pose,x.subtract(edge),color,light);
                corner(out,pose,y.subtract(edge),color,light);
                corner(out,pose,y.add(edge),color,light);
            }
        }
    }
}
