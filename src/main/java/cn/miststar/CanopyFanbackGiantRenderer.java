package cn.miststar;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import static cn.miststar.CanopyFanbackGiantMesh.*;

final class CanopyFanbackGiantRenderer extends EntityRenderer<CanopyFanbackGiant> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/canopy_fanback_giant.png");
    private static final int[][] FACE={{6,4,5,7,0,0,1},{3,1,0,2,0,0,-1},{7,5,1,3,1,0,0},
            {2,0,4,6,-1,0,0},{2,6,7,3,0,1,0},{4,0,1,5,0,-1,0}};
    CanopyFanbackGiantRenderer(EntityRendererProvider.Context context){super(context);shadowRadius=0;}
    @Override public ResourceLocation getTextureLocation(CanopyFanbackGiant mob){return SKIN;}
    private static void cube(Box b,PoseStack.Pose f,VertexConsumer out,int overlay,int light){
        for(int[] face:FACE){
            float u=b.tile()%4*.25f,v=b.tile()/4*.25f;
            float du=Math.min(.245f,(face[4]==0?b.w():b.d())/38f),dv=Math.min(.245f,(face[5]==0?b.h():b.d())/38f);
            for(int j=0;j<4;j++){
                int n=face[j];
                float x=b.x()+((n&1)!=0?b.w():0),y=b.y()+((n&2)!=0?b.h():0),z=b.z()+((n&4)!=0?b.d():0);
                out.addVertex(f,x,y,z).setColor(-1).setUv(u+(j>=2?du:0),v+(j==1||j==2?dv:0))
                        .setOverlay(overlay).setLight(light).setNormal(f,face[4],face[5],face[6]);
            }
        }
    }
    @Override public void render(CanopyFanbackGiant e,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light){
        if(e.isInvisible())return;
        boolean world=e.isAddedToLevel();
        var camera=Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        float age=e.animAge(partial),flight=e.fold(partial),feed=e.bite(partial),walk=e.step(partial);
        if(world)e.syncView(age,flight,feed,walk);
        int overlay=LivingEntityRenderer.getOverlayCoords(e,0);
        var out=buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN));
        pose.pushPose();
        if(!world && e.focus==1)pose.translate(0,0,-HEAD_Z+1f);
        for(int i=0;i<SEGMENTS.size();i++){
            var segment=SEGMENTS.get(i);
            if(!world && e.focus==1 && i>3)break;
            if(!world && e.focus==2 && Math.abs(segment.z())>9f)continue;
            double d2=world?camera.distanceToSqr(e.getX(),e.getY()+2.4,e.getZ()+segment.z()):0;
            boolean low=world?d2>56*56:e.focus==0;
            int lit=light;
            if(world){
                var p=BlockPos.containing(e.getX(),e.getY()+3,e.getZ()+segment.z());
                if(!e.level().hasChunkAt(p))continue;
                lit=LevelRenderer.getLightColor(e.level(),p);
            }
            pose.pushPose();
            pose.translate(0,0,segment.z());
            for(var g:(low?segment.far():segment.full())){
                pose.pushPose();
                float a=angle(i,g,age,flight,feed,walk);
                if(g.kind()==4){
                    pose.translate(0,4.15*S,0);
                    pose.mulPose(Axis.XP.rotation(-.075f*feed));
                    pose.translate(0,-4.15*S,0);
                }
                if(g.kind()==2)pose.translate(-g.side()*flight*.94f*S,(Math.abs(a)*1.24f+flight*.33f)*S,0);
                if(g.kind()!=0){
                    pose.translate(g.px(),g.py(),g.pz());
                    pose.mulPose((g.kind()==1?Axis.ZP:Axis.XP).rotation(a));
                    if(g.kind()==2)pose.scale(1,1-.63f*flight,1);
                    pose.translate(-g.px(),-g.py(),-g.pz());
                }
                for(var b:g.blocks())cube(b,pose.last(),out,overlay,lit);
                pose.popPose();
            }
            pose.popPose();
        }
        pose.popPose();
        super.render(e,yaw,partial,pose,buffers,light);
    }
}
