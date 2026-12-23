package com.campusbus.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public class RouteStopSaveRequest {
    @NotNull(message = "请输入站点顺序号")
    @Min(value = 1, message = "顺序号必须为正整数")
    private Integer stopOrder;

    @NotBlank(message = "请输入站点名称")
    @Size(max = 64, message = "站点名称最长 64 个字符")
    private String stopName;

    @NotBlank(message = "请选择站点类型")
    @Pattern(regexp = "^(START|WAYPOINT|END)$", message = "站点类型仅支持 START、WAYPOINT 或 END")
    private String stopType;

    @NotNull(message = "请输入经度（GCJ-02）")
    @DecimalMin(value = "-180.0", message = "经度范围须在 [-180, 180]")
    @DecimalMax(value = "180.0", message = "经度范围须在 [-180, 180]")
    @Digits(integer = 4, fraction = 6, message = "经度最多保留 6 位小数")
    private BigDecimal longitude;

    @NotNull(message = "请输入纬度（GCJ-02）")
    @DecimalMin(value = "-90.0", message = "纬度范围须在 [-90, 90]")
    @DecimalMax(value = "90.0", message = "纬度范围须在 [-90, 90]")
    @Digits(integer = 4, fraction = 6, message = "纬度最多保留 6 位小数")
    private BigDecimal latitude;

    @NotNull(message = "请输入发车后预计分钟数")
    @Min(value = 0, message = "预计分钟数不能小于 0")
    private Integer arriveOffsetMin;

    @Size(max = 120, message = "候车点提示最长 120 个字符")
    private String boardingTip;

    public Integer getStopOrder() { return stopOrder; }
    public void setStopOrder(Integer stopOrder) { this.stopOrder = stopOrder; }
    public String getStopName() { return stopName; }
    public void setStopName(String stopName) { this.stopName = stopName; }
    public String getStopType() { return stopType; }
    public void setStopType(String stopType) { this.stopType = stopType; }
    public BigDecimal getLongitude() { return longitude; }
    public void setLongitude(BigDecimal longitude) { this.longitude = longitude; }
    public BigDecimal getLatitude() { return latitude; }
    public void setLatitude(BigDecimal latitude) { this.latitude = latitude; }
    public Integer getArriveOffsetMin() { return arriveOffsetMin; }
    public void setArriveOffsetMin(Integer arriveOffsetMin) { this.arriveOffsetMin = arriveOffsetMin; }
    public String getBoardingTip() { return boardingTip; }
    public void setBoardingTip(String boardingTip) { this.boardingTip = boardingTip; }
}
