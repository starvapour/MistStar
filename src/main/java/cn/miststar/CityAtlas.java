package cn.miststar;

import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

final class CityAtlas {
    static final String ROOT="architecture", PEOPLE="characters", CHANGMING="changming";
    private static final Map<StarMail.Sender,String> SENDERS=Map.of(
            StarMail.Sender.XINGLAN,"xinglan",StarMail.Sender.ARTIST,"daoxue",
            StarMail.Sender.CHANGMING,CHANGMING,StarMail.Sender.XIAOJI,"xiaoji");
    static final Set<String> CHARACTERS=Set.copyOf(SENDERS.values());
    record Entry(String id,String parent,String icon,List<String> related) {}
    static final Map<String,Entry> ENTRIES=new LinkedHashMap<>();
    static final Map<String,List<String>> CHILDREN=new LinkedHashMap<>();
    static final Set<String> CITIES=Set.of("sacred_city","qiyue_ancestral_land","underground_great_wall","xun_city");
    static final Set<String> PLACES=new LinkedHashSet<>();
    private static final Map<ServerPlayer,Set<String>> visited=new WeakHashMap<>();

    static {
        try (var reader=new InputStreamReader(CityAtlas.class.getResourceAsStream(
                "/assets/miststar/city_atlas.json"),StandardCharsets.UTF_8)) {
            for (var entry:new Gson().fromJson(reader,Entry[].class)) {
                ENTRIES.put(entry.id,entry);
                CHILDREN.computeIfAbsent(entry.parent,k->new ArrayList<>()).add(entry.id);
                if (CITIES.contains(entry.id) || !entry.parent.isEmpty() && !entry.parent.equals(ROOT)
                        && !entry.parent.equals(PEOPLE)) PLACES.add(entry.id);
            }
        } catch (IOException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    static AtlasTree.Node node(String id) {
        var icon=BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(ENTRIES.get(id).icon)).orElseThrow();
        return new AtlasTree.Node(id,icon,null,CHILDREN.getOrDefault(id,List.of()).stream()
                .map(CityAtlas::node).toArray(AtlasTree.Node[]::new));
    }

    static String parent(String key) {
        var entry=ENTRIES.get(key);
        if (entry==null) return null;
        return CITIES.contains(entry.parent)?entry.parent:null;
    }

    // 远处扫描可建立资料，足迹进度只接受玩家本人首次踏入每座城的记录
    static void visit(ServerPlayer player,String city,String site) {
        if (!player.isAlive() || player.isSpectator() || !CITIES.contains(city)) return;
        if (visited.computeIfAbsent(player,p->new LinkedHashSet<>()).add(city)) {
            var route=player.server.getAdvancements().get(Cocoon.id("field/four_cities"));
            if (route!=null) player.getAdvancements().award(route,city);
        }
        var known=Survey.known(player);
        if (!known.contains(city)) Survey.unlock(player,city);
        if (!site.isEmpty() && city.equals(parent(site)) && !known.contains(site)) Survey.unlock(player,site);
    }

    static void visitLandmark(ServerPlayer player,Landmark site) {
        discover(player,"landmark_"+site.name().toLowerCase(Locale.ROOT));
    }

    static void visitSettlement(ServerPlayer player,Settlement site) {
        discover(player,"site_"+site.id);
    }

    static void visitUnderdeep(ServerPlayer player) {
        if (Survey.known(player).containsAll(Underdeep.IDS)) return;
        String site=Underdeep.site(player.serverLevel(),player.blockPosition());
        if (!site.isEmpty()) discover(player,site);
    }

    private static void discover(ServerPlayer player,String key) {
        if (player.isAlive() && !player.isSpectator() && PLACES.contains(key) && !Survey.known(player).contains(key))
            Survey.unlock(player,key);
    }

    // 收到信和实际读到自报姓名的那一句分开判定
    static void readName(ServerPlayer player,StarMail.Sender sender) {
        Survey.unlock(player,SENDERS.get(sender));
    }

    static boolean signed(ServerPlayer player,String key) {
        var state=StarMail.readState(player);
        return switch (key) {
            case "xinglan" -> state.introRead() && state.revealed();
            case "daoxue" -> state.artist().identified();
            case CHANGMING -> state.changming().messages().stream().limit(state.changming().shown())
                    .anyMatch(StarMail.Message::revealsName);
            case "xiaoji" -> state.xiaoji().identified();
            default -> false;
        };
    }
}
