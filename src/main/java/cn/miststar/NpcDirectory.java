package cn.miststar;

import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class NpcDirectory {
    record Child(String id,String avatar) {}
    record Branch(String id,String avatar,List<Child> children) {}
    record Directory(String subtab_key,String races_key,List<Branch> branches,Map<String,List<String>> related) {}
    static final Map<String,NpcRole> JOBS=Map.of(
            "chef_qiyue",NpcRole.QIYUE_PRIEST,
            "chef_xihai",NpcRole.XIHAI_WANDERER,
            "chef_xinyu",NpcRole.XINYU_RESIDENT,
            "chef_hengguang",NpcRole.HENGGUANG_TRAVELER,
            "angler_qiyue",NpcRole.QIYUE_PRIEST,
            "angler_xinyu",NpcRole.XINYU_VOYAGER,
            "angler_hengguang",NpcRole.HENGGUANG_TRAVELER);
    static final Directory DATA;
    static final String RACES;
    static final Map<String,String> PARENTS=new LinkedHashMap<>();
    static final Map<String,String> AVATARS=new LinkedHashMap<>();
    static final Map<String,Set<String>> LINKS=new LinkedHashMap<>();

    static {
        try (var reader=new InputStreamReader(NpcDirectory.class.getResourceAsStream(
                "/assets/miststar/npc_directory.json"),StandardCharsets.UTF_8)) {
            DATA=new Gson().fromJson(reader,Directory.class);
        } catch (IOException e) {
            throw new ExceptionInInitializerError(e);
        }
        RACES=DATA.races_key.substring("atlas.miststar.".length());
        for (var branch:DATA.branches) {
            AVATARS.put(branch.id,branch.avatar);
            for (var child:branch.children) {
                PARENTS.put(child.id,branch.id);
                AVATARS.put(child.id,child.avatar);
            }
        }
        // 先保留定稿中的正向次序，再按目录顺序补齐反向链接
        DATA.related.forEach((key,targets)->targets.forEach(target->link(key,atlasKey(target))));
        DATA.related.forEach((key,targets)->targets.forEach(target->link(atlasKey(target),key)));
    }

    private static void link(String from,String to) {
        LINKS.computeIfAbsent(from,k->new LinkedHashSet<>()).add(to);
    }

    static boolean isRace(String key) { return AVATARS.containsKey(key) && !PARENTS.containsKey(key); }

    private static String atlasKey(String key) {
        return switch (key) {
            case "living_timewheel" -> "timewheel_colony";
            case "rain_canopy" -> "rain_canopy_tree";
            case "flamefish_rift_fossil" -> "fish";
            default -> Survey.place(key);
        };
    }
}
