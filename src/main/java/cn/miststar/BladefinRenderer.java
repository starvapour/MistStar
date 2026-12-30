package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import static cn.miststar.BladefinPelagicFishGeometry.*;

final class BladefinRenderer extends EntityRenderer<Bladefin> {
    private static final ResourceLocation SKIN=ResourceLocation.parse(TEXTURE);
    private static final ResourceLocation MARKS=ResourceLocation.parse("miststar:textures/entity/bladefin_marks.png");
    private final ModelPart root=bake(),marks=markings();
    BladefinRenderer(EntityRendererProvider.Context ctx) { super(ctx); }
    @Override public ResourceLocation getTextureLocation(Bladefin e) { return SKIN; }
    private static ModelPart markings() {
        var mesh=new MeshDefinition();
        var head=CubeListBuilder.create();
        for(int side:new int[]{-1,1}) {
            float eye=side<0?-5:4;
            head.texOffs(0,10).addBox(eye,-2,-28,1,2,3)
                .texOffs(10,10).addBox(side<0?-5.15f:5,-2,-27.8f,.15f,1,1)
                .texOffs(12,16).addBox(side<0?-5.04f:5,2,-14,.04f,1,8);
            for(int i=0;i<3;i++) head.texOffs(18,8).addBox(side<0?-5.3f:5,-3+i*.4f,-21+2*i,.3f,6-i,1);
            for(int i=0;i<4;i++) head.texOffs(16,17+i).addBox(side<0?-5.06f:5,2,-4+i*3,.06f,1,2);
            var trim=CubeListBuilder.create();
            for(int i=0;i<7;i++) {
                int x=side<0?-3*(i+1):3*i;
                int z=-7+3*i;
                trim.texOffs(3*i,0).addBox(x,-.12f,z,3,1.2f,1);
                trim.texOffs(3*i,2).addBox(side<0?x:x+2,-.12f,z+1,1,1.2f,2);
            }
            mesh.getRoot().addOrReplaceChild(side<0?"left":"right",trim,PartPose.offset(4*side,1,-9));
        }
        mesh.getRoot().addOrReplaceChild("cheek",head,PartPose.ZERO);
        return LayerDefinition.create(mesh,32,32).bakeRoot();
    }
    private static ModelPart bake() {
        var mesh=new MeshDefinition();
        var base=mesh.getRoot();
        var hull=CubeListBuilder.create()
                .texOffs(0,13).addBox(-5,-5,-22,10,11,30)
                .texOffs(0,31).addBox(-4,-7,-19,8,2,27)
                .texOffs(32,24).addBox(-4,6,-17,8,1,20)
                .texOffs(4,4).addBox(-4,-4,-29,8,9,7)
                .texOffs(8,52).addBox(-3,-3,-33,6,5,4)
                .texOffs(35,57).addBox(-3,2.1f,-32,6,2,3)
                .texOffs(0,74).addBox(-4,-4,8,8,9,4)
                .texOffs(0,54).addBox(-1,-9,-9,2,2,17)
                .texOffs(0,62).addBox(-1,-11,-6,2,2,10)
                .texOffs(4,65).addBox(-1,-12,-5,2,1,5);
        for (int side:new int[]{-1,1}) {
            hull.texOffs(38,104).addBox(side<0?-7:3,4,2,4,1,7);
            var wing=CubeListBuilder.create();
            for(int i=0;i<7;i++) {
                float lead=-6+3*i;
                int width=15-2*i;
                float origin=side<0?-3*(i+1):3*i;
                wing.texOffs(4,14+i*8).addBox(origin,0,lead,3,1,width);
            }
            base.addOrReplaceChild(side<0?"left":"right",wing,PartPose.offset(4*side,1,-9));
        }
        base.addOrReplaceChild("body",hull,PartPose.ZERO);
        var mid=base.addOrReplaceChild("mid",CubeListBuilder.create()
                .texOffs(0,69).addBox(-3,-4,-1,6,8,9)
                .texOffs(9,78).addBox(-2,-3,8,4,6,7)
                .texOffs(19,79).addBox(-1.5f,-2,15,3,4,4)
                .texOffs(54,104).addBox(-.5f,3,3,1,2,8),PartPose.offset(0,0,10));
        var tail=CubeListBuilder.create().texOffs(17,83).addBox(-1.5f,-2,-1,3,4,8);
        for (int i=0;i<4;i++) {
            tail.texOffs(1,56+i*8).addBox(-1,-4-2*i,2+3*i,2,2,7-i)
                .texOffs(14,56+i*7).addBox(-1,2+2*i,2+3*i,2,2,7-i);
        }
        mid.addOrReplaceChild("end",tail,PartPose.offset(0,0,17));
        return LayerDefinition.create(mesh,ATLAS,ATLAS).bakeRoot();
    }
    @Override public void render(Bladefin mob,float yaw,float partial,PoseStack pose,MultiBufferSource draw,int light) {
        if (mob.isInvisible()) return;
        var frame=joints(mob.swim.render(mob,partial)*1.6f);
        var mid=root.getChild("mid");
        mid.yRot=frame.mid();
        mid.getChild("end").yRot=frame.end();
        marks.getChild("left").zRot=root.getChild("left").zRot=frame.left();
        marks.getChild("right").zRot=root.getChild("right").zRot=frame.right();
        pose.pushPose();
        pose.translate(0,mob.getBbHeight()*.5,0);
        if (mob.isAddedToLevel()) {
            pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
            pose.mulPose(Axis.XP.rotationDegrees(-Mth.lerp(partial,mob.xRotO,mob.getXRot())));
        }
        pose.scale(SCALE/2,-SCALE/2,SCALE/2);
        root.render(pose,draw.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,LivingEntityRenderer.getOverlayCoords(mob,0));
        marks.render(pose,draw.getBuffer(RenderType.entityCutoutNoCull(MARKS)),light,LivingEntityRenderer.getOverlayCoords(mob,0));
        pose.popPose();
        super.render(mob,yaw,partial,pose,draw,light);
    }
}
