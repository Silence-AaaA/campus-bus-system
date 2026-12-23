package com.campusbus.service;

import com.campusbus.common.BusinessException;
import com.campusbus.common.PageResult;
import com.campusbus.mapper.StatsMapper;
import com.campusbus.vo.RouteStatsVO;
import com.campusbus.vo.ScheduleStatsVO;
import com.campusbus.vo.StatsSummaryVO;
import org.springframework.stereotype.Service;

import java.time.LocalDate;

@Service
public class StatsService {
    private final StatsMapper statsMapper;

    public StatsService(StatsMapper statsMapper) {
        this.statsMapper = statsMapper;
    }

    public StatsSummaryVO getSummary(LocalDate startDate, LocalDate endDate) {
        validateDateRange(startDate, endDate);
        return statsMapper.selectSummary(startDate, endDate);
    }

    public PageResult<ScheduleStatsVO> pageBySchedule(LocalDate startDate, LocalDate endDate, Long routeId,
                                                      Integer pageNum, Integer pageSize) {
        validateDateRange(startDate, endDate);
        long total = statsMapper.countBySchedule(startDate, endDate, routeId);
        return PageResult.query(pageNum, pageSize, total,
                (offset, size) -> statsMapper.selectBySchedule(startDate, endDate, routeId, offset, size));
    }

    public PageResult<RouteStatsVO> pageByRoute(LocalDate startDate, LocalDate endDate,
                                                Integer pageNum, Integer pageSize) {
        validateDateRange(startDate, endDate);
        long total = statsMapper.countByRoute();
        return PageResult.query(pageNum, pageSize, total,
                (offset, size) -> statsMapper.selectByRoute(startDate, endDate, offset, size));
    }

    private void validateDateRange(LocalDate startDate, LocalDate endDate) {
        if (startDate != null && endDate != null && startDate.isAfter(endDate)) {
            throw new BusinessException(400, "开始日期不能晚于结束日期");
        }
    }
}
