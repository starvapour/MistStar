package cn.miststar.weather;

import java.util.Locale;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.ModContainer;

/** Stable TOML sections. Frequency and impact behaviour are separate from sustained exposure. */
public enum WeatherKind {
    BLIZZARD(1,0,18000,15300), VORTEX(1,0,14400,10800), SANDSTORM(1,0,9500,1340), OCEAN_STORM(1,0,13600,2460),
    TORNADO(1,0,22100,970), CLOUD_RAIN(.89,88,0,0), THUNDERHEAD(1,72,2100,1480),
    SEA_FOG(.92), RADIATION(1), WARMTH(1,4,0,0), METEOR(1,0,6400,2650),
    FIRE_RAIN(.8,0,4600,1700), MOON_STORM(1,0,5600,4200), CANOPY_RAIN(.58,0,7200,2460), STAR_THUNDER(1),
    DAWN_FOG(1,12,0,0);

    public final String key;
    private final double base;
    private final int range,cycle,length;
    public ModConfigSpec.BooleanValue enabled,damageEntities,moveEntities,breakBlocks,igniteFire;
    public ModConfigSpec.DoubleValue windForce,nuclearDamage;
    public ModConfigSpec.DoubleValue intensity,damage;
    public ModConfigSpec.IntValue interval,amplifier,duration,radius,period,window,chance,leadProtectionSeconds;
    public ModConfigSpec.ConfigValue<String> effect;

    WeatherKind(double base) { this(base,0,0,0); }
    WeatherKind(double base,int range,int cycle,int length) {
        key=name().toLowerCase(Locale.ROOT);
        this.base=base;
        this.range=range;
        this.cycle=cycle;
        this.length=length;
    }
    public static void register(ModContainer context) {
        var b=new ModConfigSpec.Builder();
        var updated=b.comment("Old default cloud radii migrated once. Leave true to keep manual radius choices.").define("skyRadiiUpdated",false);
        for (var kind:values()) kind.configure(b);
        context.registerConfig(ModConfig.Type.SERVER,b.build(),"miststar-weather.toml");
        // Existing saves retain explicit custom distances and all safety settings
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStartingEvent event)->{
            if (updated.get()) return;
            if (CLOUD_RAIN.radius.get()==24) CLOUD_RAIN.radius.set(CLOUD_RAIN.range);
            if (THUNDERHEAD.radius.get()==34) THUNDERHEAD.radius.set(THUNDERHEAD.range);
            updated.set(true);
            updated.save();
        });
    }
    private void configure(ModConfigSpec.Builder b) {
        b.push(key);
        enabled=b.define("enabled",true);
        intensity=b.comment("Strength at the center. Zero disables this weather.").defineInRange("intensity",base,0,1.0);
        if (range>0) radius=b.defineInRange("radius",range,1,this==WARMTH?8:this==DAWN_FOG?16:128);
        if (cycle>0) {
            period=b.comment("Ticks per cycle.").defineInRange("periodTicks",cycle,100,2400000);
            window=b.comment("Typical active ticks. Varies by up to 20% of the shorter interval. 0 never, >= period always.").defineInRange("activeTicks",length,0,2400000);
        }
        if (this==METEOR || this==MOON_STORM || this==THUNDERHEAD || this==VORTEX || this==OCEAN_STORM)
            chance=b.comment("One event attempt per this many seconds on average.").defineInRange("oneInSeconds",this==METEOR?35:this==MOON_STORM?4:18,1,3600);
        damageEntities=b.comment("Allow direct damage from this weather, including impacts.").define("damageEntities",false);
        moveEntities=b.comment("Allow this weather to push exposed living entities.").define("moveEntities",false);
        breakBlocks=b.comment("Allow this weather to erode loose exposed surface blocks or ice at impact.").define("breakBlocks",false);
        if (this==STAR_THUNDER || chance!=null && this!=METEOR)
            igniteFire=b.comment("Use vanilla lightning fire for this weather, including nearby ignition and later flashes. Requires doFireTick.").define("igniteFire",true);
        if (this==RADIATION) {
            leadProtectionSeconds=b.comment("Seconds of Nuclear Continent exposure covered by a full, undamaged lead suit.")
                    .defineInRange("leadProtectionSeconds",900,1,86400);
            nuclearDamage=b.comment("Nuclear Continent Wasteland exposure damage per interval. Zero disables this source of damage.")
                    .defineInRange("nuclearDamage",1.,0.,100.);
        }
        windForce=b.defineInRange("windForce",.12,0.,.8);
        interval=b.comment("Player exposure interval in ticks.").defineInRange("intervalTicks",20,5,72000);
        damage=b.comment("Extra periodic damage in health points. Zero leaves impact rules unchanged.").defineInRange("damage",0.,0.,100.);
        effect=b.comment("Namespaced status effect ID. Empty disables the effect.").define("effect",this==RADIATION?"miststar:radiation":"");
        amplifier=b.defineInRange("amplifier",0,0,255);
        duration=b.defineInRange("durationTicks",this==RADIATION?120:45,1,72000);
        b.pop();
    }
    public float strength() { return enabled.get()?intensity.get().floatValue():0; }
    public float at(long time) {
        float f=strength();
        if (f==0 || period==null) return f;
        int cycle=period.get(),span=window.get();
        if (span>=cycle) return f;
        if (span==0) return 0;
        // Derive each spell from elapsed world ticks so reloading and teleporting never restart it.
        long shifted=time+key.hashCode();
        int phase=Math.floorMod(shifted,cycle);
        int margin=Math.min(span,cycle-span)/5;
        if (margin>0) {
            long h=Math.floorDiv(shifted,cycle)*0x9E3779B97F4A7C15L+key.hashCode();
            span+=Math.floorMod(h^(h>>>32),2*margin+1)-margin;
        }
        return f*Mth.clamp(Math.min(phase+1,span-phase)/(float)Math.min(90,Math.max(1,span/6)),0,1);
    }
}
