package cn.miststar;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.Vec3;

final class TrileafRenderer extends EntityRenderer<Trileaf> {
    private static final ResourceLocation RUDDERS=ResourceLocation.parse("miststar:textures/entity/floating_trileaf_rudders.png");
    private static final int[][] FACES={
            {2,3,1,0,0,0,-1},{7,6,4,5,0,0,1},{6,2,0,4,-1,0,0},
            {3,7,5,1,1,0,0},{2,6,7,3,0,1,0},{4,0,1,5,0,-1,0}};
    private final BlockRenderDispatcher blocks;
    TrileafRenderer(EntityRendererProvider.Context context) {
        super(context);
        blocks=context.getBlockRenderDispatcher();
        shadowRadius=.18f;
    }
    @Override public ResourceLocation getTextureLocation(Trileaf mob) { return InventoryMenu.BLOCK_ATLAS; }
    @Override public void render(Trileaf mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        float t=mob.tickCount+partial;
        float roll=(mob.mode()==Trileaf.SNARED?1:4)*Mth.sin(t*.055f);
        float turn=Mth.clamp(Mth.wrapDegrees(mob.getYRot()-mob.yRotO)*.5f,-15,15);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        pose.scale(mob.getScale(),mob.getScale(),mob.getScale());
        pose.translate(0,.52,0);
        pose.mulPose(Axis.ZP.rotationDegrees(roll));
        pose.pushPose();
        pose.translate(-.5,-.52,-.5);
        blocks.renderSingleBlock(Shore.block(Trileaf.ID).defaultBlockState(),pose,buffers,light,overlay);
        pose.popPose();
        pose.scale(1f/16,1f/16,1f/16);
        var out=buffers.getBuffer(RenderType.entityCutoutNoCull(RUDDERS));
        for (int i=0;i<2;i++) {
            pose.pushPose();
            float swing=(mob.mode()==Trileaf.RISING?8:mob.mode()==Trileaf.SNARED?1:4)*Mth.sin(t*.18f+i*2.14f);
            pose.mulPose(Axis.YP.rotationDegrees(-69+90*i+turn+swing));
            pose.mulPose(Axis.ZP.rotationDegrees((i==0?1:-1)*((mob.mode()==Trileaf.RISING?10:18)+swing*.55f)));
            for (var b:TrileafRudders.BOXES) if (b[0]==i) {
                for (var f:FACES) for (int n=0;n<4;n++) {
                    int k=f[n];
                    boolean edge=f[6]==0;
                    float u=b[7]+(edge?8:0)+(n==1 || n==2?(edge?1:b[9]):0);
                    float v=b[8]+(n>1?(f[5]!=0?1:b[10]):0);
                    out.addVertex(pose.last(),b[1+(k&1)*3],b[2+((k>>1)&1)*3],b[3+((k>>2)&1)*3])
                            .setColor(-1).setUv(u/16,v/16).setOverlay(overlay).setLight(light).setNormal(pose.last(),f[4],f[5],f[6]);
                }
            }
            pose.popPose();
        }
        pose.popPose();
        if (mob.anchored()) {
            var root=new Vec3(0,.28*mob.getScale(),0);
            var end=mob.knot().subtract(mob.getPosition(partial));
            if (end.distanceToSqr(root)<121) rope(pose,buffers,light,root,end);
        }
        super.render(mob,yaw,partial,pose,buffers,light);
    }

    // 两条交叉的窄带，共用原版拴绳渲染管线。这里仅绘树干绳，玩家及栅栏绳交给父类。
    private static void rope(PoseStack pose,MultiBufferSource buffers,int light,Vec3 root,Vec3 end) {
        var along=end.subtract(root);
        if (along.lengthSqr()<1e-6) return;
        var side=along.cross(Math.abs(along.normalize().y)>.92?new Vec3(1,0,0):new Vec3(0,1,0)).normalize();
        var out=buffers.getBuffer(RenderType.leash());
        double sag=Math.min(.35,along.length()*.08);
        for (int j=0;j<2;j++) {
            var half=(j==0?side:along.cross(side).normalize()).scale(.014);
            for (int i=0;i<=24;i++) {
                double f=(j==0?i:24-i)/24.;
                var at=root.lerp(end,f).add(0,-4*sag*f*(1-f),0);
                int shade=(i&1)*20;
                for (int sign=-1;sign<=1;sign+=2) {
                    var v=at.add(half.scale(sign));
                    out.addVertex(pose.last(),(float)v.x,(float)v.y,(float)v.z)
                            .setColor(128+shade,99+shade,68+shade,255).setLight(light);
                }
            }
        }
    }
}
