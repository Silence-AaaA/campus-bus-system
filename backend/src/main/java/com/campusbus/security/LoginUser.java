package com.campusbus.security;

public class LoginUser {
    public static final String ROLE_PASSENGER = "PASSENGER";
    public static final String ROLE_ADMIN = "ADMIN";

    private Long id;
    private String role;
    private String account;
    private String name;

    public LoginUser() {
    }

    public LoginUser(Long id, String role, String account, String name) {
        this.id = id;
        this.role = role;
        this.account = account;
        this.name = name;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }

    public String getAccount() {
        return account;
    }

    public void setAccount(String account) {
        this.account = account;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }
}
