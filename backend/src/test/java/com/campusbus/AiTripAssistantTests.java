package com.campusbus;

import com.campusbus.ai.AiIntentClient;
import com.campusbus.ai.AiTripIntent;
import com.campusbus.ai.CampusStopLexicon;
import com.campusbus.ai.LocalRuleIntentParser;
import com.campusbus.ai.SeatRecommender;
import com.campusbus.ai.TripPlannerService;
import com.campusbus.config.AiProperties;
import com.campusbus.dto.AiPlanRequest;
import com.campusbus.entity.ScheduleSeat;
import com.campusbus.mapper.RouteMapper;
import com.campusbus.mapper.ScheduleMapper;
import com.campusbus.mapper.ScheduleSeatMapper;
import com.campusbus.vo.AiPlanResponseVO;
import com.campusbus.vo.RouteStopVO;
import com.campusbus.vo.RouteWithStopsVO;
import com.campusbus.vo.ScheduleVO;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 智能出行与选座助手单元测试（零外部依赖，离线可跑）
 * 覆盖：别名对齐、多轮追问、到达截止倒推、1 次换乘衔接、邻近站步行兜底、防幻觉、座位偏好挑选。
 */
class AiTripAssistantTests {

    private List<RouteWithStopsVO> buildSampleRoutes() {
        RouteWithStopsVO r1 = new RouteWithStopsVO();
        r1.setId(1L);
        r1.setRouteCode("R001");
        r1.setRouteName("西校区西南门—东校区弘德楼线");
        r1.setOriginCampus("西校区西南门");
        r1.setDestCampus("东校区弘德楼");
        r1.setDurationMin(12);
        r1.setStatus(1);
        r1.setStops(List.of(
                stop(11L, 1L, 1, "西校区西南门", "START", 113.931350, 35.279950, 0, "西南门入内右侧候车点（北邻校医院）"),
                stop(12L, 1L, 2, "西校区零号楼", "WAYPOINT", 113.936100, 35.282150, 4, "零号楼北侧停靠点"),
                stop(13L, 1L, 3, "西校区图书馆", "WAYPOINT", 113.941820, 35.278480, 8, "图书馆北侧停靠点"),
                stop(14L, 1L, 4, "东校区弘德楼", "END", 113.945950, 35.277220, 12, "新东校区信息工程学院/弘德楼落客区")
        ));

        RouteWithStopsVO r2 = new RouteWithStopsVO();
        r2.setId(2L);
        r2.setRouteCode("R002");
        r2.setRouteName("东校区弘德楼—西校区西南门线");
        r2.setOriginCampus("东校区弘德楼");
        r2.setDestCampus("西校区西南门");
        r2.setDurationMin(12);
        r2.setStatus(1);
        r2.setStops(List.of(
                stop(21L, 2L, 1, "东校区弘德楼", "START", 113.945950, 35.277220, 0, "弘德楼发车位"),
                stop(22L, 2L, 2, "西校区食品学院", "WAYPOINT", 113.943520, 35.278250, 4, "食品学院东侧"),
                stop(23L, 2L, 3, "西校区综合训练馆", "WAYPOINT", 113.937700, 35.279280, 8, "综合训练馆东侧"),
                stop(24L, 2L, 4, "西校区西南门", "END", 113.931350, 35.279950, 12, "西南门内侧落客区")
        ));

        RouteWithStopsVO r3 = new RouteWithStopsVO();
        r3.setId(3L);
        r3.setRouteCode("R003");
        r3.setRouteName("东校区明德苑—西校区校医院线");
        r3.setOriginCampus("东校区明德苑");
        r3.setDestCampus("西校区校医院");
        r3.setDurationMin(15);
        r3.setStatus(1);
        r3.setStops(List.of(
                stop(31L, 3L, 1, "东校区明德苑", "START", 113.950150, 35.280480, 0, "明德苑公寓候车亭"),
                stop(32L, 3L, 2, "西校区食品学院", "WAYPOINT", 113.943520, 35.278250, 6, "食品学院停靠点"),
                stop(33L, 3L, 3, "西校区第一餐厅", "WAYPOINT", 113.936680, 35.280620, 11, "第一学生餐厅门口"),
                stop(34L, 3L, 4, "西校区校医院", "END", 113.931420, 35.280480, 15, "西南门北侧校医院门口落客区")
        ));

        return List.of(r1, r2, r3);
    }

    private RouteStopVO stop(Long id, Long routeId, int order, String name, String type,
                             double lng, double lat, int offset, String tip) {
        RouteStopVO s = new RouteStopVO();
        s.setId(id);
        s.setRouteId(routeId);
        s.setStopOrder(order);
        s.setStopName(name);
        s.setStopType(type);
        s.setLongitude(BigDecimal.valueOf(lng));
        s.setLatitude(BigDecimal.valueOf(lat));
        s.setArriveOffsetMin(offset);
        s.setBoardingTip(tip);
        return s;
    }

    private ScheduleVO schedule(Long id, Long routeId, String code, LocalDate date, LocalTime time,
                                BigDecimal price, int remain, boolean canBook, boolean isCutoff, boolean alreadyBooked) {
        ScheduleVO s = new ScheduleVO();
        s.setId(id);
        s.setRouteId(routeId);
        s.setRouteCode(code);
        s.setRouteName(code + "测试线");
        s.setBusPlate("豫G·C" + id);
        s.setDepartDate(date);
        s.setDepartTime(time);
        s.setPrice(price);
        s.setTotalSeats(20);
        s.setRemainingSeats(remain);
        s.setStatus("OPEN");
        s.setCanBook(canBook);
        s.setIsCutoff(isCutoff);
        s.setAlreadyBooked(alreadyBooked);
        return s;
    }

    private ScheduleSeat seat(Long scheduleId, Long id, String no, int row, String col, String status) {
        ScheduleSeat s = new ScheduleSeat();
        s.setScheduleId(scheduleId);
        s.setId(id);
        s.setSeatNo(no);
        s.setSeatRow(row);
        s.setSeatCol(col);
        s.setSeatStatus(status);
        return s;
    }

    private TripPlannerService createService(LocalDateTime now,
                                             List<RouteWithStopsVO> routes,
                                             List<ScheduleVO> schedules,
                                             List<ScheduleSeat> seatsForAll) {
        RouteMapper routeMapper = mock(RouteMapper.class);
        ScheduleMapper scheduleMapper = mock(ScheduleMapper.class);
        ScheduleSeatMapper seatMapper = mock(ScheduleSeatMapper.class);

        when(scheduleMapper.selectNow()).thenReturn(now);
        when(routeMapper.selectEnabledRoutesWithStops()).thenReturn(routes);
        when(scheduleMapper.selectPassengerCandidatesForAi(eq(100L), any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(schedules);
        when(seatMapper.selectSeatsForRecommendation(any())).thenReturn(seatsForAll);

        AiProperties props = new AiProperties();
        props.setEnabled(false); // 默认走本地规则
        AiIntentClient client = new AiIntentClient(props, new LocalRuleIntentParser(), new ObjectMapper());
        return new TripPlannerService(client, routeMapper, scheduleMapper, new SeatRecommender(seatMapper));
    }

    @Test
    void testAliasArriveBeforeAndSeatPref() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 22, 10, 0);
        LocalDate tomorrow = now.toLocalDate().plusDays(1);
        List<ScheduleVO> schedules = List.of(
                schedule(1L, 1L, "R001", tomorrow, LocalTime.of(8, 0), new BigDecimal("1.00"), 18, true, false, false),
                schedule(2L, 1L, "R001", tomorrow, LocalTime.of(14, 0), new BigDecimal("1.00"), 20, true, false, false)
        );
        List<ScheduleSeat> seats = List.of(
                seat(1L, 101L, "01A", 1, "A", "LOCKED"),
                seat(1L, 102L, "01B", 1, "B", "AVAILABLE"),
                seat(1L, 103L, "01D", 1, "D", "AVAILABLE"),
                seat(1L, 104L, "02A", 2, "A", "AVAILABLE")
        );

        TripPlannerService service = createService(now, buildSampleRoutes(), schedules, seats);
        AiPlanRequest req = new AiPlanRequest();
        req.setMessage("明早 8 点半在信息工程学院有课，从西南门出发，要前排靠窗");
        AiPlanResponseVO res = service.plan(100L, req);

        assertEquals("LOCAL_RULE", res.getMode());
        assertEquals("RECOMMENDED", res.getStatus());
        assertEquals("西校区西南门", res.getIntent().getOriginStopName());
        assertEquals("东校区弘德楼", res.getIntent().getDestStopName());
        assertEquals("08:30", res.getIntent().getArriveBefore());
        assertEquals(1, res.getOptions().size());
        assertEquals(1L, res.getOptions().get(0).getLegs().get(0).getScheduleId());
        // 01A 已锁，必须真实挑出 01D，绝不瞎推 01A
        assertEquals("01D", res.getOptions().get(0).getLegs().get(0).getRecommendedSeat().getSeatNo());
        assertTrue(res.getReplyText().contains("01D"));
        assertTrue(res.getReplyText().contains("18 分钟缓冲"));
    }

    @Test
    void testOneTransferRecommendation() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 22, 8, 0);
        LocalDate tomorrow = now.toLocalDate().plusDays(1);
        List<ScheduleVO> schedules = List.of(
                // R003 09:00 明德苑 -> 09:06 食品学院
                schedule(5L, 3L, "R003", tomorrow, LocalTime.of(9, 0), BigDecimal.ZERO, 19, true, false, false),
                // R002 09:10 弘德楼 -> 09:14 食品学院 -> 09:18 综合训练馆（衔接等 8 分钟）
                schedule(6L, 2L, "R002", tomorrow, LocalTime.of(9, 10), new BigDecimal("1.00"), 15, true, false, false)
        );
        List<ScheduleSeat> seats = List.of(seat(5L, 201L, "01A", 1, "A", "AVAILABLE"),
                seat(6L, 302L, "01B", 1, "B", "AVAILABLE"));

        TripPlannerService service = createService(now, buildSampleRoutes(), schedules, seats);
        AiPlanRequest req = new AiPlanRequest();
        req.setMessage("明天从明德苑去综合训练馆怎么坐？");
        AiPlanResponseVO res = service.plan(100L, req);

        assertEquals("ALTERNATIVE", res.getStatus());
        assertEquals("TRANSFER", res.getOptions().get(0).getType());
        assertEquals("西校区食品学院", res.getOptions().get(0).getTransferStopName());
        assertEquals(8, res.getOptions().get(0).getTransferWaitMin());
        assertEquals(2, res.getOptions().get(0).getLegs().size());
        assertEquals(201L, res.getOptions().get(0).getLegs().get(0).getRecommendedSeat().getId());
        assertEquals(302L, res.getOptions().get(0).getLegs().get(1).getRecommendedSeat().getId());
        assertTrue(res.getReplyText().contains("09:18"));

        req.setMessage("明天从明德苑去综合训练馆，有没有免费的？");
        AiPlanResponseVO paid = service.plan(100L, req);
        assertTrue(paid.getOptions().get(0).getTags().contains("付费备选"));
        assertTrue(paid.getReplyText().contains("¥1"));

        req.setMessage("明天从明德苑去综合训练馆，9:15前到");
        AiPlanResponseVO late = service.plan(100L, req);
        assertEquals("09:15", late.getIntent().getArriveBefore());
        assertTrue(late.getOptions().stream().noneMatch(option -> "TRANSFER".equals(option.getType())));
    }

    @Test
    void testOnTimeTransferBeatsLateDirectRoute() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 22, 8, 0);
        LocalDate tomorrow = now.toLocalDate().plusDays(1);
        var routes = buildSampleRoutes();
        routes.get(0).setStops(List.of(routes.get(2).getStops().get(0), routes.get(1).getStops().get(2)));
        var schedules = List.of(
                schedule(1L, 1L, "R001", tomorrow, LocalTime.of(10, 0), BigDecimal.ONE, 18, true, false, false),
                schedule(5L, 3L, "R003", tomorrow, LocalTime.of(9, 0), BigDecimal.ZERO, 19, true, false, false),
                schedule(6L, 2L, "R002", tomorrow, LocalTime.of(9, 10), BigDecimal.ONE, 15, true, false, false));
        TripPlannerService service = createService(now, routes, schedules, List.of());
        AiPlanRequest request = new AiPlanRequest();
        request.setMessage("明天从明德苑去综合训练馆，9:20前到");
        var result = service.plan(100L, request);
        assertEquals("TRANSFER", result.getOptions().get(0).getType());
        assertTrue(result.getReplyText().contains("09:18"));

        request.setMessage("明天从明德苑去综合训练馆，9:15前到");
        var late = service.plan(100L, request);
        assertEquals("ALTERNATIVE", late.getStatus());
        assertTrue(late.getReplyText().contains("晚 53 分钟"));
    }

    @Test
    void testNextDayConnectionCannotMeetFirstDayDeadline() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 22, 8, 0);
        LocalDate tomorrow = now.toLocalDate().plusDays(1);
        var schedules = List.of(
                schedule(5L, 3L, "R003", tomorrow, LocalTime.of(23, 30), BigDecimal.ZERO, 19, true, false, false),
                schedule(6L, 2L, "R002", tomorrow.plusDays(1), LocalTime.of(0, 10), BigDecimal.ONE, 15, true, false, false));
        TripPlannerService service = createService(now, buildSampleRoutes(), schedules, List.of());
        AiPlanRequest request = new AiPlanRequest();
        request.setMessage("明天从明德苑去综合训练馆");
        assertTrue(service.plan(100L, request).getReplyText().contains("后天 00:18"));
        request.setMessage("明天从明德苑去综合训练馆，23:55前到");
        var result = service.plan(100L, request);
        assertEquals("23:55", result.getIntent().getArriveBefore());
        assertTrue(result.getOptions().stream().noneMatch(option -> "TRANSFER".equals(option.getType())));
    }

    @Test
    void testWalkFallbackNearbyStop() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 22, 8, 0);
        LocalDate tomorrow = now.toLocalDate().plusDays(1);
        // 只有 R001 西南门 -> 弘德楼，校医院距西南门约 60 米
        List<ScheduleVO> schedules = List.of(
                schedule(1L, 1L, "R001", tomorrow, LocalTime.of(8, 0), new BigDecimal("1.00"), 18, true, false, false)
        );
        List<ScheduleSeat> seats = List.of(seat(1L, 201L, "01A", 1, "A", "AVAILABLE"));

        TripPlannerService service = createService(now, buildSampleRoutes(), schedules, seats);
        AiPlanRequest req = new AiPlanRequest();
        req.setMessage("明天从校医院去弘德楼");
        AiPlanResponseVO res = service.plan(100L, req);

        assertEquals("ALTERNATIVE", res.getStatus());
        assertTrue(res.getOptions().get(0).isApproximate());
        assertNotNull(res.getOptions().get(0).getWalkNote());
        assertTrue(res.getOptions().get(0).getWalkNote().contains("西校区西南门"));
    }

    @Test
    void testFollowUpHistoryAndSeatChange() {
        CampusStopLexicon lexicon = new CampusStopLexicon(buildSampleRoutes());
        LocalRuleIntentParser parser = new LocalRuleIntentParser();
        LocalDateTime now = LocalDateTime.of(2026, 12, 22, 10, 0);

        AiPlanRequest.ChatTurn turn1 = new AiPlanRequest.ChatTurn();
        turn1.setRole("user");
        turn1.setContent("明早 8 点半去信工院，从西南门走");

        AiTripIntent merged = parser.parseWithHistory("换成下午的，还要靠过道", List.of(turn1), lexicon, now);
        assertEquals("西校区西南门", merged.getOriginStopName());
        assertEquals("东校区弘德楼", merged.getDestStopName());
        assertEquals(now.toLocalDate().plusDays(1), merged.getDepartDate());
        assertEquals(LocalTime.of(12, 0), merged.getDepartAfter());
        assertNull(merged.getArriveBefore());
        assertTrue(merged.getSeatPrefs().contains(AiTripIntent.SEAT_AISLE));
    }

    @Test
    void testUnknownStopNoHallucination() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 22, 10, 0);
        TripPlannerService service = createService(now, buildSampleRoutes(), List.of(), List.of());

        AiPlanRequest req = new AiPlanRequest();
        req.setMessage("明天想去火星广场");
        AiPlanResponseVO res = service.plan(100L, req);

        assertEquals("NO_MATCH", res.getStatus());
        assertTrue(res.getOptions().isEmpty());
        assertTrue(res.getReplyText().contains("火星广场"));
        assertTrue(res.getReplyText().contains("西校区西南门"));
    }
}
