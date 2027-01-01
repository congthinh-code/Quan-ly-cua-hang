package com.packagedfoodstore.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.tuple;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import com.packagedfoodstore.common.ConflictException;
import com.packagedfoodstore.common.InvalidInputException;
import com.packagedfoodstore.common.ResourceNotFoundException;
import com.packagedfoodstore.product.ProductService;

@SpringBootTest
@ActiveProfiles("test")
class BatchServiceTests {

    private static final LocalDate TODAY = LocalDate.now();

    @Autowired
    private BatchService batchService;

    @Autowired
    private BatchRepository batchRepository;

    @Autowired
    private ProductService productService;

    @Test
    void importsBatch() {
        var product = createProduct();
        var batch = batchService.importBatch(product, "  " + newCode() + " ",
                TODAY, TODAY.minusDays(10), TODAY.plusDays(90), 20);

        var saved = batchService.getBatchById(batch.getId());

        assertThat(saved.getBatchCode()).doesNotContain(" ");
        assertThat(saved.getExpiryDate()).isEqualTo(TODAY.plusDays(90));
        assertThat(saved.getImportedQuantity()).isEqualTo(20);
        assertThat(saved.getRemainingQuantity()).isEqualTo(20);
    }

    @Test
    void rejectsInvalidBatch() {
        var product = createProduct();
        var made = TODAY.minusDays(10);
        var expiry = TODAY.plusDays(10);

        assertImportFails(null, newCode(), TODAY, made, expiry, 1);
        assertImportFails(product, " ", TODAY, made, expiry, 1);
        assertImportFails(product, "a".repeat(51), TODAY, made, expiry, 1);
        assertImportFails(product, newCode(), null, made, expiry, 1);
        assertImportFails(product, newCode(), TODAY, null, expiry, 1);
        assertImportFails(product, newCode(), TODAY, made, null, 1);
        assertImportFails(product, newCode(), TODAY, made, expiry, 0);
        // Ngày nhập ở tương lai
        assertImportFails(product, newCode(), TODAY.plusDays(1), made, expiry, 1);
        // Sản xuất sau ngày nhập
        assertImportFails(product, newCode(), TODAY, TODAY.plusDays(1), expiry, 1);
        // Hạn sử dụng không sau ngày sản xuất
        assertImportFails(product, newCode(), TODAY, TODAY, TODAY, 1);
        // Đã hết hạn
        assertImportFails(product, newCode(), TODAY, made, TODAY.minusDays(1), 1);
    }

    @Test
    void rejectsDuplicateCodeAndUnknownProduct() {
        var product = createProduct();
        var code = newCode();
        batchService.importBatch(product, code,
                TODAY, TODAY.minusDays(1), TODAY.plusDays(10), 1);

        assertImportFails(product, code,
                TODAY, TODAY.minusDays(1), TODAY.plusDays(10), 1);

        assertThatExceptionOfType(ResourceNotFoundException.class)
            .isThrownBy(() -> batchService.importBatch("unknown-id", newCode(),
                    TODAY, TODAY.minusDays(1), TODAY.plusDays(10), 1));
    }

    @Test
    void issuesStockFromBatchExpiringFirst() {
        var product = createProduct();
        var late = addBatch(product, 90, 10);
        var early = addBatch(product, 10, 5);

        var issue = batchService.issueStock(product, 7, "Kiểm thử");

        assertThat(remaining(early)).isZero();
        assertThat(remaining(late)).isEqualTo(8);
        assertThat(batchService.getStockIssueById(issue.getId()).details())
            .extracting(d -> d.batchId(), d -> d.quantity())
            .containsExactlyInAnyOrder(
                tuple(early.getId(), 5L), tuple(late.getId(), 2L));
    }

    @Test
    void expiredBatchIsNeverSoldButBatchExpiringTodayIs() {
        var product = createProduct();
        var expired = addBatch(product, -1, 10);
        var today = addBatch(product, 0, 3);

        assertThat(batchService.getAvailableQuantities())
            .containsEntry(product, 3L);
        assertIssueFails(product, 4, null);

        batchService.issueStock(product, 3, null);

        assertThat(remaining(expired)).isEqualTo(10);
        assertThat(remaining(today)).isZero();
        assertThat(batchService.getAvailableQuantities())
            .doesNotContainKey(product);
    }

    @Test
    void rejectedIssueChangesNothing() {
        var product = createProduct();
        var batch = addBatch(product, 10, 5);

        assertIssueFails(product, 6, null);
        assertIssueFails(product, 0, null);
        assertIssueFails(product, 1,
                "a".repeat(BatchService.MAX_NOTE_LENGTH + 1));

        assertThat(remaining(batch)).isEqualTo(5);
        assertThat(batchService.findIssuesOfBatch(batch.getId())).isEmpty();
    }

    @Test
    void orderIsIssuedOnceForAllProducts() {
        var first = createProduct();
        var second = createProduct();
        var firstBatch = addBatch(first, 10, 5);
        var secondBatch = addBatch(second, 10, 5);
        var orderId = UUID.randomUUID().toString();
        var quantities = Map.of(first, 2L, second, 3L);

        batchService.issueOrderStock(orderId, quantities);

        assertThatExceptionOfType(InvalidInputException.class)
            .isThrownBy(() ->
                batchService.issueOrderStock(orderId, quantities));
        assertThat(remaining(firstBatch)).isEqualTo(3);
        assertThat(remaining(secondBatch)).isEqualTo(2);
    }

    @Test
    void orderWithOneMissingProductIssuesNothing() {
        var enough = createProduct();
        var missing = createProduct();
        var batch = addBatch(enough, 10, 5);

        assertThatExceptionOfType(InvalidInputException.class)
            .isThrownBy(() -> batchService.issueOrderStock(
                    UUID.randomUUID().toString(),
                    Map.of(enough, 1L, missing, 1L)))
            .withMessageContaining(productService.getById(missing).getName());

        assertThat(remaining(batch)).isEqualTo(5);
    }

    @Test
    void concurrentIssuesNeverExceedStock() throws Exception {
        var product = createProduct();
        var batch = addBatch(product, 10, 5);
        Callable<Boolean> issueThree = () -> {
            try {
                batchService.issueStock(product, 3, null);
                return true;
            } catch (InvalidInputException exception) {
                return false;
            }
        };

        int succeeded = 0;
        try (var executor = Executors.newFixedThreadPool(4)) {
            for (var result : executor.invokeAll(
                    List.of(issueThree, issueThree, issueThree, issueThree))) {
                succeeded += result.get() ? 1 : 0;
            }
        }

        assertThat(succeeded).isEqualTo(1);
        assertThat(remaining(batch)).isEqualTo(2);
    }

    @Test
    void disposesOnlyExpiredBatch() {
        var product = createProduct();
        var expired = addBatch(product, -1, 4);
        var valid = addBatch(product, 0, 4);

        batchService.disposeExpiredBatch(expired.getId(), " ");

        assertThat(remaining(expired)).isZero();
        assertThat(batchService.findIssuesOfBatch(expired.getId()))
            .extracting(i -> i.issueType(), i -> i.quantity(), i -> i.note())
            .containsExactly(tuple("DISPOSAL", 4L, "Xuất hủy hàng hết hạn"));

        // Lô đã hủy hết và lô còn hạn đều bị từ chối
        for (var batch : List.of(expired, valid)) {
            assertThatExceptionOfType(InvalidInputException.class)
                .isThrownBy(() ->
                    batchService.disposeExpiredBatch(batch.getId(), null));
        }
        assertThat(remaining(valid)).isEqualTo(4);
    }

    @Test
    void productCanBeDeletedOnlyWhenStockIsEmpty() {
        var product = createProduct();
        addBatch(product, 10, 2);

        assertThatExceptionOfType(ConflictException.class)
            .isThrownBy(() -> productService.deleteProduct(product))
            .withMessageContaining("vẫn còn 2 sản phẩm");

        batchService.issueStock(product, 2, null);
        productService.deleteProduct(product);

        assertThat(productService.findById(product)).isEmpty();
    }

    @Test
    void discontinuedProductCannotBeImportedButStockCanBeIssued() {
        var product = createProduct();
        var batch = addBatch(product, 10, 3);
        productService.discontinue(product);

        assertThatExceptionOfType(InvalidInputException.class)
            .isThrownBy(() -> batchService.importBatch(product, newCode(),
                    TODAY, TODAY.minusDays(1), TODAY.plusDays(30), 5))
            .withMessageContaining("đã ngừng kinh doanh");

        // Hàng còn lại vẫn xuất kho thủ công được
        batchService.issueStock(product, 3, "Trả nhà cung cấp");
        assertThat(remaining(batch)).isZero();
    }

    private String createProduct() {
        return productService.createProduct(
                "Sản phẩm kho " + newCode(), new BigDecimal("10000"), List.of())
            .getId().toString();
    }

    // Lưu thẳng qua repository vì importBatch từ chối lô đã hết hạn
    private Batch addBatch(String productId, int daysToExpiry, long quantity) {
        return batchRepository.save(new Batch(
                productId, newCode(), TODAY, TODAY.minusDays(30),
                TODAY.plusDays(daysToExpiry), quantity));
    }

    private long remaining(Batch batch) {
        return batchService.getBatchById(batch.getId()).getRemainingQuantity();
    }

    private static String newCode() {
        return "LO-" + UUID.randomUUID();
    }

    private void assertImportFails(String product, String code,
            LocalDate imported, LocalDate made, LocalDate expiry, long quantity) {

        assertThatExceptionOfType(InvalidInputException.class)
            .isThrownBy(() -> batchService.importBatch(
                    product, code, imported, made, expiry, quantity));
    }

    private void assertIssueFails(String product, long quantity, String note) {
        assertThatExceptionOfType(InvalidInputException.class)
            .isThrownBy(() -> batchService.issueStock(product, quantity, note));
    }
}
