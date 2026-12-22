package cn.miststar;

import java.util.*;

/** Live opening only. Y up from local soil surface. Units are 1/16 block. */
final class BurrowMouth {
    private BurrowMouth(){}
    record Box(float x,float y,float z,float w,float h,float d,int tile){}
    static List<Box> sample(float amount) {
        var boxes=new ArrayList<Box>(78);
        float a=Math.max(0,Math.min(1,amount));
        if(a>.001f){
            // The near-black centre stays flush with the supporting block. Nothing cuts terrain.
            float r=5.32f*a;
            boxes.add(new Box(-r,.012f,-r,2*r,.048f,2*r,0));
            for(int layer=0;layer<3;layer++){
                float radius=(2.85f+layer*1.20f)*a;
                float lip=(.55f+.18f*layer)*a;
                for(int side=0;side<4;side++)
                    edge(boxes,side,-radius,.06f,radius,2*radius-lip,(.11f+layer*.18f)*a,lip,layer+1);
            }
            for(int side=0;side<4;side++){
                edge(boxes,side,-5.28f*a,.041f,5.72f*a,10.57f*a,(.35f+.02f*side)*a,1.1f*a,3);
                float skew=side%2==1?.28f:0;
                // Offset folds close the corners, leaving an irregular stepped, dark lumen.
                for(int k=0;k<4;k++){
                    float extent=(3.05f+.26f*side+.17f*(k%2)-.46f*k)*a;
                    edge(boxes,side,(-4.85f+.15f*side)*a,.071f,(4.89f-.68f*k)*a,extent,(1.12f-.22f*k+.02f*side)*a,.79f*a,5-k);
                }
                for(int j=0;j<5;j++){
                    float x=(-5.72f+2.31f*j+skew)*a;
                    float y=(1.18f+.011f*(side*5+j)+.22f*((side+2*j)%3))*a;
                    float w=(2.34f-(j%2)*.14f)*a;
                    float radius=(5.74f+.19f*((side+j)%3)+(2-Math.abs(2-j))*.45f)*a;
                    if(j==2 || (j+side)%3==1){
                        edge(boxes,side,x+.12f*a,.074f,radius-.57f*a,w-.27f*a,y*.65f,2.19f*a,4+side%3);
                        edge(boxes,side,x+.32f*a,.075f,radius-2.35f*a,w-.67f*a,y*.47f,.89f*a,3);
                    }
                    edge(boxes,side,x,.065f,radius,w,y,1.43f*a,4+(side+j)%3);
                    edge(boxes,side,x+.10f*a,y+.065f,radius-.21f*a,w-.17f*a,.42f*a,.87f*a,7+(j%2));
                    if((j+side)%3!=0) edge(boxes,side,x+.65f*a,.07f+(.43f+.012f*side)*a,radius-1.4f*a,.72f*a,.57f*a,.61f*a,9);
                }
            }
        }
        // Remain readable even at rest, with short staggered seams and small soil crumbs.
        for(int side=0;side<4;side++)for(int i=0;i<3;i++){
            float radius=1.4f+i*1.5f+a*(5.35f-1.3f*i)-.14f*((i+side)%3);
            edge(boxes,side,(i==1?.14f:-.27f)-a*.88f+.18f*((side*2+i)%3),.016f+.001f*(side*3+i),radius,.27f+1.37f*a,.045f+a*.21f,1.51f-a*.88f,10+(i+side)%3);
        }
        return boxes;
    }
    private static void edge(List<Box> out,int side,float x,float y,float radius,float w,float h,float d,int tile){
        out.add(switch(side) {
            case 0 -> new Box(x,y,-radius,w,h,d,tile);
            case 1 -> new Box(radius-d,y,x,d,h,w,tile);
            case 2 -> new Box(-x-w,y,radius-d,w,h,d,tile);
            default -> new Box(-radius,y,-x-w,d,h,w,tile);
        });
    }
}
