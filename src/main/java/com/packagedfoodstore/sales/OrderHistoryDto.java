
package com.packagedfoodstore.sales;

import java.time.LocalDateTime;

import org.salespointframework.order.OrderStatus;

/** Một dòng trong lịch sử đơn hàng. */
public record OrderHistoryDto(
        String id,
        String code,
        String customer,
        LocalDateTime dateCreated,
        String total,
        OrderStatus orderStatus
) {
}
