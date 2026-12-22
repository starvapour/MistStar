package cn.miststar;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

final class ConetoothCaveFishParts {
    static void animate(ModelPart model,float phase,float speed) {
        var mid=model.getChild("mid");
        var peduncle=mid.getChild("peduncle");
        var fork=peduncle.getChild("fork");
        float stroke=1+.4f*speed;
        model.yRot=.018f*stroke*Mth.sin(phase);
        mid.yRot=.10f*stroke*Mth.sin(phase-.65f);
        peduncle.yRot=.14f*stroke*Mth.sin(phase-1.25f);
        fork.yRot=.2f*stroke*Mth.sin(phase-2.1f);
        model.getChild("jaw").xRot=.11f+.045f*Mth.sin(phase-.8f)+.08f*speed;
        var port=model.getChild("port");
        var star=model.getChild("star");
        port.yRot=.32f+.08f*Mth.sin(phase)+.18f*speed;
        port.zRot=-.3f-.14f*Mth.cos(phase);
        star.yRot=-port.yRot;
        star.zRot=-port.zRot;
    }
}
