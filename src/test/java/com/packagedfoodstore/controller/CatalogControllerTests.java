package com.packagedfoodstore.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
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
class CatalogControllerTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ProductService productService;

    @Test
    void anyoneCanSearchProducts() throws Exception {
        createProduct("Cà phê hòa tan", "55000", "Đồ uống");
        createProduct("Cá ngừ hộp", "32000", "Cá hộp");

        mockMvc.perform(get("/catalog").param("name", "ca phe"))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("Cà phê hòa tan")))
            .andExpect(content().string(containsString("55.000 ₫")))
            .andExpect(content().string(not(containsString("Cá ngừ hộp"))));

        mockMvc.perform(get("/catalog").param("category", "Cá hộp"))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("Cá ngừ hộp")))
            .andExpect(content().string(not(containsString("Cà phê hòa tan"))));
    }

    @Test
    void emptySearchShowsMessage() throws Exception {
        mockMvc.perform(get("/catalog").param("name", "khong-co-san-pham-nay"))
            .andExpect(status().isOk())
            .andExpect(content().string(
                    containsString("Không tìm thấy sản phẩm phù hợp.")));
    }

    @Test
    void anyoneCanViewDetails() throws Exception {
        var id = createProduct("Trà <b>sen</b>", "45000", "Trà");

        mockMvc.perform(get("/catalog/{id}", id))
            .andExpect(status().isOk())
            // Tên sản phẩm được hiển thị dạng chữ, không chạy như HTML
            .andExpect(content().string(
                    containsString("Trà &lt;b&gt;sen&lt;/b&gt;")))
            .andExpect(content().string(containsString("45.000 ₫")));
    }

    @Test
    void unknownProductReturns404() throws Exception {
        mockMvc.perform(get("/catalog/{id}", "unknown-id"))
            .andExpect(status().isNotFound());
    }

    @Test
    void stylesheetIsPublic() throws Exception {
        mockMvc.perform(get("/resources/css/app.css"))
            .andExpect(status().isOk());
    }

    private String createProduct(
            String name, String price, String... categories) {

        return productService.createProduct(
                name, new BigDecimal(price), List.of(categories))
            .getId().toString();
    }
}
