package cn.miststar;

import java.util.List;

final class EchoBasinCalfGeometry {
    static List<PelagicBoxes.Face> visual(double tick) {
        var model=new PelagicBoxes(512);
        PelagicArt.calf(model,EchoBasinWhaleGeometry.joints(tick/96,1,true));
        return model.faces;
    }
}
