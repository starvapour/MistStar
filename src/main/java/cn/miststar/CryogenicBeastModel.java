package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.resources.ResourceLocation;
import static cn.miststar.CryogenicBeastGeometry.*;

/** Client-only draw helper. Supply RenderType.entityCutout(TEXTURE), no model Y flip. */
public final class CryogenicBeastModel {
    public static final ResourceLocation TEXTURE=ResourceLocation.fromNamespaceAndPath(
            "miststar","textures/entity/cryogenic_beast.png");
    private CryogenicBeastModel(){}
    public static void draw(PoseStack stack, VertexConsumer out, double ticks, int light, int overlay){
        PoseStack.Pose pose=stack.last();
        for(Box box:pose(ticks)) for(Face f:box.part().faces()){
            vertex(out,pose,box,f,f.a(),0,0,light,overlay);
            vertex(out,pose,box,f,f.b(),0,1,light,overlay);
            vertex(out,pose,box,f,f.c(),1,1,light,overlay);
            vertex(out,pose,box,f,f.d(),1,0,light,overlay);
        }
    }
    private static void vertex(VertexConsumer out,PoseStack.Pose pose,Box box,Face f,
                               int k,int u,int v,int light,int overlay){
        out.addVertex(pose,box.x(k),box.y(k),box.z(k)).setColor(-1)
           .setUv((f.u()+u*f.w())/(float)WIDTH,(f.v()+v*f.h())/(float)HEIGHT)
           .setOverlay(overlay).setLight(light).setNormal(pose,f.nx(),f.ny(),f.nz());
    }
}
