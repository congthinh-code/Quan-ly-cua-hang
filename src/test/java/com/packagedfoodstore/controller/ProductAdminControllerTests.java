package com.packagedfoodstore.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;

import org.javamoney.moneta.Money;
import org.junit.jupiter.api.Test;
import org.salespointframework.catalog.Product;
import org.salespointframework.inventory.UniqueInventory;
import org.salespointframework.inventory.UniqueInventoryItem;
import org.salespointframework.quantity.Quantity;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.packagedfoodstore.product.ProductService;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ProductAdminControllerTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ProductService productService;

    @Autowired
    private UniqueInventory<UniqueInventoryItem> inventory;

    @Test
    void onlyAdminCanOpenAdminPages() throws Exception {
        mockMvc.perform(get("/admin/products/new"))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/login"));

        mockMvc.perform(get("/admin/products/new").with(customer()))
            .andExpect(status().isForbidden());

        mockMvc.perform(post("/admin/products").with(customer()).with(csrf())
                .param("name", "Không được lưu").param("price", "1000"))
            .andExpect(status().isForbidden());

        mockMvc.perform(get("/admin/products/new").with(admin()))
            .andExpect(status().isOk());
    }

    @Test
    void onlyAdminSeesManagementButtons() throws Exception {
        var id = createProduct("Mứt dừa").getId().toString();

        mockMvc.perform(get("/catalog").with(admin()))
            .andExpect(content().string(containsString("/admin/products/new")));
        mockMvc.perform(get("/catalog/{id}", id).with(admin()))
            .andExpect(content().string(containsString("/admin/products/" + id)));

        mockMvc.perform(get("/catalog").with(customer()))
            .andExpect(content().string(not(containsString("/admin/"))));
        mockMvc.perform(get("/catalog/{id}", id))
            .andExpect(content().string(not(containsString("/admin/"))));
    }

    @Test
    void adminCreatesProduct() throws Exception {
        mockMvc.perform(post("/admin/products").with(admin()).with(csrf())
                .param("name", "Nước mắm Phú Quốc")
                .param("price", "85.000")
                .param("categories", "Gia vị\r\n\r\nNước chấm"))
            .andExpect(status().is3xxRedirection())
            .andExpect(flash().attribute("message", "Đã thêm sản phẩm."));

        var products = productService.search("Nước mắm Phú Quốc", null);

        assertThat(products).hasSize(1);
        assertThat(products.getFirst().getPrice())
            .isEqualTo(Money.of(85000, "VND"));
        assertThat(products.getFirst().getCategories())
            .containsExactlyInAnyOrder("Gia vị", "Nước chấm");
    }

    @Test
    void adminUpdatesProduct() throws Exception {
        var id = createProduct("Tương ớt cũ").getId().toString();

        mockMvc.perform(get("/admin/products/{id}/edit", id).with(admin()))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("value=\"Tương ớt cũ\"")))
            .andExpect(content().string(containsString("value=\"10000\"")));

        mockMvc.perform(post("/admin/products/{id}", id)
                .with(admin()).with(csrf())
                .param("name", "Tương ớt mới").param("price", "12000"))
            .andExpect(redirectedUrl("/catalog/" + id));

        assertThat(productService.getById(id).getName())
            .isEqualTo("Tương ớt mới");
    }

    @Test
    void invalidInputKeepsEnteredValues() throws Exception {
        mockMvc.perform(post("/admin/products").with(admin()).with(csrf())
                .param("name", "Muối tôm").param("price", "15.5"))
            .andExpect(status().isBadRequest())
            .andExpect(content().string(
                    containsString("Giá sản phẩm phải là số nguyên")))
            .andExpect(content().string(containsString("value=\"Muối tôm\"")))
            .andExpect(content().string(containsString("value=\"15.5\"")));

        assertThat(productService.search("Muối tôm", null)).isEmpty();
    }

    @Test
    void editingUnknownProductReturns404() throws Exception {
        mockMvc.perform(get("/admin/products/{id}/edit", "unknown-id")
                .with(admin()))
            .andExpect(status().isNotFound());
    }

    @Test
    void adminDeletesProductAfterConfirming() throws Exception {
        var id = createProduct("Trà gừng").getId().toString();

        // Mở trang xác nhận thì sản phẩm vẫn còn
        mockMvc.perform(get("/admin/products/{id}/delete", id).with(admin()))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("Trà gừng")));
        assertThat(productService.findById(id)).isPresent();

        mockMvc.perform(post("/admin/products/{id}/delete", id)
                .with(admin()).with(csrf()))
            .andExpect(redirectedUrl("/catalog"))
            .andExpect(flash().attribute("message", "Đã xóa sản phẩm."));
        assertThat(productService.findById(id)).isEmpty();

        // Bấm xóa lần nữa thì sản phẩm không còn
        mockMvc.perform(post("/admin/products/{id}/delete", id)
                .with(admin()).with(csrf()))
            .andExpect(status().isNotFound());
    }

    @Test
    void customerCannotDeleteProduct() throws Exception {
        var id = createProduct("Trà sen").getId().toString();

        mockMvc.perform(post("/admin/products/{id}/delete", id)
                .with(customer()).with(csrf()))
            .andExpect(status().isForbidden());

        assertThat(productService.findById(id)).isPresent();
    }

    @Test
    void productWithStockShowsReasonInsteadOfDeleting() throws Exception {
        var product = createProduct("Trà đào");
        var id = product.getId().toString();
        var item = inventory.save(
                new UniqueInventoryItem(product, Quantity.of(5)));

        mockMvc.perform(post("/admin/products/{id}/delete", id)
                .with(admin()).with(csrf()))
            .andExpect(status().isConflict())
            .andExpect(content().string(containsString(
                    "Không thể xóa sản phẩm vì vẫn còn dữ liệu tồn kho")));

        assertThat(productService.findById(id)).isPresent();
        inventory.delete(item);
    }

    private Product createProduct(String name) {
        return productService.createProduct(
                name, new BigDecimal("10000"), List.of("Gia vị"));
    }

    private static RequestPostProcessor admin() {
        return user("admin").roles("ADMIN");
    }

    private static RequestPostProcessor customer() {
        return user("khach").roles("CUSTOMER");
    }
}
