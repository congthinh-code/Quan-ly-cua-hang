package com.packagedfoodstore.inventory;

import com.packagedfoodstore.inventory.dto.StockIssueDetailResponse;
import com.packagedfoodstore.inventory.dto.StockIssueResponse;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.packagedfoodstore.common.InvalidInputException;
import com.packagedfoodstore.common.ResourceNotFoundException;
import com.packagedfoodstore.product.ProductService;

@Service
@Transactional
public class BatchService {

    private final BatchRepository batchRepository;
    private final ProductService productService;
    private final StockIssueRepository stockIssueRepository;
    private final StockIssueDetailRepository stockIssueDetailRepository;

    public BatchService(
            BatchRepository batchRepository,
            ProductService productService,
            StockIssueRepository stockIssueRepository,
            StockIssueDetailRepository stockIssueDetailRepository) {

        this.batchRepository = batchRepository;
        this.productService = productService;
        this.stockIssueRepository = stockIssueRepository;
        this.stockIssueDetailRepository = stockIssueDetailRepository;
    }

    // Nhập hàng: tạo một lô mới
    public Batch importBatch(
            String productId,
            String batchCode,
            LocalDate importDate,
            LocalDate manufactureDate,
            LocalDate expiryDate,
            long quantity) {

        if (productId == null || productId.isBlank()) {
            throw new InvalidInputException(
                "ID sản phẩm không được để trống");
        }

        if (batchCode == null || batchCode.isBlank()) {
            throw new InvalidInputException(
                "Mã lô hàng không được để trống");
        }

        String validProductId = productId.trim();
        String validBatchCode = batchCode.trim();

        if (validBatchCode.length() > 50) {
            throw new InvalidInputException(
                "Mã lô không được dài quá 50 ký tự");
        }

        if (importDate == null
                || manufactureDate == null
                || expiryDate == null) {
            throw new InvalidInputException(
                "Ngày nhập, ngày sản xuất và hạn sử dụng không được để trống");
        }

        if (quantity <= 0) {
            throw new InvalidInputException(
                "Số lượng nhập phải lớn hơn 0");
        }

        LocalDate today = LocalDate.now();

        if (importDate.isAfter(today)) {
            throw new InvalidInputException(
                "Ngày nhập không được ở tương lai");
        }

        if (manufactureDate.isAfter(importDate)) {
            throw new InvalidInputException(
                "Ngày sản xuất không được sau ngày nhập");
        }

        if (!expiryDate.isAfter(manufactureDate)) {
            throw new InvalidInputException(
                "Hạn sử dụng phải sau ngày sản xuất");
        }

        if (expiryDate.isBefore(today)) {
            throw new InvalidInputException(
                "Không thể nhập lô hàng đã hết hạn");
        }

        productService.getById(validProductId);

        if (batchRepository.existsByBatchCode(validBatchCode)) {
            throw new InvalidInputException(
                "Mã lô hàng đã tồn tại: " + validBatchCode);
        }

        Batch batch = new Batch(
            validProductId,
            validBatchCode,
            importDate,
            manufactureDate,
            expiryDate,
            quantity
        );

        return batchRepository.save(batch);
    }

    // Lấy danh sách lô hàng của một sản phẩm
    @Transactional(readOnly = true)
    public List<Batch> findByProduct(String productId) {

        if (productId == null || productId.isBlank()) {
            throw new InvalidInputException(
                "ID sản phẩm không được để trống");
        }

        String validProductId = productId.trim();

        productService.getById(validProductId);

        return batchRepository.findByProductId(validProductId);
    }

    // Tính tổng số lượng còn lại của một sản phẩm
    @Transactional(readOnly = true)
    public long getTotalRemainingQuantity(String productId) {

        return findByProduct(productId).stream()
            .mapToLong(Batch::getRemainingQuantity)
            .sum();
    }

    // Xuất kho theo FEFO và lưu lịch sử xuất kho thủ công
    public StockIssue issueStock(
            String productId,
            long quantity,
            String note) {

        if (productId == null || productId.isBlank()) {
            throw new InvalidInputException(
                "ID sản phẩm không được để trống");
        }

        if (quantity <= 0) {
            throw new InvalidInputException(
                "Số lượng xuất phải lớn hơn 0");
        }

        String validProductId = productId.trim();

        productService.getById(validProductId);

        LocalDate today = LocalDate.now();

        // Lấy các lô còn hàng, chưa hết hạn theo FEFO.
        // Khóa bản ghi để hạn chế hai giao dịch xuất cùng một số hàng.
        List<Batch> availableBatches =
            batchRepository.findAvailableBatchesForUpdate(
                validProductId, 0, today);

        long totalAvailable = availableBatches.stream()
            .mapToLong(Batch::getRemainingQuantity)
            .sum();

        if (totalAvailable < quantity) {
            throw new InvalidInputException(
                "Không đủ hàng trong kho. Còn "
                    + totalAvailable + ", yêu cầu " + quantity);
        }

        // Tạo phiếu xuất thủ công
        String issueCode = "PX-" +
            UUID.randomUUID().toString()
                .substring(0, 8).toUpperCase();

        StockIssue stockIssue = new StockIssue(
            issueCode,
            "MANUAL",
            note
        );

        stockIssue = stockIssueRepository.save(stockIssue);

        long remaining = quantity;

        List<StockIssueDetail> details = new ArrayList<>();
        List<Batch> updatedBatches = new ArrayList<>();

        // Phân bổ số lượng từ các lô theo thứ tự FEFO
        for (Batch batch : availableBatches) {

            if (remaining == 0) {
                break;
            }

            long issueQuantity = Math.min(
                remaining,
                batch.getRemainingQuantity());

            batch.decreaseRemainingQuantity(issueQuantity);

            StockIssueDetail detail = new StockIssueDetail(
                stockIssue,
                batch,
                issueQuantity
            );

            details.add(detail);
            updatedBatches.add(batch);

            remaining -= issueQuantity;
        }

        // Lưu chi tiết phiếu xuất
        stockIssueDetailRepository.saveAll(details);

        // Lưu số lượng còn lại của từng lô
        batchRepository.saveAll(updatedBatches);

        return stockIssue;
    }

    // Xuất kho tự động khi hoàn tất đơn hàng bán
    public StockIssue issueOrderStock(
            String orderId,
            Map<String, Long> requestedQuantities) {

        if (orderId == null || orderId.isBlank()) {
            throw new InvalidInputException(
                "Mã đơn hàng không được để trống");
        }

        String validOrderId = orderId.trim();

        if (validOrderId.length() > 100) {
            throw new InvalidInputException(
                "Mã đơn hàng không được dài quá 100 ký tự");
        }

        if (requestedQuantities == null
                || requestedQuantities.isEmpty()) {
            throw new InvalidInputException(
                "Đơn hàng không có sản phẩm để xuất kho");
        }

        // Không cho phép xuất kho trùng đơn hàng
        if (stockIssueRepository.existsByOrderId(validOrderId)) {
            throw new InvalidInputException(
                "Đơn hàng đã được xuất kho: " + validOrderId);
        }

        // Chuẩn hóa ID và gộp số lượng sản phẩm trùng nhau
        Map<String, Long> quantities = new TreeMap<>();

        for (Map.Entry<String, Long> entry
                : requestedQuantities.entrySet()) {

            String productId = entry.getKey();
            Long quantity = entry.getValue();

            if (productId == null || productId.isBlank()) {
                throw new InvalidInputException(
                    "ID sản phẩm không được để trống");
            }

            if (quantity == null || quantity <= 0) {
                throw new InvalidInputException(
                    "Số lượng xuất phải lớn hơn 0");
            }

            String validProductId = productId.trim();

            quantities.merge(
                validProductId,
                quantity,
                Math::addExact
            );
        }

        LocalDate today = LocalDate.now();

        // Bước 1: Kiểm tra và khóa toàn bộ lô hàng trước khi xuất
        Map<String, List<Batch>> batchesByProduct =
            new TreeMap<>();

        for (Map.Entry<String, Long> entry
                : quantities.entrySet()) {

            String productId = entry.getKey();
            long requiredQuantity = entry.getValue();

            productService.getById(productId);

            List<Batch> availableBatches =
                batchRepository.findAvailableBatchesForUpdate(
                    productId, 0, today);

            long totalAvailable = 0;

            for (Batch batch : availableBatches) {
                totalAvailable = Math.addExact(
                    totalAvailable,
                    batch.getRemainingQuantity()
                );
            }

            if (totalAvailable < requiredQuantity) {
                throw new InvalidInputException(
                    "Không đủ hàng trong kho cho sản phẩm "
                        + productId
                        + ". Còn " + totalAvailable
                        + ", yêu cầu " + requiredQuantity);
            }

            batchesByProduct.put(
                productId,
                availableBatches
            );
        }

        // Bước 2: Tạo một phiếu xuất cho toàn bộ đơn hàng
        String issueCode = "PX-" +
            UUID.randomUUID().toString()
                .substring(0, 8).toUpperCase();

        StockIssue stockIssue = new StockIssue(
            issueCode,
            "ORDER",
            "Xuất kho tự động cho đơn hàng " + validOrderId,
            validOrderId
        );

        stockIssue = stockIssueRepository.save(stockIssue);

        // Bước 3: Phân bổ hàng theo FEFO
        List<StockIssueDetail> details = new ArrayList<>();
        List<Batch> updatedBatches = new ArrayList<>();

        for (Map.Entry<String, Long> entry
                : quantities.entrySet()) {

            long remaining = entry.getValue();

            List<Batch> availableBatches =
                batchesByProduct.get(entry.getKey());

            for (Batch batch : availableBatches) {

                if (remaining == 0) {
                    break;
                }

                long issueQuantity = Math.min(
                    remaining,
                    batch.getRemainingQuantity()
                );

                batch.decreaseRemainingQuantity(issueQuantity);

                details.add(new StockIssueDetail(
                    stockIssue,
                    batch,
                    issueQuantity
                ));

                updatedBatches.add(batch);

                remaining -= issueQuantity;
            }

            if (remaining > 0) {
                throw new IllegalStateException(
                    "Không thể phân bổ đủ hàng cho sản phẩm "
                        + entry.getKey());
            }
        }

        // Bước 4: Lưu chi tiết và cập nhật tồn kho
        stockIssueDetailRepository.saveAll(details);
        batchRepository.saveAll(updatedBatches);

        return stockIssue;
    }

    // Tìm một lô theo ID
    @Transactional(readOnly = true)
    public Batch getBatchById(Long id) {

        if (id == null || id <= 0) {
            throw new InvalidInputException(
                "ID lô hàng không hợp lệ");
        }

        return batchRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException(
                "Không tìm thấy lô hàng với ID: " + id));
    }

    // Lấy danh sách tất cả phiếu xuất kho
    @Transactional(readOnly = true)
    public List<StockIssueResponse> findAllStockIssues() {

        return stockIssueRepository
            .findAllByOrderByIssueDateDesc()
            .stream()
            .map(this::toStockIssueResponse)
            .toList();
    }

    // Lấy chi tiết một phiếu xuất kho
    @Transactional(readOnly = true)
    public StockIssueResponse getStockIssueById(Long id) {

        if (id == null || id <= 0) {
            throw new InvalidInputException(
                "ID phiếu xuất kho không hợp lệ");
        }

        StockIssue stockIssue = stockIssueRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException(
                "Không tìm thấy phiếu xuất kho với ID: " + id));

        return toStockIssueResponse(stockIssue);
    }

    // Chuyển Entity sang DTO
    private StockIssueResponse toStockIssueResponse(
            StockIssue stockIssue) {

        List<StockIssueDetailResponse> details =
            stockIssueDetailRepository
                .findByStockIssueId(stockIssue.getId())
                .stream()
                .map(detail -> new StockIssueDetailResponse(
                    detail.getId(),
                    detail.getBatch().getId(),
                    detail.getBatch().getBatchCode(),
                    detail.getBatch().getExpiryDate(),
                    detail.getQuantity()
                ))
                .toList();

        return new StockIssueResponse(
            stockIssue.getId(),
            stockIssue.getIssueCode(),
            stockIssue.getIssueDate(),
            stockIssue.getIssueType(),
            stockIssue.getNote(),
            details
        );
    }

}
