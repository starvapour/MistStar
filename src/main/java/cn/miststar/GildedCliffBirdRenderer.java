package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import static cn.miststar.GildedCliffBirdGeometry.*;

final class GildedCliffBirdRenderer extends EntityRenderer<GildedCliffBird> {
    private static final boolean BLOCKS=!Boolean.getBoolean("miststar.gildedOriginal");
    private static final ResourceLocation SKIN=ResourceLocation.parse(BLOCKS?GildedBlockPlumage.SKIN:GildedCliffBirdMesh.TEXTURE);
    private static Frame cached(float spread,float stroke){
        Frame original=frame(spread,stroke);
        return BLOCKS?GildedBlockPlumage.fit(original):original;
    }
    private static final Frame[] WINGS=new Frame[15],BACK=new Frame[12];
    static {
        for(int k=0;k<=5;k++)WINGS[k]=cached(k/5f,0);
        for(int k=6;k<WINGS.length;k++)WINGS[k]=cached(1,(k-10)*.25f);
        for(int k=0;k<BACK.length;k++)BACK[k]=stabilizers(k/12.);
    }
    GildedCliffBirdRenderer(EntityRendererProvider.Context ctx){super(ctx);shadowRadius=.35f;}
    @Override public ResourceLocation getTextureLocation(GildedCliffBird bird){return SKIN;}
    @Override public void render(GildedCliffBird bird,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light){
        if(bird.isInvisible())return;
        int spread=Math.round(bird.spread(partial)*5);
        float age=bird.tickCount+partial+bird.getId()%32;
        int wing=spread<5?spread:10+(int)Math.round(4*Math.sin(age*.42));
        int overlay=LivingEntityRenderer.getOverlayCoords(bird,0);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        var out=buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN));
        GildedCliffBirdMesh.render(pose.last(),out,light,overlay,WINGS[wing]);
        if(spread>=4 && (!bird.isAddedToLevel() || bird.open()))GildedCliffBirdMesh.render(pose.last(),out,light,overlay,BACK[Math.floorMod((int)(age*2),12)]);
        pose.popPose();
        super.render(bird,yaw,partial,pose,buffers,light);
    }
}
