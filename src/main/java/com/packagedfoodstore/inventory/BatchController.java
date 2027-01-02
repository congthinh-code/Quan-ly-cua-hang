package com.packagedfoodstore.inventory;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.ResponseStatus;

import com.packagedfoodstore.inventory.dto.BatchImportRequest;
import com.packagedfoodstore.inventory.dto.StockIssueRequest;
import com.packagedfoodstore.inventory.dto.StockIssueResponse;

/** REST API của kho: nhập lô hàng, xuất kho và tra cứu phiếu xuất. */
@RestController
@RequestMapping("/inventory")
public class BatchController {

    private final BatchService batchService;

    public BatchController(BatchService batchService) {
        this.batchService = batchService;
    }

    /** Nhập một lô hàng mới. */
    @PostMapping("/batches")
    @ResponseStatus(HttpStatus.CREATED)
    public Batch importBatch(
            @RequestBody BatchImportRequest request) {

        return batchService.importBatch(
            request.productId(),
            request.batchCode(),
            request.importDate(),
            request.manufactureDate(),
            request.expiryDate(),
            request.quantity()
        );
    }

    /** Xem danh sách lô hàng theo sản phẩm. */
    @GetMapping("/batches/product/{productId}")
    public List<Batch> findBatchesByProduct(
            @PathVariable String productId) {

        return batchService.findByProduct(productId);
    }

    /** Xem chi tiết một lô hàng. */
    @GetMapping("/batches/{id}")
    public Batch getBatchById(@PathVariable Long id) {
        return batchService.getBatchById(id);
    }

    /** Xem tổng số lượng còn lại của sản phẩm. */
    @GetMapping("/batches/product/{productId}/total")
    public long getTotalRemainingQuantity(
            @PathVariable String productId) {

        return batchService.getTotalRemainingQuantity(productId);
    }

    /** Xuất kho thủ công theo FEFO. */
    @PostMapping("/issues")
    @ResponseStatus(HttpStatus.CREATED)
    public StockIssueResponse issueStock(
            @RequestBody StockIssueRequest request) {

        StockIssue stockIssue = batchService.issueStock(
            request.productId(),
            request.quantity(),
            request.note()
        );

        return batchService.getStockIssueById(stockIssue.getId());
    }

    /** Xem danh sách phiếu xuất kho. */
    @GetMapping("/issues")
    public List<StockIssueResponse> findAllStockIssues() {
        return batchService.findAllStockIssues();
    }

    /** Xem chi tiết phiếu xuất kho. */
    @GetMapping("/issues/{id}")
    public StockIssueResponse getStockIssueById(
            @PathVariable Long id) {

        return batchService.getStockIssueById(id);
    }
}
