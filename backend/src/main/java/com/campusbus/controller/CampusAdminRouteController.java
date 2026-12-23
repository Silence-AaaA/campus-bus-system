package com.campusbus.controller;

import com.campusbus.common.ApiResponse;
import com.campusbus.common.PageResult;
import com.campusbus.dto.RouteSaveRequest;
import com.campusbus.dto.RouteStatusRequest;
import com.campusbus.dto.RouteStopSaveRequest;
import com.campusbus.entity.Route;
import com.campusbus.entity.RouteStop;
import com.campusbus.service.RouteService;
import com.campusbus.vo.RouteVO;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

/** 校园班车订票系统 — 管理端线路与途经站点接口 */
@RestController
@RequestMapping("/api/admin/routes")
public class CampusAdminRouteController {
    private final RouteService svc;
    public CampusAdminRouteController(RouteService svc) { this.svc = svc; }

    @GetMapping
    public ApiResponse<PageResult<RouteVO>> pageRoutes(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Integer status,
            @RequestParam(defaultValue = "1") Integer pageNum,
            @RequestParam(defaultValue = "10") Integer pageSize) {
        return ApiResponse.ok(svc.pageAdminRoutes(keyword, status, pageNum, pageSize));
    }

    @PostMapping
    public ApiResponse<Route> addRoute(@Valid @RequestBody RouteSaveRequest body) {
        return ApiResponse.ok(svc.createRoute(body));
    }

    @PutMapping("/{id}")
    public ApiResponse<Route> editRoute(@PathVariable("id") Long routeId,
                                        @Valid @RequestBody RouteSaveRequest body) {
        return ApiResponse.ok(svc.updateRoute(routeId, body));
    }

    @PatchMapping("/{id}/status")
    public ApiResponse<Void> toggleRouteStatus(@PathVariable("id") Long routeId,
                                               @Valid @RequestBody RouteStatusRequest body) {
        svc.updateRouteStatus(routeId, body.getStatus());
        return ApiResponse.ok();
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> removeRoute(@PathVariable("id") Long routeId) {
        svc.softDeleteRoute(routeId);
        return ApiResponse.ok();
    }

    @PostMapping("/{id}/stops")
    public ApiResponse<RouteStop> appendStop(@PathVariable("id") Long routeId,
                                             @Valid @RequestBody RouteStopSaveRequest body) {
        return ApiResponse.ok(svc.addStop(routeId, body));
    }

    @PutMapping("/{id}/stops/{stopId}")
    public ApiResponse<RouteStop> editStop(@PathVariable("id") Long routeId,
                                           @PathVariable("stopId") Long stopId,
                                           @Valid @RequestBody RouteStopSaveRequest body) {
        return ApiResponse.ok(svc.updateStop(routeId, stopId, body));
    }

    @DeleteMapping("/{id}/stops/{stopId}")
    public ApiResponse<Void> removeStop(@PathVariable("id") Long routeId,
                                        @PathVariable("stopId") Long stopId) {
        svc.softDeleteStop(routeId, stopId);
        return ApiResponse.ok();
    }
}
