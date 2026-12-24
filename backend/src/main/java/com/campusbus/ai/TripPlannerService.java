package com.campusbus.ai;

import com.campusbus.dto.AiPlanRequest;
import com.campusbus.mapper.RouteMapper;
import com.campusbus.mapper.ScheduleMapper;
import com.campusbus.vo.AiPlanResponseVO;
import com.campusbus.vo.AiPlanResponseVO.AiParsedIntentVO;
import com.campusbus.vo.AiPlanResponseVO.AiTripLegVO;
import com.campusbus.vo.AiPlanResponseVO.AiTripOptionVO;
import com.campusbus.vo.RouteStopVO;
import com.campusbus.vo.RouteWithStopsVO;
import com.campusbus.vo.ScheduleVO;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 确定性校园班车行程规划服务（零幻觉核心大脑）。
 * 所有路由匹配、1 次换乘衔接、邻近站步行距离、倒推到达时刻、座位推荐与最终回复文案，
 * 全部由本服务基于数据库真实数据计算得出。
 */
@Service
public class TripPlannerService {
    private static final DateTimeFormatter DT_OUT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final DateTimeFormatter HM_FMT = DateTimeFormatter.ofPattern("HH:mm");
    private static final int MIN_TRANSFER_WAIT_MIN = 3;
    private static final int MAX_TRANSFER_WAIT_MIN = 1440;
    private static final int MAX_WALK_METERS = 250;
    private static final int SEARCH_WINDOW_DAYS = 7;

    private final AiIntentClient aiIntentClient;
    private final RouteMapper routeMapper;
    private final ScheduleMapper scheduleMapper;
    private final SeatRecommender seatRecommender;

    public TripPlannerService(AiIntentClient aiIntentClient,
                              RouteMapper routeMapper,
                              ScheduleMapper scheduleMapper,
                              SeatRecommender seatRecommender) {
        this.aiIntentClient = aiIntentClient;
        this.routeMapper = routeMapper;
        this.scheduleMapper = scheduleMapper;
        this.seatRecommender = seatRecommender;
    }

    public AiPlanResponseVO plan(Long passengerId, AiPlanRequest request) {
        List<RouteWithStopsVO> routes = routeMapper.selectEnabledRoutesWithStops();
        CampusStopLexicon lexicon = new CampusStopLexicon(routes);
        AiPlanResponseVO resp = new AiPlanResponseVO();
        if (lexicon.getAllStopNames().isEmpty()) {
            resp.setMode("LOCAL_RULE");
            resp.setStatus("NO_MATCH");
            resp.setReplyText("目前没有已启用且配置了站点的班车线路。");
            return resp;
        }
        if (CampusNetworkQuery.matches(request.getMessage())) {
            return CampusNetworkQuery.answer(request, routes, lexicon);
        }

        LocalDateTime now = scheduleMapper.selectNow();
        if (now == null) {
            now = LocalDateTime.now();
        }
        LocalDate today = now.toLocalDate();

        AiIntentClient.ParseResult parsed = aiIntentClient.parse(request, lexicon, now);
        AiTripIntent intent = parsed.intent();

        resp.setMode(parsed.mode());
        resp.setFallbackNotice(parsed.fallbackNotice());
        resp.setIntent(toIntentVO(intent, today));

        if (intent.isNeedClarify() || !intent.hasAnyEndpoint() || !intent.getUnmatchedTerms().isEmpty()) {
            resp.setStatus(intent.getUnmatchedTerms().isEmpty() ? "NEED_CLARIFY" : "NO_MATCH");
            if (!intent.getUnmatchedTerms().isEmpty()) {
                String unknown = String.join("、", intent.getUnmatchedTerms());
                String availableStops = String.join("、", lexicon.getAllStopNames());
                resp.setReplyText("没找到「" + unknown + "」。你指的是下面哪个站？\n" + availableStops);
            } else if (intent.getClarifyQuestion() != null && !intent.getClarifyQuestion().isBlank()) {
                resp.setReplyText(intent.getClarifyQuestion());
            } else {
                resp.setReplyText("我可以帮你查班车、选座位。你想从哪儿出发，去哪个站？");
            }
            resp.setQuickReplies(buildDiscoveryQuickReplies(routes, lexicon));
            return resp;
        }

        // 起终点相同
        if (intent.getOriginStopName() != null
                && intent.getOriginStopName().equals(intent.getDestStopName())) {
            resp.setStatus("NEED_CLARIFY");
            resp.setReplyText("起点和终点都是「" + intent.getOriginStopName() + "」，不用坐班车啦。换个目的地我再帮你找。");
            resp.setQuickReplies(buildDiscoveryQuickReplies(routes, lexicon));
            return resp;
        }

        LocalDate windowEnd = today.plusDays(SEARCH_WINDOW_DAYS);
        List<ScheduleVO> allCandidates = new ArrayList<>(
                scheduleMapper.selectPassengerCandidatesForAi(passengerId, today, windowEnd));
        LocalDate requested = intent.getDepartDate();
        if (requested != null && requested.isAfter(windowEnd)) {
            allCandidates.addAll(scheduleMapper.selectPassengerCandidatesForAi(passengerId, requested, requested.plusDays(1)));
        }
        Map<Long, List<ScheduleVO>> schedulesByRoute = allCandidates.stream()
                .collect(Collectors.groupingBy(ScheduleVO::getRouteId));

        // 统一执行直达检索（含分层放宽与原因记录）
        DirectSearchOutcome direct = searchDirectOptions(
                routes, schedulesByRoute, intent, intent.getOriginStopName(), intent.getDestStopName()
        );

        List<AiTripOptionVO> options = chooseOptions(routes, schedulesByRoute, lexicon, intent, today, direct);
        if (!options.isEmpty()) {
            seatRecommender.recommend(options, intent.getSeatPrefs());
            boolean transfer = "TRANSFER".equals(options.get(0).getType());
            resp.setOptions(options);
            resp.setStatus(transfer || options.get(0).isApproximate() ? "ALTERNATIVE" : "RECOMMENDED");
            resp.setReplyText(CampusToneFormatter.buildMainReply(intent, options, today, direct.unavailableSummary));
            resp.setQuickReplies(buildFollowUpReplies(intent, transfer, options));
            return resp;
        }

        resp.setStatus("NO_MATCH");
        String directionProblem = CampusNetworkQuery.directionProblem(routes, intent);
        if (directionProblem != null) {
            resp.setReplyText(directionProblem);
            resp.setQuickReplies(List.of("有哪些站点？", "有哪些线路？"));
            return resp;
        }
        StringBuilder msg = new StringBuilder();
        msg.append("暂时没查到");
        if (intent.getOriginStopName() != null && intent.getDestStopName() != null) {
            msg.append("从「").append(intent.getOriginStopName()).append("」到「").append(intent.getDestStopName()).append("」");
        } else if (intent.getDestStopName() != null) {
            msg.append("前往「").append(intent.getDestStopName()).append("」");
        } else {
            msg.append("从「").append(intent.getOriginStopName()).append("」出发");
        }
        msg.append("的可订班次");
        if (direct.unavailableSummary != null && !direct.unavailableSummary.isBlank()) {
            msg.append("（").append(direct.unavailableSummary).append("）");
        }
        msg.append("。要换一天试试吗？");
        resp.setReplyText(msg.toString());
        List<String> suggestions = new ArrayList<>();
        suggestions.add(today.plusDays(1).equals(requested) ? "那后天呢？" : "那明天呢？");
        if (intent.hasTimeConstraint()) suggestions.add("不限时间再看看");
        if (intent.isPreferFree()) suggestions.add("去掉免费限制");
        if (intent.getOriginStopName() != null && intent.getDestStopName() != null) suggestions.add("反过来找回程");
        resp.setQuickReplies(suggestions);
        return resp;
    }

    private List<AiTripOptionVO> chooseOptions(List<RouteWithStopsVO> routes,
                                               Map<Long, List<ScheduleVO>> schedulesByRoute,
                                               CampusStopLexicon lexicon, AiTripIntent intent,
                                               LocalDate today, DirectSearchOutcome direct) {
        DirectMatch bestDirect = direct.scored.isEmpty() ? null : direct.scored.get(0).match;
        if (bestDirect != DirectMatch.EXACT && intent.getOriginStopName() != null && intent.getDestStopName() != null) {
            List<ScoredTransfer> transfers = searchTransferOptions(routes, schedulesByRoute, intent, intent.isPreferFree());
            if (transfers.isEmpty() && intent.isPreferFree() && bestDirect != DirectMatch.PAID) {
                transfers = searchTransferOptions(routes, schedulesByRoute, intent, false);
            }
            if (!transfers.isEmpty()) {
                List<AiTripOptionVO> options = new ArrayList<>();
                ScoredTransfer best = transfers.get(0);
                if (best.waitMin > CampusToneFormatter.LONG_TRANSFER_MINUTES && intent.getArriveBefore() == null) {
                    walkFromNearbyStop(routes, schedulesByRoute, lexicon, intent, today, best).stream()
                            .findFirst().ifPresent(options::add);
                }
                transfers.stream().limit(3 - options.size()).map(trip -> materializeTransferOption(trip, today, intent))
                        .forEach(options::add);
                return options;
            }
        }
        if (!direct.scored.isEmpty()) {
            return direct.scored.stream().limit(3)
                    .map(trip -> materializeDirectOption(trip, intent, today, null))
                    .toList();
        }
        return tryWalkFallback(routes, schedulesByRoute, lexicon, intent, today);
    }

    private DirectSearchOutcome searchDirectOptions(List<RouteWithStopsVO> routes,
                                                    Map<Long, List<ScheduleVO>> schedulesByRoute,
                                                    AiTripIntent intent,
                                                    String originName,
                                                    String destName) {
        Map<DirectMatch, List<DirectLegCandidate>> choices = new EnumMap<>(DirectMatch.class);
        int cutoffCnt = 0;
        int bookedCnt = 0;
        int soldOutCnt = 0;

        for (RouteWithStopsVO route : routes) {
            RouteStopPair pair = matchDirectPair(route.getStops(), originName, destName);
            if (pair == null) continue;
            List<ScheduleVO> schList = schedulesByRoute.getOrDefault(route.getId(), List.of());
            for (ScheduleVO s : schList) {
                boolean dateMatch = !intent.isDateSpecified() || Objects.equals(s.getDepartDate(), intent.getDepartDate());
                if (!Boolean.TRUE.equals(s.getCanBook())) {
                    if (dateMatch) {
                        if (Boolean.TRUE.equals(s.getAlreadyBooked())) bookedCnt++;
                        else if (Boolean.TRUE.equals(s.getIsCutoff())) cutoffCnt++;
                        else if (s.getRemainingSeats() != null && s.getRemainingSeats() <= 0) soldOutCnt++;
                    }
                    continue;
                }
                DirectLegCandidate candidate = buildDirectCandidate(route, pair.origin, pair.dest, s);
                DirectMatch match = classifyDirect(candidate, intent, dateMatch);
                choices.computeIfAbsent(match, key -> new ArrayList<>()).add(candidate);
            }
        }

        String unavailableSummary = buildUnavailableSummary(cutoffCnt, bookedCnt, soldOutCnt);
        for (DirectMatch match : DirectMatch.values()) {
            if (choices.containsKey(match)) {
                return new DirectSearchOutcome(rankDirect(choices.get(match), intent, match), unavailableSummary);
            }
        }
        return new DirectSearchOutcome(List.of(), unavailableSummary);
    }

    private DirectMatch classifyDirect(DirectLegCandidate candidate, AiTripIntent intent, boolean dateMatch) {
        boolean timeMatch = matchesTime(candidate, intent);
        if (!dateMatch) return timeMatch ? DirectMatch.OTHER_DATE : DirectMatch.OTHER_DATE_AND_TIME;
        if (!timeMatch) return DirectMatch.OTHER_TIME;
        if (intent.isPreferFree() && safePrice(candidate.schedule.getPrice()).signum() > 0) return DirectMatch.PAID;
        return DirectMatch.EXACT;
    }

    private List<ScoredTransfer> searchTransferOptions(List<RouteWithStopsVO> routes,
                                                       Map<Long, List<ScheduleVO>> schedulesByRoute,
                                                       AiTripIntent intent, boolean requireFree) {
        String originName = intent.getOriginStopName();
        String destName = intent.getDestStopName();
        List<ScoredTransfer> results = new ArrayList<>();
        Set<String> dedupe = new HashSet<>();

        for (RouteWithStopsVO r1 : routes) {
            if (r1.getStops() == null) continue;
            for (RouteWithStopsVO r2 : routes) {
                if (Objects.equals(r1.getId(), r2.getId()) || r2.getStops() == null) continue;

                for (RouteStopVO mid1 : r1.getStops()) {
                    if (mid1.getStopName() == null
                            || mid1.getStopName().equals(originName)
                            || mid1.getStopName().equals(destName)) {
                        continue;
                    }
                    RouteStopPair p1 = matchDirectPair(r1.getStops(), originName, mid1.getStopName());
                    RouteStopPair p2 = matchDirectPair(r2.getStops(), mid1.getStopName(), destName);
                    if (p1 == null || p2 == null) continue;

                    List<ScheduleVO> s1List = schedulesByRoute.getOrDefault(r1.getId(), List.of()).stream()
                            .filter(s -> Boolean.TRUE.equals(s.getCanBook()))
                            .filter(s -> !intent.isDateSpecified() || Objects.equals(s.getDepartDate(), intent.getDepartDate()))
                            .toList();
                    List<DirectLegCandidate> connections = schedulesByRoute.getOrDefault(r2.getId(), List.of()).stream()
                            .filter(schedule -> Boolean.TRUE.equals(schedule.getCanBook()))
                            .map(schedule -> buildDirectCandidate(r2, p2.origin, p2.dest, schedule))
                            .filter(leg -> !requireFree || safePrice(leg.schedule.getPrice()).signum() == 0)
                            .sorted(Comparator.comparing(DirectLegCandidate::boardDT))
                            .toList();

                    for (ScheduleVO s1 : s1List) {
                        DirectLegCandidate c1 = buildDirectCandidate(r1, p1.origin, p1.dest, s1);
                        if (requireFree && safePrice(s1.getPrice()).signum() > 0) continue;
                        if (!matchesTime(c1, intent)) continue;
                        DirectLegCandidate bestLeg2 = null;
                        long bestWait = 0;
                        for (DirectLegCandidate connection : connections) {
                            long waitMin = Duration.between(c1.arriveDT, connection.boardDT).toMinutes();
                            if (waitMin < MIN_TRANSFER_WAIT_MIN) continue;
                            if (waitMin > MAX_TRANSFER_WAIT_MIN || !intent.matchesTime(
                                    c1.schedule.getDepartDate(), c1.boardDT, connection.arriveDT)) break;
                            bestWait = waitMin;
                            bestLeg2 = connection;
                            break;
                        }

                        if (bestLeg2 != null) {
                            String key = c1.schedule.getId() + "->" + bestLeg2.schedule.getId();
                            if (!dedupe.add(key)) continue;
                            long totalMin = Duration.between(c1.boardDT, bestLeg2.arriveDT).toMinutes();
                            BigDecimal totalPrice = safePrice(c1.schedule.getPrice()).add(safePrice(bestLeg2.schedule.getPrice()));
                            int score = scoreTransfer(totalMin, bestWait);
                            results.add(new ScoredTransfer(c1, bestLeg2, mid1.getStopName(), (int) bestWait, (int) totalMin, totalPrice, score));
                        }
                    }
                }
            }
        }

        results.sort(Comparator.comparingInt((ScoredTransfer t) -> t.score).reversed()
                .thenComparingInt(t -> t.waitMin)
                .thenComparingInt(t -> t.totalMin));
        return results;
    }

    private List<AiTripOptionVO> tryWalkFallback(List<RouteWithStopsVO> routes,
                                               Map<Long, List<ScheduleVO>> schedulesByRoute,
                                               CampusStopLexicon lexicon,
                                               AiTripIntent intent,
                                               LocalDate today) {
        if (intent.getOriginStopName() != null) {
            for (CampusStopLexicon.NearbyStop near : lexicon.findNearbyStops(intent.getOriginStopName(), MAX_WALK_METERS)) {
                DirectSearchOutcome out = searchDirectOptions(
                        routes, schedulesByRoute, intent, near.stopName, intent.getDestStopName()
                );
                if (!out.scored.isEmpty()) {
                    String note = intent.getOriginStopName() + "距" + near.stopName + "直线约 " + near.distanceMeters + " 米，步行过去就能上车";
                    return out.scored.stream().limit(2)
                            .map(sc -> materializeDirectOption(sc, intent, today, note))
                            .toList();
                }
            }
        }

        return walkFromNearbyStop(routes, schedulesByRoute, lexicon, intent, today, null);
    }

    private List<AiTripOptionVO> walkFromNearbyStop(List<RouteWithStopsVO> routes,
                                                    Map<Long, List<ScheduleVO>> schedulesByRoute,
                                                    CampusStopLexicon lexicon, AiTripIntent intent,
                                                    LocalDate today, ScoredTransfer transfer) {
        if (intent.getDestStopName() != null) {
            for (CampusStopLexicon.NearbyStop near : lexicon.findNearbyStops(intent.getDestStopName(), MAX_WALK_METERS)) {
                DirectSearchOutcome out = searchDirectOptions(
                        routes, schedulesByRoute, intent, intent.getOriginStopName(), near.stopName
                );
                var matches = out.scored.stream().filter(option -> transfer == null || (option.match == DirectMatch.EXACT
                        && option.candidate.boardDT.toLocalDate().equals(transfer.leg1.boardDT.toLocalDate())
                        && option.candidate.arriveDT.isBefore(transfer.leg2.arriveDT)
                        && option.candidate.rideMin < transfer.totalMin)).limit(2).toList();
                if (!matches.isEmpty()) {
                    String note = near.stopName + "距" + intent.getDestStopName() + "直线约 " + near.distanceMeters + " 米，实际步行距离以道路为准";
                    return matches.stream()
                            .map(sc -> materializeDirectOption(sc, intent, today, note))
                            .toList();
                }
            }
        }
        return List.of();
    }

    private List<ScoredDirect> rankDirect(List<DirectLegCandidate> list, AiTripIntent intent, DirectMatch match) {
        List<ScoredDirect> scored = new ArrayList<>();
        for (DirectLegCandidate c : list) {
            int score = 100;
            if (safePrice(c.schedule.getPrice()).compareTo(BigDecimal.ZERO) == 0) {
                score += intent.isPreferFree() ? 45 : 8;
            }
            if (intent.getArriveBefore() != null) {
                LocalDateTime deadline = LocalDateTime.of(c.schedule.getDepartDate(), intent.getArriveBefore());
                long buffer = Duration.between(c.arriveDT, deadline).toMinutes();
                if (buffer >= 0) {
                    // 越贴合“到达前 10~35 分钟”越稳妥
                    if (buffer >= 10 && buffer <= 40) score += 40;
                    else if (buffer < 10) score += 28;
                    else score += Math.max(5, 30 - (int) (buffer / 15));
                } else {
                    score -= Math.min(60, (int) (-buffer));
                }
            } else if (intent.getDepartAfter() != null) {
                long delta = Math.abs(Duration.between(
                        LocalDateTime.of(c.schedule.getDepartDate(), intent.getDepartAfter()),
                        c.boardDT
                ).toMinutes());
                score += Math.max(0, 25 - (int) (delta / 20));
            }
            if (c.schedule.getRemainingSeats() != null && c.schedule.getRemainingSeats() > 5) {
                score += 6;
            }
            score -= Math.min(20, c.rideMin / 3);
            scored.add(new ScoredDirect(c, score, match));
        }

        scored.sort(Comparator.comparingInt((ScoredDirect s) -> s.score).reversed()
                .thenComparing(s -> s.candidate.boardDT));
        return scored;
    }

    private int scoreTransfer(long totalMin, long waitMin) {
        int score = 80;
        if (waitMin <= 60) score += 35;
        else if (waitMin <= 180) score += 15;
        else score -= 30;
        score -= (int) Math.min(30, totalMin / 10);
        return score;
    }

    private AiTripOptionVO materializeDirectOption(ScoredDirect sc, AiTripIntent intent, LocalDate today, String walkNote) {
        DirectLegCandidate c = sc.candidate;
        boolean relaxedDate = sc.match == DirectMatch.OTHER_DATE || sc.match == DirectMatch.OTHER_DATE_AND_TIME;
        AiTripLegVO leg = toLegVO(c);
        AiTripOptionVO opt = new AiTripOptionVO();
        opt.setOptionId("D-" + c.schedule.getId() + "-" + c.origin.getId() + "-" + c.dest.getId());
        opt.setType("DIRECT");
        opt.setApproximate(sc.match != DirectMatch.EXACT || walkNote != null);
        opt.setTitle(c.route.getRouteCode() + " 直达 · " + c.origin.getStopName() + " → " + c.dest.getStopName());
        opt.setTotalDurationMin(c.rideMin);
        opt.setTotalPrice(safePrice(c.schedule.getPrice()));
        opt.setWalkNote(walkNote);
        opt.setLegs(List.of(leg));

        List<String> tags = new ArrayList<>();
        tags.add("直达");
        if (safePrice(c.schedule.getPrice()).compareTo(BigDecimal.ZERO) == 0) tags.add("免费");
        if (c.crossNight) tags.add("跨午夜");
        if (c.schedule.getRemainingSeats() != null && c.schedule.getRemainingSeats() <= 5) tags.add("余票紧张");
        if (walkNote != null) tags.add("邻近站步行");
        if (relaxedDate) tags.add("其他日期备选");
        if (intent.isPreferFree() && opt.getTotalPrice().signum() > 0) tags.add("付费备选");
        opt.setTags(tags);
        opt.setReason(CampusToneFormatter.buildDirectReason(leg, intent, today, relaxedDate));
        return opt;
    }

    private AiTripOptionVO materializeTransferOption(ScoredTransfer tr, LocalDate today, AiTripIntent intent) {
        AiTripLegVO l1 = toLegVO(tr.leg1);
        AiTripLegVO l2 = toLegVO(tr.leg2);
        AiTripOptionVO opt = new AiTripOptionVO();
        opt.setOptionId("T-" + tr.leg1.schedule.getId() + "-" + tr.leg2.schedule.getId());
        opt.setType("TRANSFER");
        opt.setApproximate(tr.waitMin > CampusToneFormatter.LONG_TRANSFER_MINUTES);
        opt.setTitle("经「" + tr.transferStopName + "」换乘 1 次 · " + tr.leg1.route.getRouteCode() + " → " + tr.leg2.route.getRouteCode());
        opt.setTransferStopName(tr.transferStopName);
        opt.setTransferWaitMin(tr.waitMin);
        opt.setTotalDurationMin(tr.totalMin);
        opt.setTotalPrice(tr.totalPrice);
        opt.setLegs(List.of(l1, l2));

        List<String> tags = new ArrayList<>();
        tags.add("1次换乘");
        if (tr.totalPrice.compareTo(BigDecimal.ZERO) == 0) tags.add("全程免费");
        if (intent.isPreferFree() && tr.totalPrice.signum() > 0) tags.add("付费备选");
        if (tr.waitMin > CampusToneFormatter.LONG_TRANSFER_MINUTES) tags.add("等待较长");
        opt.setTags(tags);
        opt.setReason(CampusToneFormatter.buildTransferReason(opt, today));
        return opt;
    }

    private DirectLegCandidate buildDirectCandidate(RouteWithStopsVO route,
                                                    RouteStopVO origin,
                                                    RouteStopVO dest,
                                                    ScheduleVO s) {
        LocalDateTime departDT = LocalDateTime.of(s.getDepartDate(), s.getDepartTime());
        int oOff = origin.getArriveOffsetMin() == null ? 0 : origin.getArriveOffsetMin();
        int dOff = dest.getArriveOffsetMin() == null ? oOff : dest.getArriveOffsetMin();
        LocalDateTime boardDT = departDT.plusMinutes(oOff);
        LocalDateTime arriveDT = departDT.plusMinutes(dOff);
        boolean crossNight = !arriveDT.toLocalDate().equals(s.getDepartDate());
        return new DirectLegCandidate(route, origin, dest, s, boardDT, arriveDT, Math.max(0, dOff - oOff), crossNight);
    }

    private AiTripLegVO toLegVO(DirectLegCandidate c) {
        AiTripLegVO leg = new AiTripLegVO();
        leg.setScheduleId(c.schedule.getId());
        leg.setRouteId(c.route.getId());
        leg.setRouteCode(c.route.getRouteCode());
        leg.setRouteName(c.route.getRouteName());
        leg.setOriginCampus(c.route.getOriginCampus());
        leg.setDestCampus(c.route.getDestCampus());
        leg.setBusPlate(c.schedule.getBusPlate());
        leg.setDepartDate(c.schedule.getDepartDate());
        leg.setDepartTime(c.schedule.getDepartTime());
        leg.setPrice(safePrice(c.schedule.getPrice()));
        leg.setTotalSeats(c.schedule.getTotalSeats());
        leg.setRemainingSeats(c.schedule.getRemainingSeats());
        leg.setRouteDurationMin(c.route.getDurationMin());
        leg.setRideDurationMin(c.rideMin);
        leg.setOriginStopId(c.origin.getId());
        leg.setOriginStopName(c.origin.getStopName());
        leg.setOriginOffsetMin(c.origin.getArriveOffsetMin());
        leg.setOriginBoardingTip(c.origin.getBoardingTip());
        leg.setBoardDateTime(c.boardDT.format(DT_OUT));
        leg.setDestStopId(c.dest.getId());
        leg.setDestStopName(c.dest.getStopName());
        leg.setDestOffsetMin(c.dest.getArriveOffsetMin());
        leg.setArriveDateTime(c.arriveDT.format(DT_OUT));
        leg.setCrossNight(c.crossNight);
        leg.setCanBook(c.schedule.getCanBook());
        leg.setIsCutoff(c.schedule.getIsCutoff());
        leg.setAlreadyBooked(c.schedule.getAlreadyBooked());
        return leg;
    }

    private RouteStopPair matchDirectPair(List<RouteStopVO> stops, String originName, String destName) {
        if (stops == null || stops.size() < 2) return null;
        if (originName != null && destName != null) {
            for (RouteStopVO s1 : stops) {
                if (!originName.equals(s1.getStopName())) continue;
                for (RouteStopVO s2 : stops) {
                    if (destName.equals(s2.getStopName()) && s2.getStopOrder() > s1.getStopOrder()) {
                        return new RouteStopPair(s1, s2);
                    }
                }
            }
            return null;
        }
        if (destName != null) {
            RouteStopVO first = stops.get(0);
            for (RouteStopVO s2 : stops) {
                if (destName.equals(s2.getStopName()) && s2.getStopOrder() > first.getStopOrder()) {
                    return new RouteStopPair(first, s2);
                }
            }
            return null;
        }
        if (originName != null) {
            RouteStopVO last = stops.get(stops.size() - 1);
            for (RouteStopVO s1 : stops) {
                if (originName.equals(s1.getStopName()) && last.getStopOrder() > s1.getStopOrder()) {
                    return new RouteStopPair(s1, last);
                }
            }
        }
        return null;
    }

    private boolean matchesTime(DirectLegCandidate c, AiTripIntent intent) {
        return intent.matchesTime(c.schedule.getDepartDate(), c.boardDT, c.arriveDT);
    }

    private String buildUnavailableSummary(int cutoffCnt, int bookedCnt, int soldOutCnt) {
        List<String> parts = new ArrayList<>();
        if (cutoffCnt > 0) parts.add(cutoffCnt + " 班已过发车前 15 分钟截止线");
        if (bookedCnt > 0) parts.add(bookedCnt + " 班你已购票");
        if (soldOutCnt > 0) parts.add(soldOutCnt + " 班已售罄");
        return String.join("，", parts);
    }

    private AiParsedIntentVO toIntentVO(AiTripIntent intent, LocalDate today) {
        AiParsedIntentVO vo = new AiParsedIntentVO();
        vo.setOriginStopName(intent.getOriginStopName());
        vo.setDestStopName(intent.getDestStopName());
        vo.setDepartDate(intent.getDepartDate());
        vo.setDepartAfter(intent.getDepartAfter() == null ? null : intent.getDepartAfter().format(HM_FMT));
        vo.setDepartBefore(intent.getDepartBefore() == null ? null : intent.getDepartBefore().format(HM_FMT));
        vo.setArriveBefore(intent.getArriveBefore() == null ? null : intent.getArriveBefore().format(HM_FMT));
        vo.setPreferFree(intent.isPreferFree());
        vo.setSeatPrefs(new ArrayList<>(intent.getSeatPrefs()));

        List<String> tags = new ArrayList<>();
        if (intent.getOriginStopName() != null && intent.getDestStopName() != null) {
            tags.add(intent.getOriginStopName() + " → " + intent.getDestStopName());
        } else if (intent.getDestStopName() != null) {
            tags.add("去 " + intent.getDestStopName());
        } else if (intent.getOriginStopName() != null) {
            tags.add("从 " + intent.getOriginStopName());
        }
        if (intent.isDateSpecified() && intent.getDepartDate() != null) {
            tags.add(CampusToneFormatter.friendlyDate(intent.getDepartDate(), today));
        }
        if (intent.getArriveBefore() != null) {
            tags.add(intent.getArriveBefore().format(HM_FMT) + " 前到");
        } else if (intent.getDepartAfter() != null && intent.getDepartBefore() != null) {
            tags.add(intent.getDepartAfter().format(HM_FMT) + "-" + intent.getDepartBefore().format(HM_FMT) + " 出发");
        } else if (intent.getDepartAfter() != null) {
            tags.add(intent.getDepartAfter().format(HM_FMT) + " 后出发");
        } else if (intent.getDepartBefore() != null) {
            tags.add(intent.getDepartBefore().format(HM_FMT) + " 前出发");
        }
        if (intent.isPreferFree()) tags.add("偏好免费");
        String seatDesc = CampusToneFormatter.friendlySeatPrefs(intent.getSeatPrefs());
        if (!seatDesc.isEmpty()) tags.add(seatDesc);
        vo.setSummaryTags(tags);
        return vo;
    }

    private List<String> buildDiscoveryQuickReplies(List<RouteWithStopsVO> routes, CampusStopLexicon lexicon) {
        List<String> replies = new ArrayList<>();
        if (lexicon.resolveExactOrAlias("弘德楼") != null && lexicon.resolveExactOrAlias("西南门") != null) {
            replies.add("明早 8 点半去信工院，从西南门走");
        }
        if (lexicon.resolveExactOrAlias("校医院") != null) {
            replies.add("想去校医院，有没有免费的？");
        }
        if (lexicon.resolveExactOrAlias("明德苑") != null && lexicon.resolveExactOrAlias("综合训练馆") != null) {
            replies.add("明德苑去综合训练馆怎么坐？");
        }
        if (replies.isEmpty() && !routes.isEmpty()) {
            RouteWithStopsVO first = routes.get(0);
            replies.add("明天从" + first.getOriginCampus() + "去" + first.getDestCampus());
        }
        return replies;
    }

    private List<String> buildFollowUpReplies(AiTripIntent intent, boolean isTransfer, List<AiTripOptionVO> options) {
        List<String> replies = new ArrayList<>();
        if (!isTransfer) {
            if (!intent.getSeatPrefs().contains(AiTripIntent.SEAT_AISLE)) replies.add("换成靠过道");
            else replies.add("换成靠窗前排");
            if (intent.getDepartAfter() == null || intent.getDepartAfter().isBefore(LocalTime.NOON)) {
                replies.add("换成下午的");
            } else {
                replies.add("时间不限再看看");
            }
            if (!intent.isPreferFree()) replies.add("有没有免费的？");
        } else {
            replies.add("反过来怎么坐？");
            replies.add("时间不限再看看");
        }
        if (!isTransfer && !options.isEmpty() && replies.size() < 3 && intent.getOriginStopName() != null && intent.getDestStopName() != null) {
            replies.add("反过来找回程");
        }
        return replies.stream().limit(3).toList();
    }

    private static BigDecimal safePrice(BigDecimal p) {
        return p == null ? BigDecimal.ZERO : p;
    }

    private record RouteStopPair(RouteStopVO origin, RouteStopVO dest) {}

    private record DirectLegCandidate(
            RouteWithStopsVO route,
            RouteStopVO origin,
            RouteStopVO dest,
            ScheduleVO schedule,
            LocalDateTime boardDT,
            LocalDateTime arriveDT,
            int rideMin,
            boolean crossNight
    ) {}

    private enum DirectMatch {
        EXACT, PAID, OTHER_TIME, OTHER_DATE, OTHER_DATE_AND_TIME
    }

    private record ScoredDirect(DirectLegCandidate candidate, int score, DirectMatch match) {}

    private record DirectSearchOutcome(List<ScoredDirect> scored, String unavailableSummary) {}

    private record ScoredTransfer(
            DirectLegCandidate leg1,
            DirectLegCandidate leg2,
            String transferStopName,
            int waitMin,
            int totalMin,
            BigDecimal totalPrice,
            int score
    ) {}
}
