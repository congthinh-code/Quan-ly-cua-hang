package com.packagedfoodstore.inventory;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.salespointframework.catalog.Product;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.packagedfoodstore.common.InvalidInputException;
import com.packagedfoodstore.inventory.dto.BatchImportRequest;
import com.packagedfoodstore.inventory.dto.StockIssueRequest;
import com.packagedfoodstore.product.ProductService;

import jakarta.servlet.http.HttpServletResponse;

/** Các trang web quản lý kho: tổng quan, lô hàng, nhập, xuất và lịch sử. */
@Controller
@RequestMapping("/inventory")
public class InventoryPageController {

    private final BatchRepository batchRepository;
    private final BatchService batchService;
    private final ProductService productService;
    private final SalespointInventoryService inventoryService;

    public InventoryPageController(
            BatchRepository batchRepository,
            BatchService batchService,
            ProductService productService,
            SalespointInventoryService inventoryService) {

        this.batchRepository = batchRepository;
        this.batchService = batchService;
        this.productService = productService;
        this.inventoryService = inventoryService;
    }

    /** Trang tổng quan kho. */
    @GetMapping
    public String dashboard(Model model) {

        List<Batch> batches = batchRepository.findAll();
        LocalDate today = LocalDate.now();
        LocalDate warningDate = today.plusDays(30);

        // Tổng tồn lấy từ Inventory của Salespoint, phần còn hạn tính từ lô
        Map<String, Long> totals = inventoryService.findTotals();
        Map<String, Long> sellable = batchService.getAvailableQuantities();
        Map<String, String> codes = productService.findCodes();

        List<StockRowView> stock = productService.search(null, null)
            .stream()
            .map(product -> {
                String id = product.getId().toString();

                return new StockRowView(
                    codes.get(id),
                    product.getName(),
                    totals.getOrDefault(id, 0L),
                    sellable.getOrDefault(id, 0L));
            })
            .toList();

        long totalRemaining = stock.stream()
            .mapToLong(StockRowView::total)
            .sum();

        long sellableQuantity = batches.stream()
            .filter(batch -> !batch.getExpiryDate().isBefore(today))
            .mapToLong(Batch::getRemainingQuantity)
            .sum();

        long expiringBatches = batches.stream()
            .filter(batch -> batch.getRemainingQuantity() > 0)
            .filter(batch -> !batch.getExpiryDate().isBefore(today))
            .filter(batch -> !batch.getExpiryDate().isAfter(warningDate))
            .count();

        long expiredBatches = batches.stream()
            .filter(batch -> batch.getRemainingQuantity() > 0)
            .filter(batch -> batch.getExpiryDate().isBefore(today))
            .count();

        model.addAttribute("stock", stock);
        model.addAttribute("totalBatches", batches.size());
        model.addAttribute("totalRemaining", totalRemaining);
        model.addAttribute("sellableQuantity", sellableQuantity);
        model.addAttribute("expiringBatches", expiringBatches);
        model.addAttribute("expiredBatches", expiredBatches);

        return "inventory/dashboard";
    }

    /** Danh sách tất cả lô hàng. */
    @GetMapping("/batches")
    public String batches(Model model) {

        Map<String, String> productNames = productService.findAll()
            .stream()
            .collect(Collectors.toMap(
                product -> product.getId().toString(),
                Product::getName,
                (first, second) -> first
            ));

        model.addAttribute("batches", batchRepository.findAll()
            .stream()
            .map(batch -> BatchRowView.of(
                batch, productNames.get(batch.getProductId())))
            .toList());

        return "inventory/batches";
    }

    /**
     * Chi tiết một lô và các lần xuất từ lô đó.
     * Đường dẫn /batches/{id} đã được dùng cho API JSON.
     */
    @GetMapping("/batches/{id}/detail")
    public String batchDetail(@PathVariable("id") Long id, Model model) {

        Batch batch = batchService.getBatchById(id);

        model.addAttribute("batch", BatchRowView.of(
            batch,
            productService.findById(batch.getProductId())
                .map(Product::getName)
                .orElse(null)));
        model.addAttribute("issues", batchService.findIssuesOfBatch(id));

        return "inventory/batch-detail";
    }

    /** Xuất hủy số hàng còn lại của lô đã hết hạn. */
    @PostMapping("/batches/{id}/dispose")
    public String disposeBatch(
            @PathVariable("id") Long id,
            @RequestParam(name = "note", required = false) String note,
            Model model,
            HttpServletResponse response,
            RedirectAttributes redirectAttributes) {

        try {
            batchService.disposeExpiredBatch(id, note);
        } catch (InvalidInputException exception) {
            showError(model, response, exception);

            return batchDetail(id, model);
        }

        redirectAttributes.addAttribute("id", id);
        redirectAttributes.addFlashAttribute(
            "message", "Đã xuất hủy lô hàng hết hạn.");

        return "redirect:/inventory/batches/{id}/detail";
    }

    /** Form nhập kho. */
    @GetMapping("/import")
    public String importForm(Model model) {

        return showImportForm(model, new BatchImportRequest(
            null, null, LocalDate.now(), null, null, 0));
    }

    /** Xử lý nhập kho. */
    @PostMapping("/import")
    public String importBatch(
            @RequestParam(name = "productId", required = false)
            String productId,
            @RequestParam(name = "batchCode", required = false)
            String batchCode,
            @RequestParam(name = "importDate", required = false)
            LocalDate importDate,
            @RequestParam(name = "manufactureDate", required = false)
            LocalDate manufactureDate,
            @RequestParam(name = "expiryDate", required = false)
            LocalDate expiryDate,
            @RequestParam(name = "quantity", defaultValue = "0")
            long quantity,
            Model model,
            HttpServletResponse response,
            RedirectAttributes redirectAttributes) {

        try {
            batchService.importBatch(
                productId,
                batchCode,
                importDate,
                manufactureDate,
                expiryDate,
                quantity
            );
        } catch (InvalidInputException exception) {
            showError(model, response, exception);

            return showImportForm(model, new BatchImportRequest(
                productId, batchCode, importDate,
                manufactureDate, expiryDate, quantity));
        }

        redirectAttributes.addFlashAttribute(
            "message", "Nhập kho thành công!");

        return "redirect:/inventory/batches";
    }

    /** Form xuất kho. */
    @GetMapping("/issue")
    public String issueForm(Model model) {

        return showIssueForm(model, new StockIssueRequest(null, 0, null));
    }

    /** Xử lý xuất kho theo FEFO. */
    @PostMapping("/issue")
    public String issueStock(
            @RequestParam(name = "productId", required = false)
            String productId,
            @RequestParam(name = "quantity", defaultValue = "0")
            long quantity,
            @RequestParam(name = "note", required = false)
            String note,
            Model model,
            HttpServletResponse response,
            RedirectAttributes redirectAttributes) {

        try {
            batchService.issueStock(productId, quantity, note);
        } catch (InvalidInputException exception) {
            showError(model, response, exception);

            return showIssueForm(model,
                new StockIssueRequest(productId, quantity, note));
        }

        redirectAttributes.addFlashAttribute(
            "message", "Xuất kho thành công theo nguyên tắc FEFO!");

        return "redirect:/inventory/issue-history";
    }

    /** Lịch sử xuất kho. */
    @GetMapping("/issue-history")
    public String issues(Model model) {

        model.addAttribute(
            "issues",
            batchService.findAllStockIssues()
        );

        return "inventory/issues";
    }

    private String showImportForm(Model model, BatchImportRequest form) {

        // Không nhập thêm sản phẩm đã ngừng kinh doanh
        model.addAttribute("products",
            productService.searchForSale(null, null));
        model.addAttribute("form", form);

        return "inventory/import";
    }

    private String showIssueForm(Model model, StockIssueRequest form) {

        model.addAttribute("products", productService.search(null, null));
        model.addAttribute("available", batchService.getAvailableQuantities());
        model.addAttribute("form", form);

        return "inventory/issue";
    }

    private static void showError(
            Model model,
            HttpServletResponse response,
            InvalidInputException exception) {

        response.setStatus(HttpStatus.BAD_REQUEST.value());
        model.addAttribute("errorMessage", exception.getMessage());
    }

    /** Tồn kho của một sản phẩm: tổng trong kho và phần chưa hết hạn. */
    public record StockRowView(
        String code,
        String productName,
        long total,
        long sellable
    ) {}

    /** Dữ liệu một dòng trong bảng lô hàng. */
    public record BatchRowView(
        Long id,
        String productId,
        String productName,
        String batchCode,
        LocalDate importDate,
        LocalDate manufactureDate,
        LocalDate expiryDate,
        long importedQuantity,
        long remainingQuantity
    ) {

        // productName là null khi sản phẩm đã bị xóa
        static BatchRowView of(Batch batch, String productName) {
            return new BatchRowView(
                batch.getId(),
                batch.getProductId(),
                productName == null
                    ? "Sản phẩm đã xóa" : productName,
                batch.getBatchCode(),
                batch.getImportDate(),
                batch.getManufactureDate(),
                batch.getExpiryDate(),
                batch.getImportedQuantity(),
                batch.getRemainingQuantity()
            );
        }

        // Đã hết hạn mà vẫn còn hàng, cần xuất hủy
        public boolean disposable() {
            return remainingQuantity > 0
                && expiryDate.isBefore(LocalDate.now());
        }
    }
}
