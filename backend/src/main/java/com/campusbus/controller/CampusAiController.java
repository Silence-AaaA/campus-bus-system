package com.campusbus.controller;

import com.campusbus.ai.TripPlannerService;
import com.campusbus.common.ApiResponse;
import com.campusbus.dto.AiPlanRequest;
import com.campusbus.security.AuthContext;
import com.campusbus.vo.AiPlanResponseVO;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 校园班车订票系统 — 乘客端智能出行与选座助手接口
 * 受 /api/passenger/** 角色拦截器保护，仅乘客本人可调用；下单仍走既有 POST /api/passenger/orders 原子事务。
 */
@RestController
@RequestMapping("/api/passenger/ai")
public class CampusAiController {
    private final TripPlannerService tripPlannerService;

    public CampusAiController(TripPlannerService tripPlannerService) {
        this.tripPlannerService = tripPlannerService;
    }

    @PostMapping("/plan")
    public ApiResponse<AiPlanResponseVO> planTrip(@Valid @RequestBody AiPlanRequest body) {
        Long uid = AuthContext.get().getId();
        return ApiResponse.ok(tripPlannerService.plan(uid, body));
    }
}
