package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor.ARGB32;
import net.minecraft.world.inventory.InventoryMenu;

import static cn.miststar.Conduits.*;

// 每次实际交付显示一枚顺着导线前进的脉冲。尖头、亮环和收细的尾线组成同一段封闭轮廓
final class ConduitPulse {
    private static final ResourceLocation WHITE=ResourceLocation.withDefaultNamespace("block/snow");
    private static final float[] DISTANCE={0,.17f,.22f,.34f,.64f,.92f};
    private static final float[] WIDTH={2,5,5,3.25f,2.8f,2};
    private static final int[] TINT={0xffefffd5,0xffa8ff71,0xff32fa74,0xff00ea70,0xff17b866,0xff237844};
    private static final float LENGTH=DISTANCE[DISTANCE.length-1];
    private final ArrayList<Wave> waves=new ArrayList<>();

    private record Wave(Direction in,Direction out,double start,float step) {
        float position(double now) { return (float)((now-start)/step); }
        boolean connected(ConduitEntity pipe) {
            var state=pipe.getBlockState();
            return state.getValue(LINKS[in.getOpposite().ordinal()]) && state.getValue(LINKS[out.ordinal()]);
        }
    }

    void receive(Direction in,Direction out,long now,int index,float step) {
        double arrival=now+index*(double)step;
        for (int i=waves.size()-1;i>=0;i--) {
            var pulse=waves.get(i);
            if (pulse.position(now)>=1+LENGTH) waves.remove(i);
            else if (pulse.in==in && pulse.out==out && Math.abs(pulse.start-arrival)<1) return;
        }
        // 同一段可处于多条路径的交汇处，限制排队的显示样本数
        if (waves.size()<12) waves.add(new Wave(in,out,arrival,step));
    }

    boolean active(ConduitEntity pipe,double now) {
        for (var wave:waves) {
            float position=wave.position(now);
            if (position>=0 && position<1+LENGTH && wave.connected(pipe)) return true;
        }
        return false;
    }

    boolean render(ConduitEntity pipe,float partial,PoseStack.Pose pose,MultiBufferSource buffers,int overlay) {
        double now=pipe.getLevel().getGameTime()+(double)partial;
        Mesh mesh=null;
        for (int i=waves.size()-1;i>=0;i--) {
            var wave=waves.get(i);
            float position=wave.position(now);
            if (position<0) continue;
            if (position>=1+LENGTH || !wave.connected(pipe)) {
                waves.remove(i);
                continue;
            }
            if (mesh==null) {
                var sprite=Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(WHITE);
                mesh=new Mesh(pose,buffers.getBuffer(Sheets.solidBlockSheet()),sprite.getU(.5f),sprite.getV(.5f),overlay);
            }
            if (wave.in==wave.out) mesh.draw(wave.in,wave.in,position,0,1);
            else {
                mesh.draw(wave.in,wave.out,position,0,.5f);
                mesh.draw(wave.out,wave.in,position,.5f,1);
            }
        }
        return !waves.isEmpty();
    }

    private record Mesh(PoseStack.Pose pose,VertexConsumer out,float u,float v,int overlay) {
        void draw(Direction run,Direction other,float head,float start,float end) {
            for (int i=0;i<DISTANCE.length-1;i++) {
                float a=head-DISTANCE[i+1],b=head-DISTANCE[i];
                float lo=Math.max(start,a),hi=Math.min(end,b);
                if (lo>=hi) continue;
                float left=Math.clamp((lo-a)/(b-a),0,1),right=Math.clamp((hi-a)/(b-a),0,1);
                float r1=WIDTH[i+1]+left*(WIDTH[i]-WIDTH[i+1]),r2=WIDTH[i+1]+right*(WIDTH[i]-WIDTH[i+1]);
                int c1=ARGB32.lerp(left,TINT[i+1],TINT[i]),c2=ARGB32.lerp(right,TINT[i+1],TINT[i]);
                for (var normal:SIDES) if (normal.getAxis()!=run.getAxis()) {
                    point(run,other,normal,lo,r1,-1,c1);
                    point(run,other,normal,hi,r2,-1,c2);
                    point(run,other,normal,hi,r2,1,c2);
                    point(run,other,normal,lo,r1,1,c1);
                }
            }
        }

        private void point(Direction d,Direction next,Direction n,float t,float r,int edge,int color) {
            int ax=d.getStepX(),ay=d.getStepY(),az=d.getStepZ();
            int nx=n.getStepX(),ny=n.getStepY(),nz=n.getStepZ();
            int x=nx+edge*(ny*az-nz*ay);
            int y=ny+edge*(nz*ax-nx*az);
            int z=nz+edge*(nx*ay-ny*ax);
            // 在转角处按斜截面拼接，进出两半共用四个顶点，离开中心后恢复垂直截面
            int skew=x*next.getStepX()+y*next.getStepY()+z*next.getStepZ();
            float length=(t-.5f)*32-skew*r*(1-Math.abs(2*t-1));
            out.addVertex(pose,.5f+(x*r+ax*length)/32,.5f+(y*r+ay*length)/32,.5f+(z*r+az*length)/32)
                    .setColor(color).setUv(u,v).setOverlay(overlay).setLight(LightTexture.FULL_BRIGHT).setNormal(pose,nx,ny,nz);
        }
    }
}
