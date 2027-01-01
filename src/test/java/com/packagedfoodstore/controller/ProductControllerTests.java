package com.packagedfoodstore.controller;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.salespointframework.inventory.UniqueInventory;
import org.salespointframework.inventory.UniqueInventoryItem;
import org.salespointframework.quantity.Quantity;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.packagedfoodstore.product.ProductService;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ProductControllerTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ProductService productService;

    // Kho có sẵn của Salespoint, chỉ dùng để giả lập sản phẩm còn hàng
    @Autowired
    private UniqueInventory<UniqueInventoryItem> inventory;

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

    @Test
    void adminUpdatesProduct() throws Exception {
        var id = createProduct("Mì gói cũ", "5000", "Đồ khô");

        updateProduct(id, """
                {"name": "Mì gói mới", "price": 6000, "categories": ["Mì"]}
                """)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(id))
            .andExpect(jsonPath("$.name").value("Mì gói mới"));

        mockMvc.perform(get("/products/{id}", id))
            .andExpect(jsonPath("$.name").value("Mì gói mới"))
            .andExpect(jsonPath("$.price").value(6000))
            .andExpect(jsonPath("$.categories", contains("Mì")));
    }

    @Test
    void invalidUpdateReturns400AndKeepsProduct() throws Exception {
        var id = createProduct("Gạo lứt", "40000", "Đồ khô");

        updateProduct(id, "{\"name\": \"Tên khác\", \"price\": -1}")
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.detail").value("Giá sản phẩm phải lớn hơn 0"));

        mockMvc.perform(get("/products/{id}", id))
            .andExpect(jsonPath("$.name").value("Gạo lứt"))
            .andExpect(jsonPath("$.price").value(40000));
    }

    @Test
    void updatingUnknownProductReturns404() throws Exception {
        updateProduct("unknown-id", "{\"name\": \"Bánh\", \"price\": 1000}")
            .andExpect(status().isNotFound());
    }

    @Test
    void adminDeletesProduct() throws Exception {
        var id = createProduct("Sữa hộp", "8000", "Đồ uống");

        deleteProduct(id).andExpect(status().isNoContent());

        mockMvc.perform(get("/products/{id}", id))
            .andExpect(status().isNotFound());
    }

    @Test
    void deletingUnknownProductReturns404() throws Exception {
        deleteProduct("unknown-id").andExpect(status().isNotFound());
    }

    @Test
    void productWithStockCannotBeDeleted() throws Exception {
        var id = createProduct("Bột mì", "20000", "Đồ khô");
        var item = inventory.save(new UniqueInventoryItem(
                productService.getById(id), Quantity.of(5)));

        deleteProduct(id)
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.detail").value(
                    "Không thể xóa sản phẩm vì vẫn còn dữ liệu tồn kho"));

        // Sản phẩm và danh mục vẫn còn nguyên
        mockMvc.perform(get("/products/{id}", id))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.categories", contains("Đồ khô")));

        inventory.delete(item);
        deleteProduct(id).andExpect(status().isNoContent());
    }

    private ResultActions deleteProduct(String id) throws Exception {
        return mockMvc.perform(delete("/products/{id}", id)
                .with(user("admin").roles("ADMIN")).with(csrf()));
    }

    private ResultActions updateProduct(String id, String json)
            throws Exception {

        return mockMvc.perform(put("/products/{id}", id)
                .with(user("admin").roles("ADMIN")).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private String createProduct(
            String name, String price, String... categories) {

        return productService.createProduct(
                name, new BigDecimal(price), List.of(categories))
            .getId().toString();
    }
}
