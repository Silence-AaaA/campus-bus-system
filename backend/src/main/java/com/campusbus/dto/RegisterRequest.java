package com.campusbus.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public class RegisterRequest {
    @NotBlank(message = "请输入学号/工号")
    @Pattern(regexp = "^[A-Za-z0-9_]{4,20}$", message = "学号/工号须为 4-20 位字母、数字或下划线")
    private String studentNo;

    @NotBlank(message = "请输入密码")
    @Size(min = 6, max = 64, message = "密码长度须为 6-64 位")
    private String password;

    @NotBlank(message = "请确认密码")
    @Size(min = 6, max = 64, message = "确认密码长度须为 6-64 位")
    private String confirmPassword;

    @NotBlank(message = "请输入真实姓名")
    @Size(max = 32, message = "姓名最长 32 个字符")
    private String name;

    @NotNull(message = "请选择性别")
    @Min(value = 0, message = "性别值无效")
    @Max(value = 2, message = "性别值无效")
    private Integer gender;

    @NotBlank(message = "请输入手机号")
    @Pattern(regexp = "^1[3-9]\\d{9}$", message = "手机号格式不正确")
    private String phone;

    @NotBlank(message = "请输入 QQ 邮箱")
    @Size(max = 64, message = "邮箱长度不能超过 64 位")
    @Pattern(regexp = EmailSendCodeRequest.QQ_EMAIL_REGEX, message = "请输入有效的 QQ 邮箱（仅支持 @qq.com）")
    private String email;

    @NotBlank(message = "请输入邮箱验证码")
    @Pattern(regexp = "^\\d{6}$", message = "邮箱验证码须为 6 位数字")
    private String emailCode;

    @NotBlank(message = "请选择身份类型")
    @Pattern(regexp = "^(STUDENT|STAFF)$", message = "身份类型仅支持 STUDENT 或 STAFF")
    private String identityType;

    public String getStudentNo() { return studentNo; }
    public void setStudentNo(String studentNo) { this.studentNo = studentNo; }
    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }
    public String getConfirmPassword() { return confirmPassword; }
    public void setConfirmPassword(String confirmPassword) { this.confirmPassword = confirmPassword; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public Integer getGender() { return gender; }
    public void setGender(Integer gender) { this.gender = gender; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getEmailCode() { return emailCode; }
    public void setEmailCode(String emailCode) { this.emailCode = emailCode; }
    public String getIdentityType() { return identityType; }
    public void setIdentityType(String identityType) { this.identityType = identityType; }
}
