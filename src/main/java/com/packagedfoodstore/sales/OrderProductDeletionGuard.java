package com.packagedfoodstore.sales;

import java.util.Optional;

import org.salespointframework.catalog.Product;
import org.salespointframework.order.Order;
import org.salespointframework.order.OrderManagement;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.packagedfoodstore.product.ProductDeletionGuard;

/**
 * Không cho xóa hẳn sản phẩm đã từng có trong đơn hàng, để lịch sử giao dịch
 * luôn đối chiếu được với sản phẩm. Trường hợp này dùng "ngừng kinh doanh".
 */
@Component
public class OrderProductDeletionGuard implements ProductDeletionGuard {

    private final OrderManagement<Order> orderManagement;

    public OrderProductDeletionGuard(OrderManagement<Order> orderManagement) {
        this.orderManagement = orderManagement;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<String> reasonNotToDelete(Product product) {

        boolean used = orderManagement.findAll(Pageable.unpaged())
            .stream()
            .anyMatch(order -> order.getOrderLines(product)
                .stream().findAny().isPresent());

        return used
            ? Optional.of(
                "Không thể xóa sản phẩm đã có trong đơn hàng. "
                    + "Hãy chuyển sang ngừng kinh doanh")
            : Optional.empty();
    }
}
