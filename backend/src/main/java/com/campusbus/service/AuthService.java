package com.campusbus.service;

import com.campusbus.common.BusinessException;
import com.campusbus.dto.LoginRequest;
import com.campusbus.dto.RegisterRequest;
import com.campusbus.entity.Admin;
import com.campusbus.entity.Passenger;
import com.campusbus.mapper.AdminMapper;
import com.campusbus.mapper.PassengerMapper;
import com.campusbus.security.JwtUtil;
import com.campusbus.security.LoginUser;
import com.campusbus.vo.LoginResponseVO;
import com.campusbus.vo.UserProfileVO;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {
    private final AdminMapper adminMapper;
    private final PassengerMapper passengerMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final EmailCodeService emailCodeService;

    public AuthService(AdminMapper adminMapper,
                       PassengerMapper passengerMapper,
                       PasswordEncoder passwordEncoder,
                       JwtUtil jwtUtil,
                       EmailCodeService emailCodeService) {
        this.adminMapper = adminMapper;
        this.passengerMapper = passengerMapper;
        this.passwordEncoder = passwordEncoder;
        this.jwtUtil = jwtUtil;
        this.emailCodeService = emailCodeService;
    }

    public LoginResponseVO login(LoginRequest request) {
        if (LoginUser.ROLE_ADMIN.equals(request.getRole())) {
            if (request.getAccount().contains("@")) {
                throw new BusinessException(401, "管理员账号或密码错误");
            }
            Admin admin = adminMapper.selectByUsernameActive(request.getAccount());
            if (admin == null || !passwordEncoder.matches(request.getPassword(), admin.getPasswordHash())) {
                throw new BusinessException(401, "管理员账号或密码错误");
            }
            LoginUser loginUser = new LoginUser(admin.getId(), LoginUser.ROLE_ADMIN, admin.getUsername(), admin.getRealName());
            UserProfileVO profile = toAdminProfile(admin);
            return new LoginResponseVO(jwtUtil.generateToken(loginUser), profile);
        }

        Passenger passenger = request.getAccount().contains("@")
                ? passengerMapper.selectByEmailActive(EmailCodeService.normalizeEmail(request.getAccount()))
                : passengerMapper.selectByStudentNoActive(request.getAccount());
        if (passenger == null || !passwordEncoder.matches(request.getPassword(), passenger.getPasswordHash())) {
            throw new BusinessException(401, "学号/工号、QQ 邮箱或密码错误");
        }
        LoginUser loginUser = new LoginUser(passenger.getId(), LoginUser.ROLE_PASSENGER, passenger.getStudentNo(), passenger.getName());
        UserProfileVO profile = toPassengerProfile(passenger);
        return new LoginResponseVO(jwtUtil.generateToken(loginUser), profile);
    }

    @Transactional
    public UserProfileVO register(RegisterRequest request) {
        if (!request.getPassword().equals(request.getConfirmPassword())) {
            throw new BusinessException(400, "两次输入的密码不一致");
        }
        String normalizedEmail = EmailCodeService.normalizeEmail(request.getEmail());
        emailCodeService.verifyCode(normalizedEmail, request.getEmailCode());

        if (passengerMapper.countByStudentNo(request.getStudentNo()) > 0) {
            throw new BusinessException(409, "该学号/工号已注册");
        }
        if (passengerMapper.countByPhone(request.getPhone()) > 0) {
            throw new BusinessException(409, "该手机号已被占用");
        }
        if (passengerMapper.countByEmail(normalizedEmail) > 0) {
            throw new BusinessException(409, "该 QQ 邮箱已被注册");
        }

        Passenger passenger = new Passenger();
        passenger.setStudentNo(request.getStudentNo());
        passenger.setPasswordHash(passwordEncoder.encode(request.getPassword()));
        passenger.setName(request.getName());
        passenger.setGender(request.getGender());
        passenger.setPhone(request.getPhone());
        passenger.setEmail(normalizedEmail);
        passenger.setIdentityType(request.getIdentityType());
        passengerMapper.insert(passenger);
        emailCodeService.consumeCode(normalizedEmail);
        return toPassengerProfile(passenger);
    }

    public static UserProfileVO toAdminProfile(Admin admin) {
        UserProfileVO vo = new UserProfileVO();
        vo.setId(admin.getId());
        vo.setRole(LoginUser.ROLE_ADMIN);
        vo.setAccount(admin.getUsername());
        vo.setName(admin.getRealName());
        vo.setPhone(admin.getPhone());
        return vo;
    }

    public static UserProfileVO toPassengerProfile(Passenger passenger) {
        UserProfileVO vo = new UserProfileVO();
        vo.setId(passenger.getId());
        vo.setRole(LoginUser.ROLE_PASSENGER);
        vo.setAccount(passenger.getStudentNo());
        vo.setName(passenger.getName());
        vo.setGender(passenger.getGender());
        vo.setPhone(passenger.getPhone());
        vo.setEmail(passenger.getEmail());
        vo.setIdentityType(passenger.getIdentityType());
        return vo;
    }
}
