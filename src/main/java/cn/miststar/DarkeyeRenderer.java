package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class DarkeyeRenderer extends EntityRenderer<Darkeye> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/darkeye_vault_runner.png");
    private static final ResourceLocation MASK=ResourceLocation.parse("miststar:textures/entity/darkeye_vault_runner_spray_reflection.png");
    private final ModelPart root=DarkeyeVaultRunnerGeometry.bake(),body=root.getChild("body");
    private final ModelPart neck=body.getChild("neck"),head=neck.getChild("head"),tail=body.getChild("tail");
    private final ModelPart[] hip=new ModelPart[4],shin=new ModelPart[4],foot=new ModelPart[4];

    DarkeyeRenderer(EntityRendererProvider.Context ctx){
        super(ctx);
        shadowRadius=.2f;
        for(int i=0;i<4;i++){
            hip[i]=body.getChild("hip"+i);
            shin[i]=hip[i].getChild("shin"+i);
            foot[i]=shin[i].getChild("foot"+i);
        }
    }
    @Override public ResourceLocation getTextureLocation(Darkeye m){return SKIN;}
    @Override public void render(Darkeye m,float yaw,float partial,PoseStack stack,MultiBufferSource buffers,int light){
        if(m.isInvisible())return;
        int frame=m.pose(partial);
        animate(frame);
        stack.pushPose();
        float angle=Mth.rotLerp(partial,m.yBodyRotO,m.yBodyRot);
        stack.mulPose(Axis.YP.rotationDegrees(180-angle));
        float size=(float)(16*DarkeyePose.UNIT)*m.getScale();
        stack.scale(-size,-size,size);
        root.render(stack,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,LivingEntityRenderer.getOverlayCoords(m,0));
        if(Darkeye.burning(frame)){
            int warm=LightTexture.pack(Math.max(11,LightTexture.block(light)),LightTexture.sky(light));
            stack.pushPose();
            body.translateAndRotate(stack);
            tail.render(stack,buffers.getBuffer(RenderType.entityTranslucent(MASK)),warm,OverlayTexture.NO_OVERLAY);
            stack.popPose();
        }
        stack.popPose();
        super.render(m,yaw,partial,stack,buffers,light);
    }

    private void animate(int frame){
        boolean nap=frame<DarkeyePose.RUN,run=frame>=DarkeyePose.RUN && frame<DarkeyePose.AWAKE;
        boolean blink=nap || frame>=DarkeyePose.ROLL && frame<DarkeyePose.LOWER;
        double step=run?(frame-DarkeyePose.RUN)*Math.PI/6:0;
        double roll=frame>=DarkeyePose.ROLL && frame<DarkeyePose.RAISE?(frame-DarkeyePose.ROLL+1)*Math.PI/6:0;
        double jump=.5-.5*Math.cos(roll);
        float height=nap?3.4f+.12f*Mth.cos(frame*Mth.PI/3):DarkeyePose.HEIGHT;
        height+=(float)(.2*Math.sin(step)*Math.sin(step));
        body.y=-height-(float)(6*jump);
        body.zRot=(float)(Math.sin(roll)-roll);
        neck.xRot=nap?-.08f:-.45f+(float)(jump*.26+.042*Math.sin(step));
        head.xRot=-neck.xRot+(nap?.075f:.025f);
        head.getChild("eye").visible=!blink;
        head.getChild("lid").visible=blink;
        tail.xRot=nap?.06f:(float)(DarkeyePose.tailAngle(frame)+.048*Math.sin(step)-jump*.08);
        tail.yRot=nap?.13f:(float)(.08*Math.sin(step));
        // 对角迈步，腾跃时向腹侧收足，眼睑与尾根随同一状态帧切换
        for(int i=0;i<4;i++){
            double side=i==0 || i==3?1:-1;
            double down=height-1-1.22*Math.max(0,side*Math.sin(step))-2*jump;
            double dz=run?1.88*side*Math.cos(step):0;
            double bend=Math.acos(Math.min(1,Math.hypot(down,dz)/7))*(i<2?1:-1);
            double tilt=Math.atan2(dz,down);
            hip[i].xRot=(float)(tilt+bend);
            shin[i].xRot=(float)(-2*bend);
            foot[i].xRot=(float)(bend-tilt);
        }
    }
}
