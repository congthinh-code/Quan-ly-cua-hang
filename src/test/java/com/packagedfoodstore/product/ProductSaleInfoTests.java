package com.packagedfoodstore.product;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.packagedfoodstore.common.InvalidInputException;

// Kiểm tra mã sản phẩm, tìm theo mã và trạng thái kinh doanh
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ProductSaleInfoTests {

    private static final BigDecimal PRICE = new BigDecimal("15000");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ProductService productService;

    @Autowired
    private ProductSaleInfoRepository saleInfoRepository;

    @Test
    void emptyCodeIsGeneratedInOrder() {
        int first = number(codeOf(create("", "Kẹo dừa")));
        int second = number(codeOf(create(null, "Kẹo lạc")));

        assertThat(second).isEqualTo(first + 1);
    }

    @Test
    void chosenCodeIsNormalizedAndUnique() {
        var code = newCode();
        var id = create(" " + code.toLowerCase() + " ", "Cá mòi hộp");

        assertThat(codeOf(id)).isEqualTo(code);
        assertInvalid(code);
        assertInvalid("MÃ CÓ DẤU");
        assertInvalid("A".repeat(21));

        // Lưu bị từ chối thì không để lại sản phẩm dở dang
        assertThat(productService.search("Sản phẩm sai mã", null)).isEmpty();
    }

    @Test
    void updateKeepsCodeUnlessChanged() {
        var code = newCode();
        var id = create(code, "Miến dong");

        productService.updateProduct(
            id, "", "Miến dong", PRICE, List.of(), null, null);
        assertThat(codeOf(id)).isEqualTo(code);

        var changed = newCode();
        productService.updateProduct(
            id, changed, "Miến dong", PRICE, List.of(), null, null);
        assertThat(codeOf(id)).isEqualTo(changed);
    }

    @Test
    void findsProductByCode() throws Exception {
        var code = newCode();
        create(code, "Bún khô");

        mockMvc.perform(get("/catalog").param("name", code.toLowerCase()))
            .andExpect(content().string(containsString("Bún khô")))
            .andExpect(content().string(containsString(">" + code + "<")));
        mockMvc.perform(get("/products").param("name", code))
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].code").value(code));
    }

    @Test
    void duplicateCodeIsShownOnForm() throws Exception {
        var code = newCode();
        create(code, "Bánh tráng");

        mockMvc.perform(post("/admin/products").with(role("ADMIN")).with(csrf())
                .param("code", code).param("name", "Bánh tráng khác")
                .param("price", "9000"))
            .andExpect(status().isBadRequest())
            .andExpect(content().string(
                    containsString("Mã sản phẩm đã tồn tại: " + code)));
    }

    @Test
    void adminDiscontinuesAndResumesProduct() throws Exception {
        var code = newCode();
        var id = create(code, "Thịt hộp cũ");

        mockMvc.perform(post("/admin/products/{id}/discontinue", id)
                .with(role("ADMIN")).with(csrf()))
            .andExpect(status().is3xxRedirection());

        // Vẫn xem được nhưng không còn trong danh sách để bán
        assertThat(productService.isActive(id)).isFalse();
        assertThat(productService.searchForSale(code, null)).isEmpty();
        assertThat(productService.search(code, null)).hasSize(1);
        mockMvc.perform(get("/catalog/{id}", id))
            .andExpect(content().string(containsString("Ngừng kinh doanh")));

        mockMvc.perform(post("/admin/products/{id}/resume", id)
                .with(role("ADMIN")).with(csrf()))
            .andExpect(status().is3xxRedirection());
        assertThat(productService.searchForSale(code, null)).hasSize(1);
        mockMvc.perform(get("/catalog/{id}", id))
            .andExpect(content().string(not(containsString("Ngừng kinh doanh"))));
    }

    @Test
    void staffCannotDiscontinueProduct() throws Exception {
        var id = create(newCode(), "Ruốc");

        mockMvc.perform(post("/admin/products/{id}/discontinue", id)
                .with(role("STAFF")).with(csrf()))
            .andExpect(status().isForbidden());

        assertThat(productService.isActive(id)).isTrue();
    }

    @Test
    void oldProductWithoutInfoStillWorksAndGetsCode() throws Exception {
        var id = create(newCode(), "Sản phẩm có từ trước");
        saleInfoRepository.deleteById(id);

        assertThat(productService.isActive(id)).isTrue();
        mockMvc.perform(get("/catalog/{id}", id)).andExpect(status().isOk());

        productService.assignMissingCodes();
        assertThat(codeOf(id)).startsWith("SP");
    }

    @Test
    void deletingProductFreesItsCode() {
        var code = newCode();

        productService.deleteProduct(create(code, "Tạo nhầm"));

        assertThat(codeOf(create(code, "Tạo lại"))).isEqualTo(code);
    }

    private String create(String code, String name) {
        return productService.createProduct(
                code, name, PRICE, List.of("Đồ hộp"), "Hộp", null)
            .getId().toString();
    }

    private String codeOf(String id) {
        return productService.findSaleInfo(id).orElseThrow().getCode();
    }

    private void assertInvalid(String code) {
        assertThatExceptionOfType(InvalidInputException.class)
            .isThrownBy(() -> create(code, "Sản phẩm sai mã"));
    }

    private static int number(String code) {
        return Integer.parseInt(code.substring(2));
    }

    private static String newCode() {
        return "T-" + UUID.randomUUID().toString()
            .substring(0, 8).toUpperCase();
    }

    private static RequestPostProcessor role(String role) {
        return user("nguoi-dung").roles(role);
    }
}
