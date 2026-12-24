package com.packagedfoodstore.controller;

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

    private String createProduct(
            String name, String price, String... categories) {

        return productService.createProduct(
                name, new BigDecimal(price), List.of(categories))
            .getId().toString();
    }
}