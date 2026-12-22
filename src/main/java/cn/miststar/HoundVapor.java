package cn.miststar;

import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

final class HoundVapor {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/shifting_hound_flank_vapor.png");

    static void render(Visitor mob,ModelPart root,float age,float partial,float yaw,PoseStack stack,MultiBufferSource buffers,int light) {
        if (!mob.isAlive() || light==0 || mob.vapor()==0 || mob.isInWaterOrBubble() || mob.isInLava()) return;
        float remaining=AnimalAccentPose.remaining(mob.vapor(),mob.level().getGameTime(),partial);
        if (remaining<=0) return;
        boolean sprint=mob.vapor()==AnimalAccentPose.RUN;
        var out=buffers.getBuffer(RenderType.entityTranslucent(SKIN));
        var origin=mob.getPosition(partial);
        for (int side=-1;side<=1;side+=2) {
            var part=root.getChild(side<0?"left_glide1":"right_glide1");
            stack.pushPose();
            stack.translate(part.x/16f,part.y/16f,part.z/16f);
            stack.scale(1/16f,-1/16f,1/16f);
            var band=new Band(mob,part,origin,(180-yaw)*Mth.DEG_TO_RAD,stack.last(),out,light,sprint,remaining);
            AnimalAccentPose.plume(side,age,sprint,remaining,band);
            stack.popPose();
        }
    }

    private static final class Band implements AnimalAccentPose.Section {
        private final Visitor mob;
        private final ModelPart anchor;
        private final Vec3 origin;
        private final float cos,sin,v;
        private final PoseStack.Pose pose;
        private final VertexConsumer out;
        private final int light,alpha;
        private final BlockPos.MutableBlockPos cell=new BlockPos.MutableBlockPos();
        private boolean blocked;
        private float x,y,z,w,h,u;

        Band(Visitor mob,ModelPart anchor,Vec3 origin,float angle,PoseStack.Pose pose,VertexConsumer out,int light,boolean run,float remaining) {
            this.mob=mob;
            this.anchor=anchor;
            this.origin=origin;
            cos=Mth.cos(angle);
            sin=Mth.sin(angle);
            this.pose=pose;
            this.out=out;
            this.light=light;
            alpha=(int)(255*remaining);
            v=run?0:.5f;
        }

        @Override public void accept(int i,float X,float Y,float Z,float W,float H) {
            if (blocked) return;
            // 按横截面采样雾带中线，已卸载或有实体阻隔的方块之后不再绘制
            double a=(anchor.x+X)/16,b=(anchor.z+Z)/16;
            cell.set(origin.x+a*cos+b*sin,origin.y+(24-anchor.y+Y)/16,origin.z+b*cos-a*sin);
            var level=mob.level();
            if (!level.hasChunkAt(cell) || !level.getBlockState(cell).getCollisionShape(level,cell).isEmpty()
                    || !level.getFluidState(cell).isEmpty()) {
                blocked=true;
                return;
            }
            float U=(.5f+47f*i/AnimalAccentPose.SPANS)/48;
            if (i>0) {
                // 两个交叉的截面共用同一条雾轴
                for (int plane=0;plane<2;plane++) {
                    float dx=plane==0?0:w,dy=plane==0?h:0;
                    float DX=plane==0?0:W,DY=plane==0?H:0;
                    vertex(x+dx,y+dy,z,u,v+.046875f,plane);
                    vertex(x-dx,y-dy,z,u,v+.453125f,plane);
                    vertex(X-DX,Y-DY,Z,U,v+.453125f,plane);
                    vertex(X+DX,Y+DY,Z,U,v+.046875f,plane);
                }
            }
            x=X;y=Y;z=Z;w=W;h=H;u=U;
        }

        private void vertex(float x,float y,float z,float u,float v,int plane) {
            out.addVertex(pose,x,y,z).setColor(255,255,255,alpha).setUv(u,v)
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose,1-plane,plane,0);
        }
    }
}
