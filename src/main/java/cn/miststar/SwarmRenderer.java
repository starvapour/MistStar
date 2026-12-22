package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.*;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.FlyingMob;

final class SwarmRenderer<T extends FlyingMob> extends EntityRenderer<T> {
    private static final ResourceLocation GLOW=skin(TendrilButterfly.ID+"_glow");
    private static final ResourceLocation WHITE=ResourceLocation.parse("minecraft:textures/block/calcite.png");
    private final ResourceLocation texture;
    private final ModelPart body,layer;
    private final List<ModelPart> joints=new ArrayList<>(),overlays=new ArrayList<>();

    private static ResourceLocation skin(String name) { return ResourceLocation.parse("miststar:textures/entity/"+name+".png"); }
    SwarmRenderer(EntityRendererProvider.Context context,String id) {
        super(context);
        texture=skin(id);
        var roots=new HashMap<String,ModelPart>();
        var layers=new HashMap<String,ModelPart>();
        if (id.equals(EclipseBee.ID)) {
            body=EclipseBeeParts.bakeBody();
            layer=EclipseBeeParts.bakeWings();
            for (var s:EclipseBeeGeometry.SECTIONS) {
                roots.put(s.id(),roots.getOrDefault(s.parent(),body).getChild(s.id()));
                layers.put(s.id(),layers.getOrDefault(s.parent(),layer).getChild(s.id()));
                joints.add(roots.get(s.id()));
                overlays.add(layers.get(s.id()));
            }
        } else if (id.equals(TendrilButterfly.ID)) {
            body=SpiritTendrilButterflyParts.bake();
            layer=SpiritTendrilButterflyParts.bakeGlow();
            layer.visible=true;
            for (var s:SpiritTendrilButterflyGeometry.SECTIONS) {
                roots.put(s.id(),roots.getOrDefault(s.parent(),body).getChild(s.id()));
                layers.put(s.id(),layers.getOrDefault(s.parent(),layer).getChild(s.id()));
                joints.add(roots.get(s.id()));
                overlays.add(layers.get(s.id()));
            }
        } else { body=layer=null; }
    }
    @Override public ResourceLocation getTextureLocation(T mob) { return texture; }

    // Only the central bee uses the full articulated model. A single mesh supplies each moving speck.
    private static ModelPart cell() {
        var mesh=new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("cell",CubeListBuilder.create().texOffs(0,0).addBox(-1,-1,-1,2,2,2),PartPose.ZERO);
        return LayerDefinition.create(mesh,16,16).bakeRoot().getChild("cell");
    }
    private static final ModelPart CELL=cell();
    private static void motes(PoseStack pose,MultiBufferSource buffers,float t,int light,int overlay) {
        var out=buffers.getBuffer(RenderType.entityCutoutNoCull(WHITE));
        for (int i=0;i<28;i++) {
            float r=.16f+i%8*.105f,scale=.27f+.048f*(i%5);
            double a=i*2.4+t*(.095+.009*(i%7));
            pose.pushPose();
            pose.translate(r*Math.cos(a),.42*Math.sin(a*1.7+i)+.12*Math.sin(t*.41+i),r*Math.sin(a));
            pose.scale(scale,scale*.75f,scale*1.45f);
            CELL.render(pose,out,light,overlay,i%6==0?0xff473e48:0xff181424);
            pose.popPose();
        }
    }
    private static ModelPart lattice() {
        var mesh=new MeshDefinition();
        var shell=CubeListBuilder.create();
        for (int x=-4;x<=4;x++) for (int y=-4;y<=4;y++) for (int z=-4;z<=4;z++) {
            int r=x*x+y*y+z*z;
            if (r<14 || r>20 || Math.floorMod(x*7+y*3+z,9)==0) continue;
            shell.texOffs(0,0).addBox(x*3-1.5f,y*3-1.5f,z*3-1.5f,3,3,3);
        }
        mesh.getRoot().addOrReplaceChild("shell",shell,PartPose.ZERO);
        return LayerDefinition.create(mesh,16,16).bakeRoot();
    }
    private static final ModelPart SPHERE=lattice();
    private static void orb(PoseStack pose,MultiBufferSource buffers,float t,int overlay) {
        var out=buffers.getBuffer(RenderType.entityCutoutNoCull(WHITE));
        pose.mulPose(Axis.YP.rotationDegrees(t*3.6f));
        float radius=2.85f+.12f*(float)Math.sin(t*.35);
        pose.scale(radius,radius,radius);
        SPHERE.render(pose,out,LightTexture.FULL_BRIGHT,overlay,0xfff9ebff);
        for (int i=0;i<14;i++) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(i*137));
            pose.mulPose(Axis.XP.rotationDegrees(-70+i*11));
            pose.translate(0,0,.77);
            for (int n=0;n<5;n++) {
                pose.mulPose(Axis.XP.rotation((float)Math.sin(i+t*.17+n*.7)*.48f));
                pose.translate(0,0,.11);
                CELL.render(pose,out,LightTexture.FULL_BRIGHT,overlay,n==4?0xfff4dfff:0xffb476db);
            }
            pose.popPose();
        }
    }
    private void poseJoint(int i,float x,float y,float z,float rx,float ry,float rz,boolean show) {
        var part=joints.get(i);
        part.setPos(x,y,z);
        part.xRot=rx;
        part.yRot=ry;
        part.zRot=rz;
        var cover=overlays.get(i);
        cover.copyFrom(part);
        cover.visible=part.visible=show;
    }
    @Override public void render(T mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible() || mob instanceof EclipseBee bee && bee.sheltered()) return;
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        boolean preview=!mob.isAddedToLevel();
        float t=mob.tickCount+partial;
        pose.pushPose();
        if (mob instanceof EclipseColony) {
            // 实体和四翼落脚面同向，图鉴内仍允许旋转查看
            if (preview) pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
            HiveMesh.draw(pose.last(),buffers.getBuffer(RenderType.entityCutout(texture)),light,overlay);
        } else {
            pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
            pose.translate(0,mob.getBbHeight()*.5,0);
            pose.scale(1,-1,1);
            int i=0;
            if (mob instanceof EclipseBee) {
                if (!preview) { motes(pose,buffers,t,light,overlay); pose.scale(7,7,7); }
                for (var s:EclipseBeeGeometry.SECTIONS) {
                    var p=EclipseBeeGeometry.pose(s,t,1);
                    poseJoint(i++,p.x(),p.y(),p.z(),p.pitch(),p.yaw(),p.roll(),p.visible());
                }
                body.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(texture)),light,overlay);
                layer.render(pose,buffers.getBuffer(RenderType.entityTranslucent(texture)),light,overlay);
            } else if (mob instanceof TendrilButterfly butterfly) {
                int form=butterfly.form();
                if (form==1) orb(pose,buffers,t,overlay);
                else {
                    float open=preview?Math.clamp((Math.abs(t%156-78)-5)/17,0,1):butterfly.opening();
                    if (form==2) { pose.scale(10,10,10); t*=.46f; }
                    for (var s:SpiritTendrilButterflyGeometry.SECTIONS) {
                        var p=SpiritTendrilButterflyGeometry.pose(s,t,open,open,1-open);
                        poseJoint(i++,p.x(),p.y(),p.z(),p.pitch(),p.yaw(),p.roll(),p.visible());
                    }
                    body.render(pose,buffers.getBuffer(RenderType.entityTranslucent(texture)),light,overlay);
                    int alpha=170+(int)(75*Math.sin(t*.16));
                    layer.render(pose,buffers.getBuffer(RenderType.entityTranslucent(GLOW)),LightTexture.FULL_BRIGHT,overlay,
                            alpha<<24 | 0xffffff);
                }
            }
        }
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
