package com.campusbus.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public class RouteStatusRequest {
    @NotNull(message = "请指定线路状态")
    @Min(value = 0, message = "线路状态仅支持 0（停用）或 1（启用）")
    @Max(value = 1, message = "线路状态仅支持 0（停用）或 1（启用）")
    private Integer status;

    public Integer getStatus() { return status; }
    public void setStatus(Integer status) { this.status = status; }
}
