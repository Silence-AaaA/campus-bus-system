package com.campusbus.security;

import com.campusbus.common.BusinessException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class AuthInterceptor implements HandlerInterceptor {
    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtUtil jwtUtil;

    public AuthInterceptor(JwtUtil jwtUtil) {
        this.jwtUtil = jwtUtil;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String authHeader = request.getHeader("Authorization");
        if (authHeader == null || !authHeader.startsWith(BEARER_PREFIX)) {
            throw new BusinessException(401, "未登录或登录已过期，请重新登录");
        }
        String token = authHeader.substring(BEARER_PREFIX.length()).trim();
        if (token.isEmpty()) {
            throw new BusinessException(401, "未登录或登录已过期，请重新登录");
        }
        LoginUser loginUser = jwtUtil.parseToken(token);
        String uri = request.getRequestURI();
        if ((uri.equals("/api/admin") || uri.startsWith("/api/admin/")) && !LoginUser.ROLE_ADMIN.equals(loginUser.getRole())) {
            throw new BusinessException(403, "无权限访问管理端接口");
        }
        if ((uri.equals("/api/passenger") || uri.startsWith("/api/passenger/")) && !LoginUser.ROLE_PASSENGER.equals(loginUser.getRole())) {
            throw new BusinessException(403, "无权限访问乘客端接口");
        }
        AuthContext.set(loginUser);
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        AuthContext.clear();
    }
}
