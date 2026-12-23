package com.campusbus.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public class RouteSaveRequest {
    @NotBlank(message = "请输入线路编码")
    @Size(max = 20, message = "线路编码最长 20 个字符")
    private String routeCode;

    @NotBlank(message = "请输入线路名称")
    @Size(max = 64, message = "线路名称最长 64 个字符")
    private String routeName;

    @NotBlank(message = "请输入起点校区")
    @Size(max = 32, message = "起点校区最长 32 个字符")
    private String originCampus;

    @NotBlank(message = "请输入终点校区")
    @Size(max = 32, message = "终点校区最长 32 个字符")
    private String destCampus;

    @NotNull(message = "请输入预计车程（分钟）")
    @Min(value = 1, message = "预计车程必须为正整数")
    private Integer durationMin;

    @NotNull(message = "请输入参考票价")
    @DecimalMin(value = "0.00", message = "参考票价不能小于 0")
    @Digits(integer = 6, fraction = 2, message = "票价最多保留 2 位小数")
    private BigDecimal basePrice;

    public String getRouteCode() { return routeCode; }
    public void setRouteCode(String routeCode) { this.routeCode = routeCode; }
    public String getRouteName() { return routeName; }
    public void setRouteName(String routeName) { this.routeName = routeName; }
    public String getOriginCampus() { return originCampus; }
    public void setOriginCampus(String originCampus) { this.originCampus = originCampus; }
    public String getDestCampus() { return destCampus; }
    public void setDestCampus(String destCampus) { this.destCampus = destCampus; }
    public Integer getDurationMin() { return durationMin; }
    public void setDurationMin(Integer durationMin) { this.durationMin = durationMin; }
    public BigDecimal getBasePrice() { return basePrice; }
    public void setBasePrice(BigDecimal basePrice) { this.basePrice = basePrice; }
}
