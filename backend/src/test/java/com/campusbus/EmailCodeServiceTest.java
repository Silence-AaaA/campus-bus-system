package com.campusbus;

import com.campusbus.common.BusinessException;
import com.campusbus.dto.EmailSendCodeRequest;
import com.campusbus.dto.LoginRequest;
import com.campusbus.dto.RegisterRequest;
import com.campusbus.mapper.PassengerMapper;
import com.campusbus.service.EmailCodeService;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.autoconfigure.mail.MailProperties;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class EmailCodeServiceTest {

    private MailProperties configuredProps() {
        MailProperties props = new MailProperties();
        props.setHost("smtp.qq.com");
        props.setPort(465);
        props.setUsername("sender@qq.com");
        props.setPassword("dummy-auth-code");
        return props;
    }

    @Test
    void testUnconfiguredMailReturns503() {
        JavaMailSender sender = mock(JavaMailSender.class);
        PassengerMapper mapper = mock(PassengerMapper.class);
        MailProperties props = new MailProperties();
        props.setHost("smtp.qq.com");
        props.setUsername("");
        props.setPassword("");

        EmailCodeService svc = new EmailCodeService(sender, props, mapper, "", 5, 60, 10, 20, 5);
        BusinessException ex = assertThrows(BusinessException.class,
                () -> svc.sendRegisterCode("123456@qq.com", "127.0.0.1"));
        assertEquals(503, ex.getCode());
        verifyNoInteractions(sender);
    }

    @Test
    void testSendVerifyCooldownAndBruteForceLock() {
        JavaMailSender sender = mock(JavaMailSender.class);
        PassengerMapper mapper = mock(PassengerMapper.class);
        when(mapper.countByEmail("123456@qq.com")).thenReturn(0);

        EmailCodeService svc = new EmailCodeService(sender, configuredProps(), mapper, "", 5, 60, 10, 20, 5);
        Map<String, Object> res = svc.sendRegisterCode("123456@QQ.COM", "127.0.0.1");
        assertEquals(300, res.get("expireSeconds"));
        assertEquals(60, res.get("cooldownSeconds"));

        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(sender, times(1)).send(captor.capture());
        SimpleMailMessage msg = captor.getValue();
        assertEquals("sender@qq.com", msg.getFrom());
        assertArrayEquals(new String[]{"123456@qq.com"}, msg.getTo());
        Matcher matcher = Pattern.compile("(\\d{6})").matcher(msg.getText());
        assertTrue(matcher.find());
        String code = matcher.group(1);

        // Cooldown blocks rapid second send
        BusinessException cdEx = assertThrows(BusinessException.class,
                () -> svc.sendRegisterCode("123456@qq.com", "127.0.0.1"));
        assertEquals(429, cdEx.getCode());

        // Correct code succeeds case-insensitively and is not consumed until consumeCode
        assertDoesNotThrow(() -> svc.verifyCode("123456@QQ.COM", code));
        assertDoesNotThrow(() -> svc.verifyCode("123456@qq.com", code));

        // Consume removes code
        svc.consumeCode("123456@qq.com");
        BusinessException afterConsume = assertThrows(BusinessException.class,
                () -> svc.verifyCode("123456@qq.com", code));
        assertEquals(400, afterConsume.getCode());
    }

    @Test
    void testSendFailureRollsBackCooldownAndMaxAttempts() {
        JavaMailSender sender = mock(JavaMailSender.class);
        PassengerMapper mapper = mock(PassengerMapper.class);
        when(mapper.countByEmail("alice.test@qq.com")).thenReturn(0);

        doThrow(new MailSendException("auth failed"))
                .doNothing()
                .when(sender).send(any(SimpleMailMessage.class));

        EmailCodeService svc = new EmailCodeService(sender, configuredProps(), mapper, "", 5, 60, 10, 20, 3);
        BusinessException failEx = assertThrows(BusinessException.class,
                () -> svc.sendRegisterCode("alice.test@qq.com", "127.0.0.1"));
        assertEquals(502, failEx.getCode());

        // Retry immediately succeeds because reservation was rolled back
        assertDoesNotThrow(() -> svc.sendRegisterCode("alice.test@qq.com", "127.0.0.1"));

        // 3 wrong guesses invalidate the code
        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(sender, times(2)).send(captor.capture());
        String sentText = captor.getAllValues().get(1).getText();
        Matcher matcher = Pattern.compile("(\\d{6})").matcher(sentText);
        assertTrue(matcher.find());
        String realCode = matcher.group(1);
        String wrongCode = realCode.equals("000000") ? "111111" : "000000";

        assertThrows(BusinessException.class, () -> svc.verifyCode("alice.test@qq.com", wrongCode));
        assertThrows(BusinessException.class, () -> svc.verifyCode("alice.test@qq.com", wrongCode));
        BusinessException lockEx = assertThrows(BusinessException.class,
                () -> svc.verifyCode("alice.test@qq.com", wrongCode));
        assertTrue(lockEx.getMessage().contains("错误次数过多"));

        // Even real code fails after lockout
        assertThrows(BusinessException.class, () -> svc.verifyCode("alice.test@qq.com", realCode));
    }

    @Test
    void testDuplicateEmailRejectedBeforeSend() {
        JavaMailSender sender = mock(JavaMailSender.class);
        PassengerMapper mapper = mock(PassengerMapper.class);
        when(mapper.countByEmail("exist@qq.com")).thenReturn(1);

        EmailCodeService svc = new EmailCodeService(sender, configuredProps(), mapper, "", 5, 60, 10, 20, 5);
        BusinessException ex = assertThrows(BusinessException.class,
                () -> svc.sendRegisterCode("EXIST@QQ.COM", "127.0.0.1"));
        assertEquals(409, ex.getCode());
        verifyNoInteractions(sender);
    }

    @Test
    void testValidationRegexes() {
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

        EmailSendCodeRequest good = new EmailSendCodeRequest();
        good.setEmail("123456789@qq.com");
        assertTrue(validator.validate(good).isEmpty());

        good.setEmail("my.alias_01@QQ.COM");
        assertTrue(validator.validate(good).isEmpty());

        EmailSendCodeRequest bad = new EmailSendCodeRequest();
        bad.setEmail("123456789@163.com");
        Set<ConstraintViolation<EmailSendCodeRequest>> violations = validator.validate(bad);
        assertFalse(violations.isEmpty());

        bad.setEmail("a..b@qq.com");
        assertFalse(validator.validate(bad).isEmpty());

        LoginRequest loginByEmail = new LoginRequest();
        loginByEmail.setRole("PASSENGER");
        loginByEmail.setAccount("123456789@qq.com");
        loginByEmail.setPassword("123456");
        assertTrue(validator.validate(loginByEmail).isEmpty());

        LoginRequest loginByStudentNo = new LoginRequest();
        loginByStudentNo.setRole("PASSENGER");
        loginByStudentNo.setAccount("20240001");
        loginByStudentNo.setPassword("123456");
        assertTrue(validator.validate(loginByStudentNo).isEmpty());

        RegisterRequest regReq = new RegisterRequest();
        regReq.setStudentNo("20260001");
        regReq.setName("测试");
        regReq.setGender(1);
        regReq.setPhone("13911119999");
        regReq.setEmail("123456789@qq.com");
        regReq.setEmailCode("123456");
        regReq.setIdentityType("STUDENT");
        regReq.setPassword("123456");
        regReq.setConfirmPassword("123456");
        assertTrue(validator.validate(regReq).isEmpty());
    }
}
