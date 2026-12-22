package cn.miststar;

import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;
import static cn.miststar.SaltGrinderBugGeometry.*;

/** Blocky articulation with the source shell, tail, leg and claw material patches. */
final class SaltGrinderBugParts {
    private static CubeListBuilder patch(int k) {
        var uv=tile(k);
        return CubeListBuilder.create().texOffs(uv.u(),uv.v());
    }

    static ModelPart bake() {
        var mesh=new MeshDefinition();
        var root=mesh.getRoot();
        root.addOrReplaceChild("thorax",patch(0).addBox(-2,-1.8f,-5,4,3,3)
                .texOffs(6,10).addBox(-2.5f,-1.6f,-2,5,3,2)
                .texOffs(4,8).addBox(-2,-1.25f,0,4,3,3),PartPose.ZERO);
        root.addOrReplaceChild("abdomen",patch(1).addBox(-2,-1,3,4,3,3)
                .texOffs(22,10).addBox(-1.5f,-.7f,6,3,2,3),PartPose.ZERO);
        root.addOrReplaceChild("tail",patch(1).addBox(-1,-.8f,0,2,2,3)
                .texOffs(24,9).addBox(-.8f,-3.5f,2,2,3,2)
                .texOffs(21,6).addBox(-.3f,-5,1,1,2,2)
                .texOffs(26,8).addBox(-.3f,-5.7f,-.2f,1,1,2),PartPose.offset(0,.05f,8));
        for (int side:new int[]{-1,1}) {
            root.addOrReplaceChild("eye"+side,patch(5).addBox(-.5f,-.5f,-.5f,1,1,1),PartPose.offset(side*1.15f,-1.3f,-5));
            for (int k=0;k<4;k++) {
                var leg=root.addOrReplaceChild("leg"+side+"_"+k,patch(6).addBox(side<0?-2.5f:0,0,-.5f,2.5f,1,1),
                        PartPose.offset(side*1.6f,.2f,-2.5f+1.48f*k));
                leg.addOrReplaceChild("foot",patch(6).addBox(-.5f,-.1f,-.5f,1,3,1),
                        PartPose.offsetAndRotation(2.25f*side,.1f,0,0,0,-.25f*side));
            }
            var arm=root.addOrReplaceChild("arm"+side,patch(2).addBox(-.8f,-.85f,-3,1.6f,2,4),
                    PartPose.offsetAndRotation(1.4f*side,.4f,-2,0,-side*.78f,0));
            var wrist=arm.addOrReplaceChild("wrist",patch(2).addBox(-.55f,-.6f,-4,1.5f,1.5f,4),
                    PartPose.offsetAndRotation(0,0,-2.8f,0,.41f*side,0));
            var palm=wrist.addOrReplaceChild("palm",patch(3).addBox(-1.5f,-1.3f,-3,3,2.6f,4),
                    PartPose.offsetAndRotation(0,.1f,-3.6f,0,.37f*side,0));
            for (int dir:new int[]{-1,1})
                palm.addOrReplaceChild("tip"+dir,patch(4).addBox(-.5f,-.6f,-3.5f,1,1.5f,4)
                        .texOffs(75,11).addBox(-dir*.54f-.4f,-.5f,-4.4f,.8f,1,1.4f),PartPose.offset(dir,0,-2.7f));
        }
        return LayerDefinition.create(mesh,ATLAS,ATLAS).bakeRoot();
    }

    private final ModelPart body=bake();
    private final ModelPart[] legs=new ModelPart[8],tips=new ModelPart[4],arms=new ModelPart[2];
    SaltGrinderBugParts() {
        for (int i=0;i<2;i++) {
            int side=i*2-1;
            arms[i]=body.getChild("arm"+side);
            var palm=arms[i].getChild("wrist").getChild("palm");
            for (int k=0;k<2;k++) tips[2*i+k]=palm.getChild("tip"+(2*k-1));
            for (int k=0;k<4;k++) legs[4*i+k]=body.getChild("leg"+side+"_"+k);
        }
    }
    ModelPart pose(float t,boolean feeding) {
        float f=(float)Math.sin(t*(feeding?.48:.17));
        for (int i=0;i<4;i++) tips[i].yRot=(i%2==0?1:-1)*(.18f+.17f*f);
        for (int i=0;i<2;i++) arms[i].xRot=feeding?.16f+.13f*f:.03f;
        for (int i=0;i<8;i++) legs[i].yRot=(i<4?1:-1)*((i%4-1.5f)*.32f+
                (feeding?.05f:.34f)*(float)Math.sin(t*.62+i*2.5));
        body.getChild("tail").xRot=.09f*f;
        return body;
    }
}
