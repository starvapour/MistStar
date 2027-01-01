package cn.miststar;

import com.ibm.icu.text.Transliterator;
import java.util.*;

/** 岚星内置中文拼音与双语检索，不依赖任何外部拼音模组 */
final class AtlasSearch {
    private static final class Romanization {
        static final Transliterator LATIN=init();
    }
    // 常用多音字补充读音，避免检索漏命中
    private static final Map<Character, String[]> POLYPHONES = Map.ofEntries(
            Map.entry('长', new String[]{"chang", "zhang"}),
            Map.entry('浔', new String[]{"xun"}),
            Map.entry('壳', new String[]{"ke", "qiao"}),
            Map.entry('辟', new String[]{"bi", "pi"}),
            Map.entry('乘', new String[]{"cheng", "sheng"}),
            Map.entry('粘', new String[]{"nian", "zhan"}),
            Map.entry('栖', new String[]{"qi", "xi"}),
            Map.entry('核', new String[]{"he", "hu"}),
            Map.entry('剥', new String[]{"bo", "bao"}),
            Map.entry('铝', new String[]{"lv", "lu"}),
            Map.entry('绿', new String[]{"lv", "lu"}),
            Map.entry('血', new String[]{"xue", "xie"}),
            Map.entry('弹', new String[]{"tan", "dan"}),
            Map.entry('调', new String[]{"tiao", "diao"}),
            Map.entry('藏', new String[]{"cang", "zang"}),
            Map.entry('重', new String[]{"zhong", "chong"}),
            Map.entry('行', new String[]{"xing", "hang"}),
            Map.entry('乐', new String[]{"yue", "le"}),
            Map.entry('露', new String[]{"lu", "lou"}),
            Map.entry('降', new String[]{"jiang", "xiang"}),
            Map.entry('蔓', new String[]{"man", "wan"}),
            Map.entry('泡', new String[]{"pao", "bao"}),
            Map.entry('涡', new String[]{"wo", "guo"}),
            Map.entry('旋', new String[]{"xuan"}),
            Map.entry('曲', new String[]{"qu"}),
            Map.entry('角', new String[]{"jiao", "jue"}),
            Map.entry('薄', new String[]{"bo", "bao"}),
            Map.entry('泊', new String[]{"bo", "po"}),
            Map.entry('漂', new String[]{"piao"}),
            Map.entry('间', new String[]{"jian"}),
            Map.entry('种', new String[]{"zhong"}),
            Map.entry('族', new String[]{"zu"}),
            Map.entry('结', new String[]{"jie"}),
            Map.entry('缝', new String[]{"feng"}),
            Map.entry('冠', new String[]{"guan"}),
            Map.entry('背', new String[]{"bei"}),
            Map.entry('朝', new String[]{"chao", "zhao"}),
            Map.entry('散', new String[]{"san"}),
            Map.entry('落', new String[]{"luo", "la"}),
            Map.entry('模', new String[]{"mo", "mu"}),
            Map.entry('卷', new String[]{"juan"}),
            Map.entry('塞', new String[]{"sai", "se"})
    );
    private static final Map<Character, String[]> CHAR_CACHE = new HashMap<>();

    private static Transliterator init() {
        try {
            return Transliterator.getInstance("Han-Latin; Latin-ASCII");
        } catch (Throwable ignored) {
            return null;
        }
    }

    static String normalize(String text) {
        if (text == null) return "";
        return text.toLowerCase(Locale.ROOT).replace("ü", "v").replace(" ", "").replace("·", "").replace("-", "").trim();
    }

    // 每个字仍按当前 ICU 的单字读音。资源包额外文字与其它 ICU 版本按需转写。
    private static final class Readings {
        static final String[][] BUILTIN=load();
        private static String[][] load() {
            var entries=new String[0x5200][];
            var stream=AtlasSearch.class.getResourceAsStream("/assets/miststar/search/syllables.json");
            if (stream==null) return entries;
            try (var file=new java.io.InputStreamReader(stream,java.nio.charset.StandardCharsets.UTF_8)) {
                var table=com.google.gson.JsonParser.parseReader(file).getAsJsonObject();
                if (!com.ibm.icu.util.VersionInfo.ICU_VERSION.toString().equals(table.get("icu").getAsString()))
                    return entries;
                for (var group:table.getAsJsonObject("syllables").entrySet()) {
                    String sound=group.getKey(),letters=group.getValue().getAsString();
                    String[] syllable=sound.isEmpty()?new String[0]:new String[]{sound};
                    for (int i=0;i<letters.length();i++) {
                        char c=letters.charAt(i);
                        if (c>=0x4e00 && c<=0x9fff) entries[c-0x4e00]=syllable;
                    }
                }
            } catch (java.io.IOException | com.google.gson.JsonParseException ignored) {
                // 读不到内置表时正常转写。
            }
            POLYPHONES.forEach((c,options)->entries[c-0x4e00]=options);
            return entries;
        }
    }

    private static String[] readings(char ch) {
        if (ch < 0x4E00 || ch > 0x9FFF) return null;
        var cached=Readings.BUILTIN[ch-0x4e00];
        if (cached!=null) return cached;
        return CHAR_CACHE.computeIfAbsent(ch, c -> {
            var preset = POLYPHONES.get(c);
            if (preset != null) return preset;
            if (Romanization.LATIN == null) return new String[0];
            String raw = Romanization.LATIN.transliterate(String.valueOf(c)).toLowerCase(Locale.ROOT)
                    .replace("ü", "v").replaceAll("[^a-z]", "");
            return raw.isEmpty() ? new String[0] : new String[]{raw};
        });
    }

    private static boolean creativeEntry(String key) {
        return key.startsWith("creative_") || key.equals("myriad_of_beyond") || key.equals("omniscient_feather");
    }

    static Index title(String key,String title) {
        if (key.equals(NpcDirectory.RACES)) return bilingual(key,title+" races 四族");
        if (creativeEntry(key)) {
            var id=key.equals("omniscient_feather")?"admin_feather":key;
            title+=" "+id+" "+id.replace('_',' ');
        }
        if (NpcDirectory.AVATARS.containsKey(key)) title+=" "+key.replace('_',' ');
        return bilingual(key,title);
    }

    private static final Map<String,Set<String>> TRANSLATIONS=new HashMap<>();
    static {
        // 从随包语言资源读取另一语种，保留当前资源包覆盖的显示文字
        for (String lang:List.of("zh_cn","en_us")) {
            try (var reader=new com.google.gson.stream.JsonReader(new java.io.InputStreamReader(
                    AtlasSearch.class.getResourceAsStream("/assets/miststar/lang/"+lang+".json"),java.nio.charset.StandardCharsets.UTF_8))) {
                reader.beginObject();
                while (reader.hasNext()) {
                    String key=reader.nextName();
                    // 将不同档位和容量的双语全名归到同一词条
                    if (key.startsWith("block.miststar.") || key.startsWith("item.miststar.")) {
                        String item=key.substring(key.lastIndexOf('.')+1);
                        String family=item.startsWith("gas_storage_cell_") ? "gas_storage_cell" : MachineGuide.source(item);
                        // 羽毛的物品名与图鉴标题不同，禁用时也能按两种名称查阅介绍
                        if (item.equals("admin_feather")) family="omniscient_feather";
                        else if (creativeEntry(item)) family=item;
                        if (!family.isEmpty()) {
                            TRANSLATIONS.computeIfAbsent(family,k->new LinkedHashSet<>()).add(reader.nextString());
                            continue;
                        }
                    }
                    if (!key.startsWith("atlas.miststar.")) {
                        reader.skipValue();
                        continue;
                    }
                    String id=key.substring("atlas.miststar.".length());
                    String entry=id.endsWith(".desc")?id.substring(0,id.length()-5):id;
                    if (CityAtlas.ENTRIES.containsKey(entry) || Underdeep.IDS.contains(entry) || NpcDirectory.AVATARS.containsKey(entry)
                            || MachineGuide.machine(entry) || MachineGuide.AGES.contains(entry) || MachineGuide.GROUPS.contains(entry)
                            || MachineGuide.ROOTS.contains(entry) || ExpeditionGuide.gate(entry)!=null || entry.equals("ironbark_furnace")
                            || entry.equals(CuisineGuide.FOOD) || entry.equals(CuisineGuide.BOOK)
                            || entry.startsWith("kitchen_") || entry.startsWith("feast_")
                            || entry.equals("building_blocks") || entry.equals("decor_crafts")
                            || CompatGuide.owns(entry) || entry.equals("tech_tier4") || creativeEntry(entry)
                            || entry.equals(Bank.ENTRY) || entry.equals(Bank.OUTPOST)
                            || entry.equals(NpcDirectory.RACES) || entry.equals("subtab4") || entry.equals("subtab5") || entry.equals("lunar_sites")
                            || LunarJournal.site(entry)
                            || key.startsWith("atlas.miststar.enchantment_") || key.startsWith("atlas.miststar.status_")
                            || key.startsWith("atlas.miststar.star_enchanting_table") || key.startsWith("atlas.miststar.cond_enchantments_overview")
                            || key.startsWith("atlas.miststar.realm_banes") || key.startsWith("atlas.miststar.specialized_inscriptions"))
                        TRANSLATIONS.computeIfAbsent(id,k->new LinkedHashSet<>()).add(reader.nextString());
                    else reader.skipValue();
                }
                reader.endObject();
            } catch (java.io.IOException e) {
                throw new ExceptionInInitializerError(e);
            }
        }
    }

    static Index bilingual(String key,String text) {
        var versions=TRANSLATIONS.get(key);
        if (versions==null) return new Index(text);
        var combined=new StringBuilder(text);
        for (String version:versions) if (!version.equals(text)) combined.append(' ').append(version);
        return new Index(combined.toString());
    }

    /** 预计算单条文本的检索索引（原文、全拼变体、首字母变体及音节前缀序列） */
    static final class Index {
        final String raw;
        final String compact;
        private String[] fulls,initials;
        private String[][] syllables;
        private long starts;

        Index(String text) {
            raw = text == null ? "" : text.toLowerCase(Locale.ROOT);
            compact = normalize(raw);
        }

        // 先查原文与去分隔符后的文字，只有拼音或英文查询需要构造音节
        private void prepare() {
            // 按连续英文数字和单个汉字预留位置，长英文说明不按字符数分配音节数组
            int count=0;
            boolean word=false;
            for (int i=0;i<raw.length();i++) {
                char c=raw.charAt(i);
                boolean next=ascii(c);
                if (next && !word || c>=0x4e00 && c<=0x9fff) count++;
                word=next;
            }
            var tokens=new String[count][];
            int size=0,variants=1,capacity=0;
            long bits=0;
            for (int i=0;i<raw.length();) {
                char c=raw.charAt(i++);
                String[] options;
                if (ascii(c)) {
                    int start=i-1;
                    while (i<raw.length() && ascii(raw.charAt(i))) i++;
                    options=new String[]{raw.substring(start,i)};
                } else {
                    options=readings(c);
                    if (options==null || options.length==0) continue;
                }
                tokens[size++]=options;
                int width=options[0].length();
                if (options.length>1 && variants<8) {
                    variants*=options.length;
                    for (int k=1;k<options.length;k++) width=Math.max(width,options[k].length());
                }
                capacity+=width;
                // 全拼停止分支后，音节前缀匹配仍允许该字的全部读音
                for (String option:options) bits|=startBit(option.charAt(0));
            }
            starts=bits;
            syllables=size==count?tokens:Arrays.copyOf(tokens,size);
            if (size==0) {
                fulls=initials=new String[0];
                return;
            }
            var names=new String[variants];
            var heads=new String[variants];
            buildVariants(0,variants,new StringBuilder(capacity),new StringBuilder(size),names,heads);
            initials=trim(heads);
            fulls=trim(names);
        }

        private static long startBit(char c) { return 1L<<(c>='a'?c-'a'+10:c-'0'); }

        private static boolean ascii(char c) {
            return c>='a' && c<='z' || c>='0' && c<='9';
        }

        // 只在分支处递归，最多三层。右侧读音先变化，与逐字展开时的先后顺序相同
        private void buildVariants(int from,int remaining,StringBuilder name,StringBuilder head,String[] names,String[] heads) {
            for (int i=from;i<syllables.length;i++) {
                var options=syllables[i];
                if (options.length>1 && remaining>1) {
                    int prefix=name.length();
                    for (String option:options) {
                        name.append(option);
                        head.append(option.charAt(0));
                        buildVariants(i+1,remaining/options.length,name,head,names,heads);
                        name.setLength(prefix);
                        head.setLength(i);
                    }
                    return;
                }
                name.append(options[0]);
                head.append(options[0].charAt(0));
            }
            addUnique(names,name);
            addUnique(heads,head);
        }

        private static void addUnique(String[] variants,StringBuilder value) {
            for (int i=0;i<variants.length;i++) {
                if (variants[i]==null) {
                    variants[i]=value.toString();
                    return;
                }
                if (variants[i].contentEquals(value)) return;
            }
        }

        private static String[] trim(String[] variants) {
            int count=variants.length;
            while (count>0 && variants[count-1]==null) count--;
            return count==variants.length?variants:Arrays.copyOf(variants,count);
        }

        /** 返回匹配分值（越小越靠前，0 表示不匹配） */
        int match(String queryRaw, String queryNorm) {
            if (queryNorm.isEmpty()) return 0;
            if (raw.equals(queryRaw) || compact.equals(queryNorm)) return 1;
            if (raw.startsWith(queryRaw) || compact.startsWith(queryNorm)) return 2;
            if (raw.contains(queryRaw) || compact.contains(queryNorm)) return 3;
            boolean asciiQuery = isAsciiAlphaNum(queryNorm);
            if (!asciiQuery) return 0;
            if (fulls==null) prepare();
            for (String f : fulls) if (f.startsWith(queryNorm)) return 4;
            for (String init : initials) if (init.startsWith(queryNorm)) return 5;
            for (String f : fulls) if (f.contains(queryNorm)) return 6;
            for (String init : initials) if (init.contains(queryNorm)) return 7;
            if (matchSyllablePrefix(queryNorm)) return 8;
            return 0;
        }

        // 普通查询用一个 64 位整数记录可达位置，长物品名仍走不限长度的位集
        private boolean matchSyllablePrefix(String q) {
            if ((starts&startBit(q.charAt(0)))==0) return false;
            if (q.length()>Long.SIZE) return matchLongPrefix(q);
            long positions=1;
            for (var variants:syllables) {
                long next=1;
                while (positions!=0) {
                    int offset=Long.numberOfTrailingZeros(positions);
                    positions&=positions-1;
                    for (String syllable:variants) {
                        if (syllable.charAt(0)!=q.charAt(offset)) continue;
                        int length=Math.min(syllable.length(),q.length()-offset);
                        if (q.regionMatches(offset,syllable,0,length)) {
                            if (offset+length==q.length()) return true;
                            next|=1L<<(offset+length);
                        }
                        next|=1L<<(offset+1);
                    }
                }
                positions=next;
            }
            return false;
        }

        private boolean matchLongPrefix(String q) {
            BitSet positions=new BitSet(),next=new BitSet();
            for (var variants:syllables) {
                positions.set(0);
                for (int offset=positions.nextSetBit(0);offset>=0;offset=positions.nextSetBit(offset+1)) {
                    for (String syllable:variants) {
                        if (syllable.charAt(0)!=q.charAt(offset)) continue;
                        int length=Math.min(syllable.length(),q.length()-offset);
                        if (q.regionMatches(offset,syllable,0,length)) {
                            if (offset+length==q.length()) return true;
                            next.set(offset+length);
                        }
                        next.set(offset+1);
                    }
                }
                var old=positions;
                positions=next;
                next=old;
                next.clear();
            }
            return false;
        }
    }

    private static boolean isAsciiAlphaNum(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (!((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9'))) return false;
        }
        return !s.isEmpty();
    }
}
