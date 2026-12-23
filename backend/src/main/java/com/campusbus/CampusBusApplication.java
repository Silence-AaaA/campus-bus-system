package com.campusbus;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@MapperScan("com.campusbus.mapper")
public class CampusBusApplication {

    public static void main(String[] args) {
        SpringApplication.run(CampusBusApplication.class, args);
    }
}
