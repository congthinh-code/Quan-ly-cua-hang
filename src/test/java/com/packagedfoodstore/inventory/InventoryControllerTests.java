package com.packagedfoodstore.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.packagedfoodstore.product.ProductService;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class InventoryControllerTests {

    private static final LocalDate TODAY = LocalDate.now();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private BatchRepository batchRepository;

    @Autowired
    private ProductService productService;

    private String productId;
    private String code;

    @BeforeEach
    void createProduct() {
        code = "WEB-" + UUID.randomUUID();
        productId = productService.createProduct(
                "Sản phẩm " + code, new BigDecimal("10000"), List.of())
            .getId().toString();
    }

    @Test
    void importsBatchFromForm() throws Exception {
        mockMvc.perform(get("/inventory/import").with(admin()))
            .andExpect(status().isOk())
            .andExpect(content().string(
                    containsString("value=\"" + TODAY + "\"")));

        mockMvc.perform(importForm("20"))
            .andExpect(redirectedUrl("/inventory/batches"));

        mockMvc.perform(get("/inventory/batches").with(admin())
                .flashAttr("message", "Nhập kho thành công!"))
            .andExpect(content().string(containsString(code)))
            .andExpect(content().string(containsString("Nhập kho thành công!")));
    }

    @Test
    void importErrorKeepsEnteredValues() throws Exception {
        mockMvc.perform(importForm("20"));

        mockMvc.perform(importForm("35"))
            .andExpect(status().isBadRequest())
            .andExpect(content().string(containsString("Mã lô hàng đã tồn tại")))
            .andExpect(content().string(containsString("value=\"" + code + "\"")))
            .andExpect(content().string(containsString("value=\"35\"")));

        assertThat(batchRepository.findByBatchCode(code)).hasSize(1);
    }

    @Test
    void emptyImportFormShowsReason() throws Exception {
        mockMvc.perform(post("/inventory/import").with(admin()).with(csrf())
                .param("productId", productId).param("batchCode", code)
                .param("importDate", "").param("quantity", ""))
            .andExpect(status().isBadRequest())
            .andExpect(content().string(containsString("không được để trống")));
    }

    @Test
    void issuesStockAndShowsReasonWhenNotEnough() throws Exception {
        addBatch(30, 5);

        mockMvc.perform(get("/inventory/issue").with(admin()))
            .andExpect(content().string(containsString(code + " (còn 5)")));

        mockMvc.perform(issueForm("6"))
            .andExpect(status().isBadRequest())
            .andExpect(content().string(containsString("Không đủ hàng trong kho")));

        mockMvc.perform(issueForm("2"))
            .andExpect(redirectedUrl("/inventory/issue-history"));

        mockMvc.perform(get("/inventory/issue-history").with(admin()))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("Thủ công")));
    }

    @Test
    void expiredBatchIsDisposedFromDetailPage() throws Exception {
        var id = addBatch(-1, 5).getId();

        mockMvc.perform(get("/inventory/batches/{id}/detail", id).with(admin()))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("Đã hết hạn")))
            .andExpect(content().string(containsString("Xuất hủy lô này")));

        mockMvc.perform(post("/inventory/batches/{id}/dispose", id)
                .with(admin()).with(csrf()).param("note", "Bao bì hỏng"))
            .andExpect(redirectedUrl("/inventory/batches/" + id + "/detail"))
            .andExpect(flash().attributeExists("message"));

        mockMvc.perform(get("/inventory/batches/{id}/detail", id).with(admin()))
            .andExpect(content().string(containsString("Bao bì hỏng")))
            .andExpect(content().string(not(containsString("Xuất hủy lô này"))));

        // Bấm lần nữa thì hiện lý do, không lỗi 500
        mockMvc.perform(post("/inventory/batches/{id}/dispose", id)
                .with(admin()).with(csrf()))
            .andExpect(status().isBadRequest())
            .andExpect(content().string(containsString("không còn sản phẩm")));
    }

    @Test
    void unknownBatchReturns404() throws Exception {
        mockMvc.perform(get("/inventory/batches/999999/detail").with(admin()))
            .andExpect(status().isNotFound());
    }

    @Test
    void importFormListsOnlyActiveProducts() throws Exception {
        mockMvc.perform(get("/inventory/import").with(admin()))
            .andExpect(content().string(containsString(productId)));

        productService.discontinue(productId);

        mockMvc.perform(get("/inventory/import").with(admin()))
            .andExpect(content().string(not(containsString(productId))));
    }

    @Test
    void dashboardCountsBatches() throws Exception {
        addBatch(30, 5);
        addBatch(-1, 5);

        mockMvc.perform(get("/inventory").with(admin()))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("Lô sắp hết hạn (30 ngày)")));
    }

    @Test
    void apiImportsAndIssuesStock() throws Exception {
        mockMvc.perform(post("/inventory/batches").with(admin()).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("""
                    {"productId": "%s", "batchCode": "%s", "importDate": "%s",
                     "manufactureDate": "%s", "expiryDate": "%s", "quantity": 5}
                    """.formatted(productId, code, TODAY,
                        TODAY.minusDays(1), TODAY.plusDays(30))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.remainingQuantity").value(5));

        mockMvc.perform(issueApi(2))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.details[0].quantity").value(2));

        mockMvc.perform(issueApi(9))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.detail").value(
                    containsString("Không đủ hàng trong kho")));

        mockMvc.perform(get("/inventory/batches/product/{id}/total", productId)
                .with(admin()))
            .andExpect(content().string("3"));
    }

    @Test
    void customerCannotChangeStock() throws Exception {
        var id = addBatch(-1, 5).getId();

        mockMvc.perform(post("/inventory/batches/{id}/dispose", id)
                .with(user("khach").roles("CUSTOMER")).with(csrf()))
            .andExpect(status().isForbidden());

        assertThat(batchRepository.findById(id).orElseThrow()
            .getRemainingQuantity()).isEqualTo(5);
    }

    private MockHttpServletRequestBuilder importForm(String quantity) {
        return post("/inventory/import").with(admin()).with(csrf())
            .param("productId", productId)
            .param("batchCode", code)
            .param("importDate", TODAY.toString())
            .param("manufactureDate", TODAY.minusDays(1).toString())
            .param("expiryDate", TODAY.plusDays(30).toString())
            .param("quantity", quantity);
    }

    private MockHttpServletRequestBuilder issueForm(String quantity) {
        return post("/inventory/issue").with(admin()).with(csrf())
            .param("productId", productId).param("quantity", quantity);
    }

    private MockHttpServletRequestBuilder issueApi(long quantity) {
        return post("/inventory/issues").with(admin()).with(csrf())
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"productId\": \"%s\", \"quantity\": %d}"
                .formatted(productId, quantity));
    }

    private Batch addBatch(int daysToExpiry, long quantity) {
        return batchRepository.save(new Batch(
                productId, code + daysToExpiry, TODAY, TODAY.minusDays(60),
                TODAY.plusDays(daysToExpiry), quantity));
    }

    private static RequestPostProcessor admin() {
        return user("admin").roles("ADMIN");
    }
}
