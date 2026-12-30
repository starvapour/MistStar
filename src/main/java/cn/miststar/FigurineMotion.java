package cn.miststar;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.BitSet;

// 每个顶点有十六帧。只有包括首姿在内的全部坐标都相同，才共用一条轨迹。
record FigurineMotion(int[] moving,short[] poses,char[] refs) {
    static final int BUDGET=64*1024*1024;

    static DataInputStream open(String file) throws IOException {
        var stream=FigurineMotion.class.getResourceAsStream("/assets/miststar/figurines/"+file);
        if (stream==null) throw new FileNotFoundException(file);
        return new DataInputStream(new BufferedInputStream(stream));
    }

    // 用长整数预留完整网格的数组空间，随后才允许把文件中的计数用于数组长度。
    static int check(int faces,int header,boolean animated) throws IOException {
        int n=header&0x3fffffff;
        boolean shared=header>>>30==3;
        if (faces<0 || header>>>30==1 || n>faces || shared && n==0)
            throw new IOException("Invalid figurine face counts");
        long bytes=animated?140L*faces+(shared?12L:364L)*n:92L*faces;
        if (bytes>BUDGET) throw new IOException("Figurine mesh exceeds cache budget");
        return n;
    }

    static FigurineMotion read(DataInputStream in,int header,float[] base,boolean animated) throws IOException {
        boolean shared=(header>>>30)==3;
        int n=check(base.length/12,header,animated);
        if (!animated || n==0) return new FigurineMotion(new int[0],new short[0],null);
        if (!shared) {
            // 兼容老资源的绝对坐标和逐面差分流，内存中均按面、帧、角排列。
            int[] moving=new int[n];
            short[] poses=new short[n*180];
            byte[] delta=header<0?new byte[360]:null;
            for (int i=0;i<n;i++) {
                int face=moving[i]=face(in,base.length/12);
                if (delta==null) {
                    for (int j=0;j<180;j++) poses[i*180+j]=in.readShort();
                } else {
                    in.readFully(delta);
                    for (int v=0;v<4;v++)
                        decode(delta,v*90,base,face*12+v*3,poses,i*180+v*3,12);
                }
            }
            return new FigurineMotion(distinct(moving),poses,null);
        }
        // 新轨迹就地定义，随后只写两字节编号。每个模型单独编号，静态模式不读索引。
        int count=in.readInt();
        if (count<=0 || count>65535 || count>4*n) throw new IOException("Invalid trajectory count");
        if (140L*(base.length/12)+12L*n+108L*count>BUDGET)
            throw new IOException("Figurine trajectories exceed cache budget");
        int[] moving=new int[n];
        char[] refs=new char[4*n];
        // 帧内坐标连续，播放时只读相邻两段。
        int stride=count*3;
        short[] poses=new short[stride*16];
        byte[] delta=new byte[90];
        int next=0;
        for (int i=0;i<n;i++) {
            int face=moving[i]=face(in,base.length/12);
            for (int v=0;v<4;v++) {
                int id=in.readUnsignedShort();
                int p=face*12+v*3;
                if (id==65535) {
                    if (next==count) throw new IOException("Too many trajectories");
                    id=next++;
                    for (int c=0;c<3;c++) poses[id*3+c]=(short)(base[p+c]*65536f);
                    in.readFully(delta);
                    decode(delta,0,base,p,poses,id*3+stride,stride);
                } else {
                    if (id>=next) throw new IOException("Invalid trajectory index");
                    for (int c=0;c<3;c++)
                        if (poses[id*3+c]!=(short)(base[p+c]*65536f))
                            throw new IOException("Mismatched trajectory origin");
                }
                refs[4*i+v]=(char)id;
            }
        }
        if (next!=count) throw new IOException("Missing trajectories");
        return new FigurineMotion(distinct(moving),poses,refs);
    }

    // 正式资源按面号递增。旧资源允许乱序，仅出现逆序时才需要额外的判重表。
    private static int[] distinct(int[] moving) throws IOException {
        for (int i=1;i<moving.length;i++) if (moving[i]<=moving[i-1]) {
            var seen=new BitSet();
            for (int face:moving) {
                if (seen.get(face)) throw new IOException("Duplicate moving face");
                seen.set(face);
            }
            break;
        }
        return moving;
    }

    private static int face(DataInputStream in,int count) throws IOException {
        int index=in.readInt();
        if (index<0 || index>=count) throw new IOException("Invalid moving face index");
        return index;
    }

    // 每个顶点先放 45 个高字节，再放低字节。首姿用 2 的幂缩放，精确还原 short。
    private static void decode(byte[] delta,int start,float[] base,int origin,short[] poses,int offset,int step) {
        for (int c=0;c<3;c++) {
            int p=start+c*15;
            int value=(int)(base[origin+c]*65536f);
            for (int f=0;f<15;f++) {
                value+=(delta[p+f]<<8)|(delta[p+45+f]&255);
                poses[offset+c+f*step]=(short)value;
            }
        }
    }

    // 暗灯实体使用独立的逐帧缓冲，转换只在构造时发生。
    void copyTo(short[][] frames) {
        for (int i=0;i<moving.length;i++) {
            int start=moving[i]*12;
            if (start>=frames[0].length) continue;
            for (int f=1;f<16;f++) {
                if (refs==null) System.arraycopy(poses,i*180+(f-1)*12,frames[f],start,12);
                else for (int v=0;v<4;v++)
                    System.arraycopy(poses,refs[i*4+v]*3+(poses.length/16)*f,frames[f],start+3*v,3);
            }
        }
    }
}
