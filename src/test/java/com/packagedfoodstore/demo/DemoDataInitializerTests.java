package com.packagedfoodstore.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.packagedfoodstore.inventory.Batch;
import com.packagedfoodstore.inventory.BatchRepository;
import com.packagedfoodstore.inventory.SalespointInventoryService;
import com.packagedfoodstore.product.ProductService;

// Dữ liệu mẫu, chạy trên H2 trong bộ nhớ thay cho tệp data/demo
@SpringBootTest(properties =
    "spring.datasource.url=jdbc:h2:mem:demo-data-test;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@ActiveProfiles("demo")
class DemoDataInitializerTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    @Qualifier("demoDataInitializer")
    private CommandLineRunner initializer;

    @Autowired
    private ProductService productService;

    @Autowired
    private BatchRepository batchRepository;

    @Autowired
    private SalespointInventoryService inventoryService;

    @Test
    void sampleAccountsCanLogIn() throws Exception {
        mockMvc.perform(formLogin().user("quanly").password("quanly123"))
            .andExpect(authenticated().withRoles("ADMIN"));
        mockMvc.perform(formLogin().user("nhanvien").password("nhanvien123"))
            .andExpect(authenticated().withRoles("STAFF"));
    }

    @Test
    void sampleDataCoversDemoCases() {
        var today = LocalDate.now();

        assertThat(productService.findAllCategories())
            .containsExactlyInAnyOrder("Bánh kẹo", "Đồ hộp", "Thực phẩm khô");
        assertThat(productService.search("SP001", null)).hasSize(1);
        // Có hàng ngừng kinh doanh, lô sắp hết hạn và lô đã hết hạn
        assertThat(productService.search(null, null)).hasSize(10);
        assertThat(productService.searchForSale(null, null)).hasSize(9);
        assertThat(batchRepository.findAll())
            .anyMatch(batch -> batch.getExpiryDate().isBefore(today))
            .anyMatch(batch -> !batch.getExpiryDate().isBefore(today)
                && !batch.getExpiryDate().isAfter(today.plusDays(30)));
    }

    @Test
    void salespointInventoryMatchesSampleBatches() {
        long inBatches = batchRepository.findAll().stream()
            .mapToLong(Batch::getRemainingQuantity).sum();
        long inInventory = inventoryService.findTotals().values().stream()
            .mapToLong(Long::longValue).sum();

        assertThat(inInventory).isPositive().isEqualTo(inBatches);
    }

    @Test
    void existingDataIsNeverChanged() throws Exception {
        long batches = batchRepository.count();

        initializer.run();

        assertThat(productService.findAll().toList()).hasSize(10);
        assertThat(batchRepository.count()).isEqualTo(batches);
    }
}
