package com.campusbus.ai;

import com.campusbus.config.AiProperties;
import com.campusbus.dto.AiPlanRequest;
import com.campusbus.vo.AiPlanResponseVO.AiParsedIntentVO;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.time.format.TextStyle;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 预留 OpenAI 兼容协议（Chat Completions）的意图抽取客户端。
 * 严格防幻觉原则：
 * 1. LLM 仅负责把自然语言抽取为受限 JSON 意图，严禁生成任何班次/票价/余票/车牌/座号；
 * 2. 返回结果逐字段经过 Java 白名单校验（站名必须在 DB 真实站点集合内、日期时间格式合法）；
 * 3. 未配置 API Key、超时、网络异常或输出异常时，平滑降级为 LocalRuleIntentParser。
 */
@Component
public class AiIntentClient {
    private static final Logger log = LoggerFactory.getLogger(AiIntentClient.class);
    private static final Set<String> ALLOWED_SEAT_PREFS = Set.of(
            AiTripIntent.SEAT_WINDOW,
            AiTripIntent.SEAT_AISLE,
            AiTripIntent.SEAT_FRONT,
            AiTripIntent.SEAT_BACK
    );
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm").withResolverStyle(ResolverStyle.STRICT);

    private final AiProperties aiProperties;
    private final LocalRuleIntentParser localRuleParser;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public AiIntentClient(AiProperties aiProperties,
                          LocalRuleIntentParser localRuleParser,
                          ObjectMapper objectMapper) {
        this.aiProperties = aiProperties;
        this.localRuleParser = localRuleParser;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(4))
                .build();
    }

    public ParseResult parse(AiPlanRequest request, CampusStopLexicon lexicon, LocalDateTime now) {
        AiTripIntent previous = restoreContext(request.getContext(), lexicon, now.toLocalDate());
        String message = request.getMessage();
        List<AiPlanRequest.ChatTurn> history = request.getHistory();
        if (history != null) {
            for (int index = history.size() - 1; index >= 0; index--) {
                var turn = history.get(index);
                if (turn != null && "user".equalsIgnoreCase(turn.getRole()) && CampusNetworkQuery.matches(turn.getContent())) {
                    int start = index + 1;
                    if (start < history.size() && history.get(start) != null && "assistant".equalsIgnoreCase(history.get(start).getRole())) start++;
                    history = history.subList(start, history.size());
                    break;
                }
            }
        }
        if (previous != null && previous.getOriginStopName() == null && previous.getDestStopName() != null) {
            String origin = lexicon.resolveExactOrAlias(message);
            if (origin != null) {
                previous.setOriginStopName(origin);
                return new ParseResult("LOCAL_RULE", previous, null);
            }
        }
        String notice = null;
        if (aiProperties.isLlmConfigured()) {
            try {
                AiTripIntent delta = invokeLlmForIntent(message, history, previous, lexicon, now);
                return new ParseResult("LLM", AiTripIntent.merge(previous, delta), null);
            } catch (Exception ex) {
                log.warn("AI LLM 意图解析失败，自动回退至本地规则引擎: {}", ex.getMessage());
                notice = "当前智能语义接口暂不可用，已自动切换为本地规则解析。";
            }
        }
        AiTripIntent intent = previous == null
                ? localRuleParser.parseWithHistory(message, history, lexicon, now)
                : AiTripIntent.merge(previous, localRuleParser.parseSingle(message, lexicon, now));
        return new ParseResult("LOCAL_RULE", intent, notice);
    }

    private AiTripIntent restoreContext(AiParsedIntentVO context, CampusStopLexicon lexicon, LocalDate today) {
        if (context == null) return null;
        AiTripIntent previous = new AiTripIntent();
        if (lexicon.isValidStop(context.getOriginStopName())) previous.setOriginStopName(context.getOriginStopName());
        if (lexicon.isValidStop(context.getDestStopName())) previous.setDestStopName(context.getDestStopName());
        LocalDate date = context.getDepartDate();
        if (date != null && !date.isBefore(today) && !date.isAfter(today.plusDays(30))) {
            previous.setDepartDate(date);
            previous.setDateSpecified(true);
        }
        previous.setDepartAfter(safeParseTime(context.getDepartAfter()));
        previous.setDepartBefore(safeParseTime(context.getDepartBefore()));
        previous.setArriveBefore(safeParseTime(context.getArriveBefore()));
        previous.setTimeWindowSpecified(previous.hasTimeConstraint());
        previous.setPreferFree(context.isPreferFree());
        previous.setPreferFreeSpecified(context.isPreferFree());
        if (context.getSeatPrefs() != null) {
            for (String pref : context.getSeatPrefs()) {
                if (pref != null && ALLOWED_SEAT_PREFS.contains(pref)) previous.getSeatPrefs().add(pref);
            }
            previous.setSeatPrefsSpecified(!previous.getSeatPrefs().isEmpty());
        }
        return previous;
    }

    private AiTripIntent invokeLlmForIntent(String message,
                                            List<AiPlanRequest.ChatTurn> history,
                                            AiTripIntent previous,
                                            CampusStopLexicon lexicon,
                                            LocalDateTime now) throws Exception {
        String endpoint = normalizeEndpoint(aiProperties.getBaseUrl());
        ObjectNode body = objectMapper.createObjectNode();
        body.put("model", aiProperties.getModel());
        body.put("temperature", 0.0);

        ObjectNode responseFormat = objectMapper.createObjectNode();
        responseFormat.put("type", "json_object");
        body.set("response_format", responseFormat);

        ArrayNode messages = body.putArray("messages");
        ObjectNode sysMsg = messages.addObject();
        sysMsg.put("role", "system");
        String prompt = buildSystemPrompt(lexicon, now);
        if (previous != null) {
            prompt += """
                    【当前出行条件】从 %s 到 %s，日期 %s，出发区间 %s 至 %s，到达截止 %s，偏好免费 %s，座位偏好 %s。
                    以此为准，历史对话仅用于理解指代，不要把推荐班次当成乘客的新要求。只输出本轮修改的条件，未提及的字段填 null，座位填 []。
                    例如“那后天呢”只更新日期；“改成靠窗”只填 WINDOW；“回程”设 swap_endpoints 为 true。只有明确取消免费限制才填 prefer_free=false。
                    """.formatted(previous.getOriginStopName(), previous.getDestStopName(), previous.getDepartDate(),
                    previous.getDepartAfter(), previous.getDepartBefore(), previous.getArriveBefore(),
                    previous.isPreferFree(), previous.getSeatPrefs());
        }
        sysMsg.put("content", prompt);

        if (history != null && !history.isEmpty()) {
            int maxTurns = Math.max(0, aiProperties.getMaxHistoryTurns()) * 2;
            int start = Math.max(0, history.size() - maxTurns);
            for (int i = start; i < history.size(); i++) {
                AiPlanRequest.ChatTurn turn = history.get(i);
                if (turn == null || turn.getContent() == null) continue;
                String role = "assistant".equalsIgnoreCase(turn.getRole()) ? "assistant" : "user";
                ObjectNode hMsg = messages.addObject();
                hMsg.put("role", role);
                hMsg.put("content", turn.getContent().trim());
            }
        }

        ObjectNode userMsg = messages.addObject();
        userMsg.put("role", "user");
        userMsg.put("content", message.trim());

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(endpoint))
                .timeout(Duration.ofMillis(Math.max(2000, aiProperties.getTimeoutMs())))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + aiProperties.getApiKey().trim())
                .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)))
                .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IllegalStateException("HTTP " + response.statusCode());
        }

        JsonNode root = objectMapper.readTree(response.body());
        String content = root.path("choices").path(0).path("message").path("content").asText("");
        if (content.isBlank()) {
            throw new IllegalStateException("模型返回内容为空");
        }

        String jsonText = stripMarkdownFence(content);
        JsonNode parsed = objectMapper.readTree(jsonText);
        return sanitizeIntent(parsed, lexicon, now.toLocalDate());
    }

    private String buildSystemPrompt(CampusStopLexicon lexicon, LocalDateTime now) {
        StringBuilder dateHints = new StringBuilder();
        LocalDate today = now.toLocalDate();
        for (int i = 0; i <= 6; i++) {
            LocalDate d = today.plusDays(i);
            String dow = d.getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.CHINA);
            dateHints.append(d.format(DATE_FMT)).append("（").append(dow);
            if (i == 0) dateHints.append("，今天");
            else if (i == 1) dateHints.append("，明天");
            else if (i == 2) dateHints.append("，后天");
            dateHints.append("）\n");
        }

        return """
                你是校园班车订票系统的“意图解析器”。你只负责把乘客的自然语言（结合多轮上下文）抽取为严格 JSON。
                【防幻觉铁律】
                1. 只输出一个合法 JSON 对象，不要附加任何解释或 Markdown 代码块。
                2. 严禁编造班次、发车时刻、车牌、票价、余票或座位号。
                3. origin_stop 和 dest_stop 只能从下方“真实站点清单”原样挑选；不确定或不存在的地点必须填 null，并将原词放进 unmatched_terms 数组。
                4. 当前服务端时间：%s，未来 7 天日期参考：
                %s
                【真实站点清单】
                %s
                【输出 JSON 字段定义】
                {
                  "origin_stop": string | null,
                  "dest_stop": string | null,
                  "depart_date": "yyyy-MM-dd" | null,
                  "depart_after": "HH:mm" | null,
                  "depart_before": "HH:mm" | null,
                  "arrive_before": "HH:mm" | null,
                  "prefer_free": boolean | null,
                  "seat_prefs": Array<"WINDOW" | "AISLE" | "FRONT" | "BACK">,
                  "clear_time": boolean,
                  "clear_seat": boolean,
                  "swap_endpoints": boolean,
                  "unmatched_terms": Array<string>,
                  "need_clarify": boolean,
                  "clarify_question": string | null
                }
                说明：若乘客表达“某时刻有课/开会/前赶到”，应填入 arrive_before；若表达“下午/晚点出发”，填入 depart_after/depart_before。
                只有明确要求不限时间、座位不限时才分别设 clear_time、clear_seat 为 true。
                clarify_question 若需追问，使用自然简短、靠谱的校园助手口吻，不超过 40 字。
                """.formatted(
                now.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")),
                dateHints,
                lexicon.buildPromptCatalog()
        );
    }

    /**
     * 对 LLM 输出逐字段做白名单校验，防止幻觉站名、非法时间或越界日期流入行程引擎。
     */
    private AiTripIntent sanitizeIntent(JsonNode node, CampusStopLexicon lexicon, LocalDate today) {
        AiTripIntent intent = new AiTripIntent();

        String rawOrigin = nullableText(node, "origin_stop");
        if (rawOrigin != null) {
            String valid = lexicon.resolveExactOrAlias(rawOrigin);
            if (valid != null) intent.setOriginStopName(valid);
            else intent.getUnmatchedTerms().add(rawOrigin);
        }

        String rawDest = nullableText(node, "dest_stop");
        if (rawDest != null) {
            String valid = lexicon.resolveExactOrAlias(rawDest);
            if (valid != null) intent.setDestStopName(valid);
            else intent.getUnmatchedTerms().add(rawDest);
        }

        String dateStr = nullableText(node, "depart_date");
        if (dateStr != null) {
            try {
                LocalDate d = LocalDate.parse(dateStr, DATE_FMT);
                if (!d.isBefore(today) && !d.isAfter(today.plusDays(30))) {
                    intent.setDepartDate(d);
                    intent.setDateSpecified(true);
                }
            } catch (Exception ignored) {
                // 非法日期舍弃
            }
        }

        LocalTime departAfter = safeParseTime(nullableText(node, "depart_after"));
        LocalTime departBefore = safeParseTime(nullableText(node, "depart_before"));
        LocalTime arriveBefore = safeParseTime(nullableText(node, "arrive_before"));
        if (node.path("clear_time").asBoolean(false)) {
            intent.setTimeWindowSpecified(true);
        } else if (departAfter != null || departBefore != null || arriveBefore != null) {
            intent.setDepartAfter(departAfter);
            intent.setDepartBefore(departBefore);
            intent.setArriveBefore(arriveBefore);
            intent.setTimeWindowSpecified(true);
        }

        if (node.has("prefer_free") && node.get("prefer_free").isBoolean()) {
            intent.setPreferFree(node.get("prefer_free").asBoolean());
            intent.setPreferFreeSpecified(true);
        }

        JsonNode prefsNode = node.path("seat_prefs");
        if (node.path("clear_seat").asBoolean(false)) {
            intent.setSeatPrefsSpecified(true);
        } else if (prefsNode.isArray()) {
            for (JsonNode p : prefsNode) {
                String val = p.asText("").trim().toUpperCase(Locale.ROOT);
                if (ALLOWED_SEAT_PREFS.contains(val)) {
                    intent.getSeatPrefs().add(val);
                }
            }
            if (!intent.getSeatPrefs().isEmpty()) {
                intent.setSeatPrefsSpecified(true);
            }
        }

        if (node.has("swap_endpoints") && node.get("swap_endpoints").isBoolean()) {
            intent.setSwapEndpoints(node.get("swap_endpoints").asBoolean());
        }

        JsonNode unmatched = node.path("unmatched_terms");
        if (unmatched.isArray()) {
            for (JsonNode u : unmatched) {
                String t = u.asText("").trim();
                if (!t.isEmpty() && t.length() <= 16 && !intent.getUnmatchedTerms().contains(t)) {
                    intent.getUnmatchedTerms().add(t);
                }
            }
        }

        intent.setNeedClarify(node.path("need_clarify").asBoolean(false));
        String cq = nullableText(node, "clarify_question");
        if (cq != null && cq.length() <= 60) {
            intent.setClarifyQuestion(cq);
        }
        return intent;
    }

    private static String nullableText(JsonNode node, String field) {
        if (node == null || !node.has(field) || node.get(field).isNull()) return null;
        String val = node.get(field).asText("").trim();
        return val.isEmpty() || "null".equalsIgnoreCase(val) ? null : val;
    }

    private static LocalTime safeParseTime(String s) {
        if (s == null) return null;
        try {
            return LocalTime.parse(s, TIME_FMT);
        } catch (Exception e) {
            return null;
        }
    }

    private static String normalizeEndpoint(String baseUrl) {
        String trimmed = baseUrl.trim().replaceAll("/+$", "");
        if (trimmed.endsWith("/chat/completions")) {
            return trimmed;
        }
        return trimmed + "/chat/completions";
    }

    private static String stripMarkdownFence(String text) {
        String trimmed = text.trim();
        if (trimmed.startsWith("```")) {
            int firstNewline = trimmed.indexOf('\n');
            if (firstNewline > 0) {
                trimmed = trimmed.substring(firstNewline + 1);
            }
            if (trimmed.endsWith("```")) {
                trimmed = trimmed.substring(0, trimmed.length() - 3);
            }
        }
        return trimmed.trim();
    }

    public record ParseResult(String mode, AiTripIntent intent, String fallbackNotice) {}
}
