package com.campusbus.controller;

import com.campusbus.common.ApiResponse;
import com.campusbus.common.PageResult;
import com.campusbus.service.StatsService;
import com.campusbus.vo.RouteStatsVO;
import com.campusbus.vo.ScheduleStatsVO;
import com.campusbus.vo.StatsSummaryVO;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

/** 校园班车订票系统 — 管理端运营统计接口 */
@RestController
@RequestMapping("/api/admin/stats")
public class CampusAdminStatsController {
    private final StatsService svc;
    public CampusAdminStatsController(StatsService svc) { this.svc = svc; }

    @GetMapping("/summary")
    public ApiResponse<StatsSummaryVO> fetchSummary(
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate endDate) {
        return ApiResponse.ok(svc.getSummary(startDate, endDate));
    }

    @GetMapping("/by-schedule")
    public ApiResponse<PageResult<ScheduleStatsVO>> fetchBySchedule(
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate endDate,
            @RequestParam(required = false) Long routeId,
            @RequestParam(defaultValue = "1") Integer pageNum,
            @RequestParam(defaultValue = "10") Integer pageSize) {
        return ApiResponse.ok(svc.pageBySchedule(startDate, endDate, routeId, pageNum, pageSize));
    }

    @GetMapping("/by-route")
    public ApiResponse<PageResult<RouteStatsVO>> fetchByRoute(
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate endDate,
            @RequestParam(defaultValue = "1") Integer pageNum,
            @RequestParam(defaultValue = "10") Integer pageSize) {
        return ApiResponse.ok(svc.pageByRoute(startDate, endDate, pageNum, pageSize));
    }
}
