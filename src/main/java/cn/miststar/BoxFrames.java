package cn.miststar;

// 同一种模型的所有姿势共用面序和 UV。坐标与法线在双精度建模结束后才转为渲染所用的 float。
final class BoxFrames {
    private static final int SIDES=6,POINTS=8,VERTICES=SIDES*4;
    private static final int NORMAL=POINTS*3,STRIDE=NORMAL+SIDES*3;
    private final float[][] frames;
    private final int[] offsets=new int[VERTICES];
    private final float[] uv;

    private BoxFrames(int count,int faces) {
        frames=new float[count][];
        uv=new float[faces*8];
    }

    void draw(int index,EntityFaces batch) {
        var data=frames[index];
        int tex=0;
        for (int base=0;base<data.length;base+=STRIDE) {
            int n=base+NORMAL;
            for (int v=0;v<VERTICES;v+=4,n+=3) {
                batch.normal(data[n],data[n+1],data[n+2]);
                for (int k=v;k<v+4;k++,tex+=2) {
                    int p=base+offsets[k];
                    batch.vertex(data[p],data[p+1],data[p+2],uv[tex],uv[tex+1]);
                }
            }
        }
    }

    static final class Baker {
        private final int count;
        private final boolean[] first=new boolean[VERTICES];
        private BoxFrames result;
        private float[] data;
        private int frame,vertex,points;

        Baker(int count) { this.count=count; }

        void begin(int faces) {
            if (faces==0 || faces%SIDES!=0) throw new IllegalArgumentException("Incomplete box");
            if (result==null) result=new BoxFrames(count,faces);
            else checkFrame();
            if (result.uv.length!=faces*8) throw new IllegalArgumentException("Face count changes between poses");
            vertex=0;
            data=result.frames[frame++]=new float[faces/SIDES*STRIDE];
        }

        void normal(double x,double y,double z) {
            int n=vertex/VERTICES*STRIDE+NORMAL+vertex%VERTICES/4*3;
            data[n]=(float)x;
            data[n+1]=(float)y;
            data[n+2]=(float)z;
        }

        private boolean same(int p,float x,float y,float z) {
            return Float.compare(data[p],x)==0 && Float.compare(data[p+1],y)==0 && Float.compare(data[p+2],z)==0;
        }

        void vertex(double px,double py,double pz,float u,float v) {
            float x=(float)px,y=(float)py,z=(float)pz;
            int corner=vertex%VERTICES;
            // 从第一个盒子识别八角的引用次序，不约定哪两面相对。
            if (frame==1 && vertex<VERTICES) {
                int i=0;
                while (i<points && !same(i*3,x,y,z)) i++;
                if (i==points) {
                    if (points==POINTS) throw new IllegalArgumentException("Too many box corners");
                    first[corner]=true;
                    points++;
                }
                result.offsets[corner]=i*3;
            }
            int p=vertex/VERTICES*STRIDE+result.offsets[corner];
            if (first[corner]) {
                data[p]=x;
                data[p+1]=y;
                data[p+2]=z;
            } else if (!same(p,x,y,z)) throw new IllegalArgumentException("Inconsistent box corners");
            int t=vertex++*2;
            if (frame==1) {
                result.uv[t]=u;
                result.uv[t+1]=v;
            } else if (result.uv[t]!=u || result.uv[t+1]!=v) throw new IllegalArgumentException("Animated box UV");
        }

        private void checkFrame() {
            if (points!=POINTS || vertex*2!=result.uv.length) throw new IllegalArgumentException("Incomplete box frame");
        }

        BoxFrames finish() {
            checkFrame();
            if (frame!=count) throw new IllegalArgumentException("Incomplete animation");
            return result;
        }
    }
}
