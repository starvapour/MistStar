package cn.miststar;

import java.util.Arrays;

// 每格 16 个纹素。先在整机坐标拼出支承和管路，再装入内部单元与各方向的端口。
// 只在结构改变时调用，颜色为 storage_materials 的图块编号，零留给空腔。
final class StorageModel {
    static final int DARK=1,BASE=2,MID=3,WALL=4,TRIM=5,EDGE=6,LINER=7,LAMP=8;
    static final int BLACK=9,GREY=10,SILVER=11,COPPER=13,CU=14,GREEN=15,
            OUT=17,IN=18,RED=21,STOP=22,CRATE=23,SAND=24;
    static final int GLASS=25,BRIGHT=28,CYAN=29,FROST=30,ROPE=31;
    static final int VOLT=33,METER=34,PANEL=35,BIN=36,SOCKET=37;
    final int x,y,z;
    final int tier;
    final Storage.Kind kind;
    final byte[] voxels;
    private final int pipe,band,valve;
    private final boolean gas;

    StorageModel(int tier,Storage.Kind kind,int width,int height,int depth) {
        this.tier=tier;
        this.kind=kind;
        gas=kind==Storage.Kind.GAS;
        x=width*16;
        y=height*16;
        z=depth*16;
        voxels=new byte[x*y*z];
        pipe=tier==6?TRIM:tier<2?LINER:COPPER;
        band=tier==6?FROST:tier==0?ROPE:tier==1?MID:CU;
        valve=tier==6?FROST:tier<2?EDGE:RED;
    }

    private void box(int a,int b,int c,int u,int v,int w,int color) {
        if (u<=a || v<=b || w<=c) return;
        for (int j=b;j<v;j++) for (int k=c;k<w;k++) {
            int offset=x*(k+z*j);
            Arrays.fill(voxels,offset+a,offset+u,(byte)color);
        }
    }

    // 四侧均从外面看，u 向右，v 向上，d 指向腔内。
    private void panel(int f,int a,int b,int d,int u,int v,int e,int color) {
        switch (f) {
            case 0 -> box(a,b,z-e,u,v,z-d,color);
            case 1 -> box(x-e,b,z-u,x-d,v,z-a,color);
            case 2 -> box(x-u,b,d,x-a,v,e,color);
            case 3 -> box(d,b,a,e,v,u,color);
            default -> throw new IllegalArgumentException();
        }
    }

    private void post(int a,int b,int c,int r,int h,int color) {
        box(a-r,b,c-r,a+r,b+h,c+r,color);
    }

    private void rim(int d,int b,int h,int t,int color) {
        for (int f=0;f<4;f++) panel(f,d,b,d,span(f)-d,b+h,d+t,color);
    }

    private int span(int f) { return (f&1)==0?x:z; }

    private void shoulder(int d,int b,int h,int cut,int color) {
        int r=Math.min(cut,Math.min(x,z)/2-d-1);
        box(d,b,d+r,x-d,b+h,z-d-r,color);
        for (int i=0;i<r;i++) {
            box(d+r-i,b,d+i,x-d-r+i,b+h,d+i+1,color);
            box(d+r-i,b,z-d-i-1,x-d-r+i,b+h,z-d-i,color);
        }
    }

    private void disc(int a,int b,int c,int r,int h,int color) {
        for (int i=-r;i<r;i++) {
            int w=(int)Math.round(Math.sqrt(r*r-(i+.5)*(i+.5)));
            box(a-w,b,c+i,a+w,b+h,c+i+1,color);
        }
    }

    private void handwheel(int a,int c,int r) {
        post(a,y-6,c,2,5,pipe);
        for (int i=0;i<32;i++) {
            double angle=i*Math.PI/16;
            int u=a+(int)Math.round(r*Math.cos(angle)),v=c+(int)Math.round(r*Math.sin(angle));
            post(u,y-3,v,1,2,valve);
        }
        box(a-r,y-3,c-1,a+r,y-1,c+1,valve);
        box(a-1,y-3,c-r,a+1,y-1,c+r,valve);
        post(a,y-2,c,2,1,EDGE);
    }

    private void frame() {
        shoulder(2,3,3,gas?9:3,BASE);
        shoulder(1,6,1,gas?9:2,TRIM);
        shoulder(2,7,6,gas?9:3,BASE);
        shoulder(3,13,2,gas?9:3,MID);
        shoulder(4,15,1,gas?9:3,DARK);
        if (!gas) {
            rim(3,y-14,8,6,BASE);
            rim(2,y-13,2,3,EDGE);
            rim(2,y-11,2,3,LINER);
            rim(3,y-6,2,6,WALL);
        }
        for (int a=8;a<x;a+=x-16) for (int c=8;c<z;c+=z-16) {
            post(a,0,c,7,3,DARK);
            post(a,3,c,6,2,EDGE);
            post(a,5,c,5,4,BASE);
            int r=switch (kind) {case POWER,ITEM->5; case LIQUID->4; case GAS->3;};
            post(a,9,c,r+1,y-19,TRIM);
            post(a,11,c,r,y-23,WALL);
            int bands=Math.max(1,(y-20)/(kind==Storage.Kind.ITEM?24:32));
            for (int j=0;j<=bands;j++) {
                int low=11+(y-26)*j/bands;
                post(a,low,c,r+2,5,BASE);
                post(a,low+1,c,r+2,3,EDGE);
                post(a,low+2,c,r+2,1,TRIM);
            }
            if (!gas) {
                post(a,y-12,c,7,8,TRIM);
                post(a,y-5,c,6,2,EDGE);
                post(a,y-3,c,4,1,WALL);
                post(a,y-2,c,2,1,BASE);
            }
        }
        for (int f=0;f<4;f++) {
            int w=span(f);
            for (int a=0;a<w;a+=16) {
                beam(f,a,6);
                if (!gas) beam(f,a,y-10);
            }
            panel(f,9,12,1,w-9,14,4,tier==4?LAMP:EDGE);
            if (tier==4) {
                panel(f,9,5,1,w-9,6,5,LAMP);
                panel(f,9,y-12,1,w-9,y-11,4,LAMP);
            }
            for (int side=0;side<2;side++) upright(f,side==0?8:w-8,side==0?1:-1);
        }
    }

    private void beam(int f,int a,int b) {
        panel(f,a+1,b,2,a+15,b+6,5,MID);
        panel(f,a+2,b+1,1,a+14,b+5,3,WALL);
        if (a>0 && a+16<span(f) && (kind==Storage.Kind.POWER || kind==Storage.Kind.ITEM)) {
            panel(f,a+3,b+1,1,a+13,b+5,3,BASE);
            for (int i=3;i<=12;i+=2) panel(f,a+i,b+2,1,a+i+1,b+5,2,DARK);
        } else for (int i=3;i<=11;i+=8) panel(f,a+i,b+2,1,a+i+2,b+4,2,BASE);
    }

    private void upright(int f,int a,int sign) {
        switch (tier) {
            case 0 -> {
                panel(f,a-3,8,1,a+3,y-7,5,TRIM);
                panel(f,a-1,8,0,a+1,y-7,2,MID);
                for (int b=8;b<y-9;b+=y-20) for (int i=0;i<3;i++)
                    panel(f,a-5,b+2*i,0,a+5,b+2*i+1,4,i==1?WALL:ROPE);
                for (int i=0;i<5;i++) {
                    int u=a+sign*(3+2*i);
                    panel(f,u-2,y-21+2*i,1,u+2,y-17+2*i,6,MID);
                }
            }
            case 1 -> {
                panel(f,a-4,11,2,a+4,y-11,7,BASE);
                for (int b=12;b<y-12;b+=7) {
                    int r=(b&1)==0?4:5;
                    panel(f,a-r,b,1,a+r,Math.min(b+6,y-12),4,MID);
                }
                for (int i=0;i<3;i++) panel(f,a-7+i,3+3*i,1,a+7-i,6+3*i,6,i==0?BASE:MID);
            }
            case 2 -> {
                panel(f,a-1,13,1,a+1,y-13,4,EDGE);
                for (int b:new int[]{9,16,y-16,y-9}) {
                    panel(f,a-3,b-2,1,a+3,b+2,5,BASE);
                    panel(f,a-1,b-1,0,a+1,b+1,2,SILVER);
                }
            }
            case 3 -> {
                panel(f,a-2,13,2,a+2,y-13,6,TRIM);
                panel(f,a-3,y-28,1,a+3,y-12,6,LINER);
                for (int b=y-26;b<y-12;b+=3) panel(f,a-3,b,0,a+3,b+1,3,EDGE);
            }
            case 4 -> {
                panel(f,a-2,10,1,a+2,y-10,5,BASE);
                panel(f,a-1,12,0,a+1,y-12,3,LAMP);
                for (int b=15;b<y-10;b+=16) panel(f,a-3,b,0,a+3,b+2,5,WALL);
            }
            case 5 -> {
                panel(f,a-1,12,1,a+1,y-12,6,EDGE);
                for (int b:new int[]{11,y-10}) {
                    panel(f,a-4,b-1,1,a+4,b+1,4,LINER);
                    panel(f,a-2,b-2,0,a+2,b+2,3,EDGE);
                    panel(f,a-1,b-1,0,a+1,b+1,1,LAMP);
                }
                for (int i=0;i<5;i++) {
                    int u=a+sign*3*i;
                    panel(f,u-2,y-19+i*2,1,u+2,y-10,5,WALL);
                    panel(f,u-2,y-19+i*2,0,u+2,y-18+i*2,4,EDGE);
                }
            }
            case 6 -> {
                for (int k=0;k<4;k++) {
                    int u=a+sign*(1+3*k),len=5+(k*7+f*3)%11;
                    panel(f,u-1,y-8-len,1,u+2,y-8,5,EDGE);
                    panel(f,u,y-12-len,1,u+1,y-8-len,3,FROST);
                }
            }
        }
    }

    // 串联的绝缘柱与铜排横跨整个顶面。正面电量表不写入单格电芯的状态。
    private void power() {
        for (int f=0;f<4;f++) {
            int w=span(f);
            panel(f,10,14,9,w-10,y-12,10,GLASS);
            for (int a=16;a<w-16;a+=16) {
                for (int u=a+2;u<a+16;u+=12) {
                    panel(f,u-1,15,2,u+1,y-13,9,TRIM);
                    panel(f,u,16,1,u+1,y-15,3,EDGE);
                    for (int b:new int[]{15,y-18}) panel(f,u-2,b,1,u+2,b+3,7,WALL);
                }
                panel(f,a+4,16,4,a+12,y-16,10,DARK);
                panel(f,a+5,17,4,a+11,y-17,6,LINER);
                for (int b=18;b<y-19;b+=4) panel(f,a+5,b,3,a+11,b+2,5,VOLT);
            }
            for (int b:new int[]{15,y-16}) {
                panel(f,9,b-1,3,w-9,b+1,9,pipe);
                panel(f,9,b,3,w-9,b+1,6,band);
            }
        }
        box(7,y-9,7,x-7,y-7,z-7,BASE);
        for (int a=16;a<x-16;a+=16) {
            box(a+1,y-8,13,a+15,y-5,z-13,MID);
            for (int c=15;c<z-16;c+=4) box(a+3,y-6,c,a+13,y-4,c+2,DARK);
            for (int c:new int[]{14,z-14}) {
                post(a+8,y-7,c,5,3,BASE);
                post(a+8,y-5,c,4,4,pipe);
                post(a+8,y-5,c,5,1,WALL);
                post(a+8,y-3,c,5,1,WALL);
            }
            box(a+6,y-3,16,a+10,y-1,z-16,TRIM);
            box(a+7,y-2,16,a+9,y-1,z-16,EDGE);
        }
        for (int c:new int[]{14,z-14}) {
            box(12,y-3,c-2,x-12,y-1,c+2,pipe);
            box(13,y-2,c-1,x-13,y-1,c+1,band);
        }
    }

    private void tank() {
        int a=x/2,c=z/2;
        for (int f=0;f<4;f++) {
            int w=span(f);
            int d=gas?7:5;
            panel(f,12,15,d,w-12,y-13,d+1,GLASS);
            for (int u:new int[]{12,w-12}){
                panel(f,u-2,14,d-2,u+2,y-13,d+4,BASE);
                panel(f,u-1,15,d-3,u+1,y-14,d,EDGE);
            }
            // 独立量管与刻线，气体填满腔体，读数只由管内色柱高度决定。
            if (f==0 || f==1) {
                panel(f,10,16,2,15,y-16,9,BASE);
                panel(f,11,17,1,13,y-17,3,METER);
                for (int b=17;b<y-17;b+=4) panel(f,13,b,1,((b-17)%16)==0?18:16,b+1,4,SILVER);
            }
            if (f==1 || f==2) {
                int u=w-12;
                panel(f,u-2,12,1,u+2,y-11,6,pipe);
                panel(f,u-1,13,1,u,y-12,3,band);
                int rings=(y-24+26)/27;
                for (int i=0;i<=rings;i++) {
                    int b=12+(y-26)*i/rings;
                    panel(f,u-3,b-1,1,u+3,b+2,7,BASE);
                    panel(f,u-3,b,0,u+3,b+1,5,EDGE);
                }
            }
        }
        if (!gas) {
            box(7,y-8,7,x-7,y-7,z-7,GLASS);
            for (int i:new int[]{13,x-13}) {
                box(i-2,y-9,8,i+2,y-4,z-8,BASE);
                box(i-1,y-4,8,i+1,y-3,z-8,EDGE);
            }
            for (int j:new int[]{12,z-12}) box(7,y-7,j-1,x-7,y-4,j+1,MID);
            int r=Math.min(16,(Math.min(x,z)-16)*9/25);
            box(11,y-6,c-2,x-11,y-3,c+2,pipe);
            for (int i:new int[]{11,x-11}) post(i,y-7,c,3,5,EDGE);
            disc(a,y-9,c,r,4,BASE);
            disc(a,y-6,c,r-2,2,MID);
            disc(a,y-5,c,r-4,1,EDGE);
            handwheel(a,c,r/2);
            return;
        }
        int bands=(y-32)/32;
        for (int i=1;i<=bands;i++) {
            int b=16+i*(y-32)/(bands+1);
            rim(3,b-2,4,4,BASE);
            rim(2,b-1,2,2,MID);
            for (int f=0;f<4;f++) {
                int u=span(f)/2;
                panel(f,u-3,b-3,1,u+3,b+3,5,EDGE);
                panel(f,u-1,b-1,0,u+1,b+1,3,BASE);
            }
        }
        shoulder(2,y-16,3,9,BASE);
        shoulder(2,y-14,2,9,EDGE);
        shoulder(3,y-12,2,8,WALL);
        shoulder(5,y-10,2,8,MID);
        shoulder(7,y-8,2,7,BASE);
        shoulder(9,y-6,2,6,TRIM);
        shoulder(11,y-5,1,5,WALL);
        for (int i=24;i<x-16;i+=16) box(i-2,y-5,11,i+2,y-3,z-11,MID);
        disc(a-9,y-6,c,7,3,BASE);
        disc(a-9,y-3,c,6,1,EDGE);
        disc(a-9,y-2,c,5,1,DARK);
        box(a-6,y-4,c-2,a+9,y-2,c+2,pipe);
        disc(a+9,y-6,c,6,2,MID);
        handwheel(a+9,c,6);
        panel(0,a-7,y-15,1,a+7,y-5,7,DARK);
        panel(0,a-6,y-14,0,a+6,y-6,2,EDGE);
        panel(0,a-5,y-13,0,a+5,y-7,1,WALL);
        for (int i=-4;i<5;i+=2) panel(0,a+i,y-9,0,a+i+1,y-8,1,DARK);
        panel(0,a-4,y-12,0,a+4,y-10,1,PANEL);
    }

    private void warehouse() {
        int gate=Math.min(3,x/16-2),left=((x/16-gate)/2)*16,right=left+gate*16;
        for (int f=0;f<4;f++) {
            int w=span(f);
            panel(f,11,14,9,w-11,y-12,14,DARK);
            for (int a=16;a<w-16;a+=16) {
                if (f==0 && a>=left && a<right) continue;
                for (int b=16;b<y-16;b+=16) {
                    panel(f,a+1,b,5,a+15,b+15,10,BASE);
                    panel(f,a+1,b+1,3,a+15,b+14,6,MID);
                    panel(f,a+2,b+2,2,a+14,b+13,5,tier==6?TRIM:CRATE);
                    for (int j=4;j<13;j+=4) panel(f,a+2,b+j,2,a+14,b+j+1,3,tier==6?FROST:SAND);
                    for (int u:new int[]{a+3,a+12}) panel(f,u,b+2,1,u+1,b+14,3,BASE);
                    panel(f,a+5,b+5,1,a+11,b+10,3,DARK);
                    panel(f,a+6,b+6,1,a+9,b+9,2,BIN);
                    panel(f,a+9,b+7,1,a+10,b+8,2,WALL);
                }
            }
        }
        panel(0,left,15,5,right,y-14,9,BASE);
        for (int b=16;b<y-16;b+=4) {
            panel(0,left+1,b,3,right-1,b+3,6,MID);
            panel(0,left+2,b+2,2,right-2,b+3,4,WALL);
        }
        for (int i:new int[]{left,right}) {
            panel(0,i-2,12,1,i+2,y-12,7,BASE);
            panel(0,i-1,13,1,i+1,y-11,2,EDGE);
        }
        for (int i=0;i<gate*5-1;i++) for (int j=0;j<3;j++) {
            int u=left+2+i*3+j;
            panel(0,u,y-18+j,1,u+3,y-17+j,4,(i&1)==0?DARK:EDGE);
        }
        // 卷帘的长条观察窗透出实装货架。与端口重叠的部分由端口整格替换。
        int sill=y-30;
        panel(0,left+2,sill,2,right-2,sill+10,14,BASE);
        panel(0,left+3,sill+1,2,right-3,sill+9,14,0);
        panel(0,left+3,sill+1,5,right-3,sill+9,6,GLASS);
        for (int u=left+15;u<right-3;u+=16)
            panel(0,u,sill+1,3,u+2,sill+9,8,LINER);
        box(8,y-8,7,x-8,y-6,z-7,BASE);
        for (int a=16;a<x-16;a+=16) {
            box(a+1,y-7,7,a+15,y-4,z-7,MID);
            box(a+2,y-5,8,a+14,y-3,z-8,WALL);
        }
        for (int a:new int[]{12,x-12}) {
            box(a-2,y-6,11,a+2,y-2,z-11,BASE);
            box(a-1,y-3,10,a+1,y-1,z-10,EDGE);
        }
        box(9,y-3,z/2-3,x-9,y-1,z/2+3,TRIM);
        box(x/2-8,y-3,z/2-6,x/2+8,y-1,z/2+6,BASE);
        for (int i=-1;i<=1;i++) box(x/2-4,y-2,z/2+3*i-1,x/2+4,y-1,z/2+3*i+1,EDGE);
    }

    private void status() {
        // 计量灯嵌在下梁内，不把虚拟原点画成一枚独立的控制方块。
        for (int f=0;f<4;f++) {
            int a=(span(f)/32)*16;
            if (kind==Storage.Kind.ITEM && f==0) {
                panel(f,a+1,4,0,a+15,15,4,TRIM);
                panel(f,a+3,5,0,a+13,14,1,0);
                panel(f,a+3,5,1,a+13,14,2,DARK);
            } else {
                panel(f,a+1,6,0,a+15,12,2,DARK);
                panel(f,a+2,7,0,a+14,11,2,LINER);
                panel(f,a+3,8,0,a+13,10,1,PANEL);
            }
        }
    }

    // 独立的小型接头以 +Z 为外法线，旋转到端口实际面向。蓝橙色圈的四角留在管道压环之外。
    void port(int mode,boolean active) {
        int mark=mode==1?IN:mode==2?OUT:LINER;
        box(0,0,0,16,16,14,BASE);
        box(0,0,13,16,16,15,MID);
        box(1,1,14,15,15,16,WALL);
        box(2,2,14,14,14,16,mark);
        if (mode==3) {
            // 沿方框每隔三像素换色，在转角处保持与单向接口相同的厚度
            for (int i=0;i<4;i++) {
                int a=2+i*3,b=a+3;
                int color=(i&1)==0?IN:OUT;
                box(a,2,14,b,4,16,color);
                box(16-b,12,14,16-a,14,16,color);
                box(12,a,14,14,b,16,color);
                box(2,16-b,14,4,16-a,16,color);
            }
        }
        box(4,4,14,12,12,16,0);
        box(4,4,13,12,12,14,BLACK);
        for (int x:new int[]{1,14}) for (int y:new int[]{1,14}) box(x,y,15,x+1,y+1,16,DARK);
        for (int j=0;j<3;j++) {
            int v=mode==1?6+j:8-j;
            if (mode==1 || mode==2) box(7-j,v,14,9+j,v+1,15,mark);
            if (active && mode!=0) box(3+4*j,13,15,5+4*j,14,16,BRIGHT);
        }
        if (mode==0) box(5,7,14,11,9,15,GREY);
    }

    void assemble() {
        frame();
        switch (kind) {
            case POWER -> power();
            case LIQUID,GAS -> tank();
            case ITEM -> warehouse();
        }
        status();
    }

    void socket(int a,int b,int c) {
        box(a,b,c,a+16,b+16,c+16,SOCKET);
    }
}
