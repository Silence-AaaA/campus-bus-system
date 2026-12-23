package com.campusbus.vo;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

public class ScheduleVO {
    private Long id;
    private Long routeId;
    private String routeCode;
    private String routeName;
    private String originCampus;
    private String destCampus;
    private Integer durationMin;
    private Integer routeStatus;
    private String busPlate;
    private LocalDate departDate;
    private LocalTime departTime;
    private BigDecimal price;
    private Integer totalSeats;
    private Integer remainingSeats;
    private String status;
    private Boolean canBook;
    private Boolean isCutoff;
    private Boolean alreadyBooked;
    private Integer orderCount;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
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
    public Integer getDurationMin() { return durationMin; }
    public void setDurationMin(Integer durationMin) { this.durationMin = durationMin; }
    public Integer getRouteStatus() { return routeStatus; }
    public void setRouteStatus(Integer routeStatus) { this.routeStatus = routeStatus; }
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
    public Integer getRemainingSeats() { return remainingSeats; }
    public void setRemainingSeats(Integer remainingSeats) { this.remainingSeats = remainingSeats; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Boolean getCanBook() { return canBook; }
    public void setCanBook(Boolean canBook) { this.canBook = canBook; }
    public Boolean getIsCutoff() { return isCutoff; }
    public void setIsCutoff(Boolean isCutoff) { this.isCutoff = isCutoff; }
    public Boolean getAlreadyBooked() { return alreadyBooked; }
    public void setAlreadyBooked(Boolean alreadyBooked) { this.alreadyBooked = alreadyBooked; }
    public Integer getOrderCount() { return orderCount; }
    public void setOrderCount(Integer orderCount) { this.orderCount = orderCount; }
}
