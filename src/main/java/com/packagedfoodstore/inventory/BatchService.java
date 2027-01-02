package com.packagedfoodstore.inventory;

import com.packagedfoodstore.inventory.dto.BatchIssueResponse;
import com.packagedfoodstore.inventory.dto.StockIssueDetailResponse;
import com.packagedfoodstore.inventory.dto.StockIssueResponse;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.packagedfoodstore.common.InvalidInputException;
import com.packagedfoodstore.common.ResourceNotFoundException;
import com.packagedfoodstore.product.ProductService;

/**
 * Nghiệp vụ kho theo lô: nhập hàng, xuất theo FEFO (lô gần hết hạn xuất
 * trước), xuất cho đơn hàng và xuất hủy lô hết hạn.
 */
@Service
@Transactional
public class BatchService {

    static final int MAX_NOTE_LENGTH = 500;

    private final BatchRepository batchRepository;
    private final ProductService productService;
    private final StockIssueRepository stockIssueRepository;
    private final StockIssueDetailRepository stockIssueDetailRepository;
    private final SalespointInventoryService inventoryService;

    public BatchService(
            BatchRepository batchRepository,
            ProductService productService,
            StockIssueRepository stockIssueRepository,
            StockIssueDetailRepository stockIssueDetailRepository,
            SalespointInventoryService inventoryService) {

        this.batchRepository = batchRepository;
        this.productService = productService;
        this.stockIssueRepository = stockIssueRepository;
        this.stockIssueDetailRepository = stockIssueDetailRepository;
        this.inventoryService = inventoryService;
    }

    /**
     * Nhập hàng: tạo một lô mới.
     *
     * @param productId ID sản phẩm đang kinh doanh
     * @param batchCode mã lô, không trùng, tối đa 50 ký tự
     * @param importDate ngày nhập, không ở tương lai
     * @param manufactureDate ngày sản xuất, không sau ngày nhập
     * @param expiryDate hạn sử dụng, chưa qua
     * @param quantity số lượng nhập, lớn hơn 0
     * @return lô hàng đã lưu
     * @throws InvalidInputException khi dữ liệu không hợp lệ hoặc trùng mã lô
     */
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

        var product = productService.getById(validProductId);

        if (!productService.isActive(validProductId)) {
            throw new InvalidInputException(
                "Không thể nhập hàng, sản phẩm đã ngừng kinh doanh: "
                    + product.getName());
        }

        inventoryService.lock(validProductId);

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

        Batch saved = batchRepository.save(batch);
        inventoryService.increase(validProductId, quantity);

        return saved;
    }

    /** Lấy danh sách lô hàng của một sản phẩm. */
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

    /** Tính tổng số lượng còn lại của một sản phẩm. */
    @Transactional(readOnly = true)
    public long getTotalRemainingQuantity(String productId) {

        return findByProduct(productId).stream()
            .mapToLong(Batch::getRemainingQuantity)
            .sum();
    }

    /**
     * Số lượng bán được của từng sản phẩm: còn hàng và chưa hết hạn.
     * Sản phẩm không có trong kết quả nghĩa là đã hết hàng.
     *
     * @return số lượng tra theo ID sản phẩm
     */
    @Transactional(readOnly = true)
    public Map<String, Long> getAvailableQuantities() {

        return batchRepository
            .findByRemainingQuantityGreaterThanAndExpiryDateGreaterThanEqual(
                0, LocalDate.now())
            .stream()
            .collect(Collectors.groupingBy(
                Batch::getProductId,
                Collectors.summingLong(Batch::getRemainingQuantity)));
    }

    /**
     * Lấy số lượng bán được và khóa các lô của sản phẩm đến hết giao dịch,
     * để module bán hàng kiểm tra tồn kho trước khi thu tiền.
     *
     * @param productId ID sản phẩm
     * @return số lượng còn hạn trong kho
     */
    public long lockAvailableQuantity(String productId) {

        inventoryService.lock(productId);

        return batchRepository
            .findAvailableBatchesForUpdate(productId, 0, LocalDate.now())
            .stream()
            .mapToLong(Batch::getRemainingQuantity)
            .sum();
    }

    /**
     * Xuất hủy toàn bộ số hàng còn lại của một lô đã hết hạn.
     *
     * @param id ID lô hàng
     * @param note ghi chú, có thể để trống
     * @return phiếu xuất hủy
     * @throws InvalidInputException khi lô chưa hết hạn hoặc không còn hàng
     */
    public StockIssue disposeExpiredBatch(Long id, String note) {

        validateNote(note);
        inventoryService.lock(getBatchById(id).getProductId());

        Batch batch = batchRepository.findByIdForUpdate(id).orElseThrow();

        if (!batch.getExpiryDate().isBefore(LocalDate.now())) {
            throw new InvalidInputException(
                "Chỉ được xuất hủy lô hàng đã hết hạn");
        }

        long quantity = batch.getRemainingQuantity();

        if (quantity == 0) {
            throw new InvalidInputException(
                "Lô hàng không còn sản phẩm để xuất hủy");
        }

        StockIssue stockIssue = stockIssueRepository.save(new StockIssue(
            newIssueCode(),
            "DISPOSAL",
            note == null || note.isBlank()
                ? "Xuất hủy hàng hết hạn"
                : note.trim()
        ));

        batch.decreaseRemainingQuantity(quantity);
        batchRepository.save(batch);

        stockIssueDetailRepository.save(
            new StockIssueDetail(stockIssue, batch, quantity));
        decreaseInventory(batch.getProductId(), quantity);

        return stockIssue;
    }

    /** Các lần xuất hàng từ một lô, mới nhất trước. */
    @Transactional(readOnly = true)
    public List<BatchIssueResponse> findIssuesOfBatch(Long batchId) {

        return stockIssueDetailRepository.findByBatchId(batchId)
            .stream()
            .map(detail -> new BatchIssueResponse(
                detail.getStockIssue().getIssueCode(),
                detail.getStockIssue().getIssueDate(),
                detail.getStockIssue().getIssueType(),
                detail.getStockIssue().getNote(),
                detail.getQuantity()
            ))
            .sorted(Comparator.comparing(BatchIssueResponse::issueDate)
                .reversed())
            .toList();
    }

    // Lô cũ có thể thuộc sản phẩm đã bị xóa, khi đó Inventory không còn dòng
    // nào để trừ
    private void decreaseInventory(String productId, long quantity) {

        if (productService.findById(productId).isPresent()) {
            inventoryService.decrease(productId, quantity);
        }
    }

    private static String newIssueCode() {
        return "PX-" + UUID.randomUUID().toString()
            .substring(0, 8).toUpperCase();
    }

    private static void validateNote(String note) {
        if (note != null && note.length() > MAX_NOTE_LENGTH) {
            throw new InvalidInputException(
                "Ghi chú không được dài quá "
                    + MAX_NOTE_LENGTH + " ký tự");
        }
    }

    /**
     * Xuất kho theo FEFO và lưu lịch sử xuất kho thủ công.
     *
     * @param productId ID sản phẩm
     * @param quantity số lượng xuất, lớn hơn 0
     * @param note ghi chú, có thể để trống
     * @return phiếu xuất
     * @throws InvalidInputException khi không đủ hàng còn hạn
     */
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

        validateNote(note);

        String validProductId = productId.trim();

        productService.getById(validProductId);

        LocalDate today = LocalDate.now();

        inventoryService.lock(validProductId);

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
        String issueCode = newIssueCode();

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
        inventoryService.decrease(validProductId, quantity);

        return stockIssue;
    }

    /**
     * Xuất kho tự động khi hoàn tất đơn hàng bán.
     *
     * @param orderId mã đơn hàng, mỗi đơn chỉ xuất một lần
     * @param requestedQuantities số lượng cần xuất tra theo ID sản phẩm
     * @return phiếu xuất cho cả đơn
     * @throws InvalidInputException khi thiếu hàng hoặc đơn đã xuất kho; khi đó
     *         không lô nào bị trừ
     */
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

            String productName =
                productService.getById(productId).getName();

            inventoryService.lock(productId);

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
                        + productName
                        + ". Còn " + totalAvailable
                        + ", yêu cầu " + requiredQuantity);
            }

            batchesByProduct.put(
                productId,
                availableBatches
            );
        }

        // Bước 2: Tạo một phiếu xuất cho toàn bộ đơn hàng
        String issueCode = newIssueCode();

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
        quantities.forEach(inventoryService::decrease);

        return stockIssue;
    }

    /** Tìm một lô theo ID. */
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

    /** Lấy danh sách tất cả phiếu xuất kho. */
    @Transactional(readOnly = true)
    public List<StockIssueResponse> findAllStockIssues() {

        return stockIssueRepository
            .findAllByOrderByIssueDateDesc()
            .stream()
            .map(this::toStockIssueResponse)
            .toList();
    }

    /** Lấy chi tiết một phiếu xuất kho. */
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
