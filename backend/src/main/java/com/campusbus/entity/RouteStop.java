package com.campusbus.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public class RouteStop {
    private Long id;
    private Long routeId;
    private Integer stopOrder;
    private String stopName;
    private String stopType;
    private BigDecimal longitude;
    private BigDecimal latitude;
    private Integer arriveOffsetMin;
    private String boardingTip;
    private Integer isDeleted;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getRouteId() { return routeId; }
    public void setRouteId(Long routeId) { this.routeId = routeId; }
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
    public Integer getIsDeleted() { return isDeleted; }
    public void setIsDeleted(Integer isDeleted) { this.isDeleted = isDeleted; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
