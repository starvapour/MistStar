package cn.miststar;

import com.ibm.icu.text.Transliterator;
import java.util.*;

/** 岚星内置中文拼音与双语检索，不依赖任何外部拼音模组 */
final class AtlasSearch {
    private static final Transliterator LATIN = init();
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

    private static String[] readings(char ch) {
        if (ch < 0x4E00 || ch > 0x9FFF) return null;
        return CHAR_CACHE.computeIfAbsent(ch, c -> {
            var preset = POLYPHONES.get(c);
            if (preset != null) return preset;
            if (LATIN == null) return new String[0];
            String raw = LATIN.transliterate(String.valueOf(c)).toLowerCase(Locale.ROOT)
                    .replace("ü", "v").replaceAll("[^a-z]", "");
            return raw.isEmpty() ? new String[0] : new String[]{raw};
        });
    }

    static Index title(String key,String title) {
        if (key.equals(NpcDirectory.RACES)) return bilingual(key,title+" races 四族");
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
                    // 同一机型只建一条索引，六档、冰雕及另一语种的完整名称均可命中。
                    if (key.startsWith("block.miststar.") || key.startsWith("item.miststar.")) {
                        String family=MachineGuide.source(key.substring(key.lastIndexOf('.')+1));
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
                            || entry.equals(MachineGuide.ROOT) || entry.equals(MachineGuide.LINES)
                            || entry.equals(MachineGuide.POWER_ROOT) || entry.equals(MachineGuide.LOGISTICS_ROOT) || entry.equals("ironbark_furnace")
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
        final List<String> fulls;
        final List<String> initials;
        final List<String[]> syllables;

        Index(String text) {
            raw = text == null ? "" : text.toLowerCase(Locale.ROOT);
            compact = normalize(raw);
            var fullSet = new LinkedHashSet<String>();
            var initSet = new LinkedHashSet<String>();
            var sylList = new ArrayList<String[]>();
            buildVariants(raw, fullSet, initSet, sylList);
            fulls = List.copyOf(fullSet);
            initials = List.copyOf(initSet);
            syllables = List.copyOf(sylList);
        }

        private static void buildVariants(String src, Set<String> fulls, Set<String> inits, List<String[]> syls) {
            List<StringBuilder> fBuilders = new ArrayList<>();
            List<StringBuilder> iBuilders = new ArrayList<>();
            fBuilders.add(new StringBuilder());
            iBuilders.add(new StringBuilder());
            StringBuilder asciiBuf = new StringBuilder();
            for (int i = 0; i < src.length(); i++) {
                char c = src.charAt(i);
                if (c >= 0x4E00 && c <= 0x9FFF) {
                    if (!asciiBuf.isEmpty()) {
                        String token = asciiBuf.toString();
                        syls.add(new String[]{token});
                        for (var sb : fBuilders) sb.append(token);
                        for (var sb : iBuilders) sb.append(token.charAt(0));
                        asciiBuf.setLength(0);
                    }
                    String[] opts = readings(c);
                    if (opts == null || opts.length == 0) continue;
                    syls.add(opts);
                    if (opts.length == 1 || fBuilders.size() >= 8) {
                        for (var sb : fBuilders) sb.append(opts[0]);
                        for (var sb : iBuilders) sb.append(opts[0].charAt(0));
                    } else {
                        var nextF = new ArrayList<StringBuilder>();
                        var nextI = new ArrayList<StringBuilder>();
                        for (int b = 0; b < fBuilders.size(); b++) {
                            for (String opt : opts) {
                                nextF.add(new StringBuilder(fBuilders.get(b)).append(opt));
                                nextI.add(new StringBuilder(iBuilders.get(b)).append(opt.charAt(0)));
                            }
                        }
                        fBuilders = nextF;
                        iBuilders = nextI;
                    }
                } else if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')) {
                    asciiBuf.append(c);
                } else if (!asciiBuf.isEmpty()) {
                    String token = asciiBuf.toString();
                    syls.add(new String[]{token});
                    for (var sb : fBuilders) sb.append(token);
                    for (var sb : iBuilders) sb.append(token.charAt(0));
                    asciiBuf.setLength(0);
                }
            }
            if (!asciiBuf.isEmpty()) {
                String token = asciiBuf.toString();
                syls.add(new String[]{token});
                for (var sb : fBuilders) sb.append(token);
                for (var sb : iBuilders) sb.append(token.charAt(0));
            }
            for (var sb : fBuilders) if (!sb.isEmpty()) fulls.add(sb.toString());
            for (var sb : iBuilders) if (!sb.isEmpty()) inits.add(sb.toString());
        }

        /** 返回匹配分值（越小越靠前，0 表示不匹配） */
        int match(String queryRaw, String queryNorm) {
            if (queryNorm.isEmpty()) return 0;
            if (raw.equals(queryRaw) || compact.equals(queryNorm)) return 1;
            if (raw.startsWith(queryRaw) || compact.startsWith(queryNorm)) return 2;
            if (raw.contains(queryRaw) || compact.contains(queryNorm)) return 3;
            boolean asciiQuery = isAsciiAlphaNum(queryNorm);
            if (!asciiQuery) return 0;
            for (String f : fulls) if (f.startsWith(queryNorm)) return 4;
            for (String init : initials) if (init.startsWith(queryNorm)) return 5;
            for (String f : fulls) if (f.contains(queryNorm)) return 6;
            for (String init : initials) if (init.contains(queryNorm)) return 7;
            if (matchSyllablePrefix(queryNorm)) return 8;
            return 0;
        }

        private boolean matchSyllablePrefix(String q) {
            for (int start = 0; start < syllables.size(); start++)
                if (matchFrom(start, q, 0)) return true;
            return false;
        }

        private boolean matchFrom(int idx, String q, int qi) {
            if (qi >= q.length()) return true;
            if (idx >= syllables.size()) return false;
            for (String syl : syllables.get(idx)) {
                int max = Math.min(syl.length(), q.length() - qi);
                int matched = 0;
                while (matched < max && syl.charAt(matched) == q.charAt(qi + matched)) matched++;
                if (matched == 0) continue;
                // 允许匹配完整音节或仅匹配首字母（如 bingt -> bing+t, hedl -> he+d+l）
                if (matched == syl.length() && matchFrom(idx + 1, q, qi + matched)) return true;
                if (qi + matched == q.length()) return true;
                if (matchFrom(idx + 1, q, qi + 1)) return true;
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
