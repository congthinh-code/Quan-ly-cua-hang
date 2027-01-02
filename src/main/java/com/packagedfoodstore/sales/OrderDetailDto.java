package com.packagedfoodstore.sales;

import java.time.LocalDateTime;
import java.util.List;

import org.salespointframework.order.OrderStatus;

/** Toàn bộ thông tin một đơn hàng cho trang chi tiết. */
public record OrderDetailDto(

    String id,

    // Tên đăng nhập của người đặt hàng
    String customer,

    LocalDateTime dateCreated,

    String total,

    OrderStatus orderStatus,

    String paymentMethod,

    List<OrderLineDto> items

) {
}