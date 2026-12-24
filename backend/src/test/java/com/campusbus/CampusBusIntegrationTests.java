package com.campusbus;

import com.campusbus.common.BusinessException;
import com.campusbus.dto.LoginRequest;
import com.campusbus.dto.OrderCreateRequest;
import com.campusbus.dto.RefundApplyRequest;
import com.campusbus.dto.RefundReviewRequest;
import com.campusbus.dto.RouteStatusRequest;
import com.campusbus.dto.ScheduleCreateRequest;
import com.campusbus.entity.Schedule;
import com.campusbus.mapper.ScheduleMapper;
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
import com.campusbus.vo.ScheduleVO;
import com.campusbus.vo.StatsSummaryVO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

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

    @Autowired
    private ScheduleMapper scheduleMapper;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    void testPassengerAvailabilityAndPagination() {
        var all = scheduleService.pagePassengerSchedules(1L, null, null, 1L, 1, 100);
        assertTrue(all.getList().stream().anyMatch(row -> row.getId() == 6L && row.getIsCutoff()));
        assertTrue(all.getList().stream().anyMatch(row -> row.getId() == 1L && row.getAlreadyBooked()));
        var bookable = all.getList().stream().filter(ScheduleVO::getCanBook).map(ScheduleVO::getId).toList();
        assertTrue(bookable.containsAll(List.of(2L, 3L)));
        assertFalse(bookable.contains(1L));
        assertFalse(bookable.contains(6L));
        var secondPage = scheduleService.pagePassengerSchedules(1L, null, true, 1L, 2, 1);
        assertEquals(bookable.size(), secondPage.getTotal());
        assertEquals(bookable.get(1), secondPage.getList().get(0).getId());
        var otherPassenger = scheduleService.pagePassengerSchedules(1L, null, true, 4L, 1, 100);
        var otherIds = otherPassenger.getList().stream().map(ScheduleVO::getId).toList();
        assertTrue(otherIds.containsAll(List.of(1L, 2L, 3L)));
        assertFalse(otherIds.contains(6L));
        assertTrue(scheduleMapper.selectPassengerScheduleDetail(2L, 3L).getCanBook());
    }

    @Test
    void testAdminPaginationBounds() {
        var routes = routeService.pageAdminRoutes(null, null, 0, null);
        assertEquals(1, routes.getPageNum());
        assertEquals(10, routes.getPageSize());
        assertFalse(routes.getList().isEmpty());
        var schedules = scheduleService.pageAdminSchedules(null, null, null, Integer.MAX_VALUE, 200);
        assertEquals(100, schedules.getPageSize());
        assertTrue(schedules.getList().isEmpty());
        assertTrue(schedules.getTotal() > 0);
        var orders = orderService.pageAdminOrders(null, null, null, null, 1, 2);
        assertEquals(2, orders.getList().size());
    }

    @Test
    void testConcurrentBookingsOnDifferentSeats() throws Exception {
        var seats = scheduleSeatMapper.selectPassengerSeatsByScheduleId(2L).stream()
                .filter(seat -> "AVAILABLE".equals(seat.getSeatStatus())).limit(2).toList();
        int remaining = scheduleMapper.selectByIdActive(2L).getRemainingSeats();
        var workers = Executors.newFixedThreadPool(2);
        var ready = new CountDownLatch(2);
        try {
            var first = workers.submit(() -> bookAndRollback(1L, seats.get(0), ready));
            var second = workers.submit(() -> bookAndRollback(2L, seats.get(1), ready));
            assertEquals("BOOKED", first.get(10, TimeUnit.SECONDS));
            assertEquals("BOOKED", second.get(10, TimeUnit.SECONDS));
        } finally {
            workers.shutdownNow();
        }
        assertEquals(remaining, scheduleMapper.selectByIdActive(2L).getRemainingSeats());
    }

    private String bookAndRollback(Long passengerId, PassengerSeatVO seat, CountDownLatch ready) throws InterruptedException {
        var request = new OrderCreateRequest();
        request.setScheduleId(2L);
        request.setSeatId(seat.getId());
        ready.countDown();
        assertTrue(ready.await(5, TimeUnit.SECONDS));
        return new TransactionTemplate(transactionManager).execute(transaction -> {
            transaction.setRollbackOnly();
            return orderService.createOrder(passengerId, request).getOrderStatus();
        });
    }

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
        Schedule original = scheduleMapper.selectByIdActive(2L);
        OrderDetailVO booked = orderService.createOrder(1L, createReq);
        assertEquals("BOOKED", booked.getOrderStatus());
        assertEquals(0, original.getPrice().compareTo(booked.getAmount()));
        assertEquals(original.getRemainingSeats() - 1, scheduleMapper.selectByIdActive(2L).getRemainingSeats());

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
        assertFalse(scheduleMapper.selectPassengerScheduleDetail(2L, 1L).getCanBook());

        // Approve refund -> releases seat & active_flag=NULL
        RefundReviewRequest approveReq = new RefundReviewRequest();
        approveReq.setAction("APPROVE");
        approveReq.setReviewRemark("同意退票测试");
        OrderDetailVO refunded = orderService.reviewRefund(booked.getId(), 1L, approveReq);
        assertEquals("REFUNDED", refunded.getOrderStatus());
        assertTrue(scheduleMapper.selectPassengerScheduleDetail(2L, 1L).getCanBook());
        assertEquals(original.getRemainingSeats(), scheduleMapper.selectByIdActive(2L).getRemainingSeats());

        // Re-book same schedule after refund must succeed
        OrderDetailVO rebooked = orderService.createOrder(1L, createReq);
        assertEquals("BOOKED", rebooked.getOrderStatus());
    }

    @Test
    @Transactional
    void testSoftDeleteAndRescheduleSameSlot() {
        // S9 (id=9) has 0 orders; soft delete releases active_slot so identical slot can be recreated
        Schedule original = scheduleMapper.selectByIdActive(9L);
        scheduleService.softDeleteSchedule(9L);

        ScheduleCreateRequest req = new ScheduleCreateRequest();
        req.setRouteId(original.getRouteId());
        req.setBusPlate(original.getBusPlate());
        req.setDepartDate(original.getDepartDate());
        req.setDepartTime(original.getDepartTime());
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
        List<ScheduleStatsVO> bySchedule = statsService.pageBySchedule(null, null, null, 1, 100).getList();
        List<RouteStatsVO> byRoute = statsService.pageByRoute(null, null, 1, 100).getList();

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
