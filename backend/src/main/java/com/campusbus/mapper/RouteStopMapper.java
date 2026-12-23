package com.campusbus.mapper;

import com.campusbus.entity.RouteStop;
import com.campusbus.vo.RouteStopVO;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface RouteStopMapper {
    List<RouteStopVO> selectActiveByRouteId(@Param("routeId") Long routeId);

    RouteStop selectByIdAndRouteActive(@Param("id") Long id, @Param("routeId") Long routeId);

    int countDuplicateStopOrder(@Param("routeId") Long routeId,
                                @Param("stopOrder") Integer stopOrder,
                                @Param("excludeId") Long excludeId);

    int insert(RouteStop stop);

    int update(RouteStop stop);

    int softDelete(@Param("id") Long id, @Param("routeId") Long routeId);

    int softDeleteByRouteId(@Param("routeId") Long routeId);
}
