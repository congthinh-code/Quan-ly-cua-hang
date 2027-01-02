
package com.packagedfoodstore.sales;

import java.security.Principal;

import org.salespointframework.order.Order;
import org.salespointframework.order.OrderCompletionFailure;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.PathVariable;

import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.util.WebUtils;

import com.packagedfoodstore.common.InvalidInputException;
import com.packagedfoodstore.product.ProductService;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Các trang bán hàng: giỏ hàng, bán, đơn chờ thanh toán và lịch sử đơn.
 *
 * <p>Lớp này chỉ nhận yêu cầu và hiển thị thông báo, nghiệp vụ nằm ở
 * {@link SalesService}.
 */
@Controller
@RequestMapping("/sales")
public class SalesController {

    private final ProductService productService;
    private final SalesService salesService;

    public SalesController(
            ProductService productService,
            SalesService salesService) {

        this.productService = productService;
        this.salesService = salesService;
    }

    /** Trang bán hàng, tìm kiếm và lọc sản phẩm. */
    @GetMapping
    public String index(
            @RequestParam(name = "name", defaultValue = "")
            String name,

            @RequestParam(name = "category", defaultValue = "")
            String category,

            Model model) {

        // Tìm kiếm và lọc sản phẩm
        model.addAttribute(
            "products",
            productService.searchForSale(name, category)
        );

        // Mã sản phẩm, tra theo ID
        model.addAttribute("codes", productService.findCodes());

        // Lấy danh sách danh mục sản phẩm
        model.addAttribute(
            "categories",
            productService.findAllCategories()
        );

        // Giữ lại tên sản phẩm đang tìm kiếm
        model.addAttribute(
            "searchName",
            name
        );

        // Giữ lại danh mục đang được chọn
        model.addAttribute(
            "selectedCategory",
            category
        );

        // Lấy danh sách sản phẩm trong giỏ hàng
        model.addAttribute(
            "cartItems",
            salesService.getItems()
        );

        // Lấy tổng tiền giỏ hàng
        model.addAttribute(
            "cartTotal",
            salesService.getCart().getPrice()
        );

        // Số lượng còn bán được của từng sản phẩm
        model.addAttribute(
            "stock",
            salesService.getSellableQuantities()
        );

        // Lấy tổng số lượng sản phẩm
        model.addAttribute(
            "cartCount",
            salesService.getNumberOfItems()
        );

        return "sales/index";
    }

    /** Thêm sản phẩm vào giỏ hàng. */
    @PostMapping("/cart/add")
    public String addItem(
            @RequestParam String productId,
            @RequestParam(defaultValue = "1") long quantity,
            RedirectAttributes redirectAttributes) {

        try {

            salesService.addItem(productId, quantity);

            redirectAttributes.addFlashAttribute(
                "success",
                "Đã thêm sản phẩm vào giỏ hàng."
            );

        } catch (IllegalArgumentException ex) {

            redirectAttributes.addFlashAttribute(
                "error",
                ex.getMessage()
            );
        }

        return "redirect:/sales";
    }

    /** Xóa sản phẩm khỏi giỏ hàng. */
    @PostMapping("/cart/remove")
    public String removeItem(
            @RequestParam String cartItemId) {

        salesService.removeItem(cartItemId);

        return "redirect:/sales";
    }

    /** Xóa toàn bộ giỏ hàng. */
    @PostMapping("/cart/clear")
    public String clearCart() {

        salesService.clearCart();

        return "redirect:/sales";
    }

    /** Bán hàng trong một bước: tạo đơn, thu tiền, trừ kho và hoàn tất. */
    @PostMapping("/sell")
    public String sell(
            Principal principal,
            HttpServletRequest request,
            RedirectAttributes redirectAttributes) {

        try {

            Order order;

            synchronized (WebUtils.getSessionMutex(request.getSession())) {
                order = salesService.sell(principal.getName());
                salesService.clearCart();
            }

            redirectAttributes.addFlashAttribute(
                "success",
                "Bán hàng thành công."
            );

            return "redirect:/sales/orders/" + order.getId();

        } catch (RuntimeException ex) {

            redirectAttributes.addFlashAttribute(
                "error",
                "Không thể bán hàng: " + ex.getMessage()
            );

            return "redirect:/sales";
        }
    }

    /** Tạo đơn hàng chờ thanh toán. */
    @PostMapping("/checkout")
    public String checkout(
            Principal principal,
            HttpServletRequest request,
            RedirectAttributes redirectAttributes) {

        if (principal == null) {
            return "redirect:/login";
        }

        try {

            Order order;

            synchronized (WebUtils.getSessionMutex(request.getSession())) {
                order = salesService.createOrder(principal.getName());
                salesService.clearCart();
            }

            redirectAttributes.addFlashAttribute(
                "success",
                "Tạo đơn hàng thành công. Mã đơn hàng: "
                    + salesService.findOrderCodes()
                        .get(order.getId().toString())
            );

        } catch (RuntimeException ex) {

            redirectAttributes.addFlashAttribute(
                "error",
                "Không thể tạo đơn hàng: "
                    + ex.getMessage()
            );
        }

        return "redirect:/sales";
    }

    /** Lịch sử đơn hàng. */
    @GetMapping("/history")
    public String history(
            Principal principal,
            HttpServletRequest request,
            Model model) {

        if (principal == null) {
            return "redirect:/login";
        }

        var orders = salesService.getOrderHistory(
            principal.getName(),
            isAdmin(request)
        );

        model.addAttribute("orders", orders);

        model.addAttribute("orderCount", orders.size());

        return "sales/history";
    }

    /** Xem chi tiết đơn hàng. */
    @GetMapping("/orders/{orderId}")
    public String orderDetail(
            @PathVariable String orderId,
            Principal principal,
            HttpServletRequest request,
            Model model,
            RedirectAttributes redirectAttributes) {

        if (principal == null) {
            return "redirect:/login";
        }

        try {

            var order = salesService.getOrderDetail(
                orderId,
                principal.getName(),
                isAdmin(request)
            );

            model.addAttribute("order", order);

            return "sales/detail";

        } catch (IllegalArgumentException ex) {

            redirectAttributes.addFlashAttribute(
                "error",
                "Không tìm thấy đơn hàng hoặc "
                    + "không có quyền truy cập."
            );

            return "redirect:/sales/history";
        }
    }

    /** Xác nhận thanh toán tiền mặt. */
    @PostMapping("/orders/{orderId}/pay")
    public String payOrder(
            @PathVariable String orderId,
            Principal principal,
            HttpServletRequest request,
            RedirectAttributes redirectAttributes) {

        if (principal == null) {
            return "redirect:/login";
        }

        try {

            salesService.payOrder(
                orderId,
                principal.getName(),
                isAdmin(request)
            );

            redirectAttributes.addFlashAttribute(
                "success",
                "Xác nhận thanh toán tiền mặt thành công."
            );

        } catch (IllegalArgumentException ex) {

            redirectAttributes.addFlashAttribute(
                "error",
                "Không tìm thấy đơn hàng hoặc "
                    + "không có quyền truy cập."
            );

            return "redirect:/sales/history";

        } catch (IllegalStateException | InvalidInputException ex) {

            redirectAttributes.addFlashAttribute(
                "error",
                ex.getMessage()
            );

        } catch (RuntimeException ex) {

            org.slf4j.LoggerFactory
                .getLogger(SalesController.class)
                .error("Loi thanh toan don hang", ex);

            redirectAttributes.addFlashAttribute(
                "error",
                "Thanh toán không thành công. "
                    + "Vui lòng kiểm tra lại."
            );
        }

        return "redirect:/sales/orders/" + orderId;
    }

    /** Hủy đơn hàng chưa thanh toán: người đặt hoặc ADMIN. */
    @PostMapping("/orders/{orderId}/cancel")
    public String cancelOrder(
            @PathVariable String orderId,
            Principal principal,
            HttpServletRequest request,
            RedirectAttributes redirectAttributes) {

        try {

            salesService.cancelOrder(
                orderId,
                principal.getName(),
                isAdmin(request)
            );

            redirectAttributes.addFlashAttribute(
                "success",
                "Đã hủy đơn hàng."
            );

        } catch (IllegalArgumentException ex) {

            redirectAttributes.addFlashAttribute(
                "error",
                "Không tìm thấy đơn hàng hoặc "
                    + "không có quyền truy cập."
            );

            return "redirect:/sales/history";

        } catch (IllegalStateException ex) {

            redirectAttributes.addFlashAttribute(
                "error",
                ex.getMessage()
            );
        }

        return "redirect:/sales/orders/" + orderId;
    }

    /** Hoàn tất đơn hàng. */
    @PostMapping("/orders/{orderId}/complete")
    public String completeOrder(
            @PathVariable String orderId,
            Principal principal,
            HttpServletRequest request,
            RedirectAttributes redirectAttributes) {

        // Kiểm tra đăng nhập
        if (principal == null) {
            return "redirect:/login";
        }

        try {

            // Gọi nghiệp vụ hoàn tất đơn hàng
            salesService.completeOrder(
                orderId,
                principal.getName(),
                isAdmin(request)
            );

            redirectAttributes.addFlashAttribute(
                "success",
                "Hoàn tất đơn hàng thành công."
            );

        } catch (OrderCompletionFailure ex) {

            // Ghi log lỗi hoàn tất đơn hàng
            org.slf4j.LoggerFactory
                .getLogger(SalesController.class)
                .error("Loi hoan tat don hang", ex);

            redirectAttributes.addFlashAttribute(
                "error",
                "Không thể hoàn tất đơn hàng. "
                    + "Vui lòng kiểm tra số lượng tồn kho."
            );

        } catch (IllegalArgumentException ex) {

            redirectAttributes.addFlashAttribute(
                "error",
                "Không tìm thấy đơn hàng hoặc "
                    + "không có quyền truy cập."
            );

            return "redirect:/sales/history";

        } catch (IllegalStateException | InvalidInputException ex) {

            redirectAttributes.addFlashAttribute(
                "error",
                ex.getMessage()
            );

        } catch (RuntimeException ex) {

            org.slf4j.LoggerFactory
                .getLogger(SalesController.class)
                .error("Loi hoan tat don hang", ex);

            redirectAttributes.addFlashAttribute(
                "error",
                "Hoàn tất đơn hàng thất bại. "
                    + "Vui lòng kiểm tra lại."
            );
        }

        return "redirect:/sales/orders/" + orderId;
    }

    /** Cập nhật số lượng sản phẩm trong giỏ hàng. */
    @PostMapping("/cart/update")
    public String updateQuantity(
            @RequestParam String cartItemId,
            @RequestParam long quantity,
            RedirectAttributes redirectAttributes) {

        try {

            salesService.updateQuantity(
                cartItemId,
                quantity
            );

            redirectAttributes.addFlashAttribute(
                "success",
                "Cập nhật số lượng thành công."
            );

        } catch (IllegalArgumentException ex) {

            redirectAttributes.addFlashAttribute(
                "error",
                ex.getMessage()
            );

        } catch (RuntimeException ex) {

            org.slf4j.LoggerFactory
                .getLogger(SalesController.class)
                .error("Loi cap nhat so luong gio hang", ex);

            redirectAttributes.addFlashAttribute(
                "error",
                "Không thể cập nhật số lượng sản phẩm."
            );
        }

        return "redirect:/sales";
    }

    private static boolean isAdmin(HttpServletRequest request) {
        return request.isUserInRole("ADMIN");
    }
}
