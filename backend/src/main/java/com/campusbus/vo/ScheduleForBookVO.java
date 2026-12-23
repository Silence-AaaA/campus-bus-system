package com.campusbus.vo;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

/**
 * 订票事务内部锁行结果（含 route.status 与 DB 截止判定）
 */
public class ScheduleForBookVO {
    private Long id;
    private Long routeId;
    private Integer routeStatus;
    private LocalDate departDate;
    private LocalTime departTime;
    private BigDecimal price;
    private Integer remainingSeats;
    private String status;
    private Boolean beforeCutoff;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getRouteId() { return routeId; }
    public void setRouteId(Long routeId) { this.routeId = routeId; }
    public Integer getRouteStatus() { return routeStatus; }
    public void setRouteStatus(Integer routeStatus) { this.routeStatus = routeStatus; }
    public LocalDate getDepartDate() { return departDate; }
    public void setDepartDate(LocalDate departDate) { this.departDate = departDate; }
    public LocalTime getDepartTime() { return departTime; }
    public void setDepartTime(LocalTime departTime) { this.departTime = departTime; }
    public BigDecimal getPrice() { return price; }
    public void setPrice(BigDecimal price) { this.price = price; }
    public Integer getRemainingSeats() { return remainingSeats; }
    public void setRemainingSeats(Integer remainingSeats) { this.remainingSeats = remainingSeats; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Boolean getBeforeCutoff() { return beforeCutoff; }
    public void setBeforeCutoff(Boolean beforeCutoff) { this.beforeCutoff = beforeCutoff; }
}
