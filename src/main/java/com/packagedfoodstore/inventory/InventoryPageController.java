package com.packagedfoodstore.inventory;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.salespointframework.catalog.Product;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.packagedfoodstore.product.ProductService;

@Controller
@RequestMapping("/inventory")
public class InventoryPageController {

    private final BatchRepository batchRepository;
    private final BatchService batchService;
    private final ProductService productService;

    public InventoryPageController(
            BatchRepository batchRepository,
            BatchService batchService,
            ProductService productService) {

        this.batchRepository = batchRepository;
        this.batchService = batchService;
        this.productService = productService;
    }

    // Trang tổng quan kho
    @GetMapping
    public String dashboard(Model model) {

        List<Batch> batches = batchRepository.findAll();
        LocalDate today = LocalDate.now();
        LocalDate warningDate = today.plusDays(30);

        long totalRemaining = batches.stream()
            .mapToLong(Batch::getRemainingQuantity)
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

        model.addAttribute("totalBatches", batches.size());
        model.addAttribute("totalRemaining", totalRemaining);
        model.addAttribute("sellableQuantity", sellableQuantity);
        model.addAttribute("expiringBatches", expiringBatches);
        model.addAttribute("expiredBatches", expiredBatches);

        return "inventory/dashboard";
    }

    // Danh sách tất cả lô hàng
    @GetMapping("/batches")
    public String batches(Model model) {

        List<Batch> batches = batchRepository.findAll();

        Map<String, String> productNames = productService.findAll()
            .stream()
            .collect(Collectors.toMap(
                product -> product.getId().toString(),
                Product::getName,
                (first, second) -> first
            ));

        List<BatchRowView> rows = batches.stream()
            .map(batch -> new BatchRowView(
                batch.getId(),
                batch.getProductId(),
                productNames.getOrDefault(
                    batch.getProductId(), "Sản phẩm không tồn tại"),
                batch.getBatchCode(),
                batch.getImportDate(),
                batch.getManufactureDate(),
                batch.getExpiryDate(),
                batch.getImportedQuantity(),
                batch.getRemainingQuantity()
            ))
            .toList();

        model.addAttribute("batches", rows);

        return "inventory/batches";
    }

    // Form nhập kho
    @GetMapping("/import")
    public String importForm(Model model) {

        model.addAttribute(
            "products",
            productService.findAll().stream().toList()
        );

        model.addAttribute("today", LocalDate.now());

        return "inventory/import";
    }

    // Xử lý nhập kho
    @PostMapping("/import")
    public String importBatch(
            @RequestParam String productId,
            @RequestParam String batchCode,
            @RequestParam LocalDate importDate,
            @RequestParam LocalDate manufactureDate,
            @RequestParam LocalDate expiryDate,
            @RequestParam long quantity,
            RedirectAttributes redirectAttributes) {

        batchService.importBatch(
            productId,
            batchCode,
            importDate,
            manufactureDate,
            expiryDate,
            quantity
        );

        redirectAttributes.addFlashAttribute(
            "message", "Nhập kho thành công!");

        return "redirect:/inventory/batches";
    }

    // Form xuất kho
    @GetMapping("/issue")
    public String issueForm(Model model) {

        model.addAttribute(
            "products",
            productService.findAll().stream().toList()
        );

        return "inventory/issue";
    }

    // Xử lý xuất kho theo FEFO
    @PostMapping("/issue")
    public String issueStock(
            @RequestParam String productId,
            @RequestParam long quantity,
            @RequestParam(required = false) String note,
            RedirectAttributes redirectAttributes) {

        batchService.issueStock(productId, quantity, note);

        redirectAttributes.addFlashAttribute(
            "message", "Xuất kho thành công theo nguyên tắc FEFO!");

        return "redirect:/inventory/issue-history";
    }

    // Lịch sử xuất kho
    @GetMapping("/issue-history")
    public String issues(Model model) {

        model.addAttribute(
            "issues",
            batchService.findAllStockIssues()
        );

        return "inventory/issues";
    }

    // Dữ liệu một dòng trong bảng lô hàng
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
    ) {}
}