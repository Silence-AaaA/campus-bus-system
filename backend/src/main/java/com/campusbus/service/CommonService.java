package com.campusbus.service;

import com.campusbus.common.BusinessException;
import com.campusbus.entity.Admin;
import com.campusbus.entity.Passenger;
import com.campusbus.mapper.AdminMapper;
import com.campusbus.mapper.PassengerMapper;
import com.campusbus.mapper.RouteMapper;
import com.campusbus.security.LoginUser;
import com.campusbus.vo.RouteVO;
import com.campusbus.vo.RouteWithStopsVO;
import com.campusbus.vo.UserProfileVO;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;

@Service
public class CommonService {
    private final AdminMapper adminMapper;
    private final PassengerMapper passengerMapper;
    private final RouteMapper routeMapper;

    public CommonService(AdminMapper adminMapper, PassengerMapper passengerMapper, RouteMapper routeMapper) {
        this.adminMapper = adminMapper;
        this.passengerMapper = passengerMapper;
        this.routeMapper = routeMapper;
    }

    public UserProfileVO getCurrentUserProfile(LoginUser user) {
        if (LoginUser.ROLE_ADMIN.equals(user.getRole())) {
            Admin admin = adminMapper.selectByIdActive(user.getId());
            if (admin == null) {
                throw new BusinessException(401, "管理员账号不存在或已失效");
            }
            return AuthService.toAdminProfile(admin);
        }
        Passenger passenger = passengerMapper.selectByIdActive(user.getId());
        if (passenger == null) {
            throw new BusinessException(401, "乘客账号不存在或已失效");
        }
        return AuthService.toPassengerProfile(passenger);
    }

    public List<RouteVO> listRoutes(LoginUser user) {
        boolean onlyEnabled = LoginUser.ROLE_PASSENGER.equals(user.getRole());
        return routeMapper.selectCommonRoutes(onlyEnabled);
    }

    public RouteWithStopsVO getRouteWithStops(Long routeId) {
        RouteWithStopsVO vo = routeMapper.selectRouteWithStops(routeId);
        if (vo == null) {
            throw new BusinessException(404, "线路不存在");
        }
        if (vo.getStops() == null) {
            vo.setStops(Collections.emptyList());
        }
        return vo;
    }
}
