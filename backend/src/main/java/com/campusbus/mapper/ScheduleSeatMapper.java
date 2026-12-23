package com.campusbus.mapper;

import com.campusbus.entity.ScheduleSeat;
import com.campusbus.vo.AdminSeatVO;
import com.campusbus.vo.PassengerSeatVO;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface ScheduleSeatMapper {
    int batchInsert(@Param("seats") List<ScheduleSeat> seats);

    List<PassengerSeatVO> selectPassengerSeatsByScheduleId(@Param("scheduleId") Long scheduleId);

    List<ScheduleSeat> selectSeatsForRecommendation(@Param("scheduleIds") List<Long> scheduleIds);

    List<AdminSeatVO> selectAdminSeatsByScheduleId(@Param("scheduleId") Long scheduleId);

    int lockSeatAtomic(@Param("seatId") Long seatId, @Param("scheduleId") Long scheduleId);

    int releaseSeatAtomic(@Param("seatId") Long seatId, @Param("scheduleId") Long scheduleId);

    int softDeleteByScheduleId(@Param("scheduleId") Long scheduleId);
}
