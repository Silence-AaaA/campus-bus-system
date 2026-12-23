package com.campusbus.dto;

import jakarta.validation.constraints.NotNull;

public class OrderCreateRequest {
    @NotNull(message = "请选择班次")
    private Long scheduleId;

    @NotNull(message = "请选择座位")
    private Long seatId;

    public Long getScheduleId() { return scheduleId; }
    public void setScheduleId(Long scheduleId) { this.scheduleId = scheduleId; }
    public Long getSeatId() { return seatId; }
    public void setSeatId(Long seatId) { this.seatId = seatId; }
}
