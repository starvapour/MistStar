package cn.miststar.client.model;
import java.util.*;
// 模型以像素为单位，正 Y 向下，负 Z 朝前
public final class MarineFurballGeometry {
    public static final int TEX = 256;
    public static final float MODEL_SCALE = .18f;
    public record Cell(String id, int x, int y, int z, int w, int h, int d, int u, int v,
                       int kind, int axis, double phase) {
        public float offset(float t) {
            return axis == 0 ? 0f : (float)(.34 * Math.sin(t * (Math.PI / 20) + phase));
        }
    }
    private final ArrayList<Cell> list = new ArrayList<>();
    private int u=1,v=1,row=0;
    private void add(int x,int y,int z,int w,int h,int d,int kind,int axis,double phase) {
        int width=2*(w+d),height=h+d;
        if(u+width>=TEX){ u=1; v+=row+2; row=0; }
        if(v+height>=TEX) throw new IllegalStateException("atlas");
        list.add(new Cell((kind==0?"mantle_":"fringe_")+list.size(),x,y,z,w,h,d,u,v,kind,axis,phase));
        u+=width+2; row=Math.max(row,height);
    }
    private MarineFurballGeometry() {
        // Central belt: 12x12 octagonal footprint; narrow cap and keel.
        for (int j=0;j<5;j++){
            int r = new int[]{3,5,6,5,3}[j];
            int y = new int[]{-6,-5,-3,3,5}[j];
            int h = new int[]{1,2,6,2,1}[j];
            int k = new int[]{1,2,2,2,1}[j];
            add(-r,y,-r+k,2*r,h,2*(r-k),0,0,0);
            for (int s : new int[]{-1,1})
                add(-r+k,y,s<0?-r:r-k,2*(r-k),h,k,0,0,0);
        }
        // Sweeping short nap on flanks; ochre crest repeats on opposite sides.
        for (int side=0;side<4;side++) {
            int sign=side<2?1:-1;
            for(int i=0;i<3;i++) {
                int a=i*3-4;
                int top=(i+side)%2==0?-3:-2;
                int low=top+4;
                for(int j=0;j<2;j++){
                    int y=j==0?top:low;
                    int kind=j==0 && (i+side)%3==0?2:1;
                    double ph=side*Math.PI/2+i*.81+j*.64;
                    int b=sign>0?6:-7;
                    if(side%2==0) add(b,y,sign>0?a:-a-2,1,2,2,kind,2,ph);
                    else add(sign<0?a:-a-2,y,b,2,2,1,kind,2,ph);
                }
            }
        }
        // Short corner brushes bind to the two perpendicular outer planes.
        for(int sx:new int[]{-1,1}) for(int sz:new int[]{-1,1}){
            for(int j=0;j<2;j++){
                add(sx>0?4:-5,j==0?-3:1,sz>0?4:-5,1,2,1,j==0?1:3,2,sx*1.2+sz*.4+j*2.3);
            }
        }
        // Uneven combed wool at pole and underside; restrained, no eyes or limbs implied.
        for(int s:new int[]{-1,1}) {
            for(int i=-1;i<=1;i++) {
                int z=i*2;
                add(-1,s<0?-7:6,z-1,i==0?3:2,1,1,(s<0&&i==0)?2:1,1,.7*i+s*.65);
            }
        }
    }
    public static final List<Cell> CELLS = List.copyOf(new MarineFurballGeometry().list);
}
