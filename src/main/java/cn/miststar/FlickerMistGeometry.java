package cn.miststar;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Render-only mist cards and local arcs. Model origin stays fixed; forward is -Z and +Y is down. */
public final class FlickerMistGeometry {
    private FlickerMistGeometry() {}
    public static final int ATLAS=128, CYCLE=48;
    public static final String BASE_TEXTURE="miststar:textures/entity/flicker_mist.png";
    public static final String GLOW_TEXTURE="miststar:textures/entity/flicker_mist_glow.png";
    public record Vec(float x,float y,float z) {
        public Vec plus(Vec b){return new Vec(x+b.x,y+b.y,z+b.z);}
        public Vec minus(Vec b){return new Vec(x-b.x,y-b.y,z-b.z);}
        public Vec scale(float a){return new Vec(x*a,y*a,z*a);}
        public float dot(Vec b){return x*b.x+y*b.y+z*b.z;}
        public Vec cross(Vec b){return new Vec(y*b.z-z*b.y,z*b.x-x*b.z,x*b.y-y*b.x);}
    }
    public record Tile(int x,int y,int w,int h) {
        public float u(int i) {return (x+.5f+(w-1)*i)/ATLAS;}
        public float v(int i) {return (y+.5f+(h-1)*i)/ATLAS;}
    }
    public enum Kind {
        CLOUD(new Tile(2,2,44,34),false),
        VAPOUR(new Tile(49,2,44,32),false),
        VEIL(new Tile(2,39,45,32),false),
        SPINDRIFT(new Tile(2,74,40,28),false),
        BODY(new Tile(48,73,48,36),false),
        TRAIL(new Tile(51,39,64,24),false),
        SPARK_1(new Tile(2,2,36,24),true),
        SPARK_2(new Tile(41,2,30,24),true),
        SPARK_3(new Tile(73,2,37,21),true);
        public final Tile tile;
        public final boolean overlay;
        Kind(Tile tile,boolean overlay){this.tile=tile;this.overlay=overlay;}
    }
    /** a,b,c,d are top-left, top-right, bottom-right and bottom-left texture corners. */
    public record Card(Kind kind,Vec center,Vec a,Vec b,Vec c,Vec d,float alpha) {
        public Vec normal(){
            Vec n=b.minus(a).cross(c.minus(a));return n.scale(1/(float)Math.sqrt(n.dot(n)));
        }
    }
    private static float cap(float f){return Float.isFinite(f)?Math.min(1,Math.max(0,f)):0;}
    private static float sin(double p){return (float)Math.sin(p);}
    private static Card card(Kind k,float x,float y,float z,float w,float h,float yaw,float pitch,float roll,float opacity){
        Vec o=new Vec(x,y,z);
        var sx=sin(yaw);var cx=sin(yaw+Math.PI/2);
        var sy=sin(pitch);var cy=sin(pitch+Math.PI/2);
        var sz=sin(roll);var cz=sin(roll+Math.PI/2);
        Vec u=new Vec(cx*cz+sx*sy*sz,cy*sz,-sx*cz+cx*sy*sz).scale(w/2);
        Vec v=new Vec(-cx*sz+sx*sy*cz,cy*cz,sx*sz+cx*sy*cz).scale(h/2);
        return new Card(k,o,o.minus(u).minus(v),o.plus(u).minus(v),o.plus(u).plus(v),o.minus(u).plus(v),cap(opacity));
    }
    private static float pulse(float age,float start,float span){
        float t=(age-start)/span;
        return t<=0||t>=1?0:sin(Math.PI*t);
    }
    /** Obtain the full pose without mutating the entity, its velocity or the world. Trail and arcs are visual weights. */
    public static List<Card> frame(float ticks,float trail,float arcs){
        float t=Float.isFinite(ticks)?(ticks%CYCLE+CYCLE)%CYCLE:0;
        double phase=2*Math.PI*t/CYCLE;
        float q=sin(phase),r=sin(phase+Math.PI/2);
        float speed=cap(trail);
        float flick=cap(arcs);
        // The dense mist core is pinned at x=z=0. Other vanes shift less than one pixel.
        List<Card> list=new ArrayList<>();
        list.add(card(Kind.CLOUD,0,.18f*q,0,17.8f+.9f*q,11.8f+.55f*r,.18f+.19f*q,.17f,.18f+.07f*r,.49f+.05f*q));
        list.add(card(Kind.VAPOUR,-.48f*r,-.25f,.38f*q,18.25f-.52f*q,12.8f+.73f*q,1.39f+.15f*r,-.23f,.10f-.04f*q,.48f+.05f*r));
        list.add(card(Kind.VEIL,.18f*q,.13f,1.2f,18.1f,13.9f+.44f*r,-.34f+.14f*q,1.20f,.19f,.44f));
        list.add(card(Kind.SPINDRIFT,.61f+.31f*q,.73f,1.0f,17.4f,14.4f,.19f,.79f,-.27f,.61f));
        list.add(card(Kind.SPINDRIFT,-.84f,-.54f,-.71f,16.7f,14.3f,1.03f,-.61f,.23f,.53f));
        list.add(card(Kind.BODY,.21f*q,.19f*r,.06f,19.6f+.76f*q,13.4f+.42f*r,0,0,0,.74f+.05f*q));
        float tr=Math.max(pulse(t,7,5),pulse(t,28,5))*speed;
        if(tr>0){
            list.add(card(Kind.TRAIL,.1f,1.15f,8.1f+3.4f*tr,22f+7f*tr,9.05f,1.57f,-.09f,.06f,tr*.56f));
            list.add(card(Kind.TRAIL,0,0,8.5f+3.1f*tr,20f+7f*tr,6.8f,1.57f,1.1f,-.08f,tr*.32f));
        }
        float a=pulse(t,2,5)*flick,b=pulse(t,15,5)*flick,c=pulse(t,35,5)*flick;
        if(a>0) list.add(card(Kind.SPARK_1,-2.1f,-1.5f,-1.6f,7.75f,4.9f,.28f,.20f,-.38f,a*.62f));
        if(b>0) list.add(card(Kind.SPARK_2,2.4f,1.35f,1.55f,8.6f,4.55f,1.19f,.08f,.21f,b*.57f));
        if(c>0) list.add(card(Kind.SPARK_3,1.6f,-2.1f,-2.46f,9.4f,4.7f,-.52f,.22f,.01f,c*.56f));
        return List.copyOf(list);
    }
    /** A soft central camera-facing particle under the fixed three-dimensional wisps. */
    public static Card orient(Card card,Vec eye) {
        if(card.kind!=Kind.BODY)return card;
        float len=(float)Math.sqrt(eye.dot(eye));
        if(len<.001f)return card;
        Vec look=eye.scale(1/len);
        Vec u=look.cross(new Vec(0,1,0));
        if(u.dot(u)<.001f)u=new Vec(1,0,0);
        u=u.scale(1/(float)Math.sqrt(u.dot(u)));
        Vec v=u.cross(look);v=v.scale(1/(float)Math.sqrt(v.dot(v)));
        Vec w=card.b.minus(card.a),h=card.d.minus(card.a),o=card.center;
        u=u.scale((float)Math.sqrt(w.dot(w))*.5f);
        v=v.scale((float)Math.sqrt(h.dot(h))*.5f);
        return new Card(card.kind,o,o.minus(u).minus(v),o.plus(u).minus(v),o.plus(u).plus(v),o.minus(u).plus(v),card.alpha);
    }

    /** Fade transparent mist cards towards edge-on to avoid hard planar seams. */
    public static float viewerAlpha(Card card,Vec eye) {
        if(card.kind.overlay || card.kind==Kind.TRAIL)return card.alpha;
        Vec ray=eye.minus(card.center);float length=(float)Math.sqrt(ray.dot(ray));
        if(length<1e-5f)return card.alpha;
        float z=Math.abs(ray.dot(card.normal())/length);
        return card.alpha*(.10f+.90f*Math.min(1,z*1.30f));
    }
    public static List<Card> backToFront(List<Card> cards,boolean overlay,Vec eye) {
        return cards.stream().filter(c->c.kind.overlay==overlay).sorted(
            Comparator.comparingDouble((Card c)->{
                Vec d=c.center.minus(eye);return d.dot(d);
            }).reversed()).toList();
    }
}
