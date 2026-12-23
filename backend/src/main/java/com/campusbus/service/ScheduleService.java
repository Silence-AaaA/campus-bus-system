package com.campusbus.service;

import com.campusbus.common.BusinessException;
import com.campusbus.common.PageResult;
import com.campusbus.dto.ScheduleCreateRequest;
import com.campusbus.dto.ScheduleUpdateRequest;
import com.campusbus.entity.Route;
import com.campusbus.entity.Schedule;
import com.campusbus.entity.ScheduleSeat;
import com.campusbus.mapper.RouteMapper;
import com.campusbus.mapper.ScheduleMapper;
import com.campusbus.mapper.ScheduleSeatMapper;
import com.campusbus.mapper.TicketOrderMapper;
import com.campusbus.vo.AdminSeatVO;
import com.campusbus.vo.PassengerSeatVO;
import com.campusbus.vo.ScheduleVO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

@Service
public class ScheduleService {
    private static final Set<Integer> ALLOWED_SEAT_COUNTS = Set.of(20, 32, 40, 44);
    private static final String[] SEAT_COLS = {"A", "B", "C", "D"};

    private final ScheduleMapper scheduleMapper;
    private final ScheduleSeatMapper scheduleSeatMapper;
    private final RouteMapper routeMapper;
    private final TicketOrderMapper ticketOrderMapper;

    public ScheduleService(ScheduleMapper scheduleMapper,
                           ScheduleSeatMapper scheduleSeatMapper,
                           RouteMapper routeMapper,
                           TicketOrderMapper ticketOrderMapper) {
        this.scheduleMapper = scheduleMapper;
        this.scheduleSeatMapper = scheduleSeatMapper;
        this.routeMapper = routeMapper;
        this.ticketOrderMapper = ticketOrderMapper;
    }

    public PageResult<ScheduleVO> pageAdminSchedules(Long routeId, LocalDate departDate, String status,
                                                     Integer pageNum, Integer pageSize) {
        int pn = PageResult.normalizePageNum(pageNum);
        int ps = PageResult.normalizePageSize(pageSize);
        int offset = PageResult.calculateOffset(pn, ps);
        long total = scheduleMapper.countAdminPage(routeId, departDate, status);
        List<ScheduleVO> list = total > 0 ? scheduleMapper.selectAdminPage(routeId, departDate, status, offset, ps) : List.of();
        return new PageResult<>(list, total, pn, ps);
    }

    public PageResult<ScheduleVO> pagePassengerSchedules(Long routeId, LocalDate departDate, Boolean onlyAvailable,
                                                         Long passengerId, Integer pageNum, Integer pageSize) {
        int pn = PageResult.normalizePageNum(pageNum);
        int ps = PageResult.normalizePageSize(pageSize);
        int offset = PageResult.calculateOffset(pn, ps);
        long total = scheduleMapper.countPassengerPage(routeId, departDate, onlyAvailable);
        List<ScheduleVO> list = total > 0
                ? scheduleMapper.selectPassengerPage(routeId, departDate, onlyAvailable, passengerId, offset, ps)
                : List.of();
        return new PageResult<>(list, total, pn, ps);
    }

    public List<PassengerSeatVO> getPassengerSeats(Long scheduleId, Long passengerId) {
        ScheduleVO schedule = scheduleMapper.selectPassengerScheduleDetail(scheduleId, passengerId);
        if (schedule == null) {
            throw new BusinessException(404, "班次不存在或当前不可售");
        }
        return scheduleSeatMapper.selectPassengerSeatsByScheduleId(scheduleId);
    }

    public List<AdminSeatVO> getAdminSeats(Long scheduleId) {
        Schedule schedule = scheduleMapper.selectByIdActive(scheduleId);
        if (schedule == null) {
            throw new BusinessException(404, "班次不存在");
        }
        return scheduleSeatMapper.selectAdminSeatsByScheduleId(scheduleId);
    }

    @Transactional
    public Schedule createSchedule(ScheduleCreateRequest request) {
        if (!ALLOWED_SEAT_COUNTS.contains(request.getTotalSeats())) {
            throw new BusinessException(400, "总座位数仅支持 20、32、40 或 44");
        }
        Route route = routeMapper.selectForShare(request.getRouteId());
        if (route == null) {
            throw new BusinessException(404, "所选线路不存在");
        }
        if (!Integer.valueOf(1).equals(route.getStatus())) {
            throw new BusinessException(400, "仅已启用的线路允许新增班次");
        }
        validateDepartAfterNow(request.getDepartDate().atTime(request.getDepartTime()));

        Schedule schedule = new Schedule();
        schedule.setRouteId(request.getRouteId());
        schedule.setBusPlate(request.getBusPlate());
        schedule.setDepartDate(request.getDepartDate());
        schedule.setDepartTime(request.getDepartTime());
        schedule.setPrice(request.getPrice());
        schedule.setTotalSeats(request.getTotalSeats());
        schedule.setRemainingSeats(request.getTotalSeats());
        schedule.setStatus("OPEN");
        scheduleMapper.insert(schedule);

        // 自动按 2+2 布局生成座位（01A-01D ...）
        int rows = request.getTotalSeats() / 4;
        List<ScheduleSeat> seats = new ArrayList<>(request.getTotalSeats());
        for (int r = 1; r <= rows; r++) {
            for (String col : SEAT_COLS) {
                ScheduleSeat seat = new ScheduleSeat();
                seat.setScheduleId(schedule.getId());
                seat.setSeatRow(r);
                seat.setSeatCol(col);
                seat.setSeatNo(String.format("%02d%s", r, col));
                seat.setSeatStatus("AVAILABLE");
                seats.add(seat);
            }
        }
        scheduleSeatMapper.batchInsert(seats);
        return schedule;
    }

    @Transactional
    public Schedule updateSchedule(Long id, ScheduleUpdateRequest request) {
        Schedule existing = scheduleMapper.selectForUpdate(id);
        if (existing == null) {
            throw new BusinessException(404, "班次不存在");
        }
        if ("CANCELLED".equals(existing.getStatus())) {
            throw new BusinessException(409, "已取消的班次不允许编辑");
        }
        Route targetRoute = routeMapper.selectForShare(request.getRouteId());
        if (targetRoute == null) {
            throw new BusinessException(404, "所选线路不存在");
        }
        if (!existing.getRouteId().equals(request.getRouteId())) {
            int orderCount = ticketOrderMapper.countAnyByScheduleId(id);
            if (orderCount > 0) {
                throw new BusinessException(409, "该班次已有订票记录（含已退票），禁止修改所属线路");
            }
            if (!Integer.valueOf(1).equals(targetRoute.getStatus())) {
                throw new BusinessException(400, "变更后的所属线路必须处于启用状态");
            }
        }
        validateDepartAfterNow(request.getDepartDate().atTime(request.getDepartTime()));

        existing.setRouteId(request.getRouteId());
        existing.setBusPlate(request.getBusPlate());
        existing.setDepartDate(request.getDepartDate());
        existing.setDepartTime(request.getDepartTime());
        existing.setPrice(request.getPrice());
        scheduleMapper.updateEditableFields(existing);
        return existing;
    }

    @Transactional
    public void updateScheduleStatus(Long id, String targetStatus) {
        Schedule existing = scheduleMapper.selectForUpdate(id);
        if (existing == null) {
            throw new BusinessException(404, "班次不存在");
        }
        if ("CANCELLED".equals(existing.getStatus()) && !"CANCELLED".equals(targetStatus)) {
            throw new BusinessException(409, "已取消的班次状态不可逆，禁止恢复为在售或停售");
        }
        if ("OPEN".equals(targetStatus)) {
            Route route = routeMapper.selectForShare(existing.getRouteId());
            if (route == null || !Integer.valueOf(1).equals(route.getStatus())) {
                throw new BusinessException(409, "所属线路未启用，无法将班次置为在售");
            }
        }
        scheduleMapper.updateStatus(id, targetStatus);
    }

    @Transactional
    public void softDeleteSchedule(Long id) {
        Schedule existing = scheduleMapper.selectForUpdate(id);
        if (existing == null) {
            throw new BusinessException(404, "班次不存在");
        }
        int orderCount = ticketOrderMapper.countAnyByScheduleId(id);
        if (orderCount > 0) {
            throw new BusinessException(409, "该班次已有订票记录（含已退票），禁止删除");
        }
        scheduleSeatMapper.softDeleteByScheduleId(id);
        int rows = scheduleMapper.softDelete(id);
        if (rows != 1) {
            throw new BusinessException(409, "班次删除失败，请刷新重试");
        }
    }

    private void validateDepartAfterNow(LocalDateTime departDateTime) {
        LocalDateTime dbNow = scheduleMapper.selectNow();
        if (!departDateTime.isAfter(dbNow)) {
            throw new BusinessException(400, "发车时间必须晚于当前时间");
        }
    }
}
