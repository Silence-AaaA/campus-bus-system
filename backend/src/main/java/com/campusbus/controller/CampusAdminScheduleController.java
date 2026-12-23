package com.campusbus.controller;

import com.campusbus.common.ApiResponse;
import com.campusbus.common.PageResult;
import com.campusbus.dto.ScheduleCreateRequest;
import com.campusbus.dto.ScheduleStatusRequest;
import com.campusbus.dto.ScheduleUpdateRequest;
import com.campusbus.entity.Schedule;
import com.campusbus.service.ScheduleService;
import com.campusbus.vo.AdminSeatVO;
import com.campusbus.vo.ScheduleVO;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

/** 校园班车订票系统 — 管理端班次排班与实时座位图接口 */
@RestController
@RequestMapping("/api/admin/schedules")
public class CampusAdminScheduleController {
    private final ScheduleService svc;
    public CampusAdminScheduleController(ScheduleService svc) { this.svc = svc; }

    @GetMapping
    public ApiResponse<PageResult<ScheduleVO>> pageSchedules(
            @RequestParam(required = false) Long routeId,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate departDate,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") Integer pageNum,
            @RequestParam(defaultValue = "10") Integer pageSize) {
        return ApiResponse.ok(svc.pageAdminSchedules(routeId, departDate, status, pageNum, pageSize));
    }

    @PostMapping
    public ApiResponse<Schedule> addSchedule(@Valid @RequestBody ScheduleCreateRequest body) {
        return ApiResponse.ok(svc.createSchedule(body));
    }

    @PutMapping("/{id}")
    public ApiResponse<Schedule> editSchedule(@PathVariable("id") Long scheduleId,
                                              @Valid @RequestBody ScheduleUpdateRequest body) {
        return ApiResponse.ok(svc.updateSchedule(scheduleId, body));
    }

    @PatchMapping("/{id}/status")
    public ApiResponse<Void> changeScheduleStatus(@PathVariable("id") Long scheduleId,
                                                    @Valid @RequestBody ScheduleStatusRequest body) {
        svc.updateScheduleStatus(scheduleId, body.getStatus());
        return ApiResponse.ok();
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> removeSchedule(@PathVariable("id") Long scheduleId) {
        svc.softDeleteSchedule(scheduleId);
        return ApiResponse.ok();
    }

    @GetMapping("/{id}/seats")
    public ApiResponse<List<AdminSeatVO>> inspectSeatMap(@PathVariable("id") Long scheduleId) {
        return ApiResponse.ok(svc.getAdminSeats(scheduleId));
    }
}
