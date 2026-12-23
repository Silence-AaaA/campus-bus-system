package com.campusbus.vo;

import java.math.BigDecimal;
import java.util.List;

public class RouteWithStopsVO {
    private Long id;
    private String routeCode;
    private String routeName;
    private String originCampus;
    private String destCampus;
    private Integer durationMin;
    private BigDecimal basePrice;
    private Integer status;
    private List<RouteStopVO> stops;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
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
    public Integer getStatus() { return status; }
    public void setStatus(Integer status) { this.status = status; }
    public List<RouteStopVO> getStops() { return stops; }
    public void setStops(List<RouteStopVO> stops) { this.stops = stops; }
}
