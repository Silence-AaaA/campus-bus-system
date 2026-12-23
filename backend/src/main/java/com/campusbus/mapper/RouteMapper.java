package com.campusbus.mapper;

import com.campusbus.entity.Route;
import com.campusbus.vo.RouteVO;
import com.campusbus.vo.RouteWithStopsVO;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface RouteMapper {
    Route selectByIdActive(@Param("id") Long id);

    Route selectForUpdate(@Param("id") Long id);

    Route selectForShare(@Param("id") Long id);

    RouteWithStopsVO selectRouteWithStops(@Param("routeId") Long routeId);

    List<RouteWithStopsVO> selectEnabledRoutesWithStops();

    List<RouteVO> selectCommonRoutes(@Param("onlyEnabled") boolean onlyEnabled);

    List<RouteVO> selectAdminPage(@Param("keyword") String keyword,
                                  @Param("status") Integer status,
                                  @Param("offset") long offset,
                                  @Param("pageSize") int pageSize);

    long countAdminPage(@Param("keyword") String keyword,
                        @Param("status") Integer status);

    int insert(Route route);

    int update(Route route);

    int updateStatus(@Param("id") Long id, @Param("status") Integer status);

    int softDelete(@Param("id") Long id);
}
