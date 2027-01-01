package com.packagedfoodstore.product;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.ActiveProfiles;

import com.packagedfoodstore.common.ConflictException;

// Kiểm tra cơ chế để module khác từ chối việc xóa sản phẩm
@SpringBootTest
@ActiveProfiles("test")
class ProductDeletionGuardTests {

    private static final String REASON = "Sản phẩm đang được dùng";

    @TestConfiguration
    static class GuardConfig {

        @Bean
        ProductDeletionGuard testGuard() {
            return product -> product.getName().startsWith("Đang dùng")
                ? Optional.of(REASON)
                : Optional.empty();
        }
    }

    @Autowired
    private ProductService productService;

    @Test
    void guardStopsDeletion() {
        var id = create("Đang dùng: bánh gạo");

        assertThatExceptionOfType(ConflictException.class)
            .isThrownBy(() -> productService.deleteProduct(id))
            .withMessage(REASON);
        assertThat(productService.findById(id)).isPresent();
    }

    @Test
    void productIsDeletedWhenNoGuardObjects() {
        var id = create("Không dùng: bánh gạo");

        productService.deleteProduct(id);

        assertThat(productService.findById(id)).isEmpty();
    }

    private String create(String name) {
        return productService.createProduct(
                name, new BigDecimal("10000"), List.of())
            .getId().toString();
    }
}
