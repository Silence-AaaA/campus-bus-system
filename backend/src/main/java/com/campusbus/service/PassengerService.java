package com.campusbus.service;

import com.campusbus.common.BusinessException;
import com.campusbus.dto.PasswordChangeRequest;
import com.campusbus.dto.ProfileUpdateRequest;
import com.campusbus.entity.Passenger;
import com.campusbus.mapper.PassengerMapper;
import com.campusbus.vo.UserProfileVO;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PassengerService {
    private final PassengerMapper passengerMapper;
    private final PasswordEncoder passwordEncoder;

    public PassengerService(PassengerMapper passengerMapper, PasswordEncoder passwordEncoder) {
        this.passengerMapper = passengerMapper;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public UserProfileVO updateProfile(Long passengerId, ProfileUpdateRequest request) {
        int rows = passengerMapper.updateProfile(passengerId, request.getName(), request.getGender(), request.getPhone());
        if (rows != 1) {
            throw new BusinessException(404, "乘客账号不存在");
        }
        Passenger updated = passengerMapper.selectByIdActive(passengerId);
        return AuthService.toPassengerProfile(updated);
    }

    @Transactional
    public void changePassword(Long passengerId, PasswordChangeRequest request) {
        if (!request.getNewPassword().equals(request.getConfirmPassword())) {
            throw new BusinessException(400, "两次输入的新密码不一致");
        }
        if (request.getOldPassword().equals(request.getNewPassword())) {
            throw new BusinessException(400, "新密码不能与原密码相同");
        }
        Passenger passenger = passengerMapper.selectByIdActive(passengerId);
        if (passenger == null) {
            throw new BusinessException(404, "乘客账号不存在");
        }
        if (!passwordEncoder.matches(request.getOldPassword(), passenger.getPasswordHash())) {
            throw new BusinessException(400, "原密码错误");
        }
        String newHash = passwordEncoder.encode(request.getNewPassword());
        int rows = passengerMapper.updatePassword(passengerId, newHash);
        if (rows != 1) {
            throw new BusinessException(409, "密码修改失败，请重试");
        }
    }
}
