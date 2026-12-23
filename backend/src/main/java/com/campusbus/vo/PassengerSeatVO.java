package com.campusbus.vo;

/**
 * 乘客端脱敏座位 VO：严禁包含姓名、学号、手机号、订单号等他人信息
 */
public class PassengerSeatVO {
    private Long id;
    private String seatNo;
    private Integer seatRow;
    private String seatCol;
    private String seatStatus;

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
}
