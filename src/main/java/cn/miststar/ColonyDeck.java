package cn.miststar;

import static cn.miststar.HiveShape.N;
import java.util.ArrayList;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class ColonyDeck extends MovingDeck {
    private static final double CELL=(double)EclipseColony.WIDTH/N;
    private static final AABB[][] COLUMNS=load();

    ColonyDeck(EclipseColony owner) { super(owner); }

    private static AABB[][] load() {
        var result=new AABB[N*N][];
        for (int k=0;k<N*N;k++) {
            long bits=0;
            for (int y=0;y<HiveShape.H;y++) if (HiveShape.at(k%N,y,k/N)>=0) bits|=1L<<y;
            if (bits==0) continue;
            var boxes=new ArrayList<AABB>();
            double x=(k%N-N/2)*CELL,z=(k/N-N/2)*CELL;
            while (bits!=0) {
                int bottom=Long.numberOfTrailingZeros(bits);
                int top=bottom+Long.numberOfTrailingZeros(~(bits>>>bottom));
                boxes.add(new AABB(x,bottom*CELL,z,x+CELL,top*CELL,z+CELL));
                bits&= -1L<<top;
            }
            result[k]=boxes.toArray(AABB[]::new);
        }
        return result;
    }

    @Override AABB place(float yaw) { return owner.getBoundingBox(); }
    private static int cell(double offset) {
        return Mth.clamp(Mth.floor(offset/CELL)+N/2,0,N-1);
    }

    Vec3 contact(Vec3 point) {
        var local=point.subtract(owner.position());
        var column=COLUMNS[cell(local.z)*N+cell(local.x)];
        if (column==null) column=COLUMNS[(N/2)*N+N/2];
        var box=column[0];
        double y=Mth.clamp(local.y,box.minY,box.maxY);
        for (int i=1;i<column.length;i++) {
            double next=Mth.clamp(local.y,column[i].minY,column[i].maxY);
            if (Math.abs(next-local.y)<Math.abs(y-local.y)) y=next;
        }
        return owner.position().add(Mth.clamp(local.x,box.minX,box.maxX),y,Mth.clamp(local.z,box.minZ,box.maxZ));
    }

    @Override public Vec3 clip(Vec3 from,Vec3 to,float padding) {
        var a=from.subtract(origin);
        var b=to.subtract(origin);
        // 按行裁剪长斜线，只访问穿过的窄带
        int z1=cell(Math.min(a.z,b.z)-padding),z2=cell(Math.max(a.z,b.z)+padding);
        double dx=b.x-a.x,dz=b.z-a.z;
        double best=Double.POSITIVE_INFINITY;
        Vec3 nearest=null;
        for (int z=z1;z<=z2;z++) {
            double low=(z-N/2)*CELL-a.z;
            double x0=a.x,x1=b.x;
            if (dz!=0) {
                x0=a.x+dx*Mth.clamp((low-padding)/dz,0,1);
                x1=a.x+dx*Mth.clamp((low+CELL+padding)/dz,0,1);
            }
            int last=cell(Math.max(x0,x1)+padding);
            for (int x=cell(Math.min(x0,x1)-padding);x<=last;x++) {
                var column=COLUMNS[z*N+x];
                if (column==null) continue;
                for (var part:column) {
                    var box=padding==0?part:part.inflate(padding);
                    if (box.contains(a)) return from;
                    var hit=box.clip(a,b);
                    if (hit.isPresent() && a.distanceToSqr(hit.get())<best) {
                        nearest=hit.get();
                        best=a.distanceToSqr(nearest);
                    }
                }
            }
        }
        return nearest==null?null:nearest.add(origin);
    }

    @Override void intersect(AABB query,Hits hits) {
        int x1=cell(query.minX-origin.x), x2=cell(query.maxX-origin.x);
        int z1=cell(query.minZ-origin.z), z2=cell(query.maxZ-origin.z);
        for (int z=z1;z<=z2;z++) for (int x=x1;x<=x2;x++) {
            var column=COLUMNS[z*N+x];
            if (column==null) continue;
            for (var local:column) {
                if (local.maxY+origin.y<=query.minY || local.minY+origin.y>=query.maxY) continue;
                var part=local.move(origin);
                if (part.intersects(query)) hits.add(part);
            }
        }
    }
}
