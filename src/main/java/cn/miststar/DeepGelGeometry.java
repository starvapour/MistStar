package cn.miststar;

/** Closed, smoothly deformable specimen surface. No gameplay, optical shader or registration. */
public final class DeepGelGeometry {
    public static final int RINGS = 12, SLICES = 24;
    public static final int VERTICES = 2 + (RINGS - 1) * SLICES;
    public static final int TRIANGLES = 2 * SLICES * (RINGS - 1);
    public static final double STUDY_LOOP_SECONDS = 8.0;
    private static final double TAU = 2 * Math.PI;

    private DeepGelGeometry() {}
    public record Vertex(double x,double y,double z,double nx,double ny,double nz) {}
    /** Texture coordinates are per corner so the sole UV seam never splits geometry. */
    public record Face(int a,int b,int c,double au,double av,double bu,double bv,double cu,double cv) {}
    public record Mesh(Vertex[] vertices, Face[] faces) {}
    @FunctionalInterface public interface SurfaceSink {
        void vertex(Vertex p, double u, double v);
    }
    private static int at(int r,int j) {
        if(r==0)return 0;
        if(r==RINGS)return VERTICES-1;
        return 1+(r-1)*SLICES+j%SLICES;
    }
    private static Face face(int r0,int j0,int r1,int j1,int r2,int j2) {
        double a=j0/(double)SLICES,b=j1/(double)SLICES,c=j2/(double)SLICES;
        if(r0==0 || r0==RINGS)a=(b+c)*.5;
        if(r1==0 || r1==RINGS)b=(a+c)*.5;
        if(r2==0 || r2==RINGS)c=(a+b)*.5;
        return new Face(at(r0,j0),at(r1,j1),at(r2,j2),a,r0/(double)RINGS,b,r1/(double)RINGS,c,r2/(double)RINGS);
    }
    private static Face[] topology() {
        var f=new Face[TRIANGLES];int k=0;
        for(int r=0;r<RINGS;r++)for(int j=0;j<SLICES;j++) {
            if(r!=0)f[k++]=face(r,j,r,j+1,r+1,j);
            if(r!=RINGS-1)f[k++]=face(r,j+1,r+1,j+1,r+1,j);
        }
        return f;
    }
    private static final Face[] FACES=topology();

    /** Units define art proportions only. A time argument drives a reversible visual study, not behavior. */
    public static Mesh atSeconds(double seconds) {
        if(!Double.isFinite(seconds)) throw new IllegalArgumentException("non-finite seconds");
        final double time=TAU*(seconds%STUDY_LOOP_SECONDS)/STUDY_LOOP_SECONDS;
        double[][] p=new double[VERTICES][3], n=new double[VERTICES][3];
        for(int r=0;r<=RINGS;r++) for(int j=0;j<(r==0||r==RINGS?1:SLICES);j++) {
            double a=0.5 * TAU*r/RINGS, b=TAU*j/SLICES;
            double v=Math.sin(a), h=Math.cos(a);
            double ripple=1 + .046*v*v*Math.cos(3*b+h*.55+time) + .019*v*Math.cos(2*b-time+h*1.7);
            double squash=1+.095*Math.sin(time), counter=1/Math.sqrt(squash);
            double drift=.108*(h*h-.22) + .13*h*Math.sin(time+.66);
            p[at(r,j)]=new double[]{1.10*v*counter*ripple*Math.cos(b)+drift, .94*h*squash+.052*v*v*Math.cos(b-time), .99*v*counter*ripple*Math.sin(b)+.064*h*h*Math.sin(time)};
        }
        for(Face f:FACES) {
            double[] a=p[f.a], b=p[f.b],c=p[f.c];
            double x=b[0]-a[0], y=b[1]-a[1], z=b[2]-a[2], u=c[0]-a[0], v=c[1]-a[1], w=c[2]-a[2];
            for(int i:new int[]{f.a,f.b,f.c}) {n[i][0]+=y*w-z*v;n[i][1]+=z*u-x*w;n[i][2]+=x*v-y*u;}
        }
        var vertices=new Vertex[VERTICES];
        for(int i=0;i<VERTICES;i++) {
            double mag=Math.sqrt(n[i][0]*n[i][0]+n[i][1]*n[i][1]+n[i][2]*n[i][2]);
            vertices[i]=new Vertex(p[i][0],p[i][1],p[i][2],n[i][0]/mag,n[i][1]/mag,n[i][2]/mag);
        }
        return new Mesh(vertices,FACES.clone());
    }
    /** Calls the sink in outward-facing triangles. Client layer/transform/lighting are the caller's responsibility. */
    public static void emitTriangles(Mesh mesh, SurfaceSink sink) {
        for(Face f:mesh.faces) {
            sink.vertex(mesh.vertices[f.a],f.au,f.av);
            sink.vertex(mesh.vertices[f.b],f.bu,f.bv);
            sink.vertex(mesh.vertices[f.c],f.cu,f.cv);
        }
    }
}
