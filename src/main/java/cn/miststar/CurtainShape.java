package cn.miststar;

/** The bound drake fits in the 1.92 by 6.43 swept footprint. Coordinates are local, +Y up, head -Z. */
final class CurtainShape {
    record P(float x,float y,float z) {}
    interface Face {void emit(P a,P b,P c,P d,int tile);}
    private CurtainShape(){}
    private static final float[] Z={-3.03f,-1.76f,-.21f,1.15f,2.27f,3.38f};
    private static final float[] ROOF={2.47f,2.472f,2.19f,2.315f,1.917f,1.815f};
    private static final float[] SPAN={.956f,.956f,.882f,.933f,.666f,.475f};

    static void weave(float age,float force,Face out) {
        float pull=.035f*(float)Math.sin(age*.047)+.056f*force;
        var right=new P[Z.length];var left=new P[Z.length];
        for(int i=0;i<Z.length;i++){
            float swing=i>1?.026f*(float)Math.sin(i*2.61+age*.07f):0;
            right[i]=new P(SPAN[i]+swing,ROOF[i],Z[i]);
            left[i]=new P(-SPAN[i]+swing,ROOF[i]-(i>1?.046f:0),Z[i]);
        }
        for(int i=0;i<Z.length-1;i++){
            for(int side:new int[]{-1,1}){
                P p=side<0?left[i]:right[i],q=side<0?left[i+1]:right[i+1];
                float low=(i%2==0?.05f:.12f)+.018f*side;
                P a=new P(.957f*side,low,Z[i]),b=new P(.957f*side,.17f-low,Z[i+1]);
                // The outer net and the sagging strands meet only along their upper edge.
                out.emit(a,b,q,p,3);
                float edge=.88f+.045f*(float)Math.sin(i*4+side);
                float tip=.23f*(float)Math.cos(i*3+side);
                out.emit(new P((i<=1?.944f:edge)*side,.38f+tip+pull,Z[i]),
                        new P((i==0?.944f:edge)*side,.41f-tip-pull,Z[i+1]),q,p,(i+(side+1)/2)%2);
            }
            out.emit(left[i],right[i],right[i+1],left[i+1],2);
        }
        for(int i:new int[]{0,Z.length-1}){
            out.emit(new P(-.957f,.05f,Z[i]),new P(.957f,.10f,Z[i]),right[i],left[i],3);
        }
    }
}
