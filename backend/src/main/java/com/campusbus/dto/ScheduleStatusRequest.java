package com.campusbus.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public class ScheduleStatusRequest {
    @NotBlank(message = "请选择班次状态")
    @Pattern(regexp = "^(OPEN|CLOSED|CANCELLED)$", message = "班次状态仅支持 OPEN、CLOSED 或 CANCELLED")
    private String status;

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
}
