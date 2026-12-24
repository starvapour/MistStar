package cn.miststar.weather;

import static cn.miststar.weather.WeatherKind.*;
import net.minecraft.util.Mth;

/** At most one contribution per kind per location, independent of entity iteration order. */
public final class WeatherSample {
    public static final WeatherKind[] KINDS=WeatherKind.values();
    private final byte[] strengths=new byte[KINDS.length];
    // 仅服务端结算核大陆伤害需要来源，客户端仍共用辐射强度
    private boolean nuclearExposure,nuclearShielded;
    public void shieldNuclearRadiation() { nuclearShielded=true; }
    // 只给观察者同步尘带，不能让天空强度回流到个人伤害和状态。
    public WeatherSample skyView() {
        if (!nuclearShielded) return this;
        var view=new WeatherSample();
        System.arraycopy(strengths,0,view.strengths,0,strengths.length);
        view.add(RADIATION,RADIATION.strength());
        return view;
    }
    public void exposeToNuclearRadiation() {
        nuclearExposure=true;
        add(RADIATION,RADIATION.strength());
    }
    public boolean nuclearExposure() { return nuclearExposure; }
    public void add(WeatherKind k,float f) {
        int level=Mth.clamp(Math.round(100*f),0,100);
        if (level>strengths[k.ordinal()]) strengths[k.ordinal()]=(byte)level;
    }
    public float get(WeatherKind k) { return strengths[k.ordinal()]*.01f; }
    public boolean present() {
        for (byte level:strengths) if (level!=0) return true;
        return false;
    }
    public boolean sameLevels(WeatherSample other) { return java.util.Arrays.equals(strengths,other.strengths); }
    public void warm() {
        strengths[BLIZZARD.ordinal()]= (byte)Math.round(strengths[BLIZZARD.ordinal()]*(1-.78f*get(WARMTH)));
    }
    public boolean thunder() { return get(THUNDERHEAD)>0 || get(VORTEX)>0 || get(OCEAN_STORM)>0; }
    public boolean rain() { return thunder() || get(CANOPY_RAIN)>0 || get(CLOUD_RAIN)>0 || get(TORNADO)>0; }
    public boolean obscure() {
        return rain() || get(STAR_THUNDER)>0 || get(BLIZZARD)>.58f || get(SANDSTORM)>.58f || get(DAWN_FOG)>.58f;
    }
    public byte[] levels() { return strengths.clone(); }
}
