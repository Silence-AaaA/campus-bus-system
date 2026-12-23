package com.campusbus.controller;

import com.campusbus.common.ApiResponse;
import com.campusbus.common.PageResult;
import com.campusbus.dto.OrderCreateRequest;
import com.campusbus.dto.PasswordChangeRequest;
import com.campusbus.dto.ProfileUpdateRequest;
import com.campusbus.dto.RefundApplyRequest;
import com.campusbus.security.AuthContext;
import com.campusbus.service.OrderService;
import com.campusbus.service.PassengerService;
import com.campusbus.service.ScheduleService;
import com.campusbus.vo.OrderDetailVO;
import com.campusbus.vo.PassengerSeatVO;
import com.campusbus.vo.ScheduleVO;
import com.campusbus.vo.UserProfileVO;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

/** 校园班车订票系统 — 乘客端查票、选座、凭证、退票与个人中心接口 */
@RestController
@RequestMapping("/api/passenger")
public class CampusPassengerController {
    private final ScheduleService scheduleSvc;
    private final OrderService orderSvc;
    private final PassengerService passengerSvc;

    public CampusPassengerController(ScheduleService scheduleSvc,
                                     OrderService orderSvc,
                                     PassengerService passengerSvc) {
        this.scheduleSvc = scheduleSvc;
        this.orderSvc = orderSvc;
        this.passengerSvc = passengerSvc;
    }

    @GetMapping("/schedules")
    public ApiResponse<PageResult<ScheduleVO>> searchSchedules(
            @RequestParam(required = false) Long routeId,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate departDate,
            @RequestParam(required = false) Boolean onlyAvailable,
            @RequestParam(defaultValue = "1") Integer pageNum,
            @RequestParam(defaultValue = "10") Integer pageSize) {
        Long uid = AuthContext.get().getId();
        return ApiResponse.ok(scheduleSvc.pagePassengerSchedules(routeId, departDate, onlyAvailable, uid, pageNum, pageSize));
    }

    @GetMapping("/schedules/{id}/seats")
    public ApiResponse<List<PassengerSeatVO>> viewMaskedSeats(@PathVariable("id") Long scheduleId) {
        Long uid = AuthContext.get().getId();
        return ApiResponse.ok(scheduleSvc.getPassengerSeats(scheduleId, uid));
    }

    @PostMapping("/orders")
    public ApiResponse<OrderDetailVO> bookSeat(@Valid @RequestBody OrderCreateRequest body) {
        Long uid = AuthContext.get().getId();
        return ApiResponse.ok(orderSvc.createOrder(uid, body));
    }

    @GetMapping("/orders")
    public ApiResponse<PageResult<OrderDetailVO>> myOrders(
            @RequestParam(required = false) String orderStatus,
            @RequestParam(required = false) Long routeId,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate departDate,
            @RequestParam(defaultValue = "1") Integer pageNum,
            @RequestParam(defaultValue = "10") Integer pageSize) {
        Long uid = AuthContext.get().getId();
        return ApiResponse.ok(orderSvc.pagePassengerOrders(uid, orderStatus, routeId, departDate, pageNum, pageSize));
    }

    @GetMapping("/orders/{id}")
    public ApiResponse<OrderDetailVO> viewVoucher(@PathVariable("id") Long orderId) {
        Long uid = AuthContext.get().getId();
        return ApiResponse.ok(orderSvc.getPassengerOrderDetail(orderId, uid));
    }

    @PostMapping("/orders/{id}/refund")
    public ApiResponse<OrderDetailVO> requestRefund(@PathVariable("id") Long orderId,
                                                    @Valid @RequestBody RefundApplyRequest body) {
        Long uid = AuthContext.get().getId();
        return ApiResponse.ok(orderSvc.applyRefund(orderId, uid, body));
    }

    @PutMapping("/profile")
    public ApiResponse<UserProfileVO> editSelfProfile(@Valid @RequestBody ProfileUpdateRequest body) {
        Long uid = AuthContext.get().getId();
        return ApiResponse.ok(passengerSvc.updateProfile(uid, body));
    }

    @PutMapping("/password")
    public ApiResponse<Void> modifySelfPassword(@Valid @RequestBody PasswordChangeRequest body) {
        Long uid = AuthContext.get().getId();
        passengerSvc.changePassword(uid, body);
        return ApiResponse.ok();
    }
}
