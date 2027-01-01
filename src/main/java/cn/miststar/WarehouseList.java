package cn.miststar;

import java.text.CollationKey;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.ClientLanguage;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;

// 排序与筛选只改变视图，下发的取货请求始终使用服务端分配的货目标识
final class WarehouseList {
    // 只在搜索名称时建立拼音索引，数量变化、滚动和排序复用同一份索引
    private static final class Label {
        final String display,translation;
        AtlasSearch.Index index,translated;

        Label(String display,String translation) {
            this.display=display.toLowerCase(Locale.ROOT);
            this.translation=translation;
        }

        boolean matches(Word word) {
            if (display.contains(word.raw)) return true;
            if (word.normalized.isEmpty()) return false;
            if (index==null) {
                String base=chineseNames().getOrDefault(translation,"");
                index=new AtlasSearch.Index(display);
                if (!base.isEmpty() && !display.equalsIgnoreCase(base)) translated=new AtlasSearch.Index(base);
            }
            return index.match(word.raw,word.normalized)>0
                    || translated!=null && translated.match(word.raw,word.normalized)>0;
        }
    }

    // 语言或资源包重载后按需更新中文译名表
    private static Language current,chinese;
    private static Language chineseNames() {
        if (current!=Language.getInstance()) {
            var client=Minecraft.getInstance();
            current=Language.getInstance();
            chinese="zh_cn".equals(client.getLanguageManager().getSelected()) ? current
                    : ClientLanguage.loadFrom(client.getResourceManager(),List.of("zh_cn"),false);
        }
        return chinese;
    }

    private record Word(String raw,String normalized) {}

    private record Row(int id,CollationKey name,String mod,String key,Label label,String source,String tags) {
        boolean matches(Word[] words) {
            for (var word:words) {
                boolean hit=switch (word.raw.charAt(0)) {
                    case '@' -> source.contains(word.raw.substring(1));
                    case '#' -> tags.contains(word.raw.substring(1));
                    default -> key.contains(word.raw) || label.matches(word);
                };
                if (!hit) return false;
            }
            return true;
        }
    }
    private static final Comparator<Row> NAME=Comparator.comparing(Row::name);
    private final StorageMenu menu;
    private final Collator names;
    private final HashMap<Integer,Row> cache=new HashMap<>();
    private final HashMap<String,String> sources=new HashMap<>();
    private final ArrayList<Row> visible=new ArrayList<>();
    private long revision=-1,session=-1;
    private Word[] words={};
    private int order;
    private boolean descending;

    WarehouseList(StorageMenu menu,String language,WarehouseList previous) {
        if (previous!=null) {
            order=previous.order;
            descending=previous.descending;
        }
        this.menu=menu;
        names=Collator.getInstance(Locale.forLanguageTag(language.replace('_','-')));
    }

    private Row describe(int id) {
        ItemStack item=menu.sample(id);
        var fluid=menu.fluid(id);
        boolean media=!fluid.isEmpty();
        String name=(media?fluid.getHoverName():item.getHoverName()).getString();
        var key=media?BuiltInRegistries.FLUID.getKey(fluid.getFluid()):BuiltInRegistries.ITEM.getKey(item.getItem());
        String mod=key.getNamespace();
        String source=sources.computeIfAbsent(mod,k->k+" "+ModList.get().getModContainerById(k)
                .map(m->m.getModInfo().getDisplayName().toLowerCase(Locale.ROOT)).orElse(""));
        String translation=media?fluid.getFluidType().getDescriptionId(fluid):item.getDescriptionId();
        String tags=(media?fluid.getTags().map(t->t.location().toString()):item.getTags().map(t->t.location().toString()))
                .collect(Collectors.joining(" "));
        return new Row(id,names.getCollationKey(name),mod,key.toString(),new Label(name,translation),source,tags);
    }

    void filter(String query) {
        words=java.util.Arrays.stream(query.strip().toLowerCase(Locale.ROOT).split("\\s+"))
                .filter(term->!term.isEmpty()).map(term->new Word(term,AtlasSearch.normalize(term))).toArray(Word[]::new);
        revision=-1;
    }

    void sort(boolean reverse) {
        if (reverse) descending=!descending;
        else {
            order=(order+1)%3;
            descending=order==1;
        }
        revision=-1;
    }

    String sortKey() { return switch (order) { case 1 -> "sort_count"; case 2 -> "sort_mod"; default -> "sort_name"; }; }
    boolean descending() { return descending; }
    int size() { return visible.size(); }
    int id(int index) { return index<0 || index>=visible.size()?-1:visible.get(index).id; }

    void refresh() {
        if (session!=menu.version()) {
            session=menu.version();
            revision=-1;
            cache.clear();
        }
        // 按名称或模组展示时，同种货物反复进出只更新可见格读数
        long current=order==1?menu.itemRevision():menu.catalogRevision();
        if (revision==current) return;
        revision=current;
        var ids=menu.itemIds();
        cache.keySet().retainAll(ids);
        visible.clear();
        for (var id:ids) {
            var row=cache.computeIfAbsent(id,this::describe);
            if (row.matches(words)) visible.add(row);
        }
        Comparator<Row> primary=switch (order) {
            case 1 -> Comparator.comparingLong(row->menu.count(row.id));
            case 2 -> Comparator.comparing(Row::mod);
            default -> NAME;
        };
        if (descending) primary=primary.reversed();
        if (order!=0) primary=primary.thenComparing(NAME);
        visible.sort(primary.thenComparing(Row::key).thenComparingInt(Row::id));
    }
}
