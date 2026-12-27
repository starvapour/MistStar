package cn.miststar;

import net.neoforged.neoforge.client.event.ClientTickEvent;
import cn.miststar.mixin.BossBars;
import java.util.Objects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;
import net.neoforged.neoforge.event.AddPackFindersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class MistMusic {
    public static final ResourceLocation MENU_PACK=ResourceLocation.parse("miststar:resourcepacks/menu_music");

    @SubscribeEvent
    public static void menuPack(AddPackFindersEvent event) {
        event.addPackFinders(MENU_PACK,PackType.CLIENT_RESOURCES,Component.translatable("pack.miststar.menu_music"),
                PackSource.BUILT_IN,false,Pack.Position.BOTTOM);
    }

    private static final RandomSource random=RandomSource.create();
    private static SoundInstance track;
    private static String battle;
    private static net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> playingIn;
    private static String last="",lastCocoon="";
    private static final java.util.Set<SoundInstance> records=java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

    private static String choose(Minecraft mc) {
        var level=mc.level;
        var pos=mc.player.blockPosition();
        String biome=Transit.lunar(level)?level.dimension().location().getPath()
                :level.getBiome(pos).unwrapKey().orElseThrow().location().getPath();
        int moons=0;
        for (var moon : Orbits.values()) {
            var point=moon.at(level.getDayTime()/24000.,level.getSunAngle(0));
            if (point.elevation()>.1 && point.phase()!=8) moons++;
        }
        var scene=new Soundscape.Scene(biome,pos.getY()-level.getSeaLevel(),mc.player.isUnderWater(),
                !level.canSeeSky(pos),level.isNight(),level.isRaining(),moons);
        return Soundscape.pick(scene,level.dimension()==Cocoon.KEY?lastCocoon:last,random);
    }
    private static int delay;

    private static boolean onStar(Minecraft mc) {
        return mc.level!=null && (PlanetEcology.nativeWorld(mc.level) || Transit.lunar(mc.level) || mc.level.dimension()==Cocoon.KEY);
    }

    // 原版创造和水下音乐优先于群系，此处只让出背景音乐声道
    @SubscribeEvent
    public static void music(PlaySoundEvent event) {
        var sound=event.getSound();
        if (sound!=null && sound.getSource()==SoundSource.RECORDS) {
            records.add(sound);
            if (track!=null) {
                Minecraft.getInstance().getSoundManager().stop(track);
                track=null;
                delay=600;
            }
        }
        if (sound!=null && sound!=track && sound.getSource()==SoundSource.MUSIC
                && sound.getLocation().getNamespace().equals("minecraft") && (battle!=null || onStar(Minecraft.getInstance())))
            event.setSound(null);
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        var mc=Minecraft.getInstance();
        var sounds=mc.getSoundManager();
        String next=mc.level==null || mc.player==null?null:
                BossMusic.select(mc.player,((BossBars)mc.gui.getBossOverlay()).miststar$events().values());
        if (next==null && !onStar(mc)) {
            if (track!=null) sounds.stop(track);
            track=null;
            battle=null;
            playingIn=null;
            if (mc.level==null) records.clear();
            else if (!records.isEmpty()) records.removeIf(record->!sounds.isActive(record));
            return;
        }
        if (playingIn!=mc.level.dimension()) {
            if (track!=null) sounds.stop(track);
            track=null;
            battle=null;
            mc.getMusicManager().stopPlaying();
            playingIn=mc.level.dimension();
            delay=100;
        }
        if (mc.isPaused() || mc.player==null) return;
        if (!Objects.equals(next,battle)) {
            if (track!=null) sounds.stop(track);
            if (next!=null) mc.getMusicManager().stopPlaying();
            track=null;
            battle=next;
            delay=100;
        }
        // 多台唱片机同时播放时，等最后一个实例结束再开始背景音乐间歇
        if (!records.isEmpty()) {
            records.removeIf(record->!sounds.isActive(record));
            if (!records.isEmpty()) {
                delay=600;
                return;
            }
        }
        if (track!=null) {
            if (sounds.isActive(track)) return;
            track=null;
            if (battle==null) {
                var game=net.minecraft.sounds.Musics.GAME;
                delay=mc.level.dimension()==Cocoon.KEY ? 2400 : net.minecraft.util.Mth.nextInt(random,game.getMinDelay(),game.getMaxDelay());
            }
        }
        // 战歌开场和曲终续播均跳过探索间歇，不改变探索曲的防连播记录
        if (battle==null && delay>0) delay--;
        else if (mc.options.getSoundSourceVolume(SoundSource.MUSIC)>0 && mc.options.getSoundSourceVolume(SoundSource.MASTER)>0) {
            if (battle==null) {
                last=choose(mc);
                if (mc.level.dimension()==Cocoon.KEY) lastCocoon=last;
            }
            track=SimpleSoundInstance.forMusic(Miststar.MUSIC.get(battle==null?last:battle).get());
            sounds.play(track);
        }
    }
}
