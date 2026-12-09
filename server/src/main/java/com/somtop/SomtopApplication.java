package com.somtop;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.mybatis.spring.annotation.MapperScan;

@EnableCaching
@EnableScheduling
@MapperScan("com.somtop.modules")
@SpringBootApplication
public class SomtopApplication {
    public static void main(String[] args) {
        SpringApplication.run(SomtopApplication.class, args);
    }
}
