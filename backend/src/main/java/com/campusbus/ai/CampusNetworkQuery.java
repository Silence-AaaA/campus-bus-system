package com.campusbus.ai;

import com.campusbus.dto.AiPlanRequest;
import com.campusbus.vo.AiPlanResponseVO;
import com.campusbus.vo.RouteStopVO;
import com.campusbus.vo.RouteWithStopsVO;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

final class CampusNetworkQuery {
    private static final Pattern CODE = Pattern.compile("(?i)(?<![a-z0-9])[a-z]+-?\\d+(?![a-z0-9])");
    private static final Pattern STOPS = Pattern.compile("站点|车站|公交站|站名|停靠点|上车点|下车点|哪些站|几[个座]?站|多少个?站|什么站|途经|经过|停靠|经停");
    private static final Pattern LIST = Pattern.compile("哪些|哪几|多少|有几|几站|什么|所有|全部|列出|列举|列表|清单|一览|介绍|看看|查询|都在|都停|都经过|都途经|哪里|哪儿|在哪$");
    private static final Pattern LINES = Pattern.compile("线路|路线|哪几路|哪条线");
    private static final Pattern CURRENT = Pattern.compile("这班|这辆|这趟|这条|该线路|沿途|中途|这一路|这程|途经|经过|经停");
    private static final Pattern BOARD = Pattern.compile("上车|出发|始发|坐车");
    private static final Pattern ALIGHT = Pattern.compile("下车|终点");
    private static final Pattern DESTINATIONS = Pattern.compile("(?:能|可以|可|都)(?:坐车)?(?:去|到|直达)(?:哪|什么地方)");
    private static final Pattern EXISTENCE = Pattern.compile("(?:是不是|是|算不算)(?:班车|校车)?(?:站点|车站|停靠点)|(?:有没有|有).{2,12}(?:这一站|这个站|站吗)");

    private CampusNetworkQuery() {}

    static boolean matches(String message) {
        if (message == null) return false;
        String text = compact(message);
        if (DESTINATIONS.matcher(text).find() || EXISTENCE.matcher(text).find()) return true;
        if (text.matches("(?:班车|校车)?(?:站点|车站|线路|路线|站点分布)") || CODE.matcher(text).matches()) return true;
        boolean stops = STOPS.matcher(text).find();
        if (stops && CODE.matcher(text).find()) return true;
        return (stops || LINES.matcher(text).find()) && LIST.matcher(text).find();
    }

    static AiPlanResponseVO answer(AiPlanRequest request, List<RouteWithStopsVO> routes, CampusStopLexicon lexicon) {
        String text = compact(request.getMessage());
        var response = new AiPlanResponseVO();
        response.setMode("LOCAL_RULE");
        response.setIntent(new AiPlanResponseVO.AiParsedIntentVO());
        response.setStatus("NETWORK_INFO");
        response.setQuickReplies(List.of("有哪些站点？", "有哪些线路？"));

        var mentions = lexicon.findMentions(text);
        var code = CODE.matcher(text);
        String explicit = code.find() ? code.group() : null;
        boolean lines = LINES.matcher(text).find() && !text.matches(".*(?:哪些|几[个座]?|多少个?|什么)站.*");
        if (explicit != null || (!lines && mentions.isEmpty() && CURRENT.matcher(text).find())) {
            var selected = routes.stream().filter(route -> explicit != null
                    ? explicit.equalsIgnoreCase(route.getRouteCode()) : route.getId().equals(request.getSelectedRouteId())).toList();
            if (selected.isEmpty()) {
                response.setStatus(explicit == null ? "NEED_CLARIFY" : "NO_MATCH");
                response.setReplyText(explicit == null ? "你想查哪条线路？请告诉我线路编号。" : "没找到已启用的线路「" + explicit + "」。");
            } else {
                response.setReplyText(describeRoutes(selected));
            }
            return response;
        }

        if (EXISTENCE.matcher(text).find()) {
            if (mentions.size() != 1) {
                response.setStatus("NO_MATCH");
                response.setReplyText("没查到对应的站点。当前站点有：\n" + String.join("、", lexicon.getAllStopNames()));
            } else {
                String name = mentions.get(0).stopName;
                var serving = routes.stream().filter(route -> serves(route, name, "", false, false)).toList();
                response.setReplyText("「" + name + "」是班车站点。停靠线路及方向：\n" + describeRoutes(serving));
            }
            return response;
        }
        if (mentions.size() >= 2) {
            String origin = mentions.get(0).stopName;
            String dest = mentions.get(1).stopName;
            var direct = routes.stream().filter(route -> connectedStops(List.of(route), origin, true).contains(dest)).toList();
            if (direct.isEmpty()) {
                response.setStatus("NO_MATCH");
                response.setReplyText("从「" + origin + "」到「" + dest + "」没有直达线路。");
            } else {
                response.setReplyText("以下是直达线路的完整站序：\n" + describeRoutes(direct));
            }
            return response;
        }

        String stop = mentions.size() == 1 ? mentions.get(0).stopName : null;
        String campus = text.contains("东校区") && !text.contains("西校区") ? "东校区"
                : text.contains("西校区") && !text.contains("东校区") ? "西校区" : "";
        if (stop == null && campus.isEmpty() && text.matches(".*从.{2,12}(?:出发|能到|可以到|可达|直达|有哪些).*")) {
            response.setStatus("NEED_CLARIFY");
            response.setReplyText("没认出上车站，请确认站名。当前站点有：\n" + String.join("、", lexicon.getAllStopNames()));
            return response;
        }
        boolean incoming = stop != null && (text.contains("到" + mentions.get(0).matchedText)
                || text.contains("去" + mentions.get(0).matchedText) || text.contains("往" + mentions.get(0).matchedText));
        if (lines) {
            boolean start = !incoming && (text.contains("从") || BOARD.matcher(text).find());
            boolean end = incoming || ALIGHT.matcher(text).find();
            var selected = routes.stream().filter(route -> serves(route, stop, campus, start, end)).toList();
            if (selected.isEmpty()) {
                response.setStatus("NO_MATCH");
                response.setReplyText("当前没有符合这个方向的已启用线路。");
            } else {
                response.setReplyText("符合条件的已启用线路共 " + selected.size() + " 条：\n" + describeRoutes(selected));
            }
            response.setQuickReplies(List.of("有哪些站点？"));
            return response;
        }

        Set<String> names = new LinkedHashSet<>();
        String scope;
        if (stop != null) {
            incoming = incoming || text.contains("哪些站上车") || text.contains("哪些上车点");
            names.addAll(connectedStops(routes, stop, !incoming));
            scope = incoming ? "可直达「" + stop + "」的上车点" : "从「" + stop + "」出发可直达的站点";
        } else {
            boolean alighting = ALIGHT.matcher(text).find() || DESTINATIONS.matcher(text).find();
            boolean boarding = !alighting && BOARD.matcher(text).find();
            lexicon.getAllStopNames().stream().filter(name -> name.contains(campus))
                    .filter(name -> !boarding || !connectedStops(routes, name, true).isEmpty())
                    .filter(name -> !alighting || !connectedStops(routes, name, false).isEmpty()).forEach(names::add);
            scope = "当前已启用线路的" + campus + (boarding ? "上车点" : alighting ? "下车点" : "站点");
        }
        response.setReplyText(names.isEmpty() ? "暂未找到" + scope + "。"
                : scope + "（共 " + names.size() + " 个站点）：\n" + String.join("、", names) + "。");
        response.setQuickReplies(routes.stream().limit(3).map(route -> route.getRouteCode() + " 经过哪些站？").toList());
        return response;
    }

    private static boolean serves(RouteWithStopsVO route, String stop, String campus, boolean start, boolean end) {
        List<RouteStopVO> stops = route.getStops();
        if (stops == null) return false;
        int limit = start ? stops.size() - 1 : stops.size();
        for (int index = end ? 1 : 0; index < limit; index++) {
            String name = stops.get(index).getStopName();
            if (stop == null ? name.contains(campus) : stop.equals(name)) return true;
        }
        return false;
    }

    private static Set<String> connectedStops(List<RouteWithStopsVO> routes, String name, boolean departing) {
        Set<String> names = new LinkedHashSet<>();
        for (var route : routes) {
            if (route.getStops() == null) continue;
            for (var anchor : route.getStops()) {
                if (!name.equals(anchor.getStopName())) continue;
                for (var other : route.getStops()) {
                    if (departing ? other.getStopOrder() > anchor.getStopOrder() : other.getStopOrder() < anchor.getStopOrder()) {
                        names.add(other.getStopName());
                    }
                }
            }
        }
        return names;
    }

    static String directionProblem(List<RouteWithStopsVO> routes, AiTripIntent intent) {
        String origin = intent.getOriginStopName();
        String dest = intent.getDestStopName();
        var onward = origin == null ? Set.<String>of() : connectedStops(routes, origin, true);
        var incoming = dest == null ? Set.<String>of() : connectedStops(routes, dest, false);
        if (dest != null && incoming.isEmpty()) return "当前线路中，「" + dest + "」只作为始发站，没有班车能在这里下车。";
        if (origin != null && onward.isEmpty()) return "当前线路中，「" + origin + "」只作为终点站，不能从这里上车。";
        if (origin != null && dest != null && !onward.contains(dest) && Collections.disjoint(onward, incoming)) {
            return "按当前线路方向，从「" + origin + "」到「" + dest + "」没有直达或只换乘一次的路线。";
        }
        return null;
    }

    private static String describeRoutes(List<RouteWithStopsVO> routes) {
        return routes.stream().map(route -> route.getRouteCode() + "：" + (route.getStops() == null || route.getStops().isEmpty()
                ? "暂无站点" : route.getStops().stream().map(RouteStopVO::getStopName).collect(Collectors.joining(" → "))))
                .collect(Collectors.joining("\n"));
    }

    private static String compact(String message) {
        return message.replaceAll("[\\s，,。！？?!]", "");
    }
}
