package com.campusbus.mapper;

import com.campusbus.vo.RouteStatsVO;
import com.campusbus.vo.ScheduleStatsVO;
import com.campusbus.vo.StatsSummaryVO;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDate;
import java.util.List;

public interface StatsMapper {
    StatsSummaryVO selectSummary(@Param("startDate") LocalDate startDate,
                                 @Param("endDate") LocalDate endDate);

    List<ScheduleStatsVO> selectBySchedule(@Param("startDate") LocalDate startDate,
                                           @Param("endDate") LocalDate endDate,
                                           @Param("routeId") Long routeId,
                                           @Param("offset") long offset,
                                           @Param("pageSize") int pageSize);

    long countBySchedule(@Param("startDate") LocalDate startDate,
                         @Param("endDate") LocalDate endDate,
                         @Param("routeId") Long routeId);

    List<RouteStatsVO> selectByRoute(@Param("startDate") LocalDate startDate,
                                     @Param("endDate") LocalDate endDate,
                                     @Param("offset") long offset,
                                     @Param("pageSize") int pageSize);

    long countByRoute();
}
