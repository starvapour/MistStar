package cn.miststar;

// 高度数组记录各柱最高方块上方的首格空气
record TramSpan(int left,int right,int y) {
    static final int MAX=40, CLEARANCE=10;

    static TramSpan find(int[] surface,int center) {
        TramSpan best=null;
        for (int y=surface[center]+48;y>surface[center];y--) {
            int a=center,b=center;
            while (a>0 && surface[a]<y) a--;
            while (b<surface.length-1 && surface[b]<y) b++;
            if (surface[a]<y || surface[b]<y) continue;
            // 较高一侧的根贴在崖壁内侧，同高时直接扎在崖顶
            if (surface[a]>y) a++;
            if (surface[b]>y) b--;
            int length=b-a;
            if (length<10 || length>MAX || best!=null && length<=best.right-best.left) continue;
            // 只看全跨最深处，允许岸边的缓坡靠近藤身
            for (int i=a+1;i<b;i++) if (y-surface[i]>CLEARANCE) {
                best=new TramSpan(a,b,y);
                break;
            }
        }
        return best;
    }

    // 两端保留根和垂弧，按跨距分配中间各段
    static int part(int i,int length) {
        if (i==0 || i==length) return i==0?0:8;
        return Math.clamp(Math.round(8f*i/length),1,7);
    }
}
