package com.campusbus.ai;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 结构化出行意图（经白名单校验后供 Java 确定性行程引擎使用）
 */
public class AiTripIntent {
    public static final String SEAT_WINDOW = "WINDOW";
    public static final String SEAT_AISLE = "AISLE";
    public static final String SEAT_FRONT = "FRONT";
    public static final String SEAT_BACK = "BACK";

    private String originStopName;
    private String destStopName;
    private LocalDate departDate;
    private boolean dateSpecified;
    private LocalTime departAfter;
    private LocalTime departBefore;
    private LocalTime arriveBefore;
    private boolean timeWindowSpecified;
    private boolean preferFree;
    private boolean preferFreeSpecified;
    private Set<String> seatPrefs = new LinkedHashSet<>();
    private boolean seatPrefsSpecified;
    private boolean swapEndpoints;
    private List<String> unmatchedTerms = new ArrayList<>();
    private boolean needClarify;
    private String clarifyQuestion;

    public boolean hasAnyEndpoint() {
        return hasText(originStopName) || hasText(destStopName);
    }

    public boolean hasTimeConstraint() {
        return departAfter != null || departBefore != null || arriveBefore != null;
    }

    boolean matchesTime(LocalDate tripDate, LocalDateTime boarding, LocalDateTime arrival) {
        return (departAfter == null || !boarding.isBefore(tripDate.atTime(departAfter)))
                && (departBefore == null || !boarding.isAfter(tripDate.atTime(departBefore)))
                && (arriveBefore == null || !arrival.isAfter(tripDate.atTime(arriveBefore)));
    }

    public void copyEndpointsFrom(AiTripIntent prev) {
        if (prev == null) return;
        if (!hasText(this.originStopName)) this.originStopName = prev.originStopName;
        if (!hasText(this.destStopName)) this.destStopName = prev.destStopName;
    }

    /**
     * 将本轮增量追问意图合并到历史意图之上（例如上一轮问“明早去弘德楼”，本轮只说“换成下午的”）。
     */
    public static AiTripIntent merge(AiTripIntent base, AiTripIntent delta) {
        if (base == null || !delta.unmatchedTerms.isEmpty()) return delta;
        if (!delta.hasAnyEndpoint() && !delta.swapEndpoints && !delta.dateSpecified && !delta.timeWindowSpecified
                && !delta.preferFreeSpecified && !delta.seatPrefsSpecified) return delta;
        if (delta.swapEndpoints && (base.originStopName == null || base.destStopName == null)) {
            delta.setNeedClarify(true);
            delta.setClarifyQuestion("回程从哪一站出发，想在哪一站下车？");
            return delta;
        }
        AiTripIntent merged = new AiTripIntent();

        if (delta.isSwapEndpoints() && hasText(base.originStopName) && hasText(base.destStopName)) {
            merged.originStopName = base.destStopName;
            merged.destStopName = base.originStopName;
        } else {
            boolean newOrigin = hasText(delta.originStopName);
            boolean newDest = hasText(delta.destStopName);
            if (newOrigin && newDest) {
                merged.originStopName = delta.originStopName;
                merged.destStopName = delta.destStopName;
            } else if (newOrigin) {
                merged.originStopName = delta.originStopName;
                merged.destStopName = equalsSafe(base.destStopName, delta.originStopName) ? null : base.destStopName;
            } else if (newDest) {
                merged.destStopName = delta.destStopName;
                merged.originStopName = equalsSafe(base.originStopName, delta.destStopName) ? null : base.originStopName;
            } else {
                merged.originStopName = base.originStopName;
                merged.destStopName = base.destStopName;
            }
        }

        if (delta.isDateSpecified()) {
            merged.departDate = delta.departDate;
            merged.dateSpecified = true;
        } else {
            merged.departDate = base.departDate;
            merged.dateSpecified = base.dateSpecified;
        }

        if (delta.isTimeWindowSpecified()) {
            merged.departAfter = delta.departAfter;
            merged.departBefore = delta.departBefore;
            merged.arriveBefore = delta.arriveBefore;
            merged.timeWindowSpecified = true;
        } else {
            merged.departAfter = base.departAfter;
            merged.departBefore = base.departBefore;
            merged.arriveBefore = base.arriveBefore;
            merged.timeWindowSpecified = base.timeWindowSpecified;
        }

        if (delta.isPreferFreeSpecified()) {
            merged.preferFree = delta.preferFree;
            merged.preferFreeSpecified = true;
        } else {
            merged.preferFree = base.preferFree;
            merged.preferFreeSpecified = base.preferFreeSpecified;
        }

        merged.seatPrefs.addAll(base.seatPrefs);
        merged.seatPrefsSpecified = base.seatPrefsSpecified || delta.seatPrefsSpecified;
        if (delta.isSeatPrefsSpecified()) {
            if (delta.seatPrefs.isEmpty()) merged.seatPrefs.clear();
            if (delta.seatPrefs.contains(SEAT_WINDOW) || delta.seatPrefs.contains(SEAT_AISLE)) {
                merged.seatPrefs.removeAll(Set.of(SEAT_WINDOW, SEAT_AISLE));
            }
            if (delta.seatPrefs.contains(SEAT_FRONT) || delta.seatPrefs.contains(SEAT_BACK)) {
                merged.seatPrefs.removeAll(Set.of(SEAT_FRONT, SEAT_BACK));
            }
            merged.seatPrefs.addAll(delta.seatPrefs);
        }

        merged.unmatchedTerms = new ArrayList<>(delta.unmatchedTerms);
        merged.needClarify = delta.needClarify;
        merged.clarifyQuestion = delta.clarifyQuestion;
        return merged;
    }

    private static boolean hasText(String s) {
        return s != null && !s.isBlank();
    }

    private static boolean equalsSafe(String a, String b) {
        return a != null && a.equals(b);
    }

    public String getOriginStopName() { return originStopName; }
    public void setOriginStopName(String originStopName) { this.originStopName = originStopName; }
    public String getDestStopName() { return destStopName; }
    public void setDestStopName(String destStopName) { this.destStopName = destStopName; }
    public LocalDate getDepartDate() { return departDate; }
    public void setDepartDate(LocalDate departDate) { this.departDate = departDate; }
    public boolean isDateSpecified() { return dateSpecified; }
    public void setDateSpecified(boolean dateSpecified) { this.dateSpecified = dateSpecified; }
    public LocalTime getDepartAfter() { return departAfter; }
    public void setDepartAfter(LocalTime departAfter) { this.departAfter = departAfter; }
    public LocalTime getDepartBefore() { return departBefore; }
    public void setDepartBefore(LocalTime departBefore) { this.departBefore = departBefore; }
    public LocalTime getArriveBefore() { return arriveBefore; }
    public void setArriveBefore(LocalTime arriveBefore) { this.arriveBefore = arriveBefore; }
    public boolean isTimeWindowSpecified() { return timeWindowSpecified; }
    public void setTimeWindowSpecified(boolean timeWindowSpecified) { this.timeWindowSpecified = timeWindowSpecified; }
    public boolean isPreferFree() { return preferFree; }
    public void setPreferFree(boolean preferFree) { this.preferFree = preferFree; }
    public boolean isPreferFreeSpecified() { return preferFreeSpecified; }
    public void setPreferFreeSpecified(boolean preferFreeSpecified) { this.preferFreeSpecified = preferFreeSpecified; }
    public Set<String> getSeatPrefs() { return seatPrefs; }
    public void setSeatPrefs(Set<String> seatPrefs) { this.seatPrefs = seatPrefs; }
    public boolean isSeatPrefsSpecified() { return seatPrefsSpecified; }
    public void setSeatPrefsSpecified(boolean seatPrefsSpecified) { this.seatPrefsSpecified = seatPrefsSpecified; }
    public boolean isSwapEndpoints() { return swapEndpoints; }
    public void setSwapEndpoints(boolean swapEndpoints) { this.swapEndpoints = swapEndpoints; }
    public List<String> getUnmatchedTerms() { return unmatchedTerms; }
    public void setUnmatchedTerms(List<String> unmatchedTerms) { this.unmatchedTerms = unmatchedTerms; }
    public boolean isNeedClarify() { return needClarify; }
    public void setNeedClarify(boolean needClarify) { this.needClarify = needClarify; }
    public String getClarifyQuestion() { return clarifyQuestion; }
    public void setClarifyQuestion(String clarifyQuestion) { this.clarifyQuestion = clarifyQuestion; }
}
