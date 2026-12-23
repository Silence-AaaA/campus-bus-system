package com.campusbus.vo;

public class AdminSeatVO {
    private Long id;
    private String seatNo;
    private Integer seatRow;
    private String seatCol;
    private String seatStatus;
    private String passengerName;
    private String studentNo;
    private String phone;
    private String orderNo;
    private String orderStatus;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getSeatNo() { return seatNo; }
    public void setSeatNo(String seatNo) { this.seatNo = seatNo; }
    public Integer getSeatRow() { return seatRow; }
    public void setSeatRow(Integer seatRow) { this.seatRow = seatRow; }
    public String getSeatCol() { return seatCol; }
    public void setSeatCol(String seatCol) { this.seatCol = seatCol; }
    public String getSeatStatus() { return seatStatus; }
    public void setSeatStatus(String seatStatus) { this.seatStatus = seatStatus; }
    public String getPassengerName() { return passengerName; }
    public void setPassengerName(String passengerName) { this.passengerName = passengerName; }
    public String getStudentNo() { return studentNo; }
    public void setStudentNo(String studentNo) { this.studentNo = studentNo; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public String getOrderNo() { return orderNo; }
    public void setOrderNo(String orderNo) { this.orderNo = orderNo; }
    public String getOrderStatus() { return orderStatus; }
    public void setOrderStatus(String orderStatus) { this.orderStatus = orderStatus; }
}
