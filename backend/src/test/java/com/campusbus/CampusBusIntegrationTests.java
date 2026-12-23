package com.campusbus;

import com.campusbus.common.BusinessException;
import com.campusbus.dto.LoginRequest;
import com.campusbus.dto.OrderCreateRequest;
import com.campusbus.dto.RefundApplyRequest;
import com.campusbus.dto.RefundReviewRequest;
import com.campusbus.dto.RouteStatusRequest;
import com.campusbus.dto.ScheduleCreateRequest;
import com.campusbus.entity.Schedule;
import com.campusbus.mapper.ScheduleSeatMapper;
import com.campusbus.security.JwtUtil;
import com.campusbus.security.LoginUser;
import com.campusbus.service.AuthService;
import com.campusbus.service.OrderService;
import com.campusbus.service.RouteService;
import com.campusbus.service.ScheduleService;
import com.campusbus.service.StatsService;
import com.campusbus.vo.LoginResponseVO;
import com.campusbus.vo.OrderDetailVO;
import com.campusbus.vo.PassengerSeatVO;
import com.campusbus.vo.RouteStatsVO;
import com.campusbus.vo.ScheduleStatsVO;
import com.campusbus.vo.StatsSummaryVO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class CampusBusIntegrationTests {

    @Autowired
    private AuthService authService;

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private RouteService routeService;

    @Autowired
    private ScheduleService scheduleService;

    @Autowired
    private OrderService orderService;

    @Autowired
    private StatsService statsService;

    @Autowired
    private ScheduleSeatMapper scheduleSeatMapper;

    @Test
    void testLoginAndJwtRoundTrip() {
        LoginRequest adminReq = new LoginRequest();
        adminReq.setRole("ADMIN");
        adminReq.setAccount("admin");
        adminReq.setPassword("admin123");
        LoginResponseVO adminRes = authService.login(adminReq);
        assertNotNull(adminRes.getToken());
        LoginUser parsed = jwtUtil.parseToken(adminRes.getToken());
        assertEquals("ADMIN", parsed.getRole());
        assertEquals("admin", parsed.getAccount());

        LoginRequest pReq = new LoginRequest();
        pReq.setRole("PASSENGER");
        pReq.setAccount("20240001");
        pReq.setPassword("123456");
        LoginResponseVO pRes = authService.login(pReq);
        assertEquals("PASSENGER", pRes.getUser().getRole());

        assertThrows(BusinessException.class, () -> jwtUtil.parseToken("invalid.token.value"));
    }

    @Test
    @Transactional
    void testEnableEmptyRouteRejected() {
        // R004 (id=4) is draft route with 0 stops
        BusinessException ex = assertThrows(BusinessException.class, () -> routeService.updateRouteStatus(4L, 1));
        assertEquals(400, ex.getCode());
    }

    @Test
    @Transactional
    void testBookDuplicateRefundApproveAndRebook() {
        // Passenger 1 (id=1) books S2 (id=2), where no active order exists for passenger 1
        List<PassengerSeatVO> seats = scheduleSeatMapper.selectPassengerSeatsByScheduleId(2L);
        PassengerSeatVO available = seats.stream()
                .filter(s -> "AVAILABLE".equals(s.getSeatStatus()))
                .findFirst()
                .orElseThrow();

        OrderCreateRequest createReq = new OrderCreateRequest();
        createReq.setScheduleId(2L);
        createReq.setSeatId(available.getId());
        OrderDetailVO booked = orderService.createOrder(1L, createReq);
        assertEquals("BOOKED", booked.getOrderStatus());
        assertEquals(0, new BigDecimal("5.00").compareTo(booked.getAmount()));

        // Same passenger repeat booking on same schedule must fail with 409
        PassengerSeatVO anotherSeat = seats.stream()
                .filter(s -> "AVAILABLE".equals(s.getSeatStatus()) && !s.getId().equals(available.getId()))
                .findFirst()
                .orElseThrow();
        OrderCreateRequest dupReq = new OrderCreateRequest();
        dupReq.setScheduleId(2L);
        dupReq.setSeatId(anotherSeat.getId());
        BusinessException dupEx = assertThrows(BusinessException.class, () -> orderService.createOrder(1L, dupReq));
        assertEquals(409, dupEx.getCode());

        // Apply refund
        RefundApplyRequest applyReq = new RefundApplyRequest();
        applyReq.setRefundReason("临时课程冲突需要取消行程");
        OrderDetailVO pending = orderService.applyRefund(booked.getId(), 1L, applyReq);
        assertEquals("REFUND_PENDING", pending.getOrderStatus());

        // Approve refund -> releases seat & active_flag=NULL
        RefundReviewRequest approveReq = new RefundReviewRequest();
        approveReq.setAction("APPROVE");
        approveReq.setReviewRemark("同意退票测试");
        OrderDetailVO refunded = orderService.reviewRefund(booked.getId(), 1L, approveReq);
        assertEquals("REFUNDED", refunded.getOrderStatus());

        // Re-book same schedule after refund must succeed
        OrderDetailVO rebooked = orderService.createOrder(1L, createReq);
        assertEquals("BOOKED", rebooked.getOrderStatus());
    }

    @Test
    @Transactional
    void testSoftDeleteAndRescheduleSameSlot() {
        // S9 (id=9) has 0 orders; soft delete releases active_slot so identical slot can be recreated
        scheduleService.softDeleteSchedule(9L);

        ScheduleCreateRequest req = new ScheduleCreateRequest();
        req.setRouteId(3L);
        req.setBusPlate("苏A·C3002");
        req.setDepartDate(LocalDate.now().plusDays(3));
        req.setDepartTime(LocalTime.of(11, 0));
        req.setPrice(BigDecimal.ZERO);
        req.setTotalSeats(20);
        Schedule recreated = scheduleService.createSchedule(req);
        assertNotNull(recreated.getId());
        assertEquals(20, recreated.getRemainingSeats());
        assertEquals(20, scheduleSeatMapper.selectPassengerSeatsByScheduleId(recreated.getId()).size());
    }

    @Test
    @Transactional
    void testStatsNoRowMultiplication() {
        StatsSummaryVO summary = statsService.getSummary(null, null);
        List<ScheduleStatsVO> bySchedule = statsService.pageBySchedule(null, null, null, 1, 50).getList();
        List<RouteStatsVO> byRoute = statsService.pageByRoute(null, null, 1, 50).getList();

        long sumSchedValid = bySchedule.stream().mapToLong(ScheduleStatsVO::getValidTickets).sum();
        long sumRouteValid = byRoute.stream().mapToLong(RouteStatsVO::getValidTickets).sum();
        assertEquals(summary.getValidTickets(), sumSchedValid);
        assertEquals(summary.getValidTickets(), sumRouteValid);

        BigDecimal sumRouteRev = byRoute.stream()
                .map(RouteStatsVO::getActualRevenue)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(0, summary.getTotalRevenue().compareTo(sumRouteRev));
    }
}
