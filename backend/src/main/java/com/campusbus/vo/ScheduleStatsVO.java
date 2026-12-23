package com.campusbus.vo;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

public class ScheduleStatsVO {
    private Long scheduleId;
    private Long routeId;
    private String routeCode;
    private String routeName;
    private String busPlate;
    private LocalDate departDate;
    private LocalTime departTime;
    private String status;
    private Integer totalSeats;
    private Integer remainingSeats;
    private Long validTickets;
    private Long pendingRefunds;
    private Long refundedTickets;
    private BigDecimal actualRevenue;
    private BigDecimal refundAmount;
    private BigDecimal occupancyRate;

    public Long getScheduleId() { return scheduleId; }
    public void setScheduleId(Long scheduleId) { this.scheduleId = scheduleId; }
    public Long getRouteId() { return routeId; }
    public void setRouteId(Long routeId) { this.routeId = routeId; }
    public String getRouteCode() { return routeCode; }
    public void setRouteCode(String routeCode) { this.routeCode = routeCode; }
    public String getRouteName() { return routeName; }
    public void setRouteName(String routeName) { this.routeName = routeName; }
    public String getBusPlate() { return busPlate; }
    public void setBusPlate(String busPlate) { this.busPlate = busPlate; }
    public LocalDate getDepartDate() { return departDate; }
    public void setDepartDate(LocalDate departDate) { this.departDate = departDate; }
    public LocalTime getDepartTime() { return departTime; }
    public void setDepartTime(LocalTime departTime) { this.departTime = departTime; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Integer getTotalSeats() { return totalSeats; }
    public void setTotalSeats(Integer totalSeats) { this.totalSeats = totalSeats; }
    public Integer getRemainingSeats() { return remainingSeats; }
    public void setRemainingSeats(Integer remainingSeats) { this.remainingSeats = remainingSeats; }
    public Long getValidTickets() { return validTickets; }
    public void setValidTickets(Long validTickets) { this.validTickets = validTickets; }
    public Long getPendingRefunds() { return pendingRefunds; }
    public void setPendingRefunds(Long pendingRefunds) { this.pendingRefunds = pendingRefunds; }
    public Long getRefundedTickets() { return refundedTickets; }
    public void setRefundedTickets(Long refundedTickets) { this.refundedTickets = refundedTickets; }
    public BigDecimal getActualRevenue() { return actualRevenue; }
    public void setActualRevenue(BigDecimal actualRevenue) { this.actualRevenue = actualRevenue; }
    public BigDecimal getRefundAmount() { return refundAmount; }
    public void setRefundAmount(BigDecimal refundAmount) { this.refundAmount = refundAmount; }
    public BigDecimal getOccupancyRate() { return occupancyRate; }
    public void setOccupancyRate(BigDecimal occupancyRate) { this.occupancyRate = occupancyRate; }
}
