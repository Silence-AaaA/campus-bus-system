package com.campusbus.controller;

import com.campusbus.common.ApiResponse;
import com.campusbus.common.PageResult;
import com.campusbus.dto.RefundReviewRequest;
import com.campusbus.security.AuthContext;
import com.campusbus.service.OrderService;
import com.campusbus.vo.OrderDetailVO;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

/** 校园班车订票系统 — 管理端订单查询与退票审核接口 */
@RestController
@RequestMapping("/api/admin/orders")
public class CampusAdminOrderController {
    private final OrderService svc;
    public CampusAdminOrderController(OrderService svc) { this.svc = svc; }

    @GetMapping
    public ApiResponse<PageResult<OrderDetailVO>> pageOrders(
            @RequestParam(required = false) String orderStatus,
            @RequestParam(required = false) Long routeId,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate departDate,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") Integer pageNum,
            @RequestParam(defaultValue = "10") Integer pageSize) {
        return ApiResponse.ok(svc.pageAdminOrders(orderStatus, routeId, departDate, keyword, pageNum, pageSize));
    }

    @PostMapping("/{id}/refund-review")
    public ApiResponse<OrderDetailVO> auditRefund(@PathVariable("id") Long orderId,
                                                  @Valid @RequestBody RefundReviewRequest body) {
        Long adminId = AuthContext.get().getId();
        return ApiResponse.ok(svc.reviewRefund(orderId, adminId, body));
    }
}
