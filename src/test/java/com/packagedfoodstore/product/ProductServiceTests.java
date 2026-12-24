package com.packagedfoodstore.product;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;

import org.javamoney.moneta.Money;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import com.packagedfoodstore.common.InvalidInputException;
import com.packagedfoodstore.common.ResourceNotFoundException;

@SpringBootTest
@ActiveProfiles("test")
class ProductServiceTests {

    private static final BigDecimal PRICE = new BigDecimal("15000");

    @Autowired
    private ProductService productService;

    @Test
    void createsProductWithCleanedData() {
        var created = productService.createProduct(
                "  Bánh quy bơ  ", PRICE,
                Arrays.asList("Bánh kẹo", " Bánh kẹo ", "", null));

        var found = productService.findById(created.getId().toString());

        assertThat(found).isPresent();
        assertThat(found.get().getName()).isEqualTo("Bánh quy bơ");
        assertThat(found.get().getPrice()).isEqualTo(Money.of(15000, "VND"));
        assertThat(found.get().getCategories()).containsExactly("Bánh kẹo");
    }

    @Test
    void rejectsInvalidName() {
        assertInvalid(null, PRICE);
        assertInvalid("   ", PRICE);
        assertInvalid("a".repeat(ProductService.MAX_NAME_LENGTH + 1), PRICE);
    }

    @Test
    void rejectsInvalidPrice() {
        assertInvalid("Bánh", null);
        assertInvalid("Bánh", BigDecimal.ZERO);
        assertInvalid("Bánh", new BigDecimal("-1"));
        assertInvalid("Bánh", new BigDecimal("1500.5"));
        assertInvalid("Bánh", ProductService.MAX_PRICE.add(BigDecimal.ONE));
    }

    @Test
    void rejectsTooLongCategory() {
        var category = "a".repeat(ProductService.MAX_CATEGORY_LENGTH + 1);

        assertThatExceptionOfType(InvalidInputException.class)
            .isThrownBy(() -> productService.createProduct(
                    "Bánh", PRICE, List.of(category)));
    }

    @Test
    void updatesProduct() {
        var id = productService.createProduct(
                "Tên cũ", PRICE, List.of("Cũ")).getId().toString();

        productService.updateProduct(
                id, "Tên mới", new BigDecimal("20000"), List.of("Mới"));

        var updated = productService.findById(id).orElseThrow();

        assertThat(updated.getName()).isEqualTo("Tên mới");
        assertThat(updated.getPrice()).isEqualTo(Money.of(20000, "VND"));
        assertThat(updated.getCategories()).containsExactly("Mới");
    }

    @Test
    void updatingUnknownProductFails() {
        assertThatExceptionOfType(ResourceNotFoundException.class)
            .isThrownBy(() -> productService.updateProduct(
                    "unknown-id", "Bánh", PRICE, List.of()));
    }

    private void assertInvalid(String name, BigDecimal price) {
        assertThatExceptionOfType(InvalidInputException.class)
            .isThrownBy(() -> productService.createProduct(
                    name, price, List.of()));
    }
}