package com.campusbus.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public class RefundReviewRequest {
    @NotBlank(message = "请选择审批动作")
    @Pattern(regexp = "^(APPROVE|REJECT)$", message = "审批动作仅支持 APPROVE 或 REJECT")
    private String action;

    @Size(max = 200, message = "审批意见最长 200 个字符")
    private String reviewRemark;

    public String getAction() { return action; }
    public void setAction(String action) { this.action = action; }
    public String getReviewRemark() { return reviewRemark; }
    public void setReviewRemark(String reviewRemark) { this.reviewRemark = reviewRemark; }
}
