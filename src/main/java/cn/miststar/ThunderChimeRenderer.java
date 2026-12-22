package cn.miststar;

import com.google.gson.Gson;
import com.mojang.blaze3d.vertex.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;

/** 方块烘焙木盘。四块碎木各自转动，系线根部始终留在盘结。 */
final class ThunderChimeRenderer implements BlockEntityRenderer<ThunderChime.Chips> {
    private static final ResourceLocation PALETTE=ResourceLocation.parse("miststar:textures/item/"+ThunderChime.ID+"/palette.png");
    private record Data(float x,float z,float[][] faces) {}
    private record Face(float[] coordinates,Vector3f normal) {}
    private record Piece(float x,float z,Face[] faces) {}
    private static final Piece[] PIECES=load();

    private static Piece[] load() {
        try (var reader=new InputStreamReader(ThunderChimeRenderer.class.getResourceAsStream(
                "/assets/miststar/assembly/"+ThunderChime.ID+".json"),StandardCharsets.UTF_8)) {
            Data[] data=new Gson().fromJson(reader,Data[].class);
            Piece[] result=new Piece[data.length];
            for (int i=0;i<data.length;i++) {
                var raw=data[i];
                var faces=new Face[raw.faces.length];
                for (int j=0;j<faces.length;j++) {
                    float[] v=raw.faces[j];
                    var n=new Vector3f(v[6]-v[0],v[7]-v[1],v[8]-v[2])
                            .cross(v[18]-v[0],v[19]-v[1],v[20]-v[2]).normalize();
                    faces[j]=new Face(v,n);
                }
                result[i]=new Piece(raw.x,raw.z,faces);
            }
            return result;
        } catch (IOException e) {throw new UncheckedIOException(e);}
    }

    @Override public int getViewDistance() {return 32;}
    @Override public void render(ThunderChime.Chips be,float partial,PoseStack stack,
                                 MultiBufferSource buffers,int light,int overlay) {
        var level=be.getLevel();
        if (level==null) return;
        long now=level.getGameTime();
        if (!be.getBlockState().getValue(ThunderChime.RINGING)) be.visibleStart=-1;
        else if (be.visibleStart<0) be.visibleStart=now;
        float t=be.visibleStart<0?12:Math.min(12,now-be.visibleStart+partial);
        float impact=t<4?t*.25f:t<7?(7-t)/3f:t<9?(t-7)*.5f:(12-t)/3f;
        // 碰响时先回正，随后敲近。二次回摆较轻。
        float align=Math.min(1,impact*2),beat=Math.max(0,impact*2-1)*(t>7?.76f:1);
        long seed=be.getBlockPos().asLong();
        var out=buffers.getBuffer(RenderType.entityCutout(PALETTE));
        var pose=stack.last();
        for (int i=0;i<PIECES.length;i++) {
            Piece piece=PIECES[i];
            int period=266+i*49;
            float phase=(float)((Math.floorMod(now+seed-(long)t,period)+partial-t%1)*Math.PI*2/period);
            if (phase>Math.PI) phase-=2*(float)Math.PI;
            phase+=t*2*(float)Math.PI/period;
            float angle=(i%2==0?phase:-phase)*(1-align);
            float c=(float)Math.cos(angle),s=(float)Math.sin(angle);
            float dx=(i==0?.75f:i==1?-.75f:i==2?.55f:-.43f)*beat;
            for (var f:piece.faces) {
                var n=f.normal;
                float[] v=f.coordinates;
                boolean tether=v[5]>=0;
                float nx=tether?n.x:n.x*c+n.z*s,nz=tether?n.z:n.z*c-n.x*s;
                for (int j=0;j<24;j+=6) {
                    float x=v[j]-piece.x,z=v[j+2]-piece.z,k=v[j+5];
                    float X=tether?v[j]+k*dx:piece.x+c*x+s*z+dx;
                    float Z=tether?v[j+2]:piece.z+c*z-s*x;
                    out.addVertex(pose,X/16,v[j+1]/16,Z/16).setColor(255,255,255,255)
                            .setUv(v[j+3],v[j+4]).setOverlay(overlay).setLight(light).setNormal(pose,nx,n.y,nz);
                }
            }
        }
    }
}
