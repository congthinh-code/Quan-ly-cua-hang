package com.packagedfoodstore.product;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ProductPackagingTests {

    private static final BigDecimal PRICE = new BigDecimal("15000");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ProductService productService;

    @Autowired
    private ProductPackagingRepository packagingRepository;

    @Test
    void savesPackagingFromForm() throws Exception {
        mockMvc.perform(post("/admin/products").with(admin()).with(csrf())
                .param("name", "Bánh quy cách").param("price", "15000")
                .param("saleUnit", " Hộp ").param("packaging", "12 gói x 25 g"))
            .andExpect(status().is3xxRedirection());

        var id = productService.search("Bánh quy cách", null)
            .getFirst().getId().toString();

        mockMvc.perform(get("/catalog/{id}", id))
            .andExpect(content().string(containsString(">Hộp<")))
            .andExpect(content().string(containsString("12 gói x 25 g")));
        mockMvc.perform(get("/admin/products/{id}/edit", id).with(admin()))
            .andExpect(content().string(containsString("value=\"Hộp\"")));
    }

    @Test
    void invalidPackagingSavesNothing() throws Exception {
        mockMvc.perform(post("/admin/products").with(admin()).with(csrf())
                .param("name", "Bánh sai quy cách").param("price", "15000")
                .param("saleUnit", "a".repeat(31)))
            .andExpect(status().isBadRequest())
            .andExpect(content().string(
                    containsString("Đơn vị bán không được dài quá 30 ký tự")));

        assertThat(productService.search("Bánh sai quy cách", null)).isEmpty();
    }

    @Test
    void productWithoutPackagingStillWorks() throws Exception {
        var id = productService.createProduct("Hàng cũ", PRICE, List.of())
            .getId().toString();

        mockMvc.perform(get("/catalog/{id}", id)).andExpect(status().isOk());
        mockMvc.perform(get("/admin/products/{id}/edit", id).with(admin()))
            .andExpect(status().isOk());

        productService.deleteProduct(id);
        assertThat(productService.findById(id)).isEmpty();
    }

    @Test
    void updatesAndDeletesPackagingWithProduct() {
        var id = productService.createProduct(
                "Đồ hộp", PRICE, List.of(), "Lon", "330 ml")
            .getId().toString();

        productService.updateProduct(
                id, "Đồ hộp", PRICE, List.of(), "Thùng", "");

        var packaging = productService.findPackaging(id).orElseThrow();
        assertThat(packaging.getSaleUnit()).isEqualTo("Thùng");
        assertThat(packaging.getPackaging()).isNull();

        productService.deleteProduct(id);
        assertThat(packagingRepository.findById(id)).isEmpty();
    }

    private static RequestPostProcessor admin() {
        return user("admin").roles("ADMIN");
    }
}
