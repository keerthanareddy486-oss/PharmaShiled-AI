package com.pharmashield.pharmashield;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;

@SpringBootApplication(exclude = {DataSourceAutoConfiguration.class})
public class PharmashieldApplication {

    public static void main(String[] args) {
        SpringApplication.run(PharmashieldApplication.class, args);
    }
}
