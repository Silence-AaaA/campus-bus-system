package com.campusbus.ai;

import com.campusbus.dto.AiPlanRequest;
import com.campusbus.mapper.RouteMapper;
import com.campusbus.mapper.ScheduleMapper;
import com.campusbus.mapper.ScheduleSeatMapper;
import com.campusbus.vo.AiPlanResponseVO;
import com.campusbus.vo.AiPlanResponseVO.AiParsedIntentVO;
import com.campusbus.vo.AiPlanResponseVO.AiTripLegVO;
import com.campusbus.vo.AiPlanResponseVO.AiTripOptionVO;
import com.campusbus.vo.PassengerSeatVO;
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
    private final ScheduleSeatMapper scheduleSeatMapper;

    public TripPlannerService(AiIntentClient aiIntentClient,
                              RouteMapper routeMapper,
                              ScheduleMapper scheduleMapper,
                              ScheduleSeatMapper scheduleSeatMapper) {
        this.aiIntentClient = aiIntentClient;
        this.routeMapper = routeMapper;
        this.scheduleMapper = scheduleMapper;
        this.scheduleSeatMapper = scheduleSeatMapper;
    }

    public AiPlanResponseVO plan(Long passengerId, AiPlanRequest request) {
        LocalDateTime now = scheduleMapper.selectNow();
        if (now == null) {
            now = LocalDateTime.now();
        }
        LocalDate today = now.toLocalDate();

        List<RouteWithStopsVO> routes = routeMapper.selectEnabledRoutesWithStops();
        CampusStopLexicon lexicon = new CampusStopLexicon(routes);

        AiIntentClient.ParseResult parsed = aiIntentClient.parse(
                request.getMessage(),
                request.getHistory(),
                lexicon,
                now
        );
        AiTripIntent intent = parsed.intent();

        AiPlanResponseVO resp = new AiPlanResponseVO();
        resp.setMode(parsed.mode());
        resp.setFallbackNotice(parsed.fallbackNotice());
        resp.setIntent(toIntentVO(intent, today));

        if (routes == null || routes.isEmpty()) {
            resp.setStatus("NO_MATCH");
            resp.setReplyText("目前系统里还没有已启用的班车线路，稍后再来看看或者联系管理员排班吧。");
            return resp;
        }

        // 未提及任何有效起终点
        if (!intent.hasAnyEndpoint()) {
            resp.setStatus(intent.getUnmatchedTerms().isEmpty() ? "NEED_CLARIFY" : "NO_MATCH");
            if (!intent.getUnmatchedTerms().isEmpty()) {
                String unknown = String.join("、", intent.getUnmatchedTerms());
                String availableStops = String.join("、", lexicon.getAllStopNames());
                resp.setReplyText("暂未找到「" + unknown + "」这个站点，目前开通的站点有：" + availableStops + "。你可以从里面选一个再问我。");
            } else if (intent.getClarifyQuestion() != null && !intent.getClarifyQuestion().isBlank()) {
                resp.setReplyText(intent.getClarifyQuestion());
            } else {
                resp.setReplyText("你想从哪儿出发、去哪个站，大概几点前到？直接说一句话就行，比如「明早 8 点半去信工院，从西南门走」。");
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

        // 拉取未来 7 天窗口内所有在售班次（减少反复查库）
        LocalDate fromDate = today;
        LocalDate toDate = today.plusDays(SEARCH_WINDOW_DAYS);
        if (intent.getDepartDate() != null && intent.getDepartDate().isAfter(toDate)) {
            toDate = intent.getDepartDate();
        }
        List<ScheduleVO> allCandidates = scheduleMapper.selectPassengerCandidatesForAi(passengerId, fromDate, toDate);
        Map<Long, List<ScheduleVO>> schedulesByRoute = allCandidates.stream()
                .collect(Collectors.groupingBy(ScheduleVO::getRouteId));

        // 统一执行直达检索（含分层放宽与原因记录）
        DirectSearchOutcome direct = searchDirectOptions(
                routes, schedulesByRoute, intent, intent.getOriginStopName(), intent.getDestStopName(), today
        );

        boolean assumedOrigin = intent.getOriginStopName() == null && intent.getDestStopName() != null;
        boolean assumedDest = intent.getOriginStopName() != null && intent.getDestStopName() == null;

        // 1) 直达命中
        if (!direct.scored.isEmpty()) {
            List<AiTripOptionVO> topOptions = direct.scored.stream()
                    .limit(3)
                    .map(sc -> materializeDirectOption(sc, intent, today, direct.relaxedDate, direct.priceFallback, null))
                    .toList();

            enrichSeats(topOptions, intent.getSeatPrefs());
            resp.setOptions(topOptions);
            resp.setStatus((direct.relaxedDate || direct.relaxedTime || direct.priceFallback) ? "ALTERNATIVE" : "RECOMMENDED");
            resp.setReplyText(CampusToneFormatter.buildMainReply(
                    intent, topOptions, today, assumedOrigin, assumedDest,
                    direct.relaxedDate, direct.relaxedTime, false, false, direct.priceFallback,
                    direct.unavailableSummary
            ));
            resp.setQuickReplies(buildFollowUpReplies(intent, false, topOptions));
            return resp;
        }

        // 2) 若起终点明确但无直达可订方案，尝试 1 次换乘图搜索
        if (intent.getOriginStopName() != null && intent.getDestStopName() != null) {
            List<ScoredTransfer> transfers = searchTransferOptions(
                    routes, schedulesByRoute, intent, intent.getOriginStopName(), intent.getDestStopName()
            );
            if (!transfers.isEmpty()) {
                List<AiTripOptionVO> topTransfers = transfers.stream()
                        .limit(3)
                        .map(tr -> materializeTransferOption(tr, today))
                        .toList();
                enrichSeats(topTransfers, intent.getSeatPrefs());
                resp.setOptions(topTransfers);
                resp.setStatus("ALTERNATIVE");
                resp.setReplyText(CampusToneFormatter.buildMainReply(
                        intent, topTransfers, today, false, false,
                        false, false, false, true, false,
                        direct.unavailableSummary
                ));
                resp.setQuickReplies(buildFollowUpReplies(intent, true, topTransfers));
                return resp;
            }
        }

        // 3) 尝试邻近站步行备选（基于 GCJ-02 直线距离 <= 250m）
        WalkFallbackResult walkResult = tryWalkFallback(routes, schedulesByRoute, lexicon, intent, today);
        if (walkResult != null && !walkResult.options.isEmpty()) {
            enrichSeats(walkResult.options, intent.getSeatPrefs());
            resp.setOptions(walkResult.options);
            resp.setStatus("ALTERNATIVE");
            resp.setReplyText(CampusToneFormatter.buildMainReply(
                    intent, walkResult.options, today, assumedOrigin, assumedDest,
                    walkResult.relaxedDate, walkResult.relaxedTime, true, false, walkResult.priceFallback,
                    direct.unavailableSummary
            ));
            resp.setQuickReplies(buildFollowUpReplies(intent, false, walkResult.options));
            return resp;
        }

        // 4) 确实无可用班次：坦诚解释真实原因，不瞎编
        resp.setStatus("NO_MATCH");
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
        msg.append("。可以试着换个日期或取消时间/免费限制再找找看。");
        resp.setReplyText(msg.toString());
        resp.setQuickReplies(List.of("不限时间再看看", "去掉免费限制", "反过来找回程"));
        return resp;
    }

    private DirectSearchOutcome searchDirectOptions(List<RouteWithStopsVO> routes,
                                                    Map<Long, List<ScheduleVO>> schedulesByRoute,
                                                    AiTripIntent intent,
                                                    String originName,
                                                    String destName,
                                                    LocalDate today) {
        List<DirectLegCandidate> allBookable = new ArrayList<>();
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
                allBookable.add(buildDirectCandidate(route, pair.origin, pair.dest, s));
            }
        }

        String unavailableSummary = buildUnavailableSummary(cutoffCnt, bookedCnt, soldOutCnt);
        if (allBookable.isEmpty()) {
            return new DirectSearchOutcome(List.of(), false, false, false, unavailableSummary);
        }

        // 第 1 优先级：严格满足日期 + 时间 + 免费偏好
        List<DirectLegCandidate> strict = allBookable.stream()
                .filter(c -> matchesDate(c, intent))
                .filter(c -> matchesTime(c, intent))
                .filter(c -> matchesPrice(c, intent))
                .toList();
        if (!strict.isEmpty()) {
            return new DirectSearchOutcome(rankDirect(strict, intent, false, false, false), false, false, false, unavailableSummary);
        }

        // 第 2 优先级：放宽免费要求（仍满足日期+时间）
        if (intent.isPreferFree()) {
            List<DirectLegCandidate> noFree = allBookable.stream()
                    .filter(c -> matchesDate(c, intent))
                    .filter(c -> matchesTime(c, intent))
                    .toList();
            if (!noFree.isEmpty()) {
                return new DirectSearchOutcome(rankDirect(noFree, intent, false, false, true), false, false, true, unavailableSummary);
            }
        }

        // 第 3 优先级：放宽时间窗（仍满足日期）
        if (intent.hasTimeConstraint()) {
            List<DirectLegCandidate> noTime = allBookable.stream()
                    .filter(c -> matchesDate(c, intent))
                    .toList();
            if (!noTime.isEmpty()) {
                return new DirectSearchOutcome(rankDirect(noTime, intent, false, true, false), false, true, false, unavailableSummary);
            }
        }

        // 第 4 优先级：放宽日期（找未来 7 天最近班次，优先满足时间窗）
        if (intent.isDateSpecified()) {
            List<DirectLegCandidate> otherDatesMatchTime = allBookable.stream()
                    .filter(c -> !Objects.equals(c.schedule.getDepartDate(), intent.getDepartDate()))
                    .filter(c -> matchesTime(c, intent))
                    .toList();
            if (!otherDatesMatchTime.isEmpty()) {
                return new DirectSearchOutcome(rankDirect(otherDatesMatchTime, intent, true, false, false), true, false, false, unavailableSummary);
            }
            List<DirectLegCandidate> otherDatesAny = allBookable.stream()
                    .filter(c -> !Objects.equals(c.schedule.getDepartDate(), intent.getDepartDate()))
                    .toList();
            if (!otherDatesAny.isEmpty()) {
                return new DirectSearchOutcome(rankDirect(otherDatesAny, intent, true, true, false), true, true, false, unavailableSummary);
            }
        }

        return new DirectSearchOutcome(List.of(), false, false, false, unavailableSummary);
    }

    private List<ScoredTransfer> searchTransferOptions(List<RouteWithStopsVO> routes,
                                                       Map<Long, List<ScheduleVO>> schedulesByRoute,
                                                       AiTripIntent intent,
                                                       String originName,
                                                       String destName) {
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
                    List<ScheduleVO> s2List = schedulesByRoute.getOrDefault(r2.getId(), List.of()).stream()
                            .filter(s -> Boolean.TRUE.equals(s.getCanBook()))
                            .toList();

                    for (ScheduleVO s1 : s1List) {
                        DirectLegCandidate c1 = buildDirectCandidate(r1, p1.origin, p1.dest, s1);
                        if (intent.getDepartAfter() != null && c1.boardDT.toLocalTime().isBefore(intent.getDepartAfter())) {
                            continue;
                        }
                        if (intent.getDepartBefore() != null && c1.boardDT.toLocalTime().isAfter(intent.getDepartBefore())) {
                            continue;
                        }

                        DirectLegCandidate bestLeg2 = null;
                        long bestWait = Long.MAX_VALUE;
                        for (ScheduleVO s2 : s2List) {
                            DirectLegCandidate c2 = buildDirectCandidate(r2, p2.origin, p2.dest, s2);
                            long waitMin = Duration.between(c1.arriveDT, c2.boardDT).toMinutes();
                            if (waitMin < MIN_TRANSFER_WAIT_MIN || waitMin > MAX_TRANSFER_WAIT_MIN) continue;
                            if (waitMin < bestWait) {
                                bestWait = waitMin;
                                bestLeg2 = c2;
                            }
                        }

                        if (bestLeg2 != null) {
                            String key = c1.schedule.getId() + "->" + bestLeg2.schedule.getId();
                            if (!dedupe.add(key)) continue;
                            long totalMin = Duration.between(c1.boardDT, bestLeg2.arriveDT).toMinutes();
                            BigDecimal totalPrice = safePrice(c1.schedule.getPrice()).add(safePrice(bestLeg2.schedule.getPrice()));
                            int score = scoreTransfer(totalMin, bestWait, totalPrice, c1, bestLeg2, intent);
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

    private WalkFallbackResult tryWalkFallback(List<RouteWithStopsVO> routes,
                                               Map<Long, List<ScheduleVO>> schedulesByRoute,
                                               CampusStopLexicon lexicon,
                                               AiTripIntent intent,
                                               LocalDate today) {
        if (intent.getOriginStopName() != null) {
            for (CampusStopLexicon.NearbyStop near : lexicon.findNearbyStops(intent.getOriginStopName(), MAX_WALK_METERS)) {
                DirectSearchOutcome out = searchDirectOptions(
                        routes, schedulesByRoute, intent, near.stopName, intent.getDestStopName(), today
                );
                if (!out.scored.isEmpty()) {
                    String note = intent.getOriginStopName() + "距" + near.stopName + "直线约 " + near.distanceMeters + " 米，步行过去就能上车";
                    List<AiTripOptionVO> opts = out.scored.stream().limit(2)
                            .map(sc -> materializeDirectOption(sc, intent, today, out.relaxedDate, out.priceFallback, note))
                            .toList();
                    return new WalkFallbackResult(opts, out.relaxedDate, out.relaxedTime, out.priceFallback);
                }
            }
        }

        if (intent.getDestStopName() != null) {
            for (CampusStopLexicon.NearbyStop near : lexicon.findNearbyStops(intent.getDestStopName(), MAX_WALK_METERS)) {
                DirectSearchOutcome out = searchDirectOptions(
                        routes, schedulesByRoute, intent, intent.getOriginStopName(), near.stopName, today
                );
                if (!out.scored.isEmpty()) {
                    String note = near.stopName + "距" + intent.getDestStopName() + "直线约 " + near.distanceMeters + " 米，下车步行很快就能到";
                    List<AiTripOptionVO> opts = out.scored.stream().limit(2)
                            .map(sc -> materializeDirectOption(sc, intent, today, out.relaxedDate, out.priceFallback, note))
                            .toList();
                    return new WalkFallbackResult(opts, out.relaxedDate, out.relaxedTime, out.priceFallback);
                }
            }
        }
        return null;
    }

    private List<ScoredDirect> rankDirect(List<DirectLegCandidate> list,
                                          AiTripIntent intent,
                                          boolean relaxedDate,
                                          boolean relaxedTime,
                                          boolean priceFallback) {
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
            scored.add(new ScoredDirect(c, score, relaxedDate || relaxedTime || priceFallback));
        }

        scored.sort(Comparator.comparingInt((ScoredDirect s) -> s.score).reversed()
                .thenComparing(s -> s.candidate.boardDT));
        return scored;
    }

    private int scoreTransfer(long totalMin, long waitMin, BigDecimal totalPrice,
                              DirectLegCandidate c1, DirectLegCandidate c2, AiTripIntent intent) {
        int score = 80;
        if (waitMin <= 60) score += 35;
        else if (waitMin <= 180) score += 15;
        else score -= 30;
        if (totalPrice.compareTo(BigDecimal.ZERO) == 0 && intent.isPreferFree()) score += 25;
        if (intent.getArriveBefore() != null) {
            LocalDateTime deadline = LocalDateTime.of(c2.schedule.getDepartDate(), intent.getArriveBefore());
            if (!c2.arriveDT.isAfter(deadline)) score += 20;
            else score -= 35;
        }
        score -= (int) Math.min(30, totalMin / 10);
        return score;
    }

    private AiTripOptionVO materializeDirectOption(ScoredDirect sc,
                                                     AiTripIntent intent,
                                                     LocalDate today,
                                                     boolean relaxedDate,
                                                     boolean priceFallback,
                                                     String walkNote) {
        DirectLegCandidate c = sc.candidate;
        AiTripLegVO leg = toLegVO(c);
        AiTripOptionVO opt = new AiTripOptionVO();
        opt.setOptionId("D-" + c.schedule.getId() + "-" + c.origin.getId() + "-" + c.dest.getId());
        opt.setType("DIRECT");
        opt.setApproximate(sc.approximate || walkNote != null);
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
        if (priceFallback) tags.add("付费备选");
        opt.setTags(tags);
        opt.setReason(CampusToneFormatter.buildDirectReason(leg, intent, today, relaxedDate));
        return opt;
    }

    private AiTripOptionVO materializeTransferOption(ScoredTransfer tr, LocalDate today) {
        AiTripLegVO l1 = toLegVO(tr.leg1);
        AiTripLegVO l2 = toLegVO(tr.leg2);
        AiTripOptionVO opt = new AiTripOptionVO();
        opt.setOptionId("T-" + tr.leg1.schedule.getId() + "-" + tr.leg2.schedule.getId());
        opt.setType("TRANSFER");
        opt.setApproximate(tr.waitMin > 180);
        opt.setTitle("经「" + tr.transferStopName + "」换乘 1 次 · " + tr.leg1.route.getRouteCode() + " → " + tr.leg2.route.getRouteCode());
        opt.setTransferStopName(tr.transferStopName);
        opt.setTransferWaitMin(tr.waitMin);
        opt.setTotalDurationMin(tr.totalMin);
        opt.setTotalPrice(tr.totalPrice);
        opt.setLegs(List.of(l1, l2));

        List<String> tags = new ArrayList<>();
        tags.add("1次换乘");
        if (tr.totalPrice.compareTo(BigDecimal.ZERO) == 0) tags.add("全程免费");
        if (tr.waitMin > 180) tags.add("等待较长");
        opt.setTags(tags);
        opt.setReason(CampusToneFormatter.buildTransferReason(opt, today));
        return opt;
    }

    /**
     * 仅为推荐出的可订班次加载脱敏座位表并按偏好挑选主推座号 + 最多 2 个备选座号。
     */
    private void enrichSeats(List<AiTripOptionVO> options, Set<String> seatPrefs) {
        Map<Long, List<PassengerSeatVO>> seatCache = new HashMap<>();
        for (AiTripOptionVO opt : options) {
            for (AiTripLegVO leg : opt.getLegs()) {
                if (!Boolean.TRUE.equals(leg.getCanBook())) continue;
                List<PassengerSeatVO> seats = seatCache.computeIfAbsent(
                        leg.getScheduleId(),
                        scheduleSeatMapper::selectPassengerSeatsByScheduleId
                );
                if (seats == null || seats.isEmpty()) continue;

                int maxRow = seats.stream().mapToInt(s -> s.getSeatRow() == null ? 1 : s.getSeatRow()).max().orElse(1);
                List<PassengerSeatVO> available = seats.stream()
                        .filter(s -> "AVAILABLE".equals(s.getSeatStatus()))
                        .sorted((a, b) -> Integer.compare(
                                scoreSeat(b, maxRow, seatPrefs),
                                scoreSeat(a, maxRow, seatPrefs)
                        ))
                        .toList();
                if (available.isEmpty()) continue;

                PassengerSeatVO best = available.get(0);
                leg.setRecommendedSeat(best);
                leg.setBackupSeats(available.stream().skip(1).limit(2).toList());
                boolean isBack = best.getSeatRow() != null && best.getSeatRow() >= Math.max(1, maxRow - 1);
                boolean isFront = best.getSeatRow() != null && best.getSeatRow() <= 3;
                leg.setSeatReason(CampusToneFormatter.buildSeatReason(
                        best.getSeatNo(),
                        best.getSeatRow() == null ? 1 : best.getSeatRow(),
                        best.getSeatCol(),
                        seatPrefs,
                        isBack,
                        isFront
                ));
            }
        }
    }

    private int scoreSeat(PassengerSeatVO seat, int maxRow, Set<String> prefs) {
        int row = seat.getSeatRow() == null ? 1 : seat.getSeatRow();
        String col = seat.getSeatCol() == null ? "A" : seat.getSeatCol();
        boolean isWindow = "A".equals(col) || "D".equals(col);
        int score = 50;

        if (prefs == null || prefs.isEmpty()) {
            // 默认倾向靠前靠窗
            if (isWindow) score += 20;
            score += Math.max(0, 20 - row * 2);
            return score;
        }
        if (prefs.contains(AiTripIntent.SEAT_WINDOW)) score += isWindow ? 40 : -15;
        if (prefs.contains(AiTripIntent.SEAT_AISLE)) score += !isWindow ? 40 : -15;
        if (prefs.contains(AiTripIntent.SEAT_FRONT)) score += Math.max(-10, 40 - (row - 1) * 8);
        if (prefs.contains(AiTripIntent.SEAT_BACK)) score += Math.max(-10, 40 - (maxRow - row) * 8);
        return score;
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

    private boolean matchesDate(DirectLegCandidate c, AiTripIntent intent) {
        return !intent.isDateSpecified() || Objects.equals(c.schedule.getDepartDate(), intent.getDepartDate());
    }

    private boolean matchesTime(DirectLegCandidate c, AiTripIntent intent) {
        if (!intent.hasTimeConstraint()) return true;
        LocalTime boardTime = c.boardDT.toLocalTime();
        if (intent.getDepartAfter() != null && boardTime.isBefore(intent.getDepartAfter())) {
            return false;
        }
        if (intent.getDepartBefore() != null && boardTime.isAfter(intent.getDepartBefore())) {
            return false;
        }
        if (intent.getArriveBefore() != null) {
            LocalDateTime deadline = LocalDateTime.of(c.schedule.getDepartDate(), intent.getArriveBefore());
            if (c.arriveDT.isAfter(deadline)) {
                return false;
            }
        }
        return true;
    }

    private boolean matchesPrice(DirectLegCandidate c, AiTripIntent intent) {
        return !intent.isPreferFree() || safePrice(c.schedule.getPrice()).compareTo(BigDecimal.ZERO) == 0;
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
        if (!options.isEmpty() && replies.size() < 3 && intent.getOriginStopName() != null && intent.getDestStopName() != null) {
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

    private record ScoredDirect(DirectLegCandidate candidate, int score, boolean approximate) {}

    private record DirectSearchOutcome(
            List<ScoredDirect> scored,
            boolean relaxedDate,
            boolean relaxedTime,
            boolean priceFallback,
            String unavailableSummary
    ) {}

    private record ScoredTransfer(
            DirectLegCandidate leg1,
            DirectLegCandidate leg2,
            String transferStopName,
            int waitMin,
            int totalMin,
            BigDecimal totalPrice,
            int score
    ) {}

    private record WalkFallbackResult(
            List<AiTripOptionVO> options,
            boolean relaxedDate,
            boolean relaxedTime,
            boolean priceFallback
    ) {}
}
