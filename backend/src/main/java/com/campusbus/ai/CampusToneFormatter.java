package com.campusbus.ai;

import com.campusbus.vo.AiPlanResponseVO.AiTripLegVO;
import com.campusbus.vo.AiPlanResponseVO.AiTripOptionVO;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * 确定性自然语气文案生成器（防幻觉核心收口）。
 * 原则：
 * 1. 所有时刻、站点、车牌、票价、余票、座号、距离均来自数据库真实结果，绝不猜测或虚构；
 * 2. 语气自然、清爽、实在，像熟悉校内班车的靠谱同学——不油腻、不说客套废话、不卖萌过度。
 */
public final class CampusToneFormatter {
    private static final DateTimeFormatter DT_PARSE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final DateTimeFormatter HM_FMT = DateTimeFormatter.ofPattern("HH:mm");

    private CampusToneFormatter() {}

    public static String friendlyDate(LocalDate date, LocalDate today) {
        if (date == null) return "";
        long diff = Duration.between(today.atStartOfDay(), date.atStartOfDay()).toDays();
        if (diff == 0) return "今天";
        if (diff == 1) return "明天";
        if (diff == 2) return "后天";
        return date.getMonthValue() + "月" + date.getDayOfMonth() + "日";
    }

    public static String friendlyMoney(BigDecimal price) {
        if (price == null || price.compareTo(BigDecimal.ZERO) == 0) return "免费";
        return "¥" + price.stripTrailingZeros().toPlainString();
    }

    public static String friendlyWait(int minutes) {
        if (minutes < 60) return minutes + " 分钟";
        int h = minutes / 60;
        int m = minutes % 60;
        return m == 0 ? h + " 小时" : h + " 小时 " + m + " 分钟";
    }

    public static String friendlySeatPrefs(Set<String> prefs) {
        if (prefs == null || prefs.isEmpty()) return "";
        List<String> labels = new ArrayList<>();
        if (prefs.contains(AiTripIntent.SEAT_FRONT)) labels.add("前排");
        if (prefs.contains(AiTripIntent.SEAT_BACK)) labels.add("后排");
        if (prefs.contains(AiTripIntent.SEAT_WINDOW)) labels.add("靠窗");
        if (prefs.contains(AiTripIntent.SEAT_AISLE)) labels.add("过道");
        return String.join("", labels);
    }

    public static String buildSeatReason(String seatNo, int seatRow, String seatCol,
                                         Set<String> prefs, boolean isBackRegion, boolean isFrontRegion) {
        boolean isWindow = "A".equals(seatCol) || "D".equals(seatCol);
        String pos = isWindow ? "靠窗" : "过道";
        String rowDesc = seatRow <= 2 ? "前排" : (isBackRegion ? "后排" : (isFrontRegion ? "靠前" : "第 " + seatRow + " 排"));

        if (prefs != null && !prefs.isEmpty()) {
            boolean wantWindow = prefs.contains(AiTripIntent.SEAT_WINDOW);
            boolean wantAisle = prefs.contains(AiTripIntent.SEAT_AISLE);
            boolean wantFront = prefs.contains(AiTripIntent.SEAT_FRONT);
            boolean wantBack = prefs.contains(AiTripIntent.SEAT_BACK);

            boolean colHit = (!wantWindow && !wantAisle) || (wantWindow && isWindow) || (wantAisle && !isWindow);
            boolean rowHit = (!wantFront && !wantBack) || (wantFront && seatRow <= 3) || (wantBack && isBackRegion);

            if (colHit && rowHit) {
                return "已按偏好挑好" + rowDesc + pos + " " + seatNo;
            }
            if (colHit) {
                return "你要的位置紧俏，先挑了同侧" + pos + " " + seatNo + "（" + rowDesc + "）";
            }
            if (rowHit) {
                return "对应靠窗/过道暂缺，先挑了" + rowDesc + "的 " + seatNo + "（" + pos + "）";
            }
            return "符合偏好的座位暂时没有空位，推荐 " + seatNo + "（" + rowDesc + pos + "）";
        }
        return "优先推荐" + rowDesc + pos + " " + seatNo + "，上下车和视野都比较舒服";
    }

    public static String buildDirectReason(AiTripLegVO leg, AiTripIntent intent, LocalDate today, boolean relaxedDate) {
        LocalDateTime boardDT = LocalDateTime.parse(leg.getBoardDateTime(), DT_PARSE);
        LocalDateTime arriveDT = LocalDateTime.parse(leg.getArriveDateTime(), DT_PARSE);
        StringBuilder sb = new StringBuilder();

        if (relaxedDate || !boardDT.toLocalDate().equals(leg.getDepartDate())) {
            sb.append(friendlyDate(boardDT.toLocalDate(), today)).append(' ');
        }
        sb.append(boardDT.format(HM_FMT)).append(" 从").append(leg.getOriginStopName())
                .append("上车，按时刻表 ");
        sb.append(tripTime(arriveDT, boardDT, today)).append(" 到").append(leg.getDestStopName());

        if (intent.getArriveBefore() != null) {
            LocalDateTime deadline = LocalDateTime.of(leg.getDepartDate(), intent.getArriveBefore());
            long buffer = Duration.between(arriveDT, deadline).toMinutes();
            if (buffer > 0) {
                sb.append("，比 ").append(intent.getArriveBefore().format(HM_FMT))
                        .append(" 早到 ").append(buffer).append(" 分钟");
            } else if (buffer == 0) {
                sb.append("，正好赶上，没有预留时间");
            } else {
                sb.append("，会比 ").append(intent.getArriveBefore().format(HM_FMT))
                        .append(" 晚约 ").append(friendlyWait((int) -buffer));
            }
        } else {
            sb.append("，车程约 ").append(leg.getRideDurationMin()).append(" 分钟");
        }

        if (leg.getPrice() != null && leg.getPrice().compareTo(BigDecimal.ZERO) == 0) {
            sb.append("，免费乘车");
        }
        if (leg.getRemainingSeats() != null && leg.getRemainingSeats() <= 5) {
            sb.append("，余票仅剩 ").append(leg.getRemainingSeats()).append(" 张");
        }
        return sb.toString();
    }

    public static String buildTransferReason(AiTripOptionVO opt, LocalDate today) {
        AiTripLegVO leg1 = opt.getLegs().get(0);
        AiTripLegVO leg2 = opt.getLegs().get(1);
        LocalDateTime b1 = LocalDateTime.parse(leg1.getBoardDateTime(), DT_PARSE);
        LocalDateTime a1 = LocalDateTime.parse(leg1.getArriveDateTime(), DT_PARSE);
        LocalDateTime b2 = LocalDateTime.parse(leg2.getBoardDateTime(), DT_PARSE);
        LocalDateTime a2 = LocalDateTime.parse(leg2.getArriveDateTime(), DT_PARSE);

        StringBuilder sb = new StringBuilder();
        sb.append(friendlyDate(b1.toLocalDate(), today)).append(' ')
                .append(b1.format(HM_FMT)).append(" 乘 ").append(leg1.getRouteCode())
                .append("（").append(tripTime(a1, b1, today)).append(" 到").append(opt.getTransferStopName()).append("）")
                .append("，同站等约 ").append(friendlyWait(opt.getTransferWaitMin() == null ? 0 : opt.getTransferWaitMin()))
                .append(" 后转 ").append(leg2.getRouteCode())
                .append("（").append(tripTime(b2, b1, today)).append(" 上车，")
                .append(tripTime(a2, b1, today)).append(" 到").append(leg2.getDestStopName()).append("）");
        return sb.toString();
    }

    private static String tripTime(LocalDateTime time, LocalDateTime start, LocalDate today) {
        String date = time.toLocalDate().equals(start.toLocalDate()) ? "" : friendlyDate(time.toLocalDate(), today) + " ";
        return date + time.format(HM_FMT);
    }

    public static String buildMainReply(AiTripIntent intent,
                                        List<AiTripOptionVO> options,
                                        LocalDate today,
                                        String unavailableHint) {
        AiTripOptionVO top = options.get(0);
        StringBuilder sb = new StringBuilder();

        if ("TRANSFER".equals(top.getType())) {
            if (intent.isPreferFree() && top.getTotalPrice().signum() > 0) {
                sb.append("没有符合条件的免费方案，换乘共需 ").append(friendlyMoney(top.getTotalPrice())).append("：");
            }
            sb.append(top.getReason()).append("。两程需分别订票。");
            if (top.getTransferWaitMin() != null && top.getTransferWaitMin() > 180) {
                sb.append("换乘等待较长，请确认时间是否合适。");
            }
            return sb.toString();
        }

        AiTripLegVO leg = top.getLegs().get(0);
        LocalDateTime boardDT = LocalDateTime.parse(leg.getBoardDateTime(), DT_PARSE);
        LocalDateTime arriveDT = LocalDateTime.parse(leg.getArriveDateTime(), DT_PARSE);
        boolean relaxedDate = intent.isDateSpecified() && !leg.getDepartDate().equals(intent.getDepartDate());
        if (top.getWalkNote() != null) {
            sb.append("没有找到直接匹配的站点班次，但帮你找到了邻近站方案：").append(top.getWalkNote()).append("。");
        }

        if (relaxedDate) {
            sb.append(friendlyDate(intent.getDepartDate(), today)).append("暂时没有符合条件的可订班次");
            if (unavailableHint != null && !unavailableHint.isBlank()) {
                sb.append("（").append(unavailableHint).append("）");
            }
            sb.append("，先帮你看了最近能订的：");
        } else if (!intent.matchesTime(leg.getDepartDate(), boardDT, arriveDT)) {
            sb.append("你指定的时间段内没找到完全匹配的班次");
            if (unavailableHint != null && !unavailableHint.isBlank()) {
                sb.append("（").append(unavailableHint).append("）");
            }
            sb.append("，放宽时段后最接近的是这班：");
        } else if (intent.isPreferFree() && leg.getPrice().signum() > 0) {
            sb.append("没有符合条件的免费班次，付费备选是：");
        } else {
            sb.append("帮你挑好了：");
        }

        sb.append(shortLegSummary(leg, boardDT, arriveDT, today));

        if (intent.getArriveBefore() != null && !relaxedDate) {
            LocalDateTime deadline = LocalDateTime.of(leg.getDepartDate(), intent.getArriveBefore());
            long buffer = Duration.between(arriveDT, deadline).toMinutes();
            if (buffer > 0) {
                sb.append("，赶 ").append(intent.getArriveBefore().format(HM_FMT))
                        .append(" 还有 ").append(buffer).append(" 分钟缓冲");
            } else if (buffer < 0) {
                sb.append("，比你要求的时间晚 ").append(friendlyWait((int) -buffer));
            } else {
                sb.append("，正好赶上，没有预留时间");
            }
        }
        if (leg.getRecommendedSeat() != null) {
            sb.append("，推荐座号 ").append(leg.getRecommendedSeat().getSeatNo());
        }
        sb.append("。");

        if (intent.getOriginStopName() == null) {
            sb.append("你没说上车站，这里先按").append(leg.getOriginStopName()).append("上车算的。");
        } else if (intent.getDestStopName() == null) {
            sb.append("你没说下车站，这里先按到").append(leg.getDestStopName()).append("算的。");
        }
        return sb.toString();
    }

    private static String shortLegSummary(AiTripLegVO leg, LocalDateTime boardDT, LocalDateTime arriveDT, LocalDate today) {
        String arrivePart = tripTime(arriveDT, boardDT, today);
        return friendlyDate(boardDT.toLocalDate(), today) + " "
                + boardDT.format(HM_FMT) + " "
                + leg.getRouteCode() + "（" + leg.getOriginStopName() + " → " + leg.getDestStopName()
                + "，预计 " + arrivePart + " 到，"
                + friendlyMoney(leg.getPrice()) + "）";
    }
}
