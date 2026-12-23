package com.campusbus.controller;

import com.campusbus.common.ApiResponse;
import com.campusbus.security.AuthContext;
import com.campusbus.service.CommonService;
import com.campusbus.vo.RouteVO;
import com.campusbus.vo.RouteWithStopsVO;
import com.campusbus.vo.UserProfileVO;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** 校园班车订票系统 — 已登录双角色公共查询接口 */
@RestController
@RequestMapping("/api/common")
public class CampusCommonController {
    private final CommonService svc;
    public CampusCommonController(CommonService svc) { this.svc = svc; }

    @GetMapping("/me")
    public ApiResponse<UserProfileVO> fetchSelfProfile() {
        return ApiResponse.ok(svc.getCurrentUserProfile(AuthContext.get()));
    }

    @GetMapping("/routes")
    public ApiResponse<List<RouteVO>> fetchRouteOptions() {
        return ApiResponse.ok(svc.listRoutes(AuthContext.get()));
    }

    @GetMapping("/routes/{id}/stops")
    public ApiResponse<RouteWithStopsVO> fetchRouteMapStops(@PathVariable("id") Long routeId) {
        return ApiResponse.ok(svc.getRouteWithStops(routeId));
    }
}
