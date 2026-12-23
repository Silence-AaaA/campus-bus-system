package com.campusbus.vo;

import java.math.BigDecimal;

public class StatsSummaryVO {
    private Long totalSchedules;
    private Long validTickets;
    private BigDecimal totalRevenue;
    private Long pendingRefunds;
    private BigDecimal refundAmount;

    public Long getTotalSchedules() { return totalSchedules; }
    public void setTotalSchedules(Long totalSchedules) { this.totalSchedules = totalSchedules; }
    public Long getValidTickets() { return validTickets; }
    public void setValidTickets(Long validTickets) { this.validTickets = validTickets; }
    public BigDecimal getTotalRevenue() { return totalRevenue; }
    public void setTotalRevenue(BigDecimal totalRevenue) { this.totalRevenue = totalRevenue; }
    public Long getPendingRefunds() { return pendingRefunds; }
    public void setPendingRefunds(Long pendingRefunds) { this.pendingRefunds = pendingRefunds; }
    public BigDecimal getRefundAmount() { return refundAmount; }
    public void setRefundAmount(BigDecimal refundAmount) { this.refundAmount = refundAmount; }
}
