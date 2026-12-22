package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import org.joml.Quaternionf;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class ChangmingRenderer extends MobRenderer<Changming,ChangmingRenderer.Body> {
    private static final ModelLayerLocation LAYER=new ModelLayerLocation(Cocoon.id("changming"),"main");
    private static final ResourceLocation SKIN=Cocoon.id("textures/entity/changming.png");
    private final ModelPart thread;
    private final Quaternionf axis=new Quaternionf();

    @SubscribeEvent public static void layers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(LAYER,ChangmingRig::createBodyLayer);
    }
    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(Changming.TYPE.get(),ChangmingRenderer::new);
    }
    private ChangmingRenderer(EntityRendererProvider.Context context) {
        super(context,new Body(new ChangmingRig(context.bakeLayer(LAYER))),.26f);
        var mesh=new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("strand",CubeListBuilder.create().texOffs(26,39)
                .addBox(-.5f,0,-.5f,1,1,1),PartPose.ZERO);
        thread=LayerDefinition.create(mesh,512,512).bakeRoot().getChild("strand");
    }

    @Override public ResourceLocation getTextureLocation(Changming avatar) {return SKIN;}
    @Override protected int getBlockLightLevel(Changming avatar,BlockPos pos) {
        return Math.max(10,super.getBlockLightLevel(avatar,pos));
    }

    @Override public void render(Changming avatar,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        double d=avatar.isAddedToLevel()?entityRenderDispatcher.distanceToSqr(avatar):0;
        int range=d>32*32?2:d>15*15?1:0;
        model.rig.detail(range);
        if (avatar.deathTime>0) {
            BossDissolve.render(avatar,model,getTextureLocation(avatar),partial,pose,buffers,d);
            return;
        }
        super.render(avatar,yaw,partial,pose,buffers,light);
        var link=avatar.link();
        if (link==null || avatar.isInvisible() || !avatar.isAlive() || !avatar.isAddedToLevel()) return;
        var location=avatar.getPosition(partial);
        var vertex=buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN));
        float slack=Mth.lerp(partial,avatar.previous,avatar.opened);
        float angle=avatar.yBodyRot*Mth.DEG_TO_RAD;
        float x=(float)(link.getX()+.5-location.x),z=(float)(link.getZ()+.5-location.z);
        float cos=Mth.cos(angle),sin=Mth.sin(angle);
        pose.pushPose();
        pose.mulPose(axis.rotationY(-angle));
        int count=range==0?3:1;
        for (int i=0;i<count;i++) {
            int strand=i==0?0:i==1?-1:1;
            tether(pose,vertex,light,strand,range==0?12:6,avatar.tickCount+partial,slack,
                    x*cos+z*sin,(float)(link.getY()+.25-location.y),z*cos-x*sin);
        }
        pose.popPose();
    }

    // 将三束发丝从颈后弯到真实组织内部，起落时端点不随身体漂移
    private void tether(PoseStack pose,VertexConsumer vertex,int light,int side,int steps,float time,
                        float slack,float dx,float dy,float dz) {
        float x=side*.06f,y=1.32f,z=-.12f;
        float width=side==0?.62f:.36f;
        for (int n=1;n<=steps;n++) {
            float t=(float)n/steps;
            float arc=4*t*(1-t);
            float wave=Mth.sin(time*.06f+6*t+side);
            float nx=Mth.lerp(t,side*.06f,dx)+arc*(side*.59f+wave*.043f);
            float ny=Mth.lerp(t,1.32f,dy)+arc*(1.48f+side*.29f-.87f*slack+wave*.06f);
            float nz=Mth.lerp(t,-.12f,dz);
            float a=nx-x,b=ny-y,c=nz-z;
            float length=Mth.sqrt(a*a+b*b+c*c);
            pose.pushPose();
            pose.translate(x,y,z);
            pose.mulPose(axis.rotationTo(0,1,0,a/length,b/length,c/length));
            pose.scale(width,length*16+.25f,width);
            thread.render(pose,vertex,light,OverlayTexture.NO_OVERLAY);
            pose.popPose();
            x=nx;
            y=ny;
            z=nz;
        }
    }

    static final class Body extends EntityModel<Changming> {
        private final ChangmingRig rig;
        private final ModelPart[] hair=new ModelPart[48],fringe=new ModelPart[16],plumes=new ModelPart[16];
        private final ModelPart[] flames=new ModelPart[4];
        private final ModelPart head,body,left,right,forearm,palm;
        private final ModelPart eyesOpen,eyesLow,eyesShut,mouth,parted,closed;

        Body(ChangmingRig rig) {
            this.rig=rig;
            head=rig.bone("head");
            body=rig.bone("body");
            left=rig.bone("left_arm");
            right=rig.bone("right_arm");
            forearm=rig.bone("right_forearm");
            palm=rig.bone("right_hand");
            eyesOpen=rig.bone("eyes_open");
            eyesLow=rig.bone("eyes_lowered");
            eyesShut=rig.bone("eyes_shut");
            mouth=rig.bone("lip_open");
            parted=rig.bone("lip_slight");
            closed=rig.bone("lip_closed");
            for (int i=0;i<hair.length;i++) hair[i]=rig.bone("live_"+i/6+"_"+i%6);
            for (int i=0;i<fringe.length;i++) {
                fringe[i]=rig.bone("filament_"+i/2+"_"+i%2);
                plumes[i]=rig.bone("plume_"+i);
            }
            for (int i=0;i<flames.length;i++) flames[i]=rig.bone("blue_fire_"+(i<2?"front_":"back_")+i%2);
        }

        @Override public void setupAnim(Changming a,float walk,float speed,float age,float yaw,float pitch) {
            float partial=Mth.clamp(age-a.tickCount,0,1);
            float time=age+(a.getId()&127);
            float open=Mth.lerp(partial,a.previous,a.opened);
            float lead=Mth.lerp(partial,a.previousPoint,a.point);
            boolean castHair=a.action()==ChangmingBattle.HAIR;
            boolean castFlame=a.action()==ChangmingBattle.FLAME;
            boolean cross=a.action()==ChangmingBattle.CROSS;
            float flinch=a.action()==Changming.HURT?Mth.clamp((a.hurtTime-partial)/8f,0,1):0;
            float breath=Mth.sin(time*.105f);
            boolean speaking=a.action()==Changming.TALK || a.action()==Changming.GUIDE;
            head.yRot=Mth.clamp(yaw,-43,43)*Mth.DEG_TO_RAD*open*(1-lead);
            head.xRot=(1-open)*.16f+Mth.clamp(pitch,-25,25)*Mth.DEG_TO_RAD*open
                    +(speaking?.038f*Mth.sin(time*.36f):.015f*breath)-flinch*.19f;
            head.zRot=.028f*breath+.085f*lead;
            body.xRot=breath*.009f-.1f*flinch;
            body.zRot=.067f*flinch;
            float blink=time%93;
            float eye=blink<4?open*Math.abs(blink-2)*.5f:open;
            eyesOpen.visible=eye>=.73f;
            eyesShut.visible=eye<.29f;
            eyesLow.visible=!eyesOpen.visible && !eyesShut.visible;
            float lip=speaking?Mth.sin(time*1.07f)+.24f*Mth.cos(time*.42f):-1;
            mouth.visible=lip>.61f;
            parted.visible=lip>-.28f && !mouth.visible;
            closed.visible=!mouth.visible && !parted.visible;

            // 指路时展开手掌，受击收臂，左右臂以不同的节奏垂落
            left.xRot=.046f*breath-.42f*flinch;
            left.zRot=.055f*(1-open)+flinch*.2f;
            right.xRot=-1.32f*lead-.33f*flinch-.042f*breath;
            right.zRot=-.06f*(1-open)-lead*.19f;
            forearm.xRot=-.17f*lead-.62f*flinch-(speaking?.12f+.07f*breath:0);
            palm.zRot=lead*.53f;
            if (castHair) {
                head.xRot-=.15f;
                right.xRot=-1.4f;
                forearm.xRot=-.24f;
                palm.zRot=.7f;
            } else if (castFlame) {
                left.zRot=-1.48f+.09f*breath;
                right.zRot=-left.zRot;
                head.xRot-=.28f;
            } else if (cross) {
                left.xRot=-1.3f;
                right.xRot=-1.6f;
                left.zRot=.62f;
                right.zRot=-.62f;
            }
            rig.bone("left_shin").xRot=.15f*(1-open);
            rig.bone("right_shin").xRot=.24f*(1-open);
            rig.bone("left_foot").xRot=.14f*(1-open);
            rig.bone("right_foot").xRot=.08f*(1-open);
            for (int i=0;i<hair.length;i++) {
                float phase=time*.08f+i/6*1.83f-i%6*.75f;
                hair[i].xRot=.011f*Mth.sin(phase)+(.008f+flinch*.033f)*(1-open);
                hair[i].yRot=.012f*Mth.cos(phase*.76f);
                if (castHair || cross) {
                    hair[i].xRot+=(i%6==0?.22f:.033f)+.064f*Mth.cos(phase+time*.18f);
                    hair[i].yRot+=(i/6-3.5f)*(i%6==0?.061f:.011f);
                }
            }
            for (int i=0;i<fringe.length;i++) {
                fringe[i].xRot=.042f*Mth.sin(time*.123f+i);
                plumes[i].xRot=.018f*Mth.sin(time*.143f+i*.39f);
                plumes[i].zRot=.009f*Mth.cos(time*.125f+i*.39f);
                if (castFlame || cross) plumes[i].xRot+=.12f*Mth.sin(time*.44f+i*.39f);
            }
            for (int i=0;i<flames.length;i++) {
                flames[i].zRot=.055f*Mth.sin(time*.22f+i*1.57f);
                flames[i].yRot=.07f*Mth.cos(time*.18f+i);
            }
        }

        @Override public void renderToBuffer(PoseStack pose,VertexConsumer buffer,int light,int overlay,int color) {
            rig.root().render(pose,buffer,light,overlay,color);
        }
    }
}
