package com.campusbus.controller;

import com.campusbus.common.ApiResponse;
import com.campusbus.dto.EmailSendCodeRequest;
import com.campusbus.dto.LoginRequest;
import com.campusbus.dto.RegisterRequest;
import com.campusbus.service.AuthService;
import com.campusbus.service.EmailCodeService;
import com.campusbus.vo.LoginResponseVO;
import com.campusbus.vo.UserProfileVO;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** 校园班车订票系统 — 认证入口（双角色登录、QQ 邮箱验证码与乘客注册） */
@RestController
@RequestMapping("/api/auth")
public class CampusAuthController {
    private final AuthService svc;
    private final EmailCodeService emailCodeService;

    public CampusAuthController(AuthService svc, EmailCodeService emailCodeService) {
        this.svc = svc;
        this.emailCodeService = emailCodeService;
    }

    @PostMapping("/login")
    public ApiResponse<LoginResponseVO> signIn(@Valid @RequestBody LoginRequest body) {
        return ApiResponse.ok(svc.login(body));
    }

    @PostMapping("/email-code")
    public ApiResponse<Map<String, Object>> sendEmailCode(@Valid @RequestBody EmailSendCodeRequest body,
                                                          HttpServletRequest request) {
        return ApiResponse.ok(emailCodeService.sendRegisterCode(body.getEmail(), request.getRemoteAddr()));
    }

    @PostMapping("/register")
    public ApiResponse<UserProfileVO> signUpPassenger(@Valid @RequestBody RegisterRequest body) {
        return ApiResponse.ok(svc.register(body));
    }
}
