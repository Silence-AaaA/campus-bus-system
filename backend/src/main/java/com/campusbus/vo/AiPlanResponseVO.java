package com.campusbus.vo;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 乘客端智能出行规划响应
 * 所有班次、站点、时间、票价、余票、座号及距离均由后端基于数据库真实数据计算生成。
 */
public class AiPlanResponseVO {
    /** 解析引擎模式：LLM | LOCAL_RULE */
    private String mode;
    /** 若配置了 LLM 但调用失败触发回退，说明原因 */
    private String fallbackNotice;
    /** 结果状态：RECOMMENDED | ALTERNATIVE | NETWORK_INFO | NEED_CLARIFY | NO_MATCH */
    private String status;
    /** 确定性生成的助手回复文案（零幻觉） */
    private String replyText;
    /** 识别出的结构化出行需求标签 */
    private AiParsedIntentVO intent;
    /** 推荐行程方案（Top 1-3） */
    private List<AiTripOptionVO> options = new ArrayList<>();
    /** 快捷追问建议 */
    private List<String> quickReplies = new ArrayList<>();

    public String getMode() { return mode; }
    public void setMode(String mode) { this.mode = mode; }
    public String getFallbackNotice() { return fallbackNotice; }
    public void setFallbackNotice(String fallbackNotice) { this.fallbackNotice = fallbackNotice; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getReplyText() { return replyText; }
    public void setReplyText(String replyText) { this.replyText = replyText; }
    public AiParsedIntentVO getIntent() { return intent; }
    public void setIntent(AiParsedIntentVO intent) { this.intent = intent; }
    public List<AiTripOptionVO> getOptions() { return options; }
    public void setOptions(List<AiTripOptionVO> options) { this.options = options; }
    public List<String> getQuickReplies() { return quickReplies; }
    public void setQuickReplies(List<String> quickReplies) { this.quickReplies = quickReplies; }

    public static class AiParsedIntentVO {
        private String originStopName;
        private String destStopName;
        private LocalDate departDate;
        private String departAfter;
        private String departBefore;
        private String arriveBefore;
        private boolean preferFree;
        private List<String> seatPrefs = new ArrayList<>();
        private List<String> summaryTags = new ArrayList<>();

        public String getOriginStopName() { return originStopName; }
        public void setOriginStopName(String originStopName) { this.originStopName = originStopName; }
        public String getDestStopName() { return destStopName; }
        public void setDestStopName(String destStopName) { this.destStopName = destStopName; }
        public LocalDate getDepartDate() { return departDate; }
        public void setDepartDate(LocalDate departDate) { this.departDate = departDate; }
        public String getDepartAfter() { return departAfter; }
        public void setDepartAfter(String departAfter) { this.departAfter = departAfter; }
        public String getDepartBefore() { return departBefore; }
        public void setDepartBefore(String departBefore) { this.departBefore = departBefore; }
        public String getArriveBefore() { return arriveBefore; }
        public void setArriveBefore(String arriveBefore) { this.arriveBefore = arriveBefore; }
        public boolean isPreferFree() { return preferFree; }
        public void setPreferFree(boolean preferFree) { this.preferFree = preferFree; }
        public List<String> getSeatPrefs() { return seatPrefs; }
        public void setSeatPrefs(List<String> seatPrefs) { this.seatPrefs = seatPrefs; }
        public List<String> getSummaryTags() { return summaryTags; }
        public void setSummaryTags(List<String> summaryTags) { this.summaryTags = summaryTags; }
    }

    public static class AiTripOptionVO {
        private String optionId;
        /** DIRECT | TRANSFER */
        private String type;
        /** 是否为近似替代方案（例如邻近站步行、放宽日期或略晚到达） */
        private boolean approximate;
        private String title;
        private String reason;
        private List<String> tags = new ArrayList<>();
        private int totalDurationMin;
        private BigDecimal totalPrice;
        private Integer transferWaitMin;
        private String transferStopName;
        private String walkNote;
        private List<AiTripLegVO> legs = new ArrayList<>();

        public String getOptionId() { return optionId; }
        public void setOptionId(String optionId) { this.optionId = optionId; }
        public String getType() { return type; }
        public void setType(String type) { this.type = type; }
        public boolean isApproximate() { return approximate; }
        public void setApproximate(boolean approximate) { this.approximate = approximate; }
        public String getTitle() { return title; }
        public void setTitle(String title) { this.title = title; }
        public String getReason() { return reason; }
        public void setReason(String reason) { this.reason = reason; }
        public List<String> getTags() { return tags; }
        public void setTags(List<String> tags) { this.tags = tags; }
        public int getTotalDurationMin() { return totalDurationMin; }
        public void setTotalDurationMin(int totalDurationMin) { this.totalDurationMin = totalDurationMin; }
        public BigDecimal getTotalPrice() { return totalPrice; }
        public void setTotalPrice(BigDecimal totalPrice) { this.totalPrice = totalPrice; }
        public Integer getTransferWaitMin() { return transferWaitMin; }
        public void setTransferWaitMin(Integer transferWaitMin) { this.transferWaitMin = transferWaitMin; }
        public String getTransferStopName() { return transferStopName; }
        public void setTransferStopName(String transferStopName) { this.transferStopName = transferStopName; }
        public String getWalkNote() { return walkNote; }
        public void setWalkNote(String walkNote) { this.walkNote = walkNote; }
        public List<AiTripLegVO> getLegs() { return legs; }
        public void setLegs(List<AiTripLegVO> legs) { this.legs = legs; }
    }

    public static class AiTripLegVO {
        private Long scheduleId;
        private Long routeId;
        private String routeCode;
        private String routeName;
        private String originCampus;
        private String destCampus;
        private String busPlate;
        private LocalDate departDate;
        private LocalTime departTime;
        private BigDecimal price;
        private Integer totalSeats;
        private Integer remainingSeats;
        private Integer routeDurationMin;
        private Integer rideDurationMin;

        private Long originStopId;
        private String originStopName;
        private Integer originOffsetMin;
        private String originBoardingTip;
        /** 预计上车时刻：yyyy-MM-dd HH:mm */
        private String boardDateTime;

        private Long destStopId;
        private String destStopName;
        private Integer destOffsetMin;
        /** 预计下车时刻：yyyy-MM-dd HH:mm */
        private String arriveDateTime;
        private boolean crossNight;

        private Boolean canBook;
        private Boolean isCutoff;
        private Boolean alreadyBooked;

        private PassengerSeatVO recommendedSeat;
        private List<PassengerSeatVO> backupSeats = new ArrayList<>();
        private String seatReason;

        public Long getScheduleId() { return scheduleId; }
        public void setScheduleId(Long scheduleId) { this.scheduleId = scheduleId; }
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
        public Integer getRouteDurationMin() { return routeDurationMin; }
        public void setRouteDurationMin(Integer routeDurationMin) { this.routeDurationMin = routeDurationMin; }
        public Integer getRideDurationMin() { return rideDurationMin; }
        public void setRideDurationMin(Integer rideDurationMin) { this.rideDurationMin = rideDurationMin; }
        public Long getOriginStopId() { return originStopId; }
        public void setOriginStopId(Long originStopId) { this.originStopId = originStopId; }
        public String getOriginStopName() { return originStopName; }
        public void setOriginStopName(String originStopName) { this.originStopName = originStopName; }
        public Integer getOriginOffsetMin() { return originOffsetMin; }
        public void setOriginOffsetMin(Integer originOffsetMin) { this.originOffsetMin = originOffsetMin; }
        public String getOriginBoardingTip() { return originBoardingTip; }
        public void setOriginBoardingTip(String originBoardingTip) { this.originBoardingTip = originBoardingTip; }
        public String getBoardDateTime() { return boardDateTime; }
        public void setBoardDateTime(String boardDateTime) { this.boardDateTime = boardDateTime; }
        public Long getDestStopId() { return destStopId; }
        public void setDestStopId(Long destStopId) { this.destStopId = destStopId; }
        public String getDestStopName() { return destStopName; }
        public void setDestStopName(String destStopName) { this.destStopName = destStopName; }
        public Integer getDestOffsetMin() { return destOffsetMin; }
        public void setDestOffsetMin(Integer destOffsetMin) { this.destOffsetMin = destOffsetMin; }
        public String getArriveDateTime() { return arriveDateTime; }
        public void setArriveDateTime(String arriveDateTime) { this.arriveDateTime = arriveDateTime; }
        public boolean isCrossNight() { return crossNight; }
        public void setCrossNight(boolean crossNight) { this.crossNight = crossNight; }
        public Boolean getCanBook() { return canBook; }
        public void setCanBook(Boolean canBook) { this.canBook = canBook; }
        public Boolean getIsCutoff() { return isCutoff; }
        public void setIsCutoff(Boolean isCutoff) { this.isCutoff = isCutoff; }
        public Boolean getAlreadyBooked() { return alreadyBooked; }
        public void setAlreadyBooked(Boolean alreadyBooked) { this.alreadyBooked = alreadyBooked; }
        public PassengerSeatVO getRecommendedSeat() { return recommendedSeat; }
        public void setRecommendedSeat(PassengerSeatVO recommendedSeat) { this.recommendedSeat = recommendedSeat; }
        public List<PassengerSeatVO> getBackupSeats() { return backupSeats; }
        public void setBackupSeats(List<PassengerSeatVO> backupSeats) { this.backupSeats = backupSeats; }
        public String getSeatReason() { return seatReason; }
        public void setSeatReason(String seatReason) { this.seatReason = seatReason; }
    }
}
