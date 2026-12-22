package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.List;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

final class OceanStockRenderer extends MobRenderer<OceanStock, OceanStockRenderer.Body> {
    private final ResourceLocation skin;

    OceanStockRenderer(EntityRendererProvider.Context ctx,boolean lizard) {
        super(ctx,new Body(lizard),lizard?.35f:.50f);
        skin=ResourceLocation.fromNamespaceAndPath("miststar","textures/entity/"+(lizard?"island_lizard":"flute_beast")+".png");
    }

    @Override public ResourceLocation getTextureLocation(OceanStock mob) { return skin; }

    static final class Body extends EntityModel<OceanStock> {
        // 顶点编号依次用 4、2、1 标记 X、Y、Z 的高端点
        private static final int[][] QUADS={{7,6,4,5},{2,3,1,0},{2,6,7,3},{1,5,4,0},{3,7,5,1},{6,2,0,4}};
        private static final int[][] NORMALS={{1,0,0},{-1,0,0},{0,-1,0},{0,1,0},{0,0,1},{0,0,-1}};
        private final boolean lizard;
        private final float[] uv;
        private List<IslandLizardGeometry.Box> scales;
        private List<FluteBeastGeometry.Box> fleece;

        Body(boolean lizard) {
            this.lizard=lizard;
            // 两张图集的排布不同但动作不改变各面的纹理位置
            int index=0;
            if (lizard) {
                scales=IslandLizardGeometry.pose(0,0,0);
                uv=new float[scales.size()*48];
                for (var box:scales) for (var face:IslandLizardGeometry.faces(box)) {
                    double width=Math.abs(face[3]+face[4]+face[5]);
                    double height=Math.abs(face[6]+face[7]+face[8]);
                    index=map(index,face[9],face[10],width,height,IslandLizardGeometry.ATLAS);
                }
            } else {
                fleece=FluteBeastGeometry.pose(0,0,0);
                uv=new float[fleece.size()*48];
                for (var face:FluteBeastGeometry.faces(fleece))
                    index=map(index,face.u(),face.v(),face.width(),face.height(),FluteBeastGeometry.SIZE);
            }
        }

        private int map(int index,double u,double v,double w,double h,int size) {
            for (int corner=0;corner<4;corner++) {
                uv[index++]=(float)((u+(corner==1 || corner==2?w-.005:.005))/size);
                uv[index++]=(float)((v+(corner>=2?h-.005:.005))/size);
            }
            return index;
        }

        @Override public void setupAnim(OceanStock mob,float swing,float amount,float age,float yaw,float pitch) {
            boolean preview=!mob.isAddedToLevel();
            double phase=preview?age/24.0:swing/(Math.PI*2);
            double strength=preview?.55:Math.min(1,amount*2);
            if (lizard) scales=IslandLizardGeometry.pose(phase,strength,age);
            else fleece=FluteBeastGeometry.pose(phase,strength,age);
        }

        @Override public void renderToBuffer(PoseStack pose,VertexConsumer out,int light,int overlay,int color) {
            var matrix=pose.last();
            int index=0;
            if (lizard) {
                for (var b:scales) index=box(matrix,out,light,overlay,color,index,b.x(),b.y(),b.z(),b.w(),b.h(),b.d());
            } else {
                for (var b:fleece) index=box(matrix,out,light,overlay,color,index,b.x(),b.y()+b.rise(),b.z(),b.w(),b.h()-b.rise(),b.d());
            }
        }

        private int box(PoseStack.Pose matrix,VertexConsumer out,int light,int overlay,int color,int index,
                        double x,double y,double z,double w,double h,double d) {
            // 将向上的局部 Y 轴换算到原版足底高度
            for (int side=0;side<6;side++) {
                int[] normal=NORMALS[side];
                for (int corner:QUADS[side]) {
                    float px=(float)(x+((corner&4)==0?0:w))/16;
                    float py=(float)(24-y-((corner&2)==0?0:h))/16;
                    float pz=(float)(z+((corner&1)==0?0:d))/16;
                    out.addVertex(matrix,px,py,pz).setColor(color).setUv(uv[index],uv[index+1])
                            .setOverlay(overlay).setLight(light).setNormal(matrix,normal[0],normal[1],normal[2]);
                    index+=2;
                }
            }
            return index;
        }
    }
}
