package com.packagedfoodstore.controller;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.packagedfoodstore.product.ProductService;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ProductControllerTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ProductService productService;

    @Test
    void anyoneCanViewProductDetails() throws Exception {
        var id = createProduct("Cá hộp sốt cà", "25000", "Đồ hộp");

        mockMvc.perform(get("/products/{id}", id))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(id))
            .andExpect(jsonPath("$.name").value("Cá hộp sốt cà"))
            .andExpect(jsonPath("$.price").value(25000))
            .andExpect(jsonPath("$.currency").value("VND"))
            .andExpect(jsonPath("$.categories[0]").value("Đồ hộp"));
    }

    @Test
    void unknownProductReturns404() throws Exception {
        mockMvc.perform(get("/products/{id}", "unknown-id"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.detail")
                    .value("Không tìm thấy sản phẩm với ID: unknown-id"));
    }

    @Test
    void searchesByNameAndCategory() throws Exception {
        createProduct("Đậu phộng rang tỏi", "30000", "Đồ khô");
        createProduct("Đậu phộng da cá", "28000", "Ăn vặt");

        // Tìm không dấu vẫn ra kết quả có dấu
        mockMvc.perform(get("/products").param("name", "dau PHONG"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[*].name", containsInAnyOrder(
                    "Đậu phộng rang tỏi", "Đậu phộng da cá")));

        mockMvc.perform(get("/products")
                .param("name", "đậu phộng").param("category", "Đồ khô"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[*].name", contains("Đậu phộng rang tỏi")));

        mockMvc.perform(get("/products").param("category", "Ăn vặt"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[*].name", contains("Đậu phộng da cá")));
    }

    @Test
    void searchWithoutMatchReturnsEmptyList() throws Exception {
        mockMvc.perform(get("/products").param("name", "khong-co-san-pham-nay"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(0)));
    }

    private String createProduct(
            String name, String price, String... categories) {

        return productService.createProduct(
                name, new BigDecimal(price), List.of(categories))
            .getId().toString();
    }
}
