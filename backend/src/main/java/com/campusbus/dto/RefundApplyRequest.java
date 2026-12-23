package com.campusbus.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class RefundApplyRequest {
    @NotBlank(message = "请填写退票申请理由")
    @Size(min = 4, max = 200, message = "退票理由须为 4-200 个字符")
    private String refundReason;

    public String getRefundReason() { return refundReason; }
    public void setRefundReason(String refundReason) { this.refundReason = refundReason; }
}
