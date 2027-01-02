package cn.miststar;

import java.nio.file.Files;
import java.nio.file.Path;

public final class StartupTest {
    private static void testTramSpan() {
        int[] h=new int[48];
        java.util.Arrays.fill(h,70);
        if (TramSpan.find(h,24)!=null) throw new AssertionError("flat");
        for (int length:new int[]{10,17,26,40}) {
            int a=24-length/2,b=a+length;
            java.util.Arrays.fill(h,70);
            h[a]=80;
            h[b]=91;
            if (TramSpan.find(h,24)!=null) throw new AssertionError("exactly ten blocks");
            h[a]=81;
            var span=TramSpan.find(h,24);
            var expected=length==10?null:new TramSpan(a,b-1,81);
            if (!java.util.Objects.equals(span,expected)) throw new AssertionError("uneven banks "+span);
            h[b]=81;
            java.util.Arrays.fill(h,a+1,b,79);
            h[a+2]=70;
            if (!new TramSpan(a,b,81).equals(TramSpan.find(h,24))) throw new AssertionError("off-center depth "+length);
            h[a+2]=71;
            if (TramSpan.find(h,24)!=null) throw new AssertionError("shallow");
        }
        for (int len=8;len<=40;len++) for (int i=1;i<len;i++) {
            int part=TramSpan.part(i,len);
            if (part<1 || part>7 || part-TramSpan.part(i-1,len)>1) throw new AssertionError("vine segment");
        }
        System.out.println("Tram Vine: shallow, off-center, uneven and 10-40 block spans OK");
    }

    public static void main(String[] args) throws Exception {
        testGrove();
        testTramSpan();
        testAuk();
        for (int i=0;i<=40;i++) {
            var g=AnimalGeometry.grazing(i/40F);
            double hoof=8+10*Math.sin(g.lean())+5*Math.cos(g.step())+11*Math.cos(g.lower());
            if (Math.abs(hoof-24)>.001) throw new AssertionError("Floating foreleg");
            if (i==0 && (g.headY()!=-5 || g.headZ()!=-8)) throw new AssertionError("Idle head");
            if (i==40) {
                double nose=g.headY()+8.4*Math.sin(1.17)+2.5*Math.cos(1.17);
                if (Math.abs(nose-24)>.15) throw new AssertionError("Muzzle height "+nose);
            }
        }
        var field=new StringBuilder();
        for (String kind : new String[]{"leafback","sunback","stonehide","volt_runner","night_cat","white_ridge","leaper"}) {
            var seen=new java.util.HashSet<String>();
            seen.add("");
            int count=0;
            for (var part : FieldGeometry.model(kind)) {
                if (!seen.contains(part.parent()) || !seen.add(part.id()) || part.boxes().isEmpty())
                    throw new AssertionError(kind+" joint "+part.id());
                for (var b : part.boxes()) {
                    if (2*(b.w()+b.d())>64 || b.h()+b.d()>64 || b.tile()<0 || b.tile()>=16 ||
                            Math.min(b.w(),Math.min(b.h(),b.d()))<=0) throw new AssertionError(kind+" UV "+b);
                    field.append(kind+","+part.id()+","+part.parent()+","+part.x()+","+part.y()+","+part.z()+","
                            +part.pitch()+","+part.yaw()+","+part.roll()+","+b.tile()+","+b.x()+","+b.y()+","
                            +b.z()+","+b.w()+","+b.h()+","+b.d()+"\n");
                    count++;
                }
            }
            if (!seen.contains("body") || !seen.contains("tail0")) throw new AssertionError(kind);
            System.out.println(kind+" geometry: "+count+" cuboids");
        }
        Files.writeString(Path.of(args[0],"field-shape.csv"),field);
        // Numeric model snapshot for offline inspection, never packaged with the mod.
        var geometry = new StringBuilder();
        int pieces=0;
        for (var part : RoostGeometry.SECTIONS) {
            for (var b : part.boxes()) {
                if (Math.max(b.w(),b.d())*12>256 || Math.min(b.w(),b.d())*12>128 || b.h()*8>128
                        || Math.min(b.w(),b.d())*12<.5 || b.h()*8<.5 || b.tile()<0 || b.tile()>=16)
                    throw new AssertionError("Roost UV overflow "+b);
                if (b.tile()==0 && (Math.abs(b.x())*12>512 || Math.abs(b.z())*12>512
                        || Math.abs(b.max(0))*12>512 || Math.abs(b.max(2))*12>512))
                    throw new AssertionError("Roost back UV overflow "+b);
                geometry.append(part.id()).append(",").append(part.x()).append(",").append(part.y())
                        .append(",").append(part.z()).append(",").append(part.yaw()).append(",")
                        .append(b.tile()).append(",").append(b.x()).append(",").append(b.y()).append(",")
                        .append(b.z()).append(",").append(b.w()).append(",").append(b.h()).append(",").append(b.d()).append("\n");
                pieces++;
            }
        }
        Files.writeString(Path.of(args[0],"roost-shape.csv"),geometry);
        System.out.println("Roost geometry: "+pieces+" cuboids");
        Path dir = Files.createTempDirectory(Path.of(args[0]), "startup-");
        Path file = dir.resolve("miststar-startup.properties");
        if (!StartupSettings.adminFeatherEnabled(dir)) throw new AssertionError("Default must be on");
        if (!Files.readString(file).trim().equals("enableAdminFeather=true")) throw new AssertionError("Missing default");
        Files.writeString(file, "");
        if (!StartupSettings.adminFeatherEnabled(dir)) throw new AssertionError("Missing key must default to on");
        Files.writeString(file, "enableAdminFeather=true\n");
        if (!StartupSettings.adminFeatherEnabled(dir)) throw new AssertionError("Cannot enable admin feather");
        Files.writeString(file, "enableAdminFeather=false\n");
        if (StartupSettings.adminFeatherEnabled(dir)) throw new AssertionError("Cannot disable admin feather");
    }

    private static void testAuk() {
        var names = new java.util.HashSet<String>();
        for (var part : AnimalGeometry.AUK) {
            if (!names.add(part.name())) throw new AssertionError("Duplicate joint");
            for (var box : part.boxes()) {
                if (box.tile()<0 || box.tile()>=16 || 2*(box.w()+box.d())>32 || box.h()+box.d()>32)
                    throw new AssertionError("Out of atlas: "+box);
                if (part.y()+box.y()+box.h()>24) throw new AssertionError("Below ground: "+box);
                if (part.name().equals("vent") && box.z()>0) {
                    float outlet = (part.x()+box.x()+box.w()/2F)*AnimalGeometry.AUK_SCALE/16;
                    if (Math.abs(outlet-.43F)>.03F) throw new AssertionError("Exhaust alignment");
                }
            }
        }
        if (!names.containsAll(java.util.List.of("head","eye","body","fold","wing","vent","foot","tail")))
            throw new AssertionError("Missing auk joint");
    }

    private static void testGrove() {
        int total = 0;
        for (int seed = 0; seed < 1000; seed++) {
            var rng = new java.util.Random(seed * 0x9e3779b97f4a7c15L);
            var sites = GroveLayout.plan(rng::nextInt, (x,z) -> true);
            if (sites.size() < 3 || sites.size() > 8) throw new AssertionError("Invalid grove size");
            total += sites.size();
            for (var a : sites) {
                if (a.x()*a.x()+a.z()*a.z() > 64) throw new AssertionError("Outside grove");
                for (var b : sites) {
                    if (a == b) continue;
                    int dx = a.x()-b.x(), dz = a.z()-b.z();
                    if (dx*dx+dz*dz < 16) throw new AssertionError("Crowded trees");
                }
            }
            if (!GroveLayout.plan(rng::nextInt, (x,z) -> z == 0 && (x == 0 || x == 6)).isEmpty())
                throw new AssertionError("Insufficient space should cancel grove");
        }
        System.out.println("Grove layout: 1000 seeds, " + total + " trees on flat seabeds");
    }
}
