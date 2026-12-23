package com.campusbus.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public class LoginRequest {
    @NotBlank(message = "请选择登录角色")
    @Pattern(regexp = "^(PASSENGER|ADMIN)$", message = "角色仅支持 PASSENGER 或 ADMIN")
    private String role;

    @NotBlank(message = "请输入账号")
    @Size(max = 64, message = "账号长度不能超过 64 位")
    @Pattern(
            regexp = "^(?:[A-Za-z0-9_]{4,20}|(?!.*\\.\\.)[A-Za-z0-9][A-Za-z0-9._-]{1,40}[A-Za-z0-9]@[Qq][Qq]\\.[Cc][Oo][Mm])$",
            message = "请输入 4-20 位学号/工号或有效 QQ 邮箱"
    )
    private String account;

    @NotBlank(message = "请输入密码")
    @Size(min = 6, max = 64, message = "密码长度须为 6-64 位")
    private String password;

    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }
    public String getAccount() { return account; }
    public void setAccount(String account) { this.account = account; }
    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }
}
