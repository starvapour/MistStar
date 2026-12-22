package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Small flexible cliff bladder, geometric rock plane z=0. Forward is -Z; +Y down.
 * All parameters are visual coordinates, never forces, payload capabilities, or game interactions. */
public final class CliffBubbleGeometry {
    private CliffBubbleGeometry(){}
    public static final String ID="cliff_bubble";
    public static final int ATLAS=256, SIDES=28, RINGS=10;
    public static final int FRONT_U=24, BACK_U=146, V=38, WIDTH=78, HEIGHT=68;
    public static final float SCALE=16*.133f/25.54f;
    public record Sample(double x,double y,double z){}
    public record Vertex(double x,double y,double z,float u,float v){}
    public record Quad(Vertex a,Vertex b,Vertex c,Vertex d,boolean front){}
    private static double unit(float a){return Float.isFinite(a)?Math.max(0,Math.min(1,a)):0;}
    public static double squash(float press){
        double a=unit(press);return a*a*(3-2*a);
    }
    public static Sample point(double r,double angle,float press,boolean front){
        if(!Double.isFinite(r)||!Double.isFinite(angle))throw new IllegalArgumentException("non-finite polar surface");
        double m=Math.max(0,Math.min(r,1)); double x=Math.cos(angle)*m,y=Math.sin(angle)*m;
        double asym=1+.024*m*(Math.sin(3*angle+.73)+.52*Math.cos(5*angle-.60));
        double xx=x*12.77*asym,yy=y*8.96*asym+.19*m*m*Math.sin(2*angle+.28);
        // Small dry contact geometry convention: at least the central part of the back lies on the plane.
        double back=m<=.67?0:-.28*Math.pow((m-.67)/.33,1.5);
        if(!front)return new Sample(xx,yy,back);
        double shape=Math.pow(Math.max(0,1-m*m),.66);
        double dz=(x-.145)*(x-.145)/.142+(y+.12)*(y+.12)/.228;
        // A raised lip around the dimple remains visible under compression.
        double contraction=(4.85*Math.exp(-dz)-.47*Math.exp(-7*(dz-1)*(dz-1)))*squash(press)*shape;
        double belly=-7.13*shape*(1+.06*y-.028*x);
        return new Sample(xx,yy,back+belly+contraction);
    }
    private static Vertex vertex(double r,double theta,float press,boolean front){
        var p=point(r,theta,press,front);
        float u=(float)((front?FRONT_U:BACK_U)+.5+(WIDTH-1)*(.5+.5*r*Math.cos(theta)))/ATLAS;
        float v=(float)(V+.5+(HEIGHT-1)*(.5+.5*r*Math.sin(theta)))/ATLAS;
        return new Vertex(p.x,p.y,p.z,u,v);
    }
    /** Same shell topology in both states: every front edge closes exactly onto the back. */
    public static List<Quad> mesh(float press){
        var mesh=new ArrayList<Quad>();
        for(boolean front:new boolean[]{false,true}){
            Vertex[][] grid=new Vertex[RINGS+1][SIDES];
            for(int i=0;i<=RINGS;i++){
                double r=(double)i/RINGS;
                for(int j=0;j<SIDES;j++)grid[i][j]=vertex(r,2*Math.PI*j/SIDES,press,front);
            }
            for(int i=0;i<RINGS;i++)for(int j=0;j<SIDES;j++){
                int k=(j+1)%SIDES;
                var a=grid[i][j];var b=grid[i+1][j];var c=grid[i+1][k];var d=grid[i][k];
                mesh.add(front?new Quad(a,d,c,b,true):new Quad(a,b,c,d,false));
            }
        }
        return List.copyOf(mesh);
    }
}
