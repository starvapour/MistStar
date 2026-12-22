package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class ColdflameMistbirdRenderer extends EntityRenderer<ColdflameMistbird> {
    private static final ResourceLocation BODY=ResourceLocation.parse(ColdflameMistbirdGeometry.TEXTURE);
    private static final ResourceLocation VEIL=ResourceLocation.parse(ColdflameMistbirdGeometry.HAZE);
    private static final ResourceLocation GLOW=ResourceLocation.parse(ColdflameMistbirdGeometry.LOCAL_GLOW);
    private final ColdflameMistbirdGeometry.State[][] poses=new ColdflameMistbirdGeometry.State[3][54];
    ColdflameMistbirdRenderer(EntityRendererProvider.Context context){super(context);shadowRadius=.12f;}
    @Override public ResourceLocation getTextureLocation(ColdflameMistbird bird){return BODY;}
    @Override public void render(ColdflameMistbird bird,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light){
        if(bird.isInvisible())return;
        int mode=bird.mode();
        int phase=bird.isAddedToLevel()?Math.floorMod(bird.tickCount*(mode==2?5:mode==1?3:2)+(bird.getId()&63),54):mode==0?11:mode==1?4:29;
        int level=mode==0?1:mode==1?2:0;
        var frame=poses[level][phase];
        if(frame==null)poses[level][phase]=frame=ColdflameMistbirdGeometry.sample(phase,level==0?.45f:level==1?.72f:1f);
        pose.pushPose();
        pose.scale(bird.getScale(),bird.getScale(),bird.getScale());
        pose.translate(0,.196,0);
        pose.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partial,bird.yBodyRotO,bird.yBodyRot)));
        pose.mulPose(Axis.XP.rotationDegrees(180));
        ColdflameMistbirdParts.draw(pose,buffers,frame,light,LivingEntityRenderer.getOverlayCoords(bird,0),BODY,VEIL,GLOW);
        pose.popPose();
        super.render(bird,yaw,partial,pose,buffers,light);
    }
}
