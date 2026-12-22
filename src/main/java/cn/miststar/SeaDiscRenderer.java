package cn.miststar;

import com.mojang.blaze3d.vertex.*;
import java.util.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import static cn.miststar.SiltDiscAnimalGeometry.*;

final class SeaDiscRenderer extends EntityRenderer<SeaDisc> {
    private static final ResourceLocation LINING=ResourceLocation.parse("miststar:textures/entity/sea_disc_lining.png");
    private static final ResourceLocation SKIN=ResourceLocation.parse(TEXTURE);
    private final Map<SeaDisc,Bed> beds=new WeakHashMap<>();
    SeaDiscRenderer(EntityRendererProvider.Context context) { super(context); }
    @Override public ResourceLocation getTextureLocation(SeaDisc disc) { return SKIN; }

    // The delivered membrane is sampled in metre squares. Each plate follows the nearest
    // radial fold. No per-cell entities or block writes are needed.
    private record Plate(int x,int z,int node,int tint) {}
    private static final List<Plate> SURFACE=surface();
    private static List<Plate> surface() {
        List<Plate> tiles=new ArrayList<>();
        for (int z=-7;z<=7;z++) for (int x=-7;x<=7;x++) {
            if (!SeaDisc.covers(x,z)) continue;
            double angle=Math.atan2(z/6.55,x/7.42);
            int j=Math.floorMod((int)Math.round(angle*SECT/(2*Math.PI)),SECT);
            int r=Math.min(RINGS,(int)Math.round(Math.sqrt(x*x/55.+z*z/43.)*RINGS));
            tiles.add(new Plate(x,z,r==0?0:1+(r-1)*SECT+j,222+Math.floorMod(x*13+z*7,29)));
        }
        return List.copyOf(tiles);
    }
    private static final Map<Integer,List<Node>> FRAMES=new HashMap<>();
    private static final class Bed {
        private final float[] bottom=new float[SURFACE.size()];
        final float[] heights=new float[256];
        private final byte[] count=new byte[256];
        void fold(List<Node> sheet) {
            Arrays.fill(heights,0);
            Arrays.fill(count,(byte)0);
            int i=0;
            for (var tile:SURFACE) {
                float h=bottom[i++]+.17f-sheet.get(tile.node).top().y()*.65f;
                int p=(tile.x+7)*16+tile.z+7;
                for(int d=0;d<=16;d+=16) for(int s=0;s<2;s++) {
                    heights[p+d+s]+=h;
                    count[p+d+s]++;
                }
            }
            for(int k=0;k<256;k++) if(count[k]>0) heights[k]/=count[k];
        }
        private int tick=-100;
        private BlockPos origin=BlockPos.ZERO;
        void update(SeaDisc disc) {
            if (!disc.isAddedToLevel() || !disc.onGround() && !disc.isInWater()) return;
            if (origin.equals(disc.blockPosition()) && disc.tickCount-tick<20) return;
            origin=disc.blockPosition();
            tick=disc.tickCount;
            int index=0;
            for (var tile:SURFACE) {
                var p=origin.offset(tile.x,0,tile.z);
                int y=SeaDisc.floor(disc.level(),p,4);
                bottom[index++]=y==Integer.MIN_VALUE?0:Math.min(0,y-origin.getY());
            }
        }
    }
    @Override public void render(SeaDisc disc,float yaw,float partial,PoseStack pose,MultiBufferSource draw,int light) {
        if (disc.isInvisible()) return;
        var bed=beds.computeIfAbsent(disc,k->new Bed());
        bed.update(disc);
        int age=disc.tickCount+disc.getId();
        var sheet=FRAMES.computeIfAbsent(Math.floorMod(age,CYCLE)/3,k->sample(k*3,1).nodes());
        var out=draw.getBuffer(RenderType.entityCutoutNoCull(SKIN));
        int overlay=LivingEntityRenderer.getOverlayCoords(disc,0);
        var m=pose.last();
        int i=0;
        bed.fold(sheet);
        var target=disc.victim()<0?null:disc.level().getEntity(disc.victim());
        var relative=target==null?null:target.getPosition(partial).subtract(disc.getPosition(partial));
        // Depress the back under the pool, even when the quarry is on a slope.
        if (relative!=null) for (int q=0;q<256;q++) {
            double dx=q/16-7.5-relative.x,dz=q%16-7.5-relative.z;
            if (Math.max(Math.abs(dx),Math.abs(dz))<3.2)
                bed.heights[q]=Math.min(bed.heights[q],(float)relative.y+.09f);
        }
        for (var tile:SURFACE) {
            var node=sheet.get(tile.node);
            float y=bed.bottom[i++]+.021f;
            float x=tile.x,z=tile.z;
            int u=3+(tile.x+7)*6,v=2+(tile.z+7)*4;
            int c=tile.tint;
            float low=y+.015f;
            float crest=y+.17f-node.top().y()*.65f;
            // A shared lattice lets the folds travel across plate boundaries.
            for (int k=0;k<4;k++) {
                int dx=k<2?-1:1,dz=k==0 || k==3?-1:1;
                float px=x+dx*.5f,pz=z+dz*.5f;
                float h=bed.heights[(tile.x+7+(dx>0?1:0))*16+tile.z+7+(dz>0?1:0)];
                int tint=Math.clamp((int)(c+18*(h-crest)),176,255);
                out.addVertex(m.pose(),px,h,pz).setColor(tint,tint,tint,255)
                        .setUv((u+(dx>0?6:0))/128f,(v+(dz>0?4:0))/128f)
                        .setOverlay(overlay).setLight(light).setNormal(m,0,1,0);
            }
            // Close only the exposed hem. Adjacent tiles share top vertices.
            for (int k=0;k<4;k++) {
                int ax=k<2?-1:1,az=k==0||k==3?-1:1;
                int bx=k==0||k==3?-1:1,bz=k<2?1:-1;
                if (SeaDisc.covers(x+(ax+bx)*.5,z+(az+bz)*.5)) continue;
                for (int n=0;n<4;n++) {
                    boolean start=n==0||n==3;
                    int dx=start?ax:bx,dz=start?az:bz;
                    float h=bed.heights[(tile.x+7+(dx>0?1:0))*16+tile.z+7+(dz>0?1:0)];
                    out.addVertex(m.pose(),x+dx*.5f,n<2?h:Math.min(h-.12f,low),z+dz*.5f)
                            .setColor(178,193,169,255).setUv((u+(start?0:6))/128f,(n<2?119:123)/128f)
                            .setOverlay(overlay).setLight(light).setNormal(m,(ax+bx)*.5f,0,(az+bz)*.5f);
                }
            }
        }
        if (relative!=null) {
            float reach=Mth.clamp((disc.elapsed()+partial)/14f,.04f,1);
            pose.pushPose();
            pose.translate(relative.x,relative.y,relative.z);
            pose.scale(1,reach,1);
            stomach(pose.last(),draw.getBuffer(RenderType.entityCutoutNoCull(LINING)),
                    age+partial,LightTexture.pack(Math.max(12,LightTexture.block(light)),LightTexture.sky(light)));
            pose.popPose();
        }
        super.render(disc,yaw,partial,pose,draw,light);
    }
    // Concentric stepped folds with a wet inner lining. The inner view and the outside
    // bulge are the same geometry, so observers can see where the victim is.
    private static void stomach(PoseStack.Pose m,VertexConsumer v,float time,int light) {
        int o=OverlayTexture.NO_OVERLAY;
        for (int row=0;row<6;row++) {
            float y=row*.42f;
            float wave=Mth.sin(time*.16f-row*.85f);
            float r=2.32f-.19f*row+.07f*wave;
            int u=4+row*13;
            for (int side:new int[]{-1,1}) {
                float b=side*r;
                box(m,v,-r-.24f,y,b-.24f,r+.24f,y+.45f,b+.24f,u,3+row*9,47,9,235,212,222,light,o);
                box(m,v,b-.24f,y,-r,b+.24f,y+.45f,r,u,3+row*9,47,9,215,202,223,light,o);
                float rib=side*(r-.29f);
                for (int k=-1;k<=1;k++) {
                    float start=k*.78f+.1f*wave;
                    box(m,v,start-.14f,y,rib-.08f,start+.14f,y+.43f,rib+.08f,u,5+row*8,6,8,255,248,225,light,o);
                    box(m,v,rib-.08f,y,start-.14f,rib+.08f,y+.43f,start+.14f,u,5+row*8,6,8,255,248,225,light,o);
                }
            }
        }
        for (int n=-2;n<=2;n++) {
            float y=2.59f+.045f*Mth.cos(time*.23f+n);
            box(m,v,n*.55f-.28f,y-.16f,-1.67f,n*.55f+.28f,y+.06f,1.67f,41+n*9,10,9,58,255,226,194,light,o);
        }
        for (int n=-2;n<=2;n++) {
            float x=n*.52f;
            float z=n==0?.93f:Mth.sin(n*17.3f)*1.02f;
            float drip=2.36f-.33f*(1+Mth.sin(time*.08f+n));
            box(m,v,x-.055f,drip,z-.055f,x+.055f,2.47f,z+.055f,30,101,3,11,238,246,186,light,o);
            float y=drip-2.3f*((time+13*n+260)%32)/32;
            if (y>.23f) box(m,v,x-.052f,y,z-.052f,x+.052f,y+.135f,z+.052f,8,99,3,6,255,255,202,light,o);
        }
        box(m,v,-2.19f,.04f,-2.19f,2.19f,.22f+.045f*Mth.sin(time*.2f),2.19f,5,96,84,31,255,255,215,light,o);
    }

    private static void box(PoseStack.Pose m,VertexConsumer out,float x,float y,float z,float X,float Y,float Z,
                            int u,int v,int w,int h,int r,int g,int b,int light,int overlay) {
        for (int face=0;face<6;face++) {
            int axis=face>>1;
            int sign=(face&1)==0?1:-1;
            int shade=axis==1?sign>0?255:234:axis==0?215:239;
            for (int k=0;k<4;k++) {
                boolean right=k==1||k==2,back=k>=2;
                boolean high=sign>0?right:!right;
                boolean east=axis==0?sign>0:axis==1?back:high;
                boolean up=axis==1?sign>0:axis==0?high:back;
                boolean south=axis==2?sign>0:axis==0?back:high;
                boolean across=axis==0?back:axis==1?east:right;
                boolean down=axis==1?south:!up;
                out.addVertex(m.pose(),east?X:x,up?Y:y,south?Z:z)
                        .setColor(r*shade/255,g*shade/255,b*shade/255,255)
                        .setUv((u+(across?w-.08f:.08f))/ATLAS,(v+(down?h-.08f:.08f))/ATLAS)
                        .setOverlay(overlay).setLight(light)
                        .setNormal(m,axis==0?sign:0,axis==1?sign:0,axis==2?sign:0);
            }
        }
    }
}
