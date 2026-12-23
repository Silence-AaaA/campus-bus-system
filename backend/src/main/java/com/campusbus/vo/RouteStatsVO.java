package com.campusbus.vo;

import java.math.BigDecimal;

public class RouteStatsVO {
    private Long routeId;
    private String routeCode;
    private String routeName;
    private String originCampus;
    private String destCampus;
    private Integer routeStatus;
    private Long scheduleCount;
    private Long totalSeats;
    private Long validTickets;
    private Long pendingRefunds;
    private Long refundedTickets;
    private BigDecimal actualRevenue;
    private BigDecimal refundAmount;
    private BigDecimal occupancyRate;

    public Long getRouteId() { return routeId; }
    public void setRouteId(Long routeId) { this.routeId = routeId; }
    public String getRouteCode() { return routeCode; }
    public void setRouteCode(String routeCode) { this.routeCode = routeCode; }
    public String getRouteName() { return routeName; }
    public void setRouteName(String routeName) { this.routeName = routeName; }
    public String getOriginCampus() { return originCampus; }
    public void setOriginCampus(String originCampus) { this.originCampus = originCampus; }
    public String getDestCampus() { return destCampus; }
    public void setDestCampus(String destCampus) { this.destCampus = destCampus; }
    public Integer getRouteStatus() { return routeStatus; }
    public void setRouteStatus(Integer routeStatus) { this.routeStatus = routeStatus; }
    public Long getScheduleCount() { return scheduleCount; }
    public void setScheduleCount(Long scheduleCount) { this.scheduleCount = scheduleCount; }
    public Long getTotalSeats() { return totalSeats; }
    public void setTotalSeats(Long totalSeats) { this.totalSeats = totalSeats; }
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
