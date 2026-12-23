package com.campusbus.service;

import com.campusbus.common.BusinessException;
import com.campusbus.common.PageResult;
import com.campusbus.dto.RouteSaveRequest;
import com.campusbus.dto.RouteStopSaveRequest;
import com.campusbus.entity.Route;
import com.campusbus.entity.RouteStop;
import com.campusbus.mapper.RouteMapper;
import com.campusbus.mapper.RouteStopMapper;
import com.campusbus.mapper.ScheduleMapper;
import com.campusbus.vo.RouteStopVO;
import com.campusbus.vo.RouteVO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class RouteService {
    private final RouteMapper routeMapper;
    private final RouteStopMapper routeStopMapper;
    private final ScheduleMapper scheduleMapper;

    public RouteService(RouteMapper routeMapper,
                        RouteStopMapper routeStopMapper,
                        ScheduleMapper scheduleMapper) {
        this.routeMapper = routeMapper;
        this.routeStopMapper = routeStopMapper;
        this.scheduleMapper = scheduleMapper;
    }

    public PageResult<RouteVO> pageAdminRoutes(String keyword, Integer status, Integer pageNum, Integer pageSize) {
        int pn = PageResult.normalizePageNum(pageNum);
        int ps = PageResult.normalizePageSize(pageSize);
        int offset = PageResult.calculateOffset(pn, ps);
        long total = routeMapper.countAdminPage(keyword, status);
        List<RouteVO> list = total > 0 ? routeMapper.selectAdminPage(keyword, status, offset, ps) : List.of();
        return new PageResult<>(list, total, pn, ps);
    }

    @Transactional
    public Route createRoute(RouteSaveRequest request) {
        validateRouteBasic(request);
        Route route = new Route();
        route.setRouteCode(request.getRouteCode());
        route.setRouteName(request.getRouteName());
        route.setOriginCampus(request.getOriginCampus());
        route.setDestCampus(request.getDestCampus());
        route.setDurationMin(request.getDurationMin());
        route.setBasePrice(request.getBasePrice());
        route.setStatus(0);
        routeMapper.insert(route);
        return route;
    }

    @Transactional
    public Route updateRoute(Long id, RouteSaveRequest request) {
        validateRouteBasic(request);
        Route existing = routeMapper.selectForUpdate(id);
        if (existing == null) {
            throw new BusinessException(404, "线路不存在");
        }
        List<RouteStopVO> stops = routeStopMapper.selectActiveByRouteId(id);
        for (RouteStopVO stop : stops) {
            if (stop.getArriveOffsetMin() > request.getDurationMin()) {
                throw new BusinessException(400,
                        "预计车程不能小于现有站点「" + stop.getStopName() + "」的到达分钟数（+" + stop.getArriveOffsetMin() + " 分钟）");
            }
        }
        existing.setRouteCode(request.getRouteCode());
        existing.setRouteName(request.getRouteName());
        existing.setOriginCampus(request.getOriginCampus());
        existing.setDestCampus(request.getDestCampus());
        existing.setDurationMin(request.getDurationMin());
        existing.setBasePrice(request.getBasePrice());
        routeMapper.update(existing);
        return existing;
    }

    @Transactional
    public void updateRouteStatus(Long id, Integer status) {
        Route route = routeMapper.selectForUpdate(id);
        if (route == null) {
            throw new BusinessException(404, "线路不存在");
        }
        if (status == 1) {
            List<RouteStopVO> stops = routeStopMapper.selectActiveByRouteId(id);
            validateRouteStopsForEnabled(stops, route.getDurationMin());
        }
        routeMapper.updateStatus(id, status);
    }

    @Transactional
    public void softDeleteRoute(Long id) {
        Route route = routeMapper.selectForUpdate(id);
        if (route == null) {
            throw new BusinessException(404, "线路不存在");
        }
        int scheduleCount = scheduleMapper.countActiveByRouteId(id);
        if (scheduleCount > 0) {
            throw new BusinessException(409, "该线路存在未删除的班次记录，禁止删除");
        }
        routeStopMapper.softDeleteByRouteId(id);
        int rows = routeMapper.softDelete(id);
        if (rows != 1) {
            throw new BusinessException(409, "线路删除失败，请刷新重试");
        }
    }

    @Transactional
    public RouteStop addStop(Long routeId, RouteStopSaveRequest request) {
        Route route = routeMapper.selectForUpdate(routeId);
        if (route == null) {
            throw new BusinessException(404, "线路不存在");
        }
        validateStopBasic(request, route.getDurationMin());
        if (routeStopMapper.countDuplicateStopOrder(routeId, request.getStopOrder(), null) > 0) {
            throw new BusinessException(409, "站点顺序号 " + request.getStopOrder() + " 在该线路中已存在");
        }

        RouteStop stop = new RouteStop();
        stop.setRouteId(routeId);
        stop.setStopOrder(request.getStopOrder());
        stop.setStopName(request.getStopName());
        stop.setStopType(request.getStopType());
        stop.setLongitude(request.getLongitude());
        stop.setLatitude(request.getLatitude());
        stop.setArriveOffsetMin(request.getArriveOffsetMin());
        stop.setBoardingTip(request.getBoardingTip());
        routeStopMapper.insert(stop);

        if (Integer.valueOf(1).equals(route.getStatus())) {
            List<RouteStopVO> stops = routeStopMapper.selectActiveByRouteId(routeId);
            validateRouteStopsForEnabled(stops, route.getDurationMin());
        }
        return stop;
    }

    @Transactional
    public RouteStop updateStop(Long routeId, Long stopId, RouteStopSaveRequest request) {
        Route route = routeMapper.selectForUpdate(routeId);
        if (route == null) {
            throw new BusinessException(404, "线路不存在");
        }
        RouteStop existing = routeStopMapper.selectByIdAndRouteActive(stopId, routeId);
        if (existing == null) {
            throw new BusinessException(404, "站点不存在");
        }
        validateStopBasic(request, route.getDurationMin());
        if (routeStopMapper.countDuplicateStopOrder(routeId, request.getStopOrder(), stopId) > 0) {
            throw new BusinessException(409, "站点顺序号 " + request.getStopOrder() + " 在该线路中已存在");
        }

        existing.setStopOrder(request.getStopOrder());
        existing.setStopName(request.getStopName());
        existing.setStopType(request.getStopType());
        existing.setLongitude(request.getLongitude());
        existing.setLatitude(request.getLatitude());
        existing.setArriveOffsetMin(request.getArriveOffsetMin());
        existing.setBoardingTip(request.getBoardingTip());
        routeStopMapper.update(existing);

        if (Integer.valueOf(1).equals(route.getStatus())) {
            List<RouteStopVO> stops = routeStopMapper.selectActiveByRouteId(routeId);
            validateRouteStopsForEnabled(stops, route.getDurationMin());
        }
        return existing;
    }

    @Transactional
    public void softDeleteStop(Long routeId, Long stopId) {
        Route route = routeMapper.selectForUpdate(routeId);
        if (route == null) {
            throw new BusinessException(404, "线路不存在");
        }
        RouteStop existing = routeStopMapper.selectByIdAndRouteActive(stopId, routeId);
        if (existing == null) {
            throw new BusinessException(404, "站点不存在");
        }
        int rows = routeStopMapper.softDelete(stopId, routeId);
        if (rows != 1) {
            throw new BusinessException(409, "站点删除失败，请重试");
        }
        if (Integer.valueOf(1).equals(route.getStatus())) {
            List<RouteStopVO> remaining = routeStopMapper.selectActiveByRouteId(routeId);
            validateRouteStopsForEnabled(remaining, route.getDurationMin());
        }
    }

    private void validateRouteBasic(RouteSaveRequest request) {
        if (request.getOriginCampus().equals(request.getDestCampus())) {
            throw new BusinessException(400, "起点校区与终点校区不能相同");
        }
    }

    private void validateStopBasic(RouteStopSaveRequest request, int durationMin) {
        if (request.getArriveOffsetMin() > durationMin) {
            throw new BusinessException(400, "预计到达分钟数不能超过线路预计车程（" + durationMin + " 分钟）");
        }
        if ("START".equals(request.getStopType()) && request.getArriveOffsetMin() != 0) {
            throw new BusinessException(400, "起点站（START）的预计到达分钟数必须为 0");
        }
    }

    /**
     * 校验启用线路的站点拓扑不变量：
     * 1. 至少 2 个有效站点
     * 2. 最前站点必须为 START 且 arrive_offset_min = 0，且全线恰好 1 个 START
     * 3. 最后站点必须为 END，且全线恰好 1 个 END
     * 4. 中间站点必须为 WAYPOINT
     * 5. arrive_offset_min 随 stop_order 单调不减且 <= duration_min
     */
    private void validateRouteStopsForEnabled(List<RouteStopVO> stops, int durationMin) {
        if (stops == null || stops.size() < 2) {
            throw new BusinessException(400, "启用线路至少需要 2 个有效站点（须包含起点和终点）");
        }
        int startCount = 0;
        int endCount = 0;
        int prevOffset = -1;
        for (int i = 0; i < stops.size(); i++) {
            RouteStopVO stop = stops.get(i);
            if ("START".equals(stop.getStopType())) {
                startCount++;
            } else if ("END".equals(stop.getStopType())) {
                endCount++;
            }
            if (stop.getArriveOffsetMin() > durationMin) {
                throw new BusinessException(400,
                        "站点「" + stop.getStopName() + "」的到达分钟数超过线路预计车程（" + durationMin + " 分钟）");
            }
            if (stop.getArriveOffsetMin() < prevOffset) {
                throw new BusinessException(400, "各站点的预计到达分钟数必须随顺序号单调不减");
            }
            prevOffset = stop.getArriveOffsetMin();
        }
        if (startCount != 1 || !"START".equals(stops.get(0).getStopType())) {
            throw new BusinessException(400, "启用线路必须恰好有 1 个起点站（START），且顺序号排在最前");
        }
        if (stops.get(0).getArriveOffsetMin() != 0) {
            throw new BusinessException(400, "起点站（START）的预计到达分钟数必须为 0");
        }
        if (endCount != 1 || !"END".equals(stops.get(stops.size() - 1).getStopType())) {
            throw new BusinessException(400, "启用线路必须恰好有 1 个终点站（END），且顺序号排在最后");
        }
    }
}
