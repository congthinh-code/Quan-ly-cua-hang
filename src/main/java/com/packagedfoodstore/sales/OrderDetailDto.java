package com.packagedfoodstore.sales;

import java.time.LocalDateTime;
import java.util.List;

import org.salespointframework.order.OrderStatus;

public record OrderDetailDto(

    String id,

    LocalDateTime dateCreated,

    String total,

    OrderStatus orderStatus,

    String paymentMethod,

    List<OrderLineDto> items

) {
}