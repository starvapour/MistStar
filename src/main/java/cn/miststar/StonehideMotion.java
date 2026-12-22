package cn.miststar;

/** Articulation in FieldGeometry model pixels. Root motion is measured from the original stance. */
final class StonehideMotion {
    record Pose(float x,float y,float z,float pitch,float yaw,float roll,boolean visible) {}
    private static float sat(float f) { return Math.clamp(f,0,1); }
    static Pose pose(String id,float x,float y,float z,float pitch,float yaw,float roll,float stage) {
        boolean rubbing=stage>0;
        float load=sat(stage/12);
        float wave=(float)Math.sin(stage*.256);
        float pressure=load*(.5f+.5f*(float)Math.cos(stage*.256));
        float lean=load*1.5f+.42f*pressure;
        float travel=load*wave*1.38f;
        float part=sat((stage-44)/47);
        boolean fresh=stage<0;
        boolean visible=true;
        if (id.startsWith("molt")) {
            if (id.equals("moltSeam")) visible=fresh || stage>=42;
            else visible=stage>=44;
            if (id.equals("moltHinge")) {
                x-=.68f*part;
                roll=-part*(.22f+.034f*wave);
                yaw=part*.052f;
            }
            if (id.equals("moltLip")) return new Pose(x,y,z,.05f*part,0,-.135f*part,visible);
        }
        if (id.startsWith("scute")) {
            if (id.equals("scute1_2")) visible=stage<44 && stage>=-24;
            if (id.equals("scute1_1") && fresh && stage< -90) visible=false;
            if (id.equals("scute1_3") && fresh && stage< -63) visible=false;
            if (id.equals("scute-1_2") && fresh && stage< -115) visible=false;
        }
        if (rubbing) {
            if (id.startsWith("leg")) {
                // Keep each hoof planted while the shoulders travel and the knees flex.
                pitch=travel*.079f;
                roll=-lean*(x>0?.077f:.1f);
                x+=7*(float)Math.sin(roll)*(float)Math.cos(pitch);
                z-=7*(float)Math.sin(pitch);
                y=24-7*(float)Math.cos(roll)*(float)Math.cos(pitch);
                y-=Math.abs((float)Math.sin(roll))*1.37f+Math.abs((float)Math.sin(pitch))*2.31f;
            } else if (id.equals("head")) {
                x+=lean*.6f;
                y+=load*(.92f-.34f*wave);
                z+=travel*.74f;
                yaw=.19f*load;
                pitch=.12f*load+.055f*wave;
                roll=-.073f*load;
            } else if (id.equals("body") || id.startsWith("scute") || id.startsWith("molt") || id.equals("tail0")) {
                x+=lean;
                y+=load*.34f+pressure*.25f;
                z+=travel;
                if (id.equals("body")) roll=.057f*pressure;
            }
        }
        return new Pose(x,y,z,pitch,yaw,roll,visible);
    }
}
