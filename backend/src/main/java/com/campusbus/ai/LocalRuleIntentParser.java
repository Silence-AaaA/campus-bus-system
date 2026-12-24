package com.campusbus.ai;

import com.campusbus.dto.AiPlanRequest;
import org.springframework.stereotype.Component;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 本地确定性规则意图解析器（LLM 未配置或调用异常时的平滑降级引擎）。
 * 宁可诚实提示未匹配或追问，绝不臆造不存在的站点或时间。
 */
@Component
public class LocalRuleIntentParser {
    private static final Pattern ISO_DATE = Pattern.compile("(\\d{4})-(\\d{1,2})-(\\d{1,2})");
    private static final Pattern CN_DATE = Pattern.compile("(\\d{1,2})\\s*月\\s*(\\d{1,2})\\s*[日号]");
    private static final Pattern WEEKDAY = Pattern.compile("(下)?(?:周|星期|礼拜)([一二三四五六日天])");

    private static final Pattern TIME_COLON = Pattern.compile("(早上|明早|今早|上午|清晨|中午|下午|傍晚|晚上|明晚|今晚|夜间|半夜)?\\s*(\\d{1,2})\\s*[:：]\\s*(\\d{2})");
    private static final Pattern TIME_CN = Pattern.compile("(早上|明早|今早|上午|清晨|中午|下午|傍晚|晚上|明晚|今晚|夜间|半夜)?\\s*([零一二两三四五六七八九十\\d]{1,3})\\s*点\\s*(半|一刻|三刻|\\d{1,2}分?)?");
    private static final Pattern UNMATCHED_DEST = Pattern.compile("(?:去(?!掉)|到(?:达)?|往|回(?!程))\\s*([\\u4e00-\\u9fa5A-Za-z0-9]{2,12})");
    private static final Pattern UNMATCHED_ORIGIN = Pattern.compile("(?:从|由)\\s*([\\u4e00-\\u9fa5A-Za-z0-9]{2,12}?)(?=出发|上车|怎么|去|到|往|回|[\\s，,。？?]|$)");

    private static final String[] ORIGIN_PREFIXES = {"从", "由", "起点", "出发地", "上车"};
    private static final String[] DEST_PREFIXES = {"去", "到", "回", "往", "想去", "要去", "终点", "目的地", "下车"};

    private static final List<String> NON_STOP_DEST_WORDS = List.of(
            "上课", "有课", "开会", "办事", "吃晚饭", "吃午饭", "吃早饭", "免费", "前排", "后排",
            "靠窗", "过道", "今天", "明天", "后天", "上午", "下午", "晚上", "早上", "哪里", "哪儿",
            "这里", "那里", "车站", "班车", "校车", "一下", "一点", "看看", "找找", "坐车",
            "几点", "明早", "明晚", "星期", "周", "发车", "晚点", "早点", "去哪"
    );

    /**
     * 解析当前句子并按需合并最近几轮用户历史消息。
     */
    public AiTripIntent parseWithHistory(String currentMessage,
                                         List<AiPlanRequest.ChatTurn> history,
                                         CampusStopLexicon lexicon,
                                         LocalDateTime now) {
        AiTripIntent accumulated = null;
        if (history != null && !history.isEmpty()) {
            int start = Math.max(0, history.size() - 6);
            for (int i = start; i < history.size(); i++) {
                AiPlanRequest.ChatTurn turn = history.get(i);
                if (turn != null && "user".equalsIgnoreCase(turn.getRole()) && turn.getContent() != null) {
                    AiTripIntent histIntent = parseSingle(turn.getContent(), lexicon, now);
                    accumulated = (accumulated == null) ? histIntent : AiTripIntent.merge(accumulated, histIntent);
                }
            }
        }
        AiTripIntent current = parseSingle(currentMessage, lexicon, now);
        return (accumulated == null) ? current : AiTripIntent.merge(accumulated, current);
    }

    public AiTripIntent parseSingle(String rawText, CampusStopLexicon lexicon, LocalDateTime now) {
        AiTripIntent intent = new AiTripIntent();
        if (rawText == null || rawText.isBlank()) {
            intent.setNeedClarify(true);
            intent.setClarifyQuestion("你打算从哪儿出发、去哪个站？直接告诉我大概时间就行。");
            return intent;
        }
        String text = rawText.trim();

        // 1. 对调意图（追问场景：如“反过来呢”“回程”）
        if (containsAny(text, "反过来", "返程", "回程", "对调", "逆向")) {
            intent.setSwapEndpoints(true);
        }

        // 2. 起终点提取
        extractEndpoints(text, lexicon, intent);

        // 3. 日期解析
        extractDate(text, now.toLocalDate(), intent);

        // 4. 时间窗与到达截止解析
        extractTimeWindow(text, intent);

        // 5. 票价偏好
        extractPricePreference(text, intent);

        // 6. 座位偏好
        extractSeatPreferences(text, intent);

        // 7. 未匹配地名检测（避免把用户说的陌生地方静默吞掉）
        if (intent.getOriginStopName() == null) detectUnmatchedStop(text, UNMATCHED_ORIGIN, lexicon, intent);
        if (intent.getDestStopName() == null) detectUnmatchedStop(text, UNMATCHED_DEST, lexicon, intent);

        return intent;
    }

    private void extractEndpoints(String text, CampusStopLexicon lexicon, AiTripIntent intent) {
        List<CampusStopLexicon.MatchedMention> mentions = lexicon.findMentions(text);
        if (mentions.isEmpty()) {
            return;
        }

        String norm = normalizeForPrefix(text);
        String origin = null;
        String dest = null;

        for (CampusStopLexicon.MatchedMention m : mentions) {
            String before = norm.substring(Math.max(0, m.start - 6), m.start).replaceFirst("(?:改成|改为|换成|换到|是)$", "");
            String after = norm.substring(m.end, Math.min(norm.length(), m.end + 4));

            boolean looksDest = endsWithAny(before, DEST_PREFIXES)
                    || after.startsWith("有课") || after.startsWith("上课") || after.startsWith("开会")
                    || after.startsWith("下车") || after.startsWith("办事");
            boolean looksOrigin = endsWithAny(before, ORIGIN_PREFIXES) || (before.endsWith("在") && !looksDest)
                    || after.startsWith("出发") || after.startsWith("上车") || after.startsWith("走");

            // 特殊句式：“在弘德楼有课，从西南门出发”
            if (looksOrigin && !looksDest) {
                if (origin == null) origin = m.stopName;
            } else if (looksDest && !looksOrigin) {
                if (dest == null) dest = m.stopName;
            } else if (looksOrigin) {
                if (before.endsWith("从") || before.endsWith("由")) {
                    if (origin == null) origin = m.stopName;
                } else if (dest == null) {
                    dest = m.stopName;
                }
            }
        }

        // 若前缀未完全确定，按句子中出现顺序补全（保证起点 != 终点）
        if (origin == null && dest == null) {
            if (mentions.size() >= 2) {
                origin = mentions.get(0).stopName;
                for (int i = 1; i < mentions.size(); i++) {
                    if (!mentions.get(i).stopName.equals(origin)) {
                        dest = mentions.get(i).stopName;
                        break;
                    }
                }
            } else {
                // 仅出现一个站名时，默认理解为目的地（如“校医院有没有免费的”“弘德楼早八”）
                dest = mentions.get(0).stopName;
            }
        } else if (origin != null && dest == null && mentions.size() >= 2) {
            for (CampusStopLexicon.MatchedMention m : mentions) {
                if (!m.stopName.equals(origin)) {
                    dest = m.stopName;
                    break;
                }
            }
        } else if (origin == null && dest != null && mentions.size() >= 2) {
            for (CampusStopLexicon.MatchedMention m : mentions) {
                if (!m.stopName.equals(dest)) {
                    origin = m.stopName;
                    break;
                }
            }
        }

        intent.setOriginStopName(origin);
        intent.setDestStopName(dest);
    }

    private void extractDate(String text, LocalDate today, AiTripIntent intent) {
        if (containsAny(text, "大后天")) {
            intent.setDepartDate(today.plusDays(3));
            intent.setDateSpecified(true);
            return;
        }
        if (containsAny(text, "后天")) {
            intent.setDepartDate(today.plusDays(2));
            intent.setDateSpecified(true);
            return;
        }
        if (containsAny(text, "明天", "明早", "明晚", "明日")) {
            intent.setDepartDate(today.plusDays(1));
            intent.setDateSpecified(true);
            return;
        }
        if (containsAny(text, "今天", "今日", "今晚", "今早", "待会", "马上")
                || (text.contains("现在") && (intent.hasAnyEndpoint() || containsAny(text, "班车", "有车", "出发", "坐车", "现在呢")))) {
            intent.setDepartDate(today);
            intent.setDateSpecified(true);
            return;
        }

        Matcher iso = ISO_DATE.matcher(text);
        if (iso.find()) {
            try {
                LocalDate parsed = LocalDate.of(
                        Integer.parseInt(iso.group(1)),
                        Integer.parseInt(iso.group(2)),
                        Integer.parseInt(iso.group(3))
                );
                intent.setDepartDate(parsed);
                intent.setDateSpecified(true);
                return;
            } catch (Exception ignored) {
                // 非法日期忽略，不瞎猜
            }
        }

        Matcher cn = CN_DATE.matcher(text);
        if (cn.find()) {
            try {
                int month = Integer.parseInt(cn.group(1));
                int day = Integer.parseInt(cn.group(2));
                LocalDate candidate = LocalDate.of(today.getYear(), month, day);
                if (candidate.isBefore(today.minusDays(1))) {
                    candidate = candidate.plusYears(1);
                }
                intent.setDepartDate(candidate);
                intent.setDateSpecified(true);
                return;
            } catch (Exception ignored) {
                // 非法日期忽略
            }
        }

        Matcher wk = WEEKDAY.matcher(text);
        if (wk.find()) {
            boolean nextWeek = wk.group(1) != null;
            DayOfWeek targetDow = parseDayOfWeek(wk.group(2));
            if (targetDow != null) {
                int diff = targetDow.getValue() - today.getDayOfWeek().getValue();
                if (diff < 0 || (nextWeek && diff == 0)) diff += 7;
                if (nextWeek && diff < 7) diff += 7;
                intent.setDepartDate(today.plusDays(diff));
                intent.setDateSpecified(true);
            }
        }
    }

    private void extractTimeWindow(String text, AiTripIntent intent) {
        if (containsAny(text, "时间不限", "不限时间", "随便几点", "几点都可以", "时间都可以", "取消时间限制")) {
            intent.setTimeWindowSpecified(true);
            return;
        }

        // 优先识别“早八”高频校园词
        if (text.matches(".*早[八8](?!\\s*[点:：]).*")) {
            intent.setArriveBefore(LocalTime.of(8, 0));
            intent.setTimeWindowSpecified(true);
            return;
        }

        // 精确时刻解析（优先 HH:mm，再解析中文 X点半）
        LocalTime exactTime = parseExactTime(text.replaceAll("[早晚前后]一点", ""));
        if (exactTime != null) {
            boolean isArriveIntent = containsAny(text, "前到", "之前到", "以前到", "前赶到", "有课", "上课", "开会", "签到", "到达", "点前");
            boolean isAfterIntent = containsAny(text, "以后", "之后", "以后出发", "后出发", "晚于", "往后", "以后有");
            boolean isBeforeDepart = containsAny(text, "前发车", "前出发", "前走", "之前走");

            if (isArriveIntent && !isAfterIntent) {
                intent.setArriveBefore(exactTime);
            } else if (isBeforeDepart) {
                intent.setDepartBefore(exactTime);
            } else if (isAfterIntent) {
                intent.setDepartAfter(exactTime);
            } else {
                // 未明确说“前到”还是“后走”时，按该时刻前后窗口（默认提前 45 分钟到延后 60 分钟）
                intent.setDepartAfter(exactTime.minusMinutes(45));
                intent.setDepartBefore(exactTime.plusMinutes(60));
            }
            intent.setTimeWindowSpecified(true);
            return;
        }

        // 粗粒度时段解析
        if (containsAny(text, "明早", "今早", "早上", "清晨", "早晨", "早班", "一早", "上午")) {
            intent.setDepartAfter(LocalTime.of(6, 0));
            intent.setDepartBefore(LocalTime.of(12, 0));
            intent.setTimeWindowSpecified(true);
        } else if (containsAny(text, "中午", "午饭", "午间")) {
            intent.setDepartAfter(LocalTime.of(11, 0));
            intent.setDepartBefore(LocalTime.of(14, 0));
            intent.setTimeWindowSpecified(true);
        } else if (containsAny(text, "下午", "午后")) {
            intent.setDepartAfter(LocalTime.of(12, 0));
            intent.setDepartBefore(LocalTime.of(18, 0));
            intent.setTimeWindowSpecified(true);
        } else if (containsAny(text, "明晚", "今晚", "傍晚", "晚上", "晚班", "夜间", "夜里", "跨夜", "深夜")) {
            intent.setDepartAfter(LocalTime.of(17, 30));
            intent.setDepartBefore(LocalTime.of(23, 59));
            intent.setTimeWindowSpecified(true);
        }
    }

    private LocalTime parseExactTime(String text) {
        Matcher mColon = TIME_COLON.matcher(text);
        if (mColon.find()) {
            String period = mColon.group(1);
            int hour = Integer.parseInt(mColon.group(2));
            int minute = Integer.parseInt(mColon.group(3));
            hour = adjustHourByPeriod(hour, period);
            if (hour >= 0 && hour <= 23 && minute >= 0 && minute <= 59) {
                return LocalTime.of(hour, minute);
            }
        }

        Matcher mCn = TIME_CN.matcher(text);
        if (mCn.find()) {
            String period = mCn.group(1);
            int hour = parseChineseHour(mCn.group(2));
            if (hour < 0 || hour > 23) return null;
            int minute = 0;
            String minPart = mCn.group(3);
            if (minPart != null) {
                if (minPart.equals("半")) minute = 30;
                else if (minPart.equals("一刻")) minute = 15;
                else if (minPart.equals("三刻")) minute = 45;
                else {
                    String digits = minPart.replace("分", "").trim();
                    if (!digits.isEmpty()) {
                        try {
                            minute = Integer.parseInt(digits);
                        } catch (NumberFormatException ignored) {
                            minute = 0;
                        }
                    }
                }
            }
            hour = adjustHourByPeriod(hour, period);
            if (hour >= 0 && hour <= 23 && minute >= 0 && minute <= 59) {
                return LocalTime.of(hour, minute);
            }
        }
        return null;
    }

    private int adjustHourByPeriod(int hour, String period) {
        if (period == null) return hour;
        if (containsAny(period, "下午", "傍晚", "晚上", "明晚", "今晚", "夜间") && hour >= 1 && hour <= 11) {
            return hour + 12;
        }
        if (period.equals("中午") && hour >= 1 && hour <= 2) {
            return hour + 12;
        }
        if (period.equals("半夜") && hour == 12) {
            return 0;
        }
        return hour;
    }

    private void extractPricePreference(String text, AiTripIntent intent) {
        if (containsAny(text, "不要免费", "不限免费", "去掉免费", "取消免费", "付费也行", "收费也行", "花钱也行", "不用免费", "不限价格")) {
            intent.setPreferFree(false);
            intent.setPreferFreeSpecified(true);
        } else if (containsAny(text, "免费", "不要钱", "0元", "0 元", "零元", "不花钱", "白嫖", "免票")) {
            intent.setPreferFree(true);
            intent.setPreferFreeSpecified(true);
        }
    }

    private void extractSeatPreferences(String text, AiTripIntent intent) {
        boolean anyMention = false;
        if (containsAny(text, "不挑座", "随便坐", "座位不限", "座位无所谓")) {
            intent.setSeatPrefsSpecified(true);
            return;
        }
        if (containsAny(text, "靠窗", "窗边", "看风景", "A座", "D座", "a座", "d座")
                && !containsAny(text, "不靠窗", "不要靠窗")) {
            intent.getSeatPrefs().add(AiTripIntent.SEAT_WINDOW);
            anyMention = true;
        }
        if (containsAny(text, "过道", "靠道", "好下车", "方便下车", "B座", "C座", "b座", "c座")
                && !containsAny(text, "不过道", "不要过道")) {
            intent.getSeatPrefs().add(AiTripIntent.SEAT_AISLE);
            anyMention = true;
        }
        if (containsAny(text, "前排", "靠前", "第一排", "前面一点", "不晕车", "早下车")
                && !containsAny(text, "不要前排", "不坐前排")) {
            intent.getSeatPrefs().add(AiTripIntent.SEAT_FRONT);
            anyMention = true;
        }
        if (containsAny(text, "后排", "靠后", "最后一排", "后面一点", "安静")
                && !containsAny(text, "不要后排", "不坐后排")) {
            intent.getSeatPrefs().add(AiTripIntent.SEAT_BACK);
            anyMention = true;
        }
        if (anyMention) {
            intent.setSeatPrefsSpecified(true);
        }
    }

    private void detectUnmatchedStop(String text, Pattern pattern, CampusStopLexicon lexicon, AiTripIntent intent) {
        Matcher m = pattern.matcher(text);
        while (m.find()) {
            String candidate = m.group(1).replaceFirst("(?:怎么|如何|有没有|有免费|有车|可以吗|的车|的班车|吗|呢).*", "");
            if (candidate.length() < 2) continue;
            if (candidate.matches("[零一二两三四五六七八九十\\d]+(?:点|月|号|日|$).*")) continue;
            if (NON_STOP_DEST_WORDS.stream().anyMatch(candidate::startsWith)) continue;
            if (lexicon.resolveExactOrAlias(candidate) == null) {
                intent.getUnmatchedTerms().add(candidate);
                break;
            }
        }
    }

    private int parseChineseHour(String token) {
        if (token == null || token.isBlank()) return -1;
        if (token.matches("\\d+")) {
            return Integer.parseInt(token);
        }
        return switch (token) {
            case "零", "〇" -> 0;
            case "一" -> 1;
            case "二", "两" -> 2;
            case "三" -> 3;
            case "四" -> 4;
            case "五" -> 5;
            case "六" -> 6;
            case "七" -> 7;
            case "八" -> 8;
            case "九" -> 9;
            case "十" -> 10;
            case "十一" -> 11;
            case "十二" -> 12;
            case "十三" -> 13;
            case "十四" -> 14;
            case "十五" -> 15;
            case "十六" -> 16;
            case "十七" -> 17;
            case "十八" -> 18;
            case "十九" -> 19;
            case "二十" -> 20;
            case "二十一" -> 21;
            case "二十二" -> 22;
            case "二十三" -> 23;
            default -> -1;
        };
    }

    private DayOfWeek parseDayOfWeek(String ch) {
        return switch (ch) {
            case "一" -> DayOfWeek.MONDAY;
            case "二" -> DayOfWeek.TUESDAY;
            case "三" -> DayOfWeek.WEDNESDAY;
            case "四" -> DayOfWeek.THURSDAY;
            case "五" -> DayOfWeek.FRIDAY;
            case "六" -> DayOfWeek.SATURDAY;
            case "日", "天" -> DayOfWeek.SUNDAY;
            default -> null;
        };
    }

    private static String normalizeForPrefix(String s) {
        return s.toLowerCase(java.util.Locale.ROOT)
                .replaceAll("[\\s·，,。.!?！？、：:；;\"'“”‘’()（）]+", "");
    }

    private static boolean endsWithAny(String s, String... suffixes) {
        for (String suf : suffixes) {
            if (s.endsWith(suf)) return true;
        }
        return false;
    }

    private static boolean containsAny(String s, String... keys) {
        for (String k : keys) {
            if (s.contains(k)) return true;
        }
        return false;
    }
}
