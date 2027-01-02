package com.packagedfoodstore;

import org.salespointframework.EnableSalespoint;
import org.springframework.boot.SpringApplication;

/**
 * Lớp khởi động ứng dụng.
 *
 * <p>{@code @EnableSalespoint} bật Spring Boot cùng các module của Salespoint.
 */
@EnableSalespoint
public class PackagedFoodStoreApplication {

    /**
     * Khởi động ứng dụng.
     *
     * @param args tham số dòng lệnh, ví dụ {@code --spring.profiles.active=demo}
     */
    public static void main(String[] args) {
        SpringApplication.run(
            PackagedFoodStoreApplication.class, args
        );
    }
}
