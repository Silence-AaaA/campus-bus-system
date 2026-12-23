package com.campusbus.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

public class ScheduleCreateRequest {
    @NotNull(message = "请选择所属线路")
    private Long routeId;

    @NotBlank(message = "请输入车牌号")
    @Size(max = 16, message = "车牌号最长 16 个字符")
    private String busPlate;

    @NotNull(message = "请选择发车日期")
    private LocalDate departDate;

    @NotNull(message = "请选择发车时刻")
    private LocalTime departTime;

    @NotNull(message = "请输入班次票价")
    @DecimalMin(value = "0.00", message = "票价不能小于 0")
    @Digits(integer = 6, fraction = 2, message = "票价最多保留 2 位小数")
    private BigDecimal price;

    @NotNull(message = "请选择总座位数")
    private Integer totalSeats;

    public Long getRouteId() { return routeId; }
    public void setRouteId(Long routeId) { this.routeId = routeId; }
    public String getBusPlate() { return busPlate; }
    public void setBusPlate(String busPlate) { this.busPlate = busPlate; }
    public LocalDate getDepartDate() { return departDate; }
    public void setDepartDate(LocalDate departDate) { this.departDate = departDate; }
    public LocalTime getDepartTime() { return departTime; }
    public void setDepartTime(LocalTime departTime) { this.departTime = departTime; }
    public BigDecimal getPrice() { return price; }
    public void setPrice(BigDecimal price) { this.price = price; }
    public Integer getTotalSeats() { return totalSeats; }
    public void setTotalSeats(Integer totalSeats) { this.totalSeats = totalSeats; }
}
