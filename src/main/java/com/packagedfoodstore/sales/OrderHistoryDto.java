
package com.packagedfoodstore.sales;

import java.time.LocalDateTime;

import org.salespointframework.order.OrderStatus;

public record OrderHistoryDto(
        String id,
        String customer,
        LocalDateTime dateCreated,
        String total,
        OrderStatus orderStatus
) {
}
