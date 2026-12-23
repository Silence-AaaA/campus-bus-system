package com.campusbus.mapper;

import com.campusbus.entity.TicketOrder;
import com.campusbus.vo.OrderDetailVO;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDate;
import java.util.List;

public interface TicketOrderMapper {
    TicketOrder selectForUpdate(@Param("id") Long id);

    OrderDetailVO selectDetailById(@Param("id") Long id, @Param("passengerId") Long passengerId);

    List<OrderDetailVO> selectPage(@Param("passengerId") Long passengerId,
                                   @Param("orderStatus") String orderStatus,
                                   @Param("routeId") Long routeId,
                                   @Param("departDate") LocalDate departDate,
                                   @Param("keyword") String keyword,
                                   @Param("offset") long offset,
                                   @Param("pageSize") int pageSize);

    long countPage(@Param("passengerId") Long passengerId,
                   @Param("orderStatus") String orderStatus,
                   @Param("routeId") Long routeId,
                   @Param("departDate") LocalDate departDate,
                   @Param("keyword") String keyword);

    int countActiveBooking(@Param("scheduleId") Long scheduleId, @Param("passengerId") Long passengerId);

    int countAnyByScheduleId(@Param("scheduleId") Long scheduleId);

    int insert(TicketOrder order);

    int applyRefundAtomic(@Param("id") Long id,
                          @Param("passengerId") Long passengerId,
                          @Param("refundReason") String refundReason);

    int approveRefundAtomic(@Param("id") Long id,
                            @Param("reviewedBy") Long reviewedBy,
                            @Param("reviewRemark") String reviewRemark);

    int rejectRefundAtomic(@Param("id") Long id,
                           @Param("reviewedBy") Long reviewedBy,
                           @Param("reviewRemark") String reviewRemark);
}
