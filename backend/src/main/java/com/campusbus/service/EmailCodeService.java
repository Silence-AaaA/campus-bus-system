package com.campusbus.service;

import com.campusbus.common.BusinessException;
import com.campusbus.dto.EmailSendCodeRequest;
import com.campusbus.mapper.PassengerMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.mail.MailProperties;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;

/**
 * QQ 邮箱注册验证码服务：内存存储、频控、防爆破校验与 SMTP 发信
 */
@Service
public class EmailCodeService {
    private static final Logger log = LoggerFactory.getLogger(EmailCodeService.class);
    private static final Pattern QQ_EMAIL_PATTERN = Pattern.compile(EmailSendCodeRequest.QQ_EMAIL_REGEX);
    private static final long HOUR_MILLIS = 3_600_000L;
    private static final int CLEANUP_THRESHOLD = 500;

    private final JavaMailSender mailSender;
    private final MailProperties mailProperties;
    private final PassengerMapper passengerMapper;
    private final SecureRandom secureRandom = new SecureRandom();

    private final String customFrom;
    private final int expireMinutes;
    private final int cooldownSeconds;
    private final int maxPerHourPerEmail;
    private final int maxPerHourPerIp;
    private final int maxVerifyAttempts;

    private final ConcurrentHashMap<String, CodeEntry> codeStore = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Deque<Long>> emailSendHistory = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Deque<Long>> ipSendHistory = new ConcurrentHashMap<>();

    public EmailCodeService(JavaMailSender mailSender,
                            MailProperties mailProperties,
                            PassengerMapper passengerMapper,
                            @Value("${app.mail.from:}") String customFrom,
                            @Value("${app.mail.code-expire-minutes:5}") int expireMinutes,
                            @Value("${app.mail.send-cooldown-seconds:60}") int cooldownSeconds,
                            @Value("${app.mail.max-per-hour-per-email:10}") int maxPerHourPerEmail,
                            @Value("${app.mail.max-per-hour-per-ip:20}") int maxPerHourPerIp,
                            @Value("${app.mail.max-verify-attempts:5}") int maxVerifyAttempts) {
        this.mailSender = mailSender;
        this.mailProperties = mailProperties;
        this.passengerMapper = passengerMapper;
        this.customFrom = customFrom;
        this.expireMinutes = expireMinutes;
        this.cooldownSeconds = cooldownSeconds;
        this.maxPerHourPerEmail = maxPerHourPerEmail;
        this.maxPerHourPerIp = maxPerHourPerIp;
        this.maxVerifyAttempts = maxVerifyAttempts;
    }

    public static String normalizeEmail(String rawEmail) {
        return rawEmail == null ? "" : rawEmail.trim().toLowerCase(Locale.ROOT);
    }

    public boolean isMailConfigured() {
        return StringUtils.hasText(mailProperties.getHost())
                && StringUtils.hasText(mailProperties.getUsername())
                && StringUtils.hasText(mailProperties.getPassword());
    }

    public Map<String, Object> sendRegisterCode(String rawEmail, String clientIp) {
        String email = normalizeEmail(rawEmail);
        if (!QQ_EMAIL_PATTERN.matcher(email).matches() || email.length() > 64) {
            throw new BusinessException(400, "请输入有效的 QQ 邮箱（仅支持 @qq.com）");
        }
        if (passengerMapper.countByEmail(email) > 0) {
            throw new BusinessException(409, "该 QQ 邮箱已被注册");
        }
        if (!isMailConfigured()) {
            throw new BusinessException(503, "邮箱发信服务尚未配置，请先配置 QQ 邮箱账号与 SMTP 授权码");
        }

        long now = System.currentTimeMillis();
        cleanupIfNeeded(now);

        long cooldownMillis = cooldownSeconds * 1000L;
        AtomicBoolean reserved = new AtomicBoolean(false);
        CodeEntry[] previousHolder = new CodeEntry[1];
        long[] remainingSeconds = new long[1];

        codeStore.compute(email, (k, existing) -> {
            if (existing != null) {
                long elapsed = now - existing.lastSentAt;
                if (existing.sending || elapsed < cooldownMillis) {
                    long remain = Math.max(1L, (cooldownMillis - elapsed + 999L) / 1000L);
                    remainingSeconds[0] = remain;
                    return existing;
                }
            }
            previousHolder[0] = existing;
            reserved.set(true);
            return CodeEntry.sendingPlaceholder(now);
        });

        if (!reserved.get()) {
            throw new BusinessException(429, "发送过于频繁，请在 " + remainingSeconds[0] + " 秒后重试");
        }

        if (!recordSendWindow(emailSendHistory, email, now, maxPerHourPerEmail)) {
            restoreOrRemoveEntry(email, previousHolder[0]);
            throw new BusinessException(429, "该邮箱本小时发送次数已达上限，请稍后再试");
        }

        boolean ipTracked = StringUtils.hasText(clientIp);
        if (ipTracked && !recordSendWindow(ipSendHistory, clientIp.trim(), now, maxPerHourPerIp)) {
            removeTimestamp(emailSendHistory, email, now);
            restoreOrRemoveEntry(email, previousHolder[0]);
            throw new BusinessException(429, "当前网络请求过于频繁，请稍后再试");
        }

        String code = String.format("%06d", secureRandom.nextInt(1_000_000));
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            String from = StringUtils.hasText(customFrom)
                    ? customFrom.trim()
                    : mailProperties.getUsername().trim();
            message.setFrom(from);
            message.setTo(email);
            message.setSubject("【校途班车】注册邮箱验证码");
            message.setText(buildEmailBody(code));
            mailSender.send(message);
        } catch (RuntimeException ex) {
            removeTimestamp(emailSendHistory, email, now);
            if (ipTracked) {
                removeTimestamp(ipSendHistory, clientIp.trim(), now);
            }
            restoreOrRemoveEntry(email, previousHolder[0]);
            log.warn("Failed to send verification email to {}: {}", maskEmail(email), ex.getMessage());
            throw new BusinessException(502, "验证码发送失败，请检查 QQ 邮箱地址及 SMTP 授权码配置");
        }

        long expiresAt = now + expireMinutes * 60_000L;
        codeStore.put(email, new CodeEntry(code, now, expiresAt, 0, false));

        Map<String, Object> result = new HashMap<>();
        result.put("expireSeconds", expireMinutes * 60);
        result.put("cooldownSeconds", cooldownSeconds);
        return result;
    }

    /**
     * 校验注册验证码（不立即消费，待落库成功后由 consumeCode 移除，避免其他字段冲突导致用户被迫重发）
     */
    public void verifyCode(String rawEmail, String rawCode) {
        String email = normalizeEmail(rawEmail);
        String code = rawCode == null ? "" : rawCode.trim();
        if (!QQ_EMAIL_PATTERN.matcher(email).matches()) {
            throw new BusinessException(400, "请输入有效的 QQ 邮箱（仅支持 @qq.com）");
        }
        if (!code.matches("^\\d{6}$")) {
            throw new BusinessException(400, "请输入 6 位数字验证码");
        }

        long now = System.currentTimeMillis();
        String[] errorMsg = new String[1];
        codeStore.compute(email, (k, entry) -> {
            if (entry == null || entry.sending || entry.code == null) {
                errorMsg[0] = "请先获取 QQ 邮箱验证码";
                return entry;
            }
            if (now > entry.expiresAt) {
                errorMsg[0] = "邮箱验证码已过期，请重新获取";
                return null;
            }
            byte[] expected = entry.code.getBytes(StandardCharsets.UTF_8);
            byte[] actual = code.getBytes(StandardCharsets.UTF_8);
            if (!MessageDigest.isEqual(expected, actual)) {
                int nextAttempts = entry.attempts + 1;
                if (nextAttempts >= maxVerifyAttempts) {
                    errorMsg[0] = "验证码错误次数过多，请重新获取";
                    return null;
                }
                errorMsg[0] = "邮箱验证码不正确";
                return new CodeEntry(entry.code, entry.lastSentAt, entry.expiresAt, nextAttempts, false);
            }
            return entry;
        });

        if (errorMsg[0] != null) {
            throw new BusinessException(400, errorMsg[0]);
        }
    }

    public void consumeCode(String rawEmail) {
        String email = normalizeEmail(rawEmail);
        codeStore.remove(email);
    }

    private String buildEmailBody(String code) {
        return "您好！\n\n"
                + "您正在注册「校途」校园班车订票系统账号，本次验证码为：" + code + "\n"
                + "验证码有效期为 " + expireMinutes + " 分钟，请勿泄露给他人。\n\n"
                + "如非本人操作，请忽略此邮件。";
    }

    private boolean recordSendWindow(ConcurrentHashMap<String, Deque<Long>> historyMap,
                                     String key,
                                     long now,
                                     int limit) {
        AtomicBoolean allowed = new AtomicBoolean(false);
        historyMap.compute(key, (k, deque) -> {
            Deque<Long> q = deque == null ? new ArrayDeque<>() : deque;
            pruneOlderThanHour(q, now);
            if (q.size() >= limit) {
                return q;
            }
            q.addLast(now);
            allowed.set(true);
            return q;
        });
        return allowed.get();
    }

    private void removeTimestamp(ConcurrentHashMap<String, Deque<Long>> historyMap, String key, long ts) {
        historyMap.computeIfPresent(key, (k, deque) -> {
            deque.remove(ts);
            return deque.isEmpty() ? null : deque;
        });
    }

    private void restoreOrRemoveEntry(String email, CodeEntry previous) {
        if (previous == null) {
            codeStore.remove(email);
        } else {
            codeStore.put(email, previous);
        }
    }

    private void pruneOlderThanHour(Deque<Long> deque, long now) {
        long cutoff = now - HOUR_MILLIS;
        while (!deque.isEmpty() && deque.peekFirst() < cutoff) {
            deque.pollFirst();
        }
    }

    private void cleanupIfNeeded(long now) {
        if (codeStore.size() > CLEANUP_THRESHOLD) {
            codeStore.entrySet().removeIf(e -> {
                CodeEntry v = e.getValue();
                return !v.sending && now > v.expiresAt && (now - v.lastSentAt > cooldownSeconds * 1000L);
            });
        }
        if (emailSendHistory.size() > CLEANUP_THRESHOLD) {
            for (String key : emailSendHistory.keySet()) {
                emailSendHistory.computeIfPresent(key, (k, q) -> {
                    pruneOlderThanHour(q, now);
                    return q.isEmpty() ? null : q;
                });
            }
        }
        if (ipSendHistory.size() > CLEANUP_THRESHOLD) {
            for (String key : ipSendHistory.keySet()) {
                ipSendHistory.computeIfPresent(key, (k, q) -> {
                    pruneOlderThanHour(q, now);
                    return q.isEmpty() ? null : q;
                });
            }
        }
    }

    private String maskEmail(String email) {
        int at = email.indexOf('@');
        if (at <= 2) {
            return "***" + (at >= 0 ? email.substring(at) : "");
        }
        return email.substring(0, 2) + "***" + email.substring(at);
    }

    private static final class CodeEntry {
        private final String code;
        private final long lastSentAt;
        private final long expiresAt;
        private final int attempts;
        private final boolean sending;

        private CodeEntry(String code, long lastSentAt, long expiresAt, int attempts, boolean sending) {
            this.code = code;
            this.lastSentAt = lastSentAt;
            this.expiresAt = expiresAt;
            this.attempts = attempts;
            this.sending = sending;
        }

        private static CodeEntry sendingPlaceholder(long now) {
            return new CodeEntry(null, now, now, 0, true);
        }
    }
}
