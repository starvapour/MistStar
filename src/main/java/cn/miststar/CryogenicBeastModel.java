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
        var batch=new EntityFaces(stack.last(),out,light,overlay,-1);
        for(Box box:pose(ticks)) for(Face f:box.part().faces()){
            batch.normal(f.nx(),f.ny(),f.nz());
            vertex(batch,box,f,f.a(),0,0);
            vertex(batch,box,f,f.b(),0,1);
            vertex(batch,box,f,f.c(),1,1);
            vertex(batch,box,f,f.d(),1,0);
        }
    }
    private static void vertex(EntityFaces batch,Box box,Face f,int k,int u,int v){
        batch.vertex(box.x(k),box.y(k),box.z(k),(f.u()+u*f.w())/(float)WIDTH,(f.v()+v*f.h())/(float)HEIGHT);
    }
}
