package com.campusbus.ai;

import com.campusbus.config.AiProperties;
import com.campusbus.dto.AiPlanRequest;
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
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");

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

    public ParseResult parse(String message,
                             List<AiPlanRequest.ChatTurn> history,
                             CampusStopLexicon lexicon,
                             LocalDateTime now) {
        if (!aiProperties.isLlmConfigured()) {
            AiTripIntent fallback = localRuleParser.parseWithHistory(message, history, lexicon, now);
            return new ParseResult("LOCAL_RULE", fallback, null);
        }

        try {
            AiTripIntent llmIntent = invokeLlmForIntent(message, history, lexicon, now);
            return new ParseResult("LLM", llmIntent, null);
        } catch (Exception ex) {
            log.warn("AI LLM 意图解析失败，自动回退至本地规则引擎: {}", ex.getMessage());
            AiTripIntent fallback = localRuleParser.parseWithHistory(message, history, lexicon, now);
            return new ParseResult("LOCAL_RULE", fallback, "当前智能语义接口暂不可用，已自动切换为本地规则解析。");
        }
    }

    private AiTripIntent invokeLlmForIntent(String message,
                                            List<AiPlanRequest.ChatTurn> history,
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
        sysMsg.put("content", buildSystemPrompt(lexicon, now));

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
                  "prefer_free": boolean,
                  "seat_prefs": Array<"WINDOW" | "AISLE" | "FRONT" | "BACK">,
                  "swap_endpoints": boolean,
                  "unmatched_terms": Array<string>,
                  "need_clarify": boolean,
                  "clarify_question": string | null
                }
                说明：若乘客表达“某时刻有课/开会/前赶到”，应填入 arrive_before；若表达“下午/晚点出发”，填入 depart_after/depart_before。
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
        if (departAfter != null || departBefore != null || arriveBefore != null) {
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
        if (prefsNode.isArray()) {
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
