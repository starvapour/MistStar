package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import java.util.ArrayList;
import org.joml.Vector3f;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;


final class RoostRenderer extends MobRenderer<Roost, RoostRenderer.Island> {
    private static final ResourceLocation SKIN =
            ResourceLocation.fromNamespaceAndPath("miststar","textures/entity/roost.png");
    private final net.minecraft.world.item.ItemStack shell=new net.minecraft.world.item.ItemStack(Wildlife.get(BloomSeed.SHELL));
    RoostRenderer(EntityRendererProvider.Context ctx) { super(ctx,new Island(),0); }
    @Override public ResourceLocation getTextureLocation(Roost animal) { return SKIN; }

    @Override public net.minecraft.world.phys.Vec3 getRenderOffset(Roost animal,float partial) {
        return super.getRenderOffset(animal,partial).add(0,RoostGeometry.bob(animal,partial),0);
    }

    @Override public void render(Roost animal,float yaw,float partial,PoseStack pose,net.minecraft.client.renderer.MultiBufferSource buffers,int light) {
        super.render(animal,yaw,partial,pose,buffers,light);
        if (animal.isInvisible()) return;
        var renderer=net.minecraft.client.Minecraft.getInstance().getBlockRenderer();
        pose.pushPose();
        pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(-yaw));
        GreyRingCraneRenderer.nest(animal,partial,pose,buffers,light,getOverlayCoords(animal,0));
        for (int i=0;i<Roost.BLOOMS.size();i++) {
            if (animal.rooted(i)) {
                var point=Roost.BLOOMS.get(i);
                pose.pushPose();
                pose.translate(point.x,Roost.HEIGHT+.050625,point.z);
                pose.scale(.54f,.54f,.54f);
                net.minecraft.client.Minecraft.getInstance().getItemRenderer().renderStatic(shell,
                        net.minecraft.world.item.ItemDisplayContext.NONE,light,getOverlayCoords(animal,0),pose,buffers,animal.level(),0);
                pose.popPose();
                continue;
            }
            if (!animal.blooms(i)) continue;
            var center=Roost.BLOOMS.get(i);
            pose.pushPose();
            pose.translate(center.x-.5,Roost.HEIGHT,center.z-.5);
            renderer.renderSingleBlock(Shore.block("cloud_bloom_flower").defaultBlockState().setValue(Shore.Bloom.TONE,animal.bloomTone(i)),pose,buffers,light,getOverlayCoords(animal,0));
            pose.popPose();
        }
        pose.popPose();
    }

    static final class Island extends EntityModel<Roost> {
        private final RoostGeometry.Frame frame=new RoostGeometry.Frame();
        private static final Quad[][] PARTS=bake();
        private boolean supplying;

        @Override public void setupAnim(Roost animal,float stride,float amount,float age,float yaw,float pitch) {
            frame.update(animal,age-animal.tickCount);
            supplying=animal.supplying();
        }

        // 上半图集连续铺满整座岛背，下半按材质分成十六张 256×128 局部采样区
        private record Quad(float x,float y,float z,float dx,float dy,float dz,float ex,float ey,float ez,
                            float u,float v,float u1,float v1,int nx,int ny,int nz) {
            void draw(PoseStack.Pose matrix,VertexConsumer out,int light,int overlay,int color,Vector3f normal) {
                matrix.normal().transform(nx,ny,nz,normal).normalize();
                vertex(matrix,out,x,y,z,u,v,normal,light,overlay,color);
                vertex(matrix,out,x+dx,y+dy,z+dz,u1,v,normal,light,overlay,color);
                vertex(matrix,out,x+dx+ex,y+dy+ey,z+dz+ez,u1,v1,normal,light,overlay,color);
                vertex(matrix,out,x+ex,y+ey,z+ez,u,v1,normal,light,overlay,color);
            }
            static void vertex(PoseStack.Pose s,VertexConsumer out,float x,float y,float z,float u,float v,
                               Vector3f n,int light,int overlay,int color) {
                out.addVertex(s.pose(),x,y,z).setColor(color).setUv(u,v).setOverlay(overlay).setLight(light)
                        .setNormal(n.x,n.y,n.z);
            }
        }

        private static Quad[][] bake() {
            var all=new Quad[RoostGeometry.SECTIONS.size()][];
            for (int i=0;i<all.length;i++) {
                var part=RoostGeometry.SECTIONS.get(i);
                var faces=new ArrayList<Quad>();
                int index=0;
                for (var b:part.boxes()) {
                    int seed=(part.id().hashCode()+index++)*1140671485;
                    for (int axis=0;axis<3;axis++) {
                        face(faces,part,b,axis,-1,seed);
                        face(faces,part,b,axis,1,~seed);
                    }
                }
                all[i]=faces.toArray(Quad[]::new);
            }
            return all;
        }

        // 只在烘焙时检查整张被相邻方体遮住的面，运行时直接遍历可见面
        private static void face(ArrayList<Quad> faces,RoostGeometry.Section part,RoostGeometry.Box b,int axis,int sign,int seed) {
            float[] start={b.x(),b.y(),b.z()}, size={b.w(),b.h(),b.d()};
            int s=(axis+1)%3,t=(axis+2)%3;
            if (axis==0 || axis==1 && b.w()>=b.d()) { int swap=s;s=t;t=swap; }
            float plane=start[axis]+(sign>0?size[axis]:0);
            for (var other:part.boxes()) {
                if (other==b) continue;
                if (other.min(s)>start[s] || other.max(s)<start[s]+size[s] ||
                        other.min(t)>start[t] || other.max(t)<start[t]+size[t]) continue;
                if (sign<0?other.min(axis)<plane && other.max(axis)>=plane:other.min(axis)<=plane && other.max(axis)>plane) return;
            }
            // 横向一个模型单位是 12 个纹素，竖向是 8 个，换算后各方向均为每格 16 像素
            int w=Math.round(size[s]*12),h=Math.round(size[t]*(t==1?8:12));
            int u=b.tile()%4*256+Math.floorMod(seed,257-w);
            int v=1024+b.tile()/4*128+Math.floorMod(seed>>>9,129-h);
            if (b.tile()==0 && axis==1 && sign<0) {
                s=0;t=2;
                w=Math.round(size[0]*12);
                h=Math.round(size[2]*12);
                u=512+Math.round(start[0]*12);
                v=512+Math.round(start[2]*12);
            }
            int orient=(s+1)%3==t?1:-1;
            float[] across=new float[3], down=new float[3];
            start[axis]=plane;
            if (orient!=sign) start[s]+=size[s];
            across[s]=orient*sign*size[s];
            down[t]=size[t];
            faces.add(new Quad(start[0],start[1],start[2],across[0],across[1],across[2],down[0],down[1],down[2],
                    u/1024f,v/1536f,(u+w)/1024f,(v+h)/1536f,axis==0?sign:0,axis==1?sign:0,axis==2?sign:0));
        }

        @Override public void renderToBuffer(PoseStack pose,VertexConsumer buffer,int light,int overlay,int color) {
            pose.pushPose();
            pose.translate(0,1.5-Roost.HEIGHT,0);
            pose.scale(Roost.UNIT,Roost.RISE,Roost.UNIT);
            var normal=new Vector3f();
            for (int i=0;i<PARTS.length;i++) {
                if (!supplying && RoostGeometry.SECTIONS.get(i).id().equals("tube")) continue;
                pose.pushPose();
                pose.mulPose(frame.pose[i]);
                for (var face:PARTS[i]) face.draw(pose.last(),buffer,light,overlay,color,normal);
                pose.popPose();
            }
            pose.popPose();
        }
    }
}
