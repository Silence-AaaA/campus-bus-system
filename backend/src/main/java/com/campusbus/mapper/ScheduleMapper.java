package com.campusbus.mapper;

import com.campusbus.entity.Schedule;
import com.campusbus.vo.ScheduleForBookVO;
import com.campusbus.vo.ScheduleVO;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public interface ScheduleMapper {
    LocalDateTime selectNow();

    Schedule selectByIdActive(@Param("id") Long id);

    Schedule selectForUpdate(@Param("id") Long id);

    ScheduleForBookVO selectForBooking(@Param("id") Long id);

    List<ScheduleVO> selectAdminPage(@Param("routeId") Long routeId,
                                     @Param("departDate") LocalDate departDate,
                                     @Param("status") String status,
                                     @Param("offset") long offset,
                                     @Param("pageSize") int pageSize);

    long countAdminPage(@Param("routeId") Long routeId,
                        @Param("departDate") LocalDate departDate,
                        @Param("status") String status);

    List<ScheduleVO> selectPassengerPage(@Param("routeId") Long routeId,
                                         @Param("departDate") LocalDate departDate,
                                         @Param("onlyAvailable") Boolean onlyAvailable,
                                         @Param("passengerId") Long passengerId,
                                         @Param("offset") long offset,
                                         @Param("pageSize") int pageSize);

    long countPassengerPage(@Param("routeId") Long routeId,
                            @Param("departDate") LocalDate departDate,
                            @Param("onlyAvailable") Boolean onlyAvailable,
                            @Param("passengerId") Long passengerId);

    ScheduleVO selectPassengerScheduleDetail(@Param("id") Long id,
                                             @Param("passengerId") Long passengerId);

    List<ScheduleVO> selectPassengerCandidatesForAi(@Param("passengerId") Long passengerId,
                                                    @Param("fromDate") LocalDate fromDate,
                                                    @Param("toDate") LocalDate toDate);

    int countActiveByRouteId(@Param("routeId") Long routeId);

    int insert(Schedule schedule);

    int updateEditableFields(Schedule schedule);

    int updateStatus(@Param("id") Long id, @Param("status") String status);

    int softDelete(@Param("id") Long id);

    int decrementRemainingSeatAtomic(@Param("scheduleId") Long scheduleId);

    int incrementRemainingSeatAtomic(@Param("scheduleId") Long scheduleId);
}
