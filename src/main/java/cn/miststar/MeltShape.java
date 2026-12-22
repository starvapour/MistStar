package cn.miststar;

/** 模型坐标以通讯端底部为零。远端为舱内局部的放大投影，不能据此倒推生物真实尺寸。 */
final class MeltShape {
    static final double FAR=56,SCALE=.87,RISE=7;
    static final int STEPS=24;
    record Pose(float x,float y,float z,float height,int rgba,int light) {}
    private static Pose pose(double x,double y,double z,double h,int color,int light) {
        return new Pose((float)x,(float)y,(float)z,(float)h,color,light);
    }
    static boolean terminal(String part) {
        return switch(part) {
            case "left","right","wire0","wire1","wire2","beam","foil","lampleft","lampright","core" -> true;
            default -> false;
        };
    }
    static boolean translucent(String part) {
        return part.equals("film") || part.equals("beam") || part.equals("dome");
    }
    static Pose part(String id,int step,int state) {
        double t=step*2*Math.PI/STEPS;
        double wave=.5-.5*Math.cos(t);
        boolean slow=state==2 || state==3;
        double pulse=state==3?1:slow?.12+.4*wave:state==4?.04:.24;
        int bright=state==3?0xff96fffc:state==2?0xffb88583:0xffffcb93;
        if (id.startsWith("flow")) {
            double streak=.5+.5*Math.sin(t+id.charAt(4)*1.15);
            return pose(0,0,0,1,0xffff0000|((int)(210+45*streak)<<8)|(int)(190+65*streak),15);
        }
        if (id.startsWith("chain")) {
            double k=t+id.charAt(5)*1.5;
            return pose(.11*Math.cos(k),.07*Math.sin(k),0,1,0xffffffff,14);
        }
        if (id.startsWith("arc")) {
            int i=Integer.parseInt(id.substring(3));
            double crest=.5+.5*Math.sin(.81*i-t);
            double h=1+pulse*(.42+2.99*crest);
            return pose(0,-2.22*(h-1),0,h,slow?0xffe6ffff:0xffffb988,15);
        }
        return switch(id) {
            case "lens" -> pose(.67*Math.cos(t),.58*Math.sin(t),-.17*Math.sin(t),1,0xffffffff,15);
            case "film" -> pose(0,0,0,1,0xbaffffff,11);
            case "dome" -> pose(0,0,0,1,0x57ffffff,5);
            case "frame" -> pose(0,0,0,1,0xffffffff,7);
            case "field" -> pose(0,0,0,1,bright,state==3?15:10);
            case "lampleft","lampright" -> pose((id.equals("lampleft")?-1:1)*pulse*.77,0,0,1,bright,state==3?15:8);
            case "beam" -> pose(0,0,0,1,0x90ffffff,10);
            case "left","right" -> pose((id.equals("left")?-1:1)*pulse*.77,0,0,1,0xffffffff,5);
            case "foil" -> pose(0,Math.sin(t)*.61,.26*wave,1,0xffffffff,15);
            case "wire0","wire1","wire2" -> pose(0,Math.sin(t+id.charAt(4)*1.8)*pulse*.68,.15,1,bright,15);
            default -> pose(0,0,0,1,0xffffffff,15);
        };
    }
}
