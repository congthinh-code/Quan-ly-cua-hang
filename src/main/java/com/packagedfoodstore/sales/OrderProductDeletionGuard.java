package com.packagedfoodstore.sales;

import java.util.Optional;
import java.util.stream.Stream;

import org.salespointframework.catalog.Product;
import org.salespointframework.order.Order;
import org.salespointframework.order.OrderManagement;
import org.salespointframework.order.OrderStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.packagedfoodstore.product.ProductDeletionGuard;

// Không cho xóa sản phẩm nằm trong đơn chưa hoàn tất, vì khi đó đơn không thể
// xuất kho. Đơn đã hoàn tất tự lưu tên và giá nên không bị ảnh hưởng.
@Component
public class OrderProductDeletionGuard implements ProductDeletionGuard {

    private final OrderManagement<Order> orderManagement;

    public OrderProductDeletionGuard(OrderManagement<Order> orderManagement) {
        this.orderManagement = orderManagement;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<String> reasonNotToDelete(Product product) {

        boolean used = Stream.of(OrderStatus.OPEN, OrderStatus.PAID)
            .flatMap(status -> orderManagement.findBy(status).stream())
            .anyMatch(order -> order.getOrderLines(product)
                .stream().findAny().isPresent());

        return used
            ? Optional.of(
                "Không thể xóa sản phẩm vì vẫn còn đơn hàng chưa hoàn tất")
            : Optional.empty();
    }
}
