package cn.miststar;

import java.util.ArrayList;
import java.util.List;
import cn.miststar.AnimalGeometry.Box;

// Articulated skeleton in model pixels. Local +Z points towards the tail.
// Material slots 0..3 hide, 4 eye, 5 iris, 6 accents, 7 foot, 8..14 species details, 15 collar.
final class FieldGeometry {
    record Joint(String id, String parent, float x, float y, float z,
                 float pitch, float yaw, float roll, List<Box> boxes) {}
    private final List<Joint> joints = new ArrayList<>();
    private List<Box> boxes;

    static List<Joint> model(String kind) {
        var m = new FieldGeometry();
        switch (kind) {
            case "sunback" -> m.sun();
            case "leafback" -> m.garden();
            case "stonehide" -> m.boar();
            case "volt_runner" -> m.runner();
            case "white_ridge" -> m.ridge();
            case "night_cat" -> m.cat();
            case "leaper" -> m.fish();
            default -> throw new IllegalArgumentException(kind);
        }
        return m.joints;
    }

    private void joint(String id, String parent, float x,float y,float z,float pitch,float yaw,float roll) {
        boxes = new ArrayList<>();
        joints.add(new Joint(id,parent,x,y,z,pitch,yaw,roll,boxes));
    }
    private void joint(String id,float x,float y,float z) {
        joint(id,"",x,y,z,0,0,0);
    }
    private void b(int m,float x,float y,float z,int w,int h,int d) {
        boxes.add(new Box(m,x,y,z,w,h,d));
    }
    private void pair(int m,float center,float y,float z,int w,int h,int d) {
        for (int s : new int[]{-1,1}) b(m,s*center-w*.5F,y,z,w,h,d);
    }

    private void sun() {
        joint("body",0,15,0);
        b(0,-6,-2,-9,12,8,18);
        b(1,-4.5F,-1.25F,-11,9,6,3);
        b(1,-5,-2.7F,-7,10,2,14);
        b(2,-5,4.3F,-8,10,2,16);
        for (int end : new int[]{-9,7}) b(1,-5.5F,-1.3F,end-.5F,11,6,3);
        joint("head",0,16,-8);
        b(1,-4,-2,-5,8,5,6);
        b(2,-3,.5F,-7,6,3,5);
        b(3,-2.5F,.3F,-7.4F,5,2,2);
        pair(7,1.4F,.6F,-7.55F,1,1,1);
        pair(4,3.63F,-.9F,-5.18F,1,1,2);
        pair(6,3.4F,-1.65F,-5.23F,1,1,2);
        for (int s : new int[]{-1,1}) {
            joint("ear"+s,"head",s*3,-1.2F,-1,0,0,s*.8F);
            b(1,-1,-2,-.5F,2,3,1);
            b(8,-.5F,-2.5F,-.6F,1,2,1);
        }
        joint("tail0",0,15,9);
        b(1,-1,0,0,2,2,3);
        b(8,-.5F,1,2,1,2,2);
        for (int i=0;i<4;i++) {
            joint("leg"+i,i%2==0 ? 4 : -4,21,i<2 ? -6 : 6);
            b(3,-1.5F,-.4F,-1.5F,3,3,3);
            pair(7,.57F,2,-1.6F,1,1,3);
        }
    }

    private void garden() {
        joint("body",0,10,0);
        b(0,-6,-4,-9,12,10,18);
        b(1,-5.5F,-3,-10,11,8,20);
        b(2,-4.5F,4.4F,-7,9,2,14);
        b(8,-6.5F,-5,-8,13,2,16);
        b(3,-5,-5.65F,-9,10,2,18);
        for (int s : new int[]{-1,1}) for (int i=0;i<6;i++) {
            float x=5.6F*s, z=-7+i*2.6F;
            b(8,x-1,-4.5F,z,2,2+i%2,2);
            b(9,x-.9F,-5.3F,z-.2F,2,3+i%3,2);
            b(10,x-.53F,-4.1F,z+.23F,1,4+(i*5+s+2)%4,1);
        }
        for (int i=0;i<9;i++) {
            int x=(i*7)%9-4,z=i*2-8,h=2+i%4;
            joint("fern"+i,"",x,5,z,0,i*.82F,(i%3-1)*.17F);
            b(8,-.5F,-h,-.5F,1,h+1,1);
            b(9,-2,-h,-1.5F,4,2,3);
            b(10,-1.4F,-h-1,-1,3,2,2);
            b(11,1,-h-.4F,-.5F,2,1,1);
            b(9,-3,-h+.7F,-.6F,2,1,1);
        }
        joint("coat",0,5,0);
        for (int i=0;i<5;i++) {
            int x=(i%2==0 ? 4 : -4), z=i*3-6,h=4+i%3;
            b(12,x-.5F,-h,z-.5F,1,h,1);
            b(13,x-1.5F,-h-1,z-1.5F,3,2,3);
            b(14,x-1,-h-1.6F,z-1,2,1,2);
            b(14,x+.45F,-h-.75F,z-1.62F,1,1,1);
        }
        joint("neck","",0,9,-7,.49F,0,0);
        b(0,-3,-6,-3,6,8,6);
        b(1,-2.5F,-12,-2.6F,5,8,5);
        b(2,-1.5F,-12,-3,3,10,1);
        pair(9,2.4F,-6,-1,1,3,3);
        joint("head","neck",0,-12,0,-.53F,0,0);
        b(1,-3,-3,-4,6,5,6);
        b(2,-2.5F,-1,-7,5,3,4);
        b(3,-2,.9F,-6.6F,4,2,4);
        pair(7,1.5F,-1.19F,-6.8F,1,1,1);
        joint("eyes","head",0,0,0,0,0,0);
        pair(4,2.72F,-2,-4.15F,1,2,2);
        pair(5,2.81F,-2,-4.24F,1,1,1);
        for (int i=0;i<4;i++) {
            joint("leg"+i,i%2==0 ? 4 : -4,14,i<2 ? -6 : 6);
            b(0,-2.5F,-3,-2.5F,5,7,5);
            b(1,-2,3,-2,4,6,4);
            b(3,-2.5F,8,-2.5F,5,2,5);
            for (int t=-1;t<=1;t++) b(6,t*1.45F-.5F,9,-2.86F,1,1,2);
        }
        joint("tail0","",0,9,8,-.33F,0,0);
        b(0,-3,-3,0,6,6,6);
        b(1,-2,-2,5,4,4,6);
        joint("tip0","tail0",0,0,10,-.11F,0,0);
        b(1,-1.5F,-1.5F,0,3,3,5);
        b(2,-1,-1,5,2,2,4);
        b(3,-.5F,-.5F,9,1,1,3);
    }

    private void saddle(int y, int width) {
        joint("saddle",0,y,0);
        b(12,-4.5F,-1,-4,9,2,8);
        float strap=width==11 ? -4.6F : -1;
        b(12,-width*.5F,-.3F,strap,width,1,2);
        b(13,-4,-1.8F,2.5F,8,2,2);
        b(13,-3,-1.4F,-4.5F,6,1,2);
        pair(12,width*.5F,.2F,strap+.03F,1,5,2);
        pair(14,width*.5F+.17F,3,strap-.5F,1,2,3);
    }

    private void boar() {
        joint("body",0,12,0);
        b(0,-6,-5,-9,12,11,18);
        b(2,-5,4,-7,10,3,14);
        b(1,-5,-6,-9,10,3,6);
        b(3,-4,-5.6F,-3,8,2,8);
        b(1,-5.5F,-4,7,11,9,4);
        for (int s : new int[]{-1,1}) for (int i=0;i<5;i++) {
            float z=-9+i*3.7F;
            joint("scute"+s+"_"+i,"",5.45F*s,8+i%2,z,0,(2-i)*s*.09F,s*-.16F);
            b(i%2==0 ? 1 : 3,-1,0,0,2,5+i%3,4);
            b(8,s*.39F-1,.72F,.5F,2,2+i%2,3);
            b(1,s*.6F-1,1.6F,i%2+.1F,2,1,2);
            b(3,s*.56F-.5F,4,.3F,1,2,2);
        }
        joint("head",0,12,-8);
        b(1,-4.5F,-4,-6,9,9,7);
        b(3,-3.5F,-2,-9,7,6,4);
        b(2,-3,1,-11,6,4,5);
        b(9,-2.5F,.65F,-11.5F,5,3,2);
        pair(7,1.26F,1.4F,-11.72F,1,1,1);
        pair(4,3.95F,-1.2F,-6.78F,1,1,2);
        pair(8,3.56F,-2.4F,-6.7F,2,1,3);
        for (int s : new int[]{-1,1}) {
            joint("ear"+s,"head",s*3,-3,-2,.26F,0,s*.56F);
            b(3,-1.5F,-3,-1,3,4,2);
            b(9,-1,-2.6F,-1.1F,2,3,1);
            joint("tusk"+s,"head",s*2.7F,3,-9,0,-s*.31F,0);
            b(10,-1,-1,-3,2,2,4);
            b(6,-.95F,-2,-4.2F,2,2,2);
            b(6,-.7F,-4,-4.3F,1,3,1);
            b(11,-.7F,-4.7F,-4,1,1,2);
            b(11,-.7F,-5.2F,-2.8F,1,1,1);
        }
        // Contact-side disbonding. The pale seam is visible under a lifting, pebble-studded flap.
        joint("moltSeam",6.13F,8.21F,-2.1F);
        b(8,-.95F,.34F,-.1F,1,5,4);
        b(8,-.97F,1.4F,3.47F,1,3,2);
        b(6,-.92F,2.24F,-1.1F,1,2,2);
        b(8,-.9F,-.37F,.75F,1,2,2);
        joint("moltHinge",6.33F,8.68F,-2.15F);
        b(1,-.72F,.23F,.04F,1,4,4);
        b(3,-.55F,.48F,-.74F,1,3,1);
        b(3,-.5F,1.31F,3.52F,1,2,2);
        b(8,-.42F,.67F,1.65F,1,1,2);
        b(3,-.34F,2.38F,.2F,1,1,1);
        joint("moltLip","moltHinge",.14F,3.39F,1.68F,0,0,0);
        b(3,-.6F,.21F,-1.47F,1,2,3);
        b(8,-.54F,.62F,1.5F,1,1,1);
        b(1,-.59F,1.48F,-.31F,1,1,2);
        saddle(6,13);
        joint("tail0",0,9,10);
        b(3,-1,0,0,2,2,2);
        b(7,-.5F,1,1,1,4,1);
        for (int i=0;i<4;i++) {
            joint("leg"+i,i%2==0 ? 4 : -4,17,i<2 ? -6 : 6);
            b(1,-2.5F,-3,-2.5F,5,6,5);
            b(3,-2,2,-2,4,3,4);
            pair(7,.85F,5,-2.3F,1,2,4);
        }
    }

    private void runner() {
        joint("body",0,6,0);
        b(0,-5.5F,-5,-9,11,11,18);
        b(1,-5,-4.7F,-10,10,9,4);
        b(1,-5,-4.8F,7,10,9,4);
        b(2,-4,4.5F,-7,8,2,13);
        b(6,-2.5F,5.8F,-7,5,1,9);
        for (int s : new int[]{-1,1}) {
            joint("channel"+s,5.45F*s,5,0);
            for (int row=0;row<3;row++)
                b(3,-.5F,row*1.65F-1,-7+row,1,1,14-row*2);
            joint("charge"+s,5.84F*s,5,0);
            for (int row=0;row<3;row++) for (int i=0;i<5-row;i++)
                b(row==1 ? 10 : 9,-.5F,row*1.65F-1,-6.5F+row*1.5F+i*3,1,1,1);
        }
        joint("neck","",0,4,-7,.48F,0,0);
        b(0,-3.5F,-5,-3,7,7,6);
        b(1,-2.5F,-10,-2.5F,5,7,5);
        b(2,-1.5F,-9,-3.1F,3,6,1);
        b(3,-1,-9,1.9F,2,6,1);
        joint("head","neck",0,-9,0,-.24F,0,0);
        b(1,-3,-3,-5,6,6,6);
        b(0,-2.5F,-2,-8,5,4,4);
        b(3,-2,-1.3F,-10,4,3,3);
        b(2,-1.5F,1.4F,-9.7F,3,1,6);
        pair(4,2.79F,-1.6F,-5.1F,1,2,2);
        pair(5,2.86F,-1.6F,-5.17F,1,1,1);
        pair(7,1.3F,-.6F,-10.12F,1,1,1);
        for (int s : new int[]{-1,1}) {
            joint("ear"+s,"head",s*1.6F,-2,-1,-.45F,0,s*.3F);
            b(3,-.5F,-3,-1,1,3,2);
            b(6,-.48F,-2.04F,-1.14F,1,2,1);
        }
        saddle(1,11);
        joint("tail0","",0,3,10,-1.02F,0,0);
        b(3,-1,-1,0,2,2,6);
        joint("tip0","tail0",0,0,5,-.23F,0,0);
        b(7,-1.5F,-1.5F,0,3,3,6);
        b(3,-1,-1,5,2,2,3);
        for (int i=0;i<4;i++) {
            boolean front=i<2;
            joint("leg"+i,i%2==0 ? 3.8F : -3.8F,10,front ? -6.5F : 6.5F);
            b(1,-2,-2,-2.5F,4,6,5);
            b(3,-1.5F,3,front ? -2 : -1,3,3,3);
            joint("knee"+i,"leg"+i,0,6,front ? -.5F : .5F,0,0,0);
            b(1,-1.5F,0,-1.5F,3,2,3);
            b(3,-1,1,-1,2,5,2);
            b(6,-1.15F,5,-1.2F,2,1,2);
            b(7,-1.5F,6,-2,3,2,3);
        }
    }

    private void ridge() {
        joint("body",0,16,0);
        b(0,-3.5F,-2.5F,-7,7,6,14);
        pair(1,3.05F,-2.18F,-6.6F,2,5,4);
        pair(0,3.06F,-1.83F,3.6F,2,5,3);
        b(2,-2.5F,2.8F,-6,5,1,11);
        b(1,-3,-3.2F,-8,6,5,5);
        b(6,-.5F,-3.48F,-8,1,1,5);
        b(6,-.5F,-2.75F,-3.1F,1,1,10);
        joint("head",0,15,-7);
        b(0,-3,-2.5F,-4,6,5,5);
        b(1,-2,-1.7F,-6,4,3,3);
        b(3,-1,-1,-8,2,2,3);
        b(2,-1.5F,1,-7.4F,3,1,5);
        b(6,-.5F,-2.7F,-4,1,1,5);
        pair(5,2.6F,-1.5F,-4.24F,1,1,2);
        pair(4,2.67F,-1.45F,-4.31F,1,1,1);
        pair(1,2.49F,-2.15F,-4.45F,1,1,3);
        pair(8,1.8F,-3.25F,-.9F,2,2,2);
        pair(9,1.8F,-3.5F,.18F,1,1,1);
        pair(10,1.62F,.7F,-5.9F,1,1,1);
        joint("tail0","",0,15,6,-.19F,0,0);
        b(0,-1.5F,-1.5F,0,3,3,6);
        b(6,-.5F,-1.7F,1,1,1,5);
        joint("tip0","tail0",0,0,5,-.12F,0,0);
        b(1,-1,-1,0,2,2,5);
        b(3,-.5F,-.5F,5,1,1,3);
        paws(false);
    }

    private void cat() {
        joint("body",0,17,0);
        b(0,-2.5F,-2,-5,5,5,10);
        b(1,-2,-2.5F,-6,4,4,4);
        b(2,-2,1,-6.2F,4,3,3);
        b(3,-1.5F,2.6F,-5,3,1,6);
        joint("head",0,15.6F,-5);
        b(0,-3,-2.5F,-4,6,5,5);
        b(1,-2.5F,-2.85F,-3.6F,5,1,4);
        pair(2,2.5F,.16F,-4.23F,2,2,2);
        pair(5,1.67F,-1.42F,-4.19F,2,1,1);
        pair(4,1.42F,-1.5F,-4.28F,1,1,1);
        pair(6,2.24F,-1.62F,-4.23F,1,1,1);
        b(2,-1.5F,.32F,-4.65F,3,2,1);
        b(9,-.5F,.13F,-4.85F,1,1,1);
        for (int s : new int[]{-1,1}) {
            joint("ear"+s,"head",s*1.8F,-2,-1.75F,0,0,s*.25F);
            b(1,-1,-2,-1,2,3,2);
            b(0,s*.45F-.5F,-3,-1,1,1,2);
            b(8,-.5F,-1.8F,-1.12F,1,2,1);
        }
        for (int i=0;i<3;i++) {
            joint("tail"+i,"",(i-1)*1.35F,16,4.4F,i==1 ? 1.12F : i==0 ? .14F : .58F,(i-1)*.58F,0);
            b(0,-.5F,-.5F,0,1,1,5);
            joint("tip"+i,"tail"+i,0,0,4.85F,.31F,0,0);
            b(1,-.5F,-.5F,0,1,1,5);
            joint("curl"+i,"tip"+i,0,0,4.85F,-.54F,0,0);
            b(0,-.5F,-.5F,0,1,1,3);
            b(2,-.5F,-.5F,3,1,1,1);
        }
        paws(true);
    }

    private void paws(boolean cat) {
        joint("collar",0,cat ? 16 : 15,cat ? -5 : -6);
        int w=cat ? 5 : 7;
        b(15,-(w+1)*.5F,-1.9F,-1,w+1,4,1);
        b(15,-1,1.7F,-1.3F,2,2,1);
        for (int i=0;i<4;i++) {
            boolean front=i<2;
            joint("leg"+i,(i%2==0 ? 1 : -1)*(cat ? 1.8F : 2.7F),18,
                    (front ? -1 : 1)*(cat ? 3.6F : 4.8F));
            if (!cat || !front) b(0,-1.5F,-2,-1.5F,3,4,3);
            b(1,-1,-1,-1,2,4,2);
            joint("knee"+i,"leg"+i,0,3,0,0,0,0);
            b(3,-1,0,-1,2,2,2);
            b(7,-1,2,-2,2,1,3);
            if (!cat) pair(10,.55F,2,-2.18F,1,1,1);
        }
    }

    private void fish() {
        joint("body",0,20,0);
        b(0,-1.5F,-2.5F,-4,3,5,8);
        b(1,-1.5F,-2,-6,3,4,2);
        b(2,-1,-.5F,-7,2,2,2);
        b(2,-1,1.72F,-5.5F,2,1,9);
        pair(4,1.2F,-1.42F,-5.88F,1,1,1);
        pair(5,1.15F,-1.67F,-5.92F,1,1,1);
        pair(6,1.12F,-1.66F,-4.27F,1,3,1);
        pair(3,1.09F,-1.2F,-3.65F,1,3,1);
        b(1,-.5F,-4,0,1,2,3);
        b(8,-.5F,-4.6F,0,1,1,2);
        b(11,-.5F,-3.7F,-1,1,2,2);
        b(8,-.5F,2,2,1,2,2);
        for (int s : new int[]{-1,1}) {
            joint("fin"+s,"",s*1.42F,20,-3,0,s*.4F,s*.29F);
            b(8,-.5F,0,0,1,1,3);
            b(9,-.5F,.7F,1,1,1,3);
        }
        joint("tail0",0,20,3.6F);
        b(0,-1,-1.5F,0,2,3,3);
        b(11,-.5F,-1,2.65F,1,2,2);
        joint("tip0","tail0",0,0,4.5F,0,0,0);
        for (int s : new int[]{-1,1}) {
            b(9,-.5F,s-1,0,1,2,2);
            b(8,-.5F,s*2-1,1,1,2,2);
            b(10,-.5F,s*3-.5F,2,1,1,2);
        }
    }
}
