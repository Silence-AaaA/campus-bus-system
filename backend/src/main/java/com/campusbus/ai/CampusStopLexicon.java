package com.campusbus.ai;

import com.campusbus.vo.RouteStopVO;
import com.campusbus.vo.RouteWithStopsVO;

import java.util.*;

/**
 * 校内站点词典与坐标距离工具。
 * 严格以数据库当前启用线路的真实站点集合作为白名单，绝不返回数据库中不存在的站名。
 */
public class CampusStopLexicon {
    private static final double EARTH_RADIUS_METERS = 6371000.0;

    /** 站点名（去校区前缀前/后）常见口语别名：仅当目标站点在当前 DB 启用站点中存在时才生效 */
    private static final List<AliasRule> STATIC_ALIASES = List.of(
            new AliasRule("信息工程学院", "弘德楼"),
            new AliasRule("信工院", "弘德楼"),
            new AliasRule("信工楼", "弘德楼"),
            new AliasRule("信息学院", "弘德楼"),
            new AliasRule("看病", "校医院"),
            new AliasRule("医院", "校医院"),
            new AliasRule("诊所", "校医院"),
            new AliasRule("医务室", "校医院"),
            new AliasRule("第一餐厅", "第一餐厅"),
            new AliasRule("一餐", "第一餐厅"),
            new AliasRule("一食堂", "第一餐厅"),
            new AliasRule("食堂", "第一餐厅"),
            new AliasRule("吃饭", "第一餐厅"),
            new AliasRule("图书馆", "图书馆"),
            new AliasRule("借书", "图书馆"),
            new AliasRule("自习", "图书馆"),
            new AliasRule("训练馆", "综合训练馆"),
            new AliasRule("体育馆", "综合训练馆"),
            new AliasRule("打球", "综合训练馆"),
            new AliasRule("健身", "综合训练馆"),
            new AliasRule("食品学院", "食品学院"),
            new AliasRule("食品系", "食品学院"),
            new AliasRule("食品楼", "食品学院"),
            new AliasRule("零号楼", "零号楼"),
            new AliasRule("0号楼", "零号楼"),
            new AliasRule("明德苑", "明德苑"),
            new AliasRule("宿舍", "明德苑"),
            new AliasRule("公寓", "明德苑"),
            new AliasRule("西南门", "西南门"),
            new AliasRule("大门口", "西南门"),
            new AliasRule("南门", "西南门"),
            new AliasRule("校门口", "西南门"),
            new AliasRule("正门", "西南门"),
            new AliasRule("网球场", "网球场")
    );

    private final Map<String, StopMeta> canonicalStops = new LinkedHashMap<>();
    /** 别名 -> 真实站名（按词长倒序排列，优先匹配更具体的词） */
    private final List<Map.Entry<String, String>> aliasEntries;

    public CampusStopLexicon(List<RouteWithStopsVO> routes) {
        Map<String, String> aliasMap = new LinkedHashMap<>();

        if (routes != null) {
            for (RouteWithStopsVO route : routes) {
                if (route.getStops() == null) continue;
                for (RouteStopVO stop : route.getStops()) {
                    String name = trimToNull(stop.getStopName());
                    if (name == null) continue;

                    StopMeta meta = canonicalStops.computeIfAbsent(name, n -> new StopMeta(
                            n,
                            stop.getLongitude() == null ? null : stop.getLongitude().doubleValue(),
                            stop.getLatitude() == null ? null : stop.getLatitude().doubleValue(),
                            new LinkedHashSet<>()
                    ));
                    if (stop.getBoardingTip() != null && !stop.getBoardingTip().isBlank()) {
                        meta.boardingTips.add(stop.getBoardingTip().trim());
                    }

                    // 注册完整站名与去掉“东校区/西校区”前缀后的简称
                    aliasMap.putIfAbsent(normalize(name), name);
                    String stripped = stripCampusPrefix(name);
                    if (stripped.length() >= 2) {
                        aliasMap.putIfAbsent(normalize(stripped), name);
                    }

                    // 从 boarding_tip 中自动提取斜杠/括号前的地标词（例如“新东校区信息工程学院/弘德楼落客区”）
                    if (stop.getBoardingTip() != null) {
                        String tip = stop.getBoardingTip();
                        for (String token : tip.split("[/、，,（）()\\s]+")) {
                            String cleaned = token
                                    .replace("新东校区", "")
                                    .replace("东校区", "")
                                    .replace("西校区", "")
                                    .replace("候车点", "")
                                    .replace("候车亭", "")
                                    .replace("停靠点", "")
                                    .replace("落客区", "")
                                    .replace("发车位", "")
                                    .replace("门口", "")
                                    .replace("入内右侧", "")
                                    .replace("内侧", "")
                                    .replace("北侧", "")
                                    .replace("东侧", "")
                                    .replace("西侧", "")
                                    .replace("南侧", "")
                                    .trim();
                            if (cleaned.length() >= 3 && cleaned.length() <= 10 && !cleaned.contains("红绿灯")) {
                                aliasMap.putIfAbsent(normalize(cleaned), name);
                            }
                        }
                    }
                }
            }
        }

        // 注入静态口语别名（仅映射到 DB 中真实存在的站点）
        for (AliasRule rule : STATIC_ALIASES) {
            String target = findCanonicalContaining(rule.stopKeyword);
            if (target != null) {
                aliasMap.putIfAbsent(normalize(rule.alias), target);
            }
        }

        this.aliasEntries = aliasMap.entrySet().stream()
                .sorted((a, b) -> Integer.compare(b.getKey().length(), a.getKey().length()))
                .toList();
    }

    public boolean isValidStop(String stopName) {
        return stopName != null && canonicalStops.containsKey(stopName);
    }

    public Set<String> getAllStopNames() {
        return Collections.unmodifiableSet(canonicalStops.keySet());
    }

    public Collection<StopMeta> getAllStopMetas() {
        return Collections.unmodifiableCollection(canonicalStops.values());
    }

    public StopMeta getMeta(String stopName) {
        return canonicalStops.get(stopName);
    }

    /** 将 LLM 或用户给出的原始站名安全对齐到 DB 真实站名；失败返回 null */
    public String resolveExactOrAlias(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String trimmed = raw.trim();
        if (canonicalStops.containsKey(trimmed)) {
            return trimmed;
        }
        String norm = normalize(trimmed);
        for (Map.Entry<String, String> entry : aliasEntries) {
            if (norm.equals(entry.getKey())) {
                return entry.getValue();
            }
        }
        for (Map.Entry<String, String> entry : aliasEntries) {
            if (entry.getKey().length() >= 2 && (norm.contains(entry.getKey()) || entry.getKey().contains(norm) && norm.length() >= 2)) {
                return entry.getValue();
            }
        }
        return null;
    }

    /** 在一段中文句子中按出现顺序查找全部匹配到的真实站点（去重位置区间） */
    public List<MatchedMention> findMentions(String text) {
        if (text == null || text.isBlank()) return List.of();
        String normText = normalize(text);
        boolean[] occupied = new boolean[normText.length()];
        List<MatchedMention> matches = new ArrayList<>();

        for (Map.Entry<String, String> entry : aliasEntries) {
            String alias = entry.getKey();
            if (alias.isEmpty()) continue;
            int fromIdx = 0;
            while (fromIdx < normText.length()) {
                int idx = normText.indexOf(alias, fromIdx);
                if (idx < 0) break;
                int end = idx + alias.length();
                if (!isOccupied(occupied, idx, end)) {
                    for (int i = idx; i < end; i++) occupied[i] = true;
                    matches.add(new MatchedMention(idx, end, alias, entry.getValue()));
                }
                fromIdx = end;
            }
        }

        matches.sort(Comparator.comparingInt(m -> m.start));
        return matches;
    }

    /** 计算某站点在 maxMeters 米以内的其他真实邻近站（按距离升序） */
    public List<NearbyStop> findNearbyStops(String stopName, double maxMeters) {
        StopMeta target = canonicalStops.get(stopName);
        if (target == null || target.lng == null || target.lat == null) return List.of();

        List<NearbyStop> list = new ArrayList<>();
        for (StopMeta other : canonicalStops.values()) {
            if (other.name.equals(stopName) || other.lng == null || other.lat == null) continue;
            double dist = haversineMeters(target.lat, target.lng, other.lat, other.lng);
            if (dist <= maxMeters) {
                list.add(new NearbyStop(other.name, (int) Math.round(dist)));
            }
        }
        list.sort(Comparator.comparingInt(n -> n.distanceMeters));
        return list;
    }

    /** 构造供 LLM System Prompt 使用的实时站点清单（含备注） */
    public String buildPromptCatalog() {
        StringBuilder sb = new StringBuilder();
        for (StopMeta meta : canonicalStops.values()) {
            sb.append("- ").append(meta.name);
            if (!meta.boardingTips.isEmpty()) {
                sb.append("（备注：").append(String.join("；", meta.boardingTips)).append("）");
            }
            sb.append('\n');
        }
        return sb.toString();
    }

    private String findCanonicalContaining(String keyword) {
        for (String name : canonicalStops.keySet()) {
            if (name.contains(keyword)) return name;
        }
        return null;
    }

    private static boolean isOccupied(boolean[] occupied, int start, int end) {
        for (int i = start; i < end; i++) {
            if (occupied[i]) return true;
        }
        return false;
    }

    private static String stripCampusPrefix(String name) {
        return name.replace("新东校区", "")
                .replace("东校区", "")
                .replace("西校区", "")
                .replace("校内", "")
                .trim();
    }

    private static String normalize(String s) {
        return s.toLowerCase(Locale.ROOT)
                .replaceAll("[\\s·，,。.!?！？、：:；;\"'“”‘’()（）]+", "");
    }

    private static String trimToNull(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }

    public static double haversineMeters(double lat1, double lng1, double lat2, double lng2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return EARTH_RADIUS_METERS * c;
    }

    private record AliasRule(String alias, String stopKeyword) {}

    public static class StopMeta {
        public final String name;
        public final Double lng;
        public final Double lat;
        public final Set<String> boardingTips;

        public StopMeta(String name, Double lng, Double lat, Set<String> boardingTips) {
            this.name = name;
            this.lng = lng;
            this.lat = lat;
            this.boardingTips = boardingTips;
        }
    }

    public static class MatchedMention {
        public final int start;
        public final int end;
        public final String matchedText;
        public final String stopName;

        public MatchedMention(int start, int end, String matchedText, String stopName) {
            this.start = start;
            this.end = end;
            this.matchedText = matchedText;
            this.stopName = stopName;
        }
    }

    public static class NearbyStop {
        public final String stopName;
        public final int distanceMeters;

        public NearbyStop(String stopName, int distanceMeters) {
            this.stopName = stopName;
            this.distanceMeters = distanceMeters;
        }
    }
}
