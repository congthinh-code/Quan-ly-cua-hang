package com.packagedfoodstore;

import org.salespointframework.EnableSalespoint;
import org.springframework.boot.SpringApplication;

@EnableSalespoint
public class PackagedFoodStoreApplication {

    public static void main(String[] args) {
        SpringApplication.run(
            PackagedFoodStoreApplication.class, args
        );
    }
}
