package com.campusbus.mapper;

import com.campusbus.entity.Passenger;
import org.apache.ibatis.annotations.Param;

public interface PassengerMapper {
    Passenger selectByStudentNoActive(@Param("studentNo") String studentNo);

    Passenger selectByEmailActive(@Param("email") String email);

    Passenger selectByIdActive(@Param("id") Long id);

    int countByStudentNo(@Param("studentNo") String studentNo);

    int countByPhone(@Param("phone") String phone);

    int countByEmail(@Param("email") String email);

    int insert(Passenger passenger);

    int updateProfile(@Param("id") Long id,
                      @Param("name") String name,
                      @Param("gender") Integer gender,
                      @Param("phone") String phone);

    int updatePassword(@Param("id") Long id,
                       @Param("passwordHash") String passwordHash);
}
