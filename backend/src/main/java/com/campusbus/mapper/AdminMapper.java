package com.campusbus.mapper;

import com.campusbus.entity.Admin;
import org.apache.ibatis.annotations.Param;

public interface AdminMapper {
    Admin selectByUsernameActive(@Param("username") String username);

    Admin selectByIdActive(@Param("id") Long id);
}
