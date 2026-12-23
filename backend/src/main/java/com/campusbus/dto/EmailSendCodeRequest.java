package com.campusbus.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 发送 QQ 邮箱注册验证码请求
 */
public class EmailSendCodeRequest {
    public static final String QQ_EMAIL_REGEX =
            "^(?!.*\\.\\.)[A-Za-z0-9][A-Za-z0-9._-]{1,40}[A-Za-z0-9]@[Qq][Qq]\\.[Cc][Oo][Mm]$";

    @NotBlank(message = "请输入 QQ 邮箱")
    @Size(max = 64, message = "邮箱长度不能超过 64 位")
    @Pattern(regexp = QQ_EMAIL_REGEX, message = "请输入有效的 QQ 邮箱（仅支持 @qq.com）")
    private String email;

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }
}
