package com.campusbus.vo;

public class LoginResponseVO {
    private String token;
    private UserProfileVO user;

    public LoginResponseVO() {
    }

    public LoginResponseVO(String token, UserProfileVO user) {
        this.token = token;
        this.user = user;
    }

    public String getToken() { return token; }
    public void setToken(String token) { this.token = token; }
    public UserProfileVO getUser() { return user; }
    public void setUser(UserProfileVO user) { this.user = user; }
}
