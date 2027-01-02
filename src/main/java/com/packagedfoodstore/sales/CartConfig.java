package com.packagedfoodstore.sales;

import org.salespointframework.order.Cart;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.context.annotation.SessionScope;
import org.springframework.web.util.HttpSessionMutexListener;

/** Khai báo giỏ hàng của Salespoint cho từng phiên đăng nhập. */
@Configuration
public class CartConfig {

    /** Mỗi phiên đăng nhập có một giỏ hàng riêng. */
    @Bean
    @SessionScope
    public Cart cart() {
        return new Cart();
    }

    /**
     * Cho phép khóa theo phiên đăng nhập, để bấm bán hàng hai lần liên tiếp
     * không tạo hai đơn từ cùng một giỏ.
     */
    @Bean
    public HttpSessionMutexListener sessionMutexListener() {
        return new HttpSessionMutexListener();
    }
}
