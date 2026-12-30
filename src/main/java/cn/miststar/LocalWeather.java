package cn.miststar;

import cn.miststar.weather.*;
import java.lang.ref.WeakReference;
import java.util.*;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.*;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.*;
import net.minecraft.server.level.*;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import static cn.miststar.weather.WeatherKind.*;

/** Server authority. Each observer has a separate snapshot; no global weather is changed. */
final class LocalWeather {
    static final Map<String,WeatherKind> REGIONS=Map.of(
            "tianzhu_mountain",BLIZZARD,"xiankong_mountain",VORTEX,"nuclear_wasteland",RADIATION,"wailing_gorge",RADIATION,
            "qiumo_desert",SANDSTORM,"gulong_rainforest",TORNADO,"abyss",OCEAN_STORM);
    static final Map<String,WeatherKind> MOONS=Map.of("shuanglin",METEOR,"gangli",FIRE_RAIN,"qingshang",MOON_STORM);
    private static final ResourceKey<net.minecraft.world.level.biome.Biome> CLOUD_VAULT=
            ResourceKey.create(Registries.BIOME,ResourceLocation.fromNamespaceAndPath("miststar","cloud_vault"));
    private static net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> surfaceBiome(Level w,BlockPos p) {
        var biome=w.getBiome(p);
        if (!biome.is(CLOUD_VAULT)) return biome;
        int y=Math.max(w.getSeaLevel(),Math.min(w.getMaxBuildHeight()-1,w.getHeight(Heightmap.Types.MOTION_BLOCKING,p.getX(),p.getZ())));
        return w.getBiome(p.atY(y));
    }
    private static final Map<ServerLevel,Map<Integer,WeakReference<Entity>>> sources=new WeakHashMap<>();
    private static final Map<ServerPlayer,Reading> latest=new WeakHashMap<>();
    record Reading(ResourceLocation dimension,BlockPos pos,WeatherSample sample,WeatherSample ambient,WeatherPhysics.Track track,boolean override) {}
    static BlockPos observation(ServerPlayer p) {
        return p.getVehicle() instanceof net.minecraft.world.entity.vehicle.Boat boat && boat.isInWater()
                ?p.blockPosition().above():p.blockPosition();
    }
    static WeatherSample current(ServerPlayer p) {
        var r=latest.get(p);
        return r!=null && observation(p).equals(r.pos) && p.level().dimension().location().equals(r.dimension)?r.sample:null;
    }
    record Packet(ResourceLocation dimension,byte[] levels,WeatherPhysics.Track track,boolean override) implements CustomPacketPayload {
        static final Type<Packet> TYPE = MiststarPayloads.type("weather");
        @Override public Type<Packet> type() { return TYPE; }
    }

    static void registerPayloads(PayloadRegistrar registrar) {
        registrar.playToClient(Packet.TYPE,StreamCodec.ofMember((s,b)->{
            b.writeResourceLocation(s.dimension);
            b.writeByteArray(s.levels);
            b.writeBoolean(s.track!=null);
            if (s.track!=null) {
                b.writeEnum(s.track.kind());
                b.writeBlockPos(s.track.origin());
                b.writeLong(s.track.born());
            }
            b.writeBoolean(s.override);
        },b->new Packet(b.readResourceLocation(),b.readByteArray(WeatherSample.KINDS.length),
                b.readBoolean()?new WeatherPhysics.Track(b.readEnum(WeatherKind.class),b.readBlockPos(),b.readLong()):null,
                b.readBoolean())),(s,ctx)->WeatherView.receive(s.dimension,s.levels,s.track,s.override));
    }

    static void register(ModContainer context) {
        NeoForge.EVENT_BUS.addListener(WeatherPhysics::tick);
        WeatherKind.register(context);
        NeoForge.EVENT_BUS.addListener((EntityJoinLevelEvent event)->{
            var e=event.getEntity();
            if (e instanceof net.minecraft.world.entity.LightningBolt bolt && event.getLevel() instanceof ServerLevel w)
                LunarWeather.natural(w,bolt);
            if (e instanceof WeatherSource && event.getLevel() instanceof ServerLevel w)
                sources.computeIfAbsent(w,k->new HashMap<>()).put(e.getId(),new WeakReference<>(e));
        });
        NeoForge.EVENT_BUS.addListener((EntityLeaveLevelEvent event)->{
            var e=event.getEntity();
            if (e instanceof WeatherSource && event.getLevel() instanceof ServerLevel w && sources.containsKey(w))
                sources.get(w).remove(e.getId());
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e)->latest.remove(e.getEntity()));
        NeoForge.EVENT_BUS.addListener((PlayerTickEvent.Post e)->{
            if (e.getEntity() instanceof ServerPlayer p) tick(p);
        });
    }
    static boolean outdoors(ServerLevel w,BlockPos p) {
        return w.hasChunkAt(p) && w.getHeight(Heightmap.Types.MOTION_BLOCKING,p.getX(),p.getZ())<=p.getY();
    }
    static boolean warm(ServerLevel w,BlockPos p) {
        int r=WARMTH.radius.get(),px=p.getX(),pz=p.getZ();
        int low=Math.max(p.getY()-3,w.getMinBuildHeight()),high=Math.min(p.getY()+2,w.getMaxBuildHeight()-1);
        var tree=Shore.block(ThawTree.ID);
        Predicate<BlockState> root=state->state.is(tree) && ThawTree.root(state);
        // 每个已加载区块只取一次。调色板可能保留已拆掉的树根，命中后仍按原圆柱查实
        for (int cx=(px-r)>>4;cx<=(px+r)>>4;cx++)
            for (int cz=(pz-r)>>4;cz<=(pz+r)>>4;cz++) {
                var chunk=w.getChunkSource().getChunkNow(cx,cz);
                if (chunk==null) continue;
                boolean standard=!w.isDebug() && chunk.getClass()==LevelChunk.class;
                for (int sy=low>>4;sy<=high>>4;sy++) {
                    var section=standard?chunk.getSection(w.getSectionIndexFromSectionY(sy)):null;
                    // 调试世界与自定义区块的可见方块不一定来自调色板
                    boolean direct=section!=null && section.getClass()==LevelChunkSection.class;
                    if (direct && (section.hasOnlyAir() || !section.maybeHas(root))) continue;
                    var pos=direct?null:new BlockPos.MutableBlockPos();
                    int y0=Math.max(low,sy<<4),y1=Math.min(high,(sy<<4)+15);
                    for (int x=Math.max(px-r,cx<<4);x<=Math.min(px+r,(cx<<4)+15);x++)
                        for (int z=Math.max(pz-r,cz<<4);z<=Math.min(pz+r,(cz<<4)+15);z++) {
                            int dx=x-px,dz=z-pz;
                            if (dx*dx+dz*dz>r*r) continue;
                            for (int y=y0;y<=y1;y++)
                                if (root.test(direct?section.getBlockState(x&15,y&15,z&15)
                                        :chunk.getBlockState(pos.set(x,y,z)))) return true;
                        }
                }
            }
        return false;
    }
    static WeatherSample at(ServerLevel w,BlockPos p) {
        return sample(w,p,false);
    }
    // 观察者在屋内仍能看到屋外的风暴，个人受力和湿润只读原来的露天采样
    static WeatherSample ambient(ServerLevel w,BlockPos p) {
        return sample(w,p,true).skyView();
    }
    static net.minecraft.world.level.biome.Biome.Precipitation precipitation(Level w,BlockPos p) {
        if (!w.isRaining() || w instanceof ServerLevel server && WeatherControl.area(server,p)!=null)
            return net.minecraft.world.level.biome.Biome.Precipitation.NONE;
        return surfaceBiome(w,p).value().getPrecipitationAt(p);
    }
    static boolean obscured(ServerLevel w,BlockPos p) {
        return precipitation(w,p)!=net.minecraft.world.level.biome.Biome.Precipitation.NONE || ambient(w,p).obscure();
    }
    static boolean nuclearRegion(net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> biome) {
        return biome.unwrapKey().map(key->key.location()).filter(id->id.getNamespace().equals("miststar"))
                .map(id->REGIONS.get(id.getPath())==RADIATION).orElse(false);
    }
    private static void nuclearField(ServerLevel w,BlockPos p,WeatherSample sample) {
        if (RADIATION.strength()<=0) return;
        if (Clearspace.sheltered(w,p) || BorderlandWisp.filters(w,p)) sample.shieldNuclearRadiation();
        else sample.exposeToNuclearRadiation();
    }
    private static WeatherSample sample(ServerLevel w,BlockPos p,boolean ambient) {
        var sample=new WeatherSample();
        if (!w.hasChunkAt(p)) return sample;
        var area=WeatherControl.area(w,p);
        if (area!=null) {
            var k=area.kind();
            boolean inNuclearRegion=PlanetEcology.nativeWorld(w) && nuclearRegion(surfaceBiome(w,p));
            if (k==DAWN_FOG && DawnFog.exposed(w,p)) sample.add(k,k.strength());
            else if (k!=null && !(inNuclearRegion && k==RADIATION) && (k==RADIATION || k==WARMTH || ambient && !Transit.lunar(w) || outdoors(w,p))) sample.add(k,k.strength());
            // 环境辐射独立于降水和晴天状态
            if (inNuclearRegion) nuclearField(w,p,sample);
            return sample;
        }
        if (Transit.lunar(w)) {
            var moon=MOONS.get(w.dimension().location().getPath());
            if (moon!=null && outdoors(w,p)) sample.add(moon,moon.at(w.getGameTime()));
            return sample;
        }
        if (!PlanetEcology.nativeWorld(w)) return sample;
        if (RADIATION.strength()>0 && SpireSkein.near(w,p) && !Clearspace.sheltered(w,p)) sample.add(RADIATION,RADIATION.strength());
        if (RADIATION.strength()>0 && GhostfireAnt.pulse(w,p) && !Clearspace.sheltered(w,p) && !BorderlandWisp.filters(w,p)) sample.add(RADIATION,RADIATION.strength());
        var biome=surfaceBiome(w,p);
        var region=biome.unwrapKey().map(key->key.location()).orElse(null);
        var kind=region!=null && region.getNamespace().equals("miststar")?REGIONS.get(region.getPath()):null;
        if (kind==RADIATION) nuclearField(w,p,sample);
        if (WARMTH.strength()>0 && biome.value().coldEnoughToSnow(p) && warm(w,p)) sample.add(WARMTH,WARMTH.strength());
        sample.add(DAWN_FOG,DawnFog.strength(w,p));
        if (!ambient && !outdoors(w,p)) return sample;
        if (w.isThundering() && w.isRainingAt(p)) sample.add(STAR_THUNDER,STAR_THUNDER.strength());
        if (kind!=null && kind!=RADIATION) sample.add(kind,kind.at(w.getGameTime()));
        if (kind==TORNADO && sample.get(TORNADO)==0) sample.add(CANOPY_RAIN,CANOPY_RAIN.at(w.getGameTime()));
        // 天气源独立采样，重叠时由客户端选定主导降水
        if (region!=null && region.getNamespace().equals("miststar")
                && (region.getPath().equals("rainbow_shelf") || region.getPath().equals("abyss"))
                && p.getY()<=w.getSeaLevel()+9 && sample.get(OCEAN_STORM)==0)
            sample.add(SEA_FOG,seaFog(w.getDayTime()));
        for (var ref:sources.getOrDefault(w,Map.of()).values()) {
            var e=ref.get();
            if (e==null || !e.isAlive() || e.level()!=w) continue;
            var source=(WeatherSource)e;
            var field=source.weatherKind();
            if (field==null || field.radius==null) continue;
            float edge=cloudEnvelope(e,p,field.radius.get());
            if (edge>0 && w.getEntity(e.getId())==e)
                sample.add(field,field.at(w.getGameTime())*edge*source.weatherStrength());
        }
        sample.warm();
        return sample;
    }
    // Keep the whole body and the surface below it inside the storm, then fade in three dimensions
    static float cloudEnvelope(Entity e,BlockPos p,int radius) {
        double dx=e.getX()-p.getX()-.5,dz=e.getZ()-p.getZ()-.5;
        double distance=dx*dx+dz*dz;
        if (distance>=radius*radius) return 0;
        double y=p.getY()+.5-e.getY();
        double vertical=Math.min((128+y)/32,(e.getBbHeight()+48-y)/48);
        if (vertical<=0) return 0;
        return (float)(Mth.smoothstep(Math.min(1,vertical))*Mth.smoothstep(Math.min(1,4*(1-Math.sqrt(distance)/radius))));
    }
    static float seaFog(long day) {
        int time=Math.floorMod(day+700,24000);
        return SEA_FOG.strength()*Mth.clamp(Math.min(time,2100-time)/350f,0,1);
    }
    static boolean wet(ServerLevel w,BlockPos p) {
        return WeatherControl.area(w,p)!=null?at(w,p).rain():w.isRainingAt(p) || PlanetEcology.nativeWorld(w) && at(w,p).rain();
    }
    static void tick(ServerPlayer p) {
        var w=p.serverLevel();
        var pos=observation(p);
        var dim=w.dimension().location();
        var old=latest.get(p);
        boolean override=WeatherControl.area(w,pos)!=null;
        boolean changed=old==null || !dim.equals(old.dimension) || old.override!=override;
        boolean active=p.isAlive() && !p.isSpectator() && (override || PlanetEcology.nativeWorld(w) || Transit.lunar(w));
        if (!active && old==null) return;
        if (!active || changed || (p.tickCount+p.getId())%5==0 || !old.pos.equals(pos)) {
            var s=active?at(w,pos):new WeatherSample();
            var view=active && !outdoors(w,pos) ? ambient(w,pos) : s.skyView();
            var track=active?WeatherPhysics.nearby(w,pos,view,changed?null:old.track):null;
            // 快速生成新区块时服务端可能降速，为活动中的局部气象保留客户端超时余量
            int heartbeat=override || view.present()?20:80;
            if (changed || !Objects.equals(track,old.track) || (p.tickCount+p.getId())%heartbeat==0 || !view.sameLevels(old.ambient))
                PacketDistributor.sendToPlayer(p, new Packet(dim,view.levels(),track,active && override));
            if (s.get(SEA_FOG)>.6f && p.getVehicle() instanceof net.minecraft.world.entity.vehicle.Boat
                    && p.getVehicle().isInWater() && (old==null || old.sample.get(SEA_FOG)<=.6f || (p.tickCount+p.getId())%80==0))
                Wildlife.award(p,"fog_sail");
            if (s.get(RADIATION)==0 || !RADIATION.effect.get().equals("miststar:radiation"))
                Radiation.clear(p);
            if (!active) { latest.remove(p); return; }
            old=new Reading(dim,pos,s,view,track,override);
            latest.put(p,old);
        }
        apply(p,old.sample);
    }
    static void apply(ServerPlayer p,WeatherSample s) {
        if (!p.isAlive() || p.isSpectator()) return;
        for (var kind:WeatherSample.KINDS) {
            float intensity=s.get(kind);
            if (intensity<=0) continue;
            if (kind==BLIZZARD || kind==VORTEX || kind==SANDSTORM || kind==TORNADO || kind==OCEAN_STORM || kind==METEOR || kind==FIRE_RAIN || kind==MOON_STORM)
                Wildlife.award(p,"extreme_weather");
            if (kind==RADIATION) {
                if (SiphonArmor.complete(p)) {
                    p.removeEffect(Radiation.EFFECT);
                    Wildlife.award(p,"radiation_suit_entry");
                    continue;
                }
                if (s.nuclearExposure() && LeadArmor.shield(p)) continue;
                Wildlife.award(p,"radiation_enjoy");
            }
            if (p.tickCount%kind.interval.get()!=0) continue;
            var id=ResourceLocation.tryParse(kind.effect.get());
            if (id!=null && !kind.effect.get().isBlank()) {
                var key=ResourceKey.create(Registries.MOB_EFFECT,id);
                BuiltInRegistries.MOB_EFFECT.getHolder(key).ifPresent(effect->{
                    var current=p.getEffect(effect);
                    if (effect.value()==Radiation.EFFECT.get() && current!=null && !current.isAmbient()) return;
                    if (!effect.value().isInstantenous())
                        p.addEffect(new MobEffectInstance(effect,kind.duration.get(),kind.amplifier.get(),true,false,true));
                });
            }
            float damage=kind.damageEntities.get()?kind.damage.get().floatValue():0;
            if (kind==RADIATION && s.nuclearExposure()) damage=Math.max(damage,RADIATION.nuclearDamage.get().floatValue());
            if (damage>0 && !p.getAbilities().invulnerable) p.hurt(p.damageSources().generic(),damage*intensity);
        }
    }
}
