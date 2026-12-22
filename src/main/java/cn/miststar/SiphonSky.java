package cn.miststar;

import java.util.Map;
import net.minecraft.server.level.ServerLevel;

record SiphonSky(String entry,String achievement) {
    private static final Map<String,SiphonSky> SCANS=Map.ofEntries(
            Map.entry("starlock",new SiphonSky(SiphonAlgae.ID,"behind_blue_light")),
            Map.entry("black_mountain",new SiphonSky(SiphonAlgae.ID,"roots_of_a_star")),
            Map.entry(Architect.SCENE,new SiphonSky(Architect.ID,"borrowed_moment")),
            Map.entry(StellarSpot.SCENE,new SiphonSky(StellarSpot.ID,"nothing_happened")),
            Map.entry(Flyby.SCENE,new SiphonSky(Flyby.ID,"passing_without_a_word")),
            Map.entry(PulsarTree.SCENE,new SiphonSky(PulsarTree.ID,"beneath_the_shell")),
            Map.entry(CanopyPassage.SCENE,new SiphonSky(CanopyPassage.ID,"through_the_canopy")),
            Map.entry(SoulModulator.SCENE,new SiphonSky(SoulModulator.ID,"beyond_white")),
            Map.entry(VelocityFold.SCENE,new SiphonSky(VelocityFold.ID,"second_ignition")),
            Map.entry(FalseStar.SCENE,new SiphonSky(FalseStar.ID,"not_a_sun")),
            Map.entry(DormantSentinel.SCENE,new SiphonSky(DormantSentinel.ID,"silver_constellation")),
            Map.entry(TerminalCosmos.RINGS,new SiphonSky("","last_light_inward")),
            Map.entry(TianyuanNexus.SCENE,new SiphonSky(TianyuanNexus.ID,"where_light_ends")),
            Map.entry(DarkVoice.SCENE,new SiphonSky(DarkVoice.ID,"empty_square")),
            Map.entry(TerminalCosmos.SCENE,new SiphonSky("","silent_gaze")),
            Map.entry(WatermoonOrbit.SCENE,new SiphonSky("","across_the_clouds")));

    static SiphonSky current(ServerLevel level) {
        var wave=CocoonTide.get(level).wave();
        int day=wave.day(level.getGameTime(),level.getDayTime());
        return SCANS.get(CocoonTide.SCENES[CocoonTide.visible(day)]);
    }

    static int scannedCount(java.util.Set<String> known) {
        var distinct=new java.util.HashSet<String>();
        for (var scan:SCANS.values()) if (!scan.entry.isEmpty() && known.contains(scan.entry)) distinct.add(scan.entry);
        return distinct.size();
    }

    static String sceneFor(String key) {
        for (String scene:CocoonTide.SCENES) {
            var scan=SCANS.get(scene);
            if (scan!=null && !scan.entry.isEmpty() && scan.entry.equals(key)) return scene;
        }
        return "";
    }
}
