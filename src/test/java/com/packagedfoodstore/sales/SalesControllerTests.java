package com.packagedfoodstore.sales;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.salespointframework.accountancy.Accountancy;
import org.salespointframework.accountancy.OrderPaymentEntry;
import org.salespointframework.order.Order;
import org.salespointframework.order.Order.OrderIdentifier;
import org.salespointframework.order.OrderManagement;
import org.salespointframework.order.OrderStatus;
import org.salespointframework.useraccount.Password.UnencryptedPassword;
import org.salespointframework.useraccount.Role;
import org.salespointframework.useraccount.UserAccountManagement;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.domain.Pageable;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.packagedfoodstore.common.ConflictException;
import com.packagedfoodstore.inventory.Batch;
import com.packagedfoodstore.inventory.BatchRepository;
import com.packagedfoodstore.inventory.BatchService;
import com.packagedfoodstore.inventory.StockIssueRepository;
import com.packagedfoodstore.product.ProductService;

// Kiểm tra cả luồng bán hàng: giỏ hàng, đơn hàng, thanh toán, trừ kho
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SalesControllerTests {

    private static final String STAFF = "sales-test-staff";
    private static final String OTHER = "sales-test-other";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ProductService productService;

    @Autowired
    private BatchRepository batchRepository;

    @Autowired
    private BatchService batchService;

    @Autowired
    private SalesService salesService;

    @Autowired
    private StockIssueRepository stockIssueRepository;

    @Autowired
    private OrderManagement<Order> orderManagement;

    @Autowired
    private Accountancy accountancy;

    @Autowired
    private UserAccountManagement userAccountManagement;

    private String productName;
    private String productId;
    private Batch batch;
    private MockHttpSession cart;

    // Mỗi test có sản phẩm riêng, giá 20.000 đồng, còn 5 trong kho
    @BeforeEach
    void setUp() {
        for (var username : List.of(STAFF, OTHER)) {
            if (userAccountManagement.findByUsername(username).isEmpty()) {
                userAccountManagement.create(
                        username,
                        UnencryptedPassword.of("test-only"),
                        Role.of("STAFF"));
            }
        }

        productName = "Bánh " + UUID.randomUUID();
        productId = productService.createProduct(
                productName, new BigDecimal("20000"), List.of("Bánh kẹo"))
            .getId().toString();
        batch = addBatch(5);
        cart = new MockHttpSession();
    }

    @Test
    void anonymousIsSentToLogin() throws Exception {
        mockMvc.perform(get("/sales"))
            .andExpect(redirectedUrl("/login"));
    }

    @Test
    void cartAddsUpdatesAndRemovesItems() throws Exception {
        add(2);
        add(1);
        page().andExpect(content().string(containsString("60.000 đ")));

        var itemId = cartItemId();
        mockMvc.perform(post("/sales/cart/update").session(cart)
                .with(admin()).with(csrf())
                .param("cartItemId", itemId).param("quantity", "4"))
            .andExpect(flash().attributeExists("success"));
        page().andExpect(content().string(containsString("80.000 đ")));

        mockMvc.perform(post("/sales/cart/update").session(cart)
                .with(admin()).with(csrf())
                .param("cartItemId", itemId).param("quantity", "0"))
            .andExpect(flash().attributeExists("error"));

        mockMvc.perform(post("/sales/cart/remove").session(cart)
                .with(admin()).with(csrf()).param("cartItemId", itemId));
        page().andExpect(content().string(containsString("Giỏ hàng đang trống")));
    }

    @Test
    void searchFiltersProductsAndShowsStock() throws Exception {
        mockMvc.perform(get("/sales").with(admin()).param("name", productName))
            .andExpect(content().string(containsString(">" + productName + "<")))
            .andExpect(content().string(containsString(">5</td>")));

        mockMvc.perform(get("/sales").with(admin())
                .param("name", "không có sản phẩm này"))
            .andExpect(content().string(
                    containsString("Không tìm thấy sản phẩm phù hợp")));
    }

    @Test
    void emptyCartCannotBeOrdered() throws Exception {
        checkout(admin())
            .andExpect(flash().attribute("error",
                    containsString("Giỏ hàng đang trống")));
    }

    @Test
    void soldOrderReducesStockExactlyOnce() throws Exception {
        var orderId = order(admin(), 3);
        assertThat(statusOf(orderId)).isEqualTo(OrderStatus.OPEN);

        // Chưa thanh toán thì chưa hoàn tất được
        act(orderId, "complete", admin())
            .andExpect(flash().attributeExists("error"));

        act(orderId, "pay", admin())
            .andExpect(flash().attributeExists("success"));
        assertThat(remaining()).isEqualTo(5);

        act(orderId, "complete", admin())
            .andExpect(flash().attributeExists("success"));
        assertThat(statusOf(orderId)).isEqualTo(OrderStatus.COMPLETED);
        assertThat(remaining()).isEqualTo(2);

        act(orderId, "complete", admin())
            .andExpect(flash().attributeExists("error"));
        assertThat(remaining()).isEqualTo(2);

        mockMvc.perform(get("/sales/orders/{id}", orderId).with(admin()))
            .andExpect(content().string(containsString("60.000 đ")))
            .andExpect(content().string(containsString("Đơn hàng đã hoàn tất.")));
    }

    @Test
    void orderBeyondStockIsRejectedAndCartIsKept() throws Exception {
        add(6);

        checkout(admin()).andExpect(flash().attribute("error",
                containsString(productName + " còn 5, đơn hàng cần 6")));

        page().andExpect(content().string(containsString("120.000 đ")));
    }

    @Test
    void expiredStockCannotBeSold() throws Exception {
        batchRepository.delete(batch);
        batchRepository.save(new Batch(
                productId, "HH-" + UUID.randomUUID(), LocalDate.now(),
                LocalDate.now().minusDays(30), LocalDate.now().minusDays(1), 5));
        add(1);

        checkout(admin()).andExpect(flash().attribute("error",
                containsString("còn 0")));
    }

    @Test
    void paidOrderReservesStock() throws Exception {
        var first = order(admin(), 3);
        var second = order(admin(), 3);

        act(first, "pay", admin())
            .andExpect(flash().attributeExists("success"));

        // Còn 5 nhưng 3 đã dành cho đơn đầu, nên không được thu tiền đơn sau
        act(second, "pay", admin()).andExpect(flash().attribute("error",
                containsString("còn 2, đơn hàng cần 3")));
        assertThat(statusOf(second)).isEqualTo(OrderStatus.OPEN);

        act(first, "complete", admin())
            .andExpect(flash().attributeExists("success"));
    }

    @Test
    void concurrentPaymentsNeverOversell() throws Exception {
        var orders = List.of(
                order(admin(), 3), order(admin(), 3), order(admin(), 3));

        runTogether(orders.stream()
            .map(id -> (Callable<?>) () -> act(id, "pay", admin()))
            .toList());

        assertThat(orders).extracting(this::statusOf)
            .containsExactlyInAnyOrder(
                OrderStatus.PAID, OrderStatus.OPEN, OrderStatus.OPEN);
    }

    @Test
    void payingTwiceTogetherRecordsOnePayment() throws Exception {
        var orderId = order(admin(), 1);
        Callable<?> pay = () -> act(orderId, "pay", admin());

        runTogether(List.of(pay, pay, pay));

        var order = orderManagement.get(OrderIdentifier.of(orderId)).orElseThrow();
        assertThat(accountancy.findAll(OrderPaymentEntry.class).stream()
            .filter(entry -> entry.belongsTo(order))).hasSize(1);
    }

    @Test
    void failedCompletionKeepsOrderPaidAndExplainsWhy() throws Exception {
        var orderId = order(admin(), 3);
        act(orderId, "pay", admin());
        // Hàng bị xuất thủ công sau khi đã thu tiền
        batchService.issueStock(productId, 4, null);

        act(orderId, "complete", admin()).andExpect(flash().attribute("error",
                containsString("Không đủ hàng trong kho")));

        assertThat(statusOf(orderId)).isEqualTo(OrderStatus.PAID);
        assertThat(remaining()).isEqualTo(1);
        assertThat(stockIssueRepository.existsByOrderId(orderId)).isFalse();

        // Nhập thêm hàng thì hoàn tất được
        addBatch(5);
        act(orderId, "complete", admin())
            .andExpect(flash().attributeExists("success"));
    }

    // Trang kho hiện mã dễ đọc, dữ liệu đã lưu vẫn giữ ID đầy đủ
    @Test
    void stockIssuePagesShowShortOrderCode() throws Exception {
        var orderId = order(admin(), 1);
        act(orderId, "pay", admin());
        act(orderId, "complete", admin());

        var code = salesService.findOrderCodes().get(orderId);

        for (var page : List.of(
                "/inventory/issue-history",
                "/inventory/batches/" + batch.getId() + "/detail")) {

            mockMvc.perform(get(page).with(admin()).accept("text/html"))
                .andExpect(status().isOk())
                .andExpect(content().string(
                        containsString("cho đơn hàng " + code + "<")))
                .andExpect(content().string(not(containsString(orderId))));
        }

        assertThat(stockIssueRepository.existsByOrderId(orderId)).isTrue();
        assertThat(batchService.findIssuesOfBatch(batch.getId()))
            .singleElement()
            .satisfies(issue -> assertThat(issue.note()).endsWith(orderId));
    }

    @Test
    void staffCancelsOwnUnpaidOrder() throws Exception {
        var orderId = order(staff(STAFF), 2);

        mockMvc.perform(get("/sales/orders/{id}", orderId)
                .with(staff(STAFF)))
            .andExpect(content().string(containsString("Hủy đơn hàng")))
            .andExpect(content().string(
                    containsString("/pay\"")));

        act(orderId, "cancel", staff(STAFF))
            .andExpect(flash().attribute("success", "Đã hủy đơn hàng."));

        assertThat(statusOf(orderId)).isEqualTo(OrderStatus.CANCELED);
        assertThat(remaining()).isEqualTo(5);

        // Đơn đã hủy không thanh toán được
        act(orderId, "pay", admin())
            .andExpect(flash().attributeExists("error"));
        assertThat(statusOf(orderId)).isEqualTo(OrderStatus.CANCELED);
    }

    @Test
    void paidOrderCannotBeCanceled() throws Exception {
        var orderId = order(admin(), 1);
        act(orderId, "pay", admin());

        act(orderId, "cancel", admin()).andExpect(flash().attribute("error",
                "Chỉ được hủy đơn hàng chưa thanh toán."));

        assertThat(statusOf(orderId)).isEqualTo(OrderStatus.PAID);
    }

    @Test
    void staffCannotTouchOrdersOfOthers() throws Exception {
        var orderId = order(staff(STAFF), 1);

        mockMvc.perform(get("/sales/orders/{id}", orderId).with(staff(OTHER)))
            .andExpect(redirectedUrl("/sales/history"));
        mockMvc.perform(get("/sales/history").with(staff(OTHER)))
            .andExpect(content().string(not(containsString(orderId))));
        act(orderId, "cancel", staff(OTHER))
            .andExpect(flash().attributeExists("error"));
        act(orderId, "pay", staff(OTHER))
            .andExpect(flash().attributeExists("error"));

        assertThat(statusOf(orderId)).isEqualTo(OrderStatus.OPEN);
    }

    @Test
    void adminHandlesOrdersOfEveryStaff() throws Exception {
        var orderId = order(staff(STAFF), 2);

        mockMvc.perform(get("/sales/history").with(admin()))
            .andExpect(content().string(containsString(orderId)))
            .andExpect(content().string(containsString(STAFF)));

        act(orderId, "pay", admin())
            .andExpect(flash().attributeExists("success"));
        act(orderId, "complete", admin())
            .andExpect(flash().attributeExists("success"));
        assertThat(remaining()).isEqualTo(3);
    }

    @Test
    void productUsedInAnyOrderCannotBeDeleted() throws Exception {
        var orderId = order(admin(), 5);
        batchService.issueStock(productId, 5, null);

        assertThatExceptionOfType(ConflictException.class)
            .isThrownBy(() -> productService.deleteProduct(productId))
            .withMessageContaining("đã có trong đơn hàng");

        // Kể cả đơn đã hủy, để lịch sử luôn đối chiếu được
        act(orderId, "cancel", admin());
        assertThatExceptionOfType(ConflictException.class)
            .isThrownBy(() -> productService.deleteProduct(productId));

        // Ngừng kinh doanh, đổi tên và giá thì đơn cũ vẫn giữ tên lúc bán
        productService.updateProduct(productId, "Tên đã đổi",
                new BigDecimal("99000"), List.of());
        productService.discontinue(productId);
        mockMvc.perform(get("/sales/orders/{id}", orderId).with(admin()))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString(productName)));
    }

    @Test
    void staffSellsInOneStep() throws Exception {
        add(staff(STAFF), 3);
        var code = productService.findSaleInfo(productId)
            .orElseThrow().getCode();

        var url = sell(staff(STAFF))
            .andExpect(flash().attribute("success", "Bán hàng thành công."))
            .andReturn().getResponse().getRedirectedUrl();
        var orderId = url.substring(url.lastIndexOf('/') + 1);

        assertThat(statusOf(orderId)).isEqualTo(OrderStatus.COMPLETED);
        assertThat(remaining()).isEqualTo(2);
        assertThat(stockIssueRepository.existsByOrderId(orderId)).isTrue();
        page().andExpect(content().string(containsString("Giỏ hàng đang trống")));

        mockMvc.perform(get(url).with(staff(STAFF)))
            .andExpect(content().string(containsString("60.000 đ")))
            .andExpect(content().string(containsString(code)));
        mockMvc.perform(get("/sales/history").with(staff(STAFF)))
            .andExpect(content().string(containsString(orderId)));
    }

    @Test
    void rejectedSaleLeavesNoOrderAndNoStockChange() throws Exception {
        add(staff(STAFF), 6);
        long orders = orderCount();

        sell(staff(STAFF)).andExpect(redirectedUrl("/sales"))
            .andExpect(flash().attribute("error",
                containsString(productName + " còn 5, đơn hàng cần 6")));

        assertThat(orderCount()).isEqualTo(orders);
        assertThat(remaining()).isEqualTo(5);
        page().andExpect(content().string(containsString("120.000 đ")));
    }

    @Test
    void concurrentSalesNeverOversell() throws Exception {
        // Mỗi nhân viên một giỏ, cùng muốn mua 3 trong 5 sản phẩm còn lại
        var tasks = new ArrayList<Callable<?>>();
        for (int i = 0; i < 3; i++) {
            cart = new MockHttpSession();
            add(staff(STAFF), 3);
            var session = cart;
            tasks.add(() -> mockMvc.perform(post("/sales/sell")
                    .session(session).with(staff(STAFF)).with(csrf())));
        }
        long orders = orderCount();

        runTogether(tasks);

        assertThat(orderCount()).isEqualTo(orders + 1);
        assertThat(remaining()).isEqualTo(2);
    }

    @Test
    void clickingSellTwiceCreatesOneOrder() throws Exception {
        add(staff(STAFF), 1);
        long orders = orderCount();
        Callable<?> click = () -> sell(staff(STAFF));

        runTogether(List.of(click, click));

        assertThat(orderCount()).isEqualTo(orders + 1);
        assertThat(remaining()).isEqualTo(4);
    }

    @Test
    void changedPriceStopsSaleAndUpdatesCart() throws Exception {
        add(staff(STAFF), 2);
        productService.updateProduct(productId, productName,
                new BigDecimal("25000"), List.of());
        long orders = orderCount();

        sell(staff(STAFF)).andExpect(flash().attribute("error",
                containsString("đổi từ 20.000 đ thành 25.000 đ")));
        assertThat(orderCount()).isEqualTo(orders);
        assertThat(remaining()).isEqualTo(5);
        page().andExpect(content().string(containsString("50.000 đ")));

        // Nhân viên đã thấy giá mới, xác nhận lại thì bán được
        sell(staff(STAFF)).andExpect(flash().attributeExists("success"));
        assertThat(remaining()).isEqualTo(3);
    }

    @Test
    void waitingOrderKeepsPriceOfItsCreation() throws Exception {
        var orderId = order(staff(STAFF), 2);
        productService.updateProduct(productId, productName,
                new BigDecimal("25000"), List.of());

        act(orderId, "pay", staff(STAFF))
            .andExpect(flash().attributeExists("success"));
        act(orderId, "complete", staff(STAFF))
            .andExpect(flash().attributeExists("success"));

        mockMvc.perform(get("/sales/orders/{id}", orderId).with(staff(STAFF)))
            .andExpect(content().string(containsString("40.000 đ")));
    }

    @Test
    void discontinuedProductCannotBeSold() throws Exception {
        var waiting = order(staff(STAFF), 1);
        cart = new MockHttpSession();
        add(staff(STAFF), 1);
        productService.discontinue(productId);

        // Đang nằm trong giỏ thì bị bỏ ra
        sell(staff(STAFF)).andExpect(flash().attribute("error",
                containsString("đã ngừng kinh doanh và được bỏ khỏi giỏ hàng")));
        page().andExpect(content().string(containsString("Giỏ hàng đang trống")))
            .andExpect(content().string(not(containsString(productName))));

        // Không thêm lại được, đơn chờ không thu tiền được
        mockMvc.perform(post("/sales/cart/add").session(cart)
                .with(staff(STAFF)).with(csrf()).param("productId", productId))
            .andExpect(flash().attribute("error",
                    containsString("Sản phẩm đã ngừng kinh doanh")));
        act(waiting, "pay", staff(STAFF)).andExpect(flash().attribute("error",
                containsString("Sản phẩm đã ngừng kinh doanh")));
        assertThat(statusOf(waiting)).isEqualTo(OrderStatus.OPEN);
        assertThat(remaining()).isEqualTo(5);
    }

    @Test
    void findsProductByCodeOnSalesPage() throws Exception {
        var code = productService.findSaleInfo(productId)
            .orElseThrow().getCode();

        mockMvc.perform(get("/sales").with(staff(STAFF)).param("name", code))
            .andExpect(content().string(containsString(">" + code + "<")))
            .andExpect(content().string(containsString(productName)));
    }

    @Test
    void otherRolesCannotSell() throws Exception {
        mockMvc.perform(get("/sales").with(user("khach").roles("CUSTOMER")))
            .andExpect(status().isForbidden());
        mockMvc.perform(post("/sales/sell")
                .with(user("khach").roles("CUSTOMER")).with(csrf()))
            .andExpect(status().isForbidden());
    }

    private ResultActions sell(RequestPostProcessor account) throws Exception {
        return mockMvc.perform(post("/sales/sell").session(cart)
                .with(account).with(csrf()));
    }

    private long orderCount() {
        return orderManagement.findAll(Pageable.unpaged()).stream().count();
    }

    private void add(long quantity) throws Exception {
        add(admin(), quantity);
    }

    private void add(RequestPostProcessor account, long quantity)
            throws Exception {

        mockMvc.perform(post("/sales/cart/add").session(cart)
                .with(account).with(csrf())
                .param("productId", productId)
                .param("quantity", String.valueOf(quantity)))
            .andExpect(flash().attributeExists("success"));
    }

    private ResultActions checkout(RequestPostProcessor account)
            throws Exception {

        return mockMvc.perform(post("/sales/checkout").session(cart)
                .with(account).with(csrf()));
    }

    // Tạo một đơn và trả về ID đơn hàng, tra từ mã DH-... trong thông báo
    private String order(RequestPostProcessor account, long quantity)
            throws Exception {

        cart = new MockHttpSession();
        add(account, quantity);

        var message = (String) checkout(account)
            .andExpect(flash().attributeExists("success"))
            .andReturn().getFlashMap().get("success");

        var code = message.substring(message.lastIndexOf(' ') + 1);
        assertThat(code).matches("DH-\\d{3,}");

        return salesService.findOrderCodes().entrySet().stream()
            .filter(entry -> entry.getValue().equals(code))
            .findFirst().orElseThrow()
            .getKey();
    }

    private ResultActions act(
            String orderId, String action, RequestPostProcessor account)
            throws Exception {

        return mockMvc.perform(post("/sales/orders/{id}/{action}", orderId, action)
                .with(account).with(csrf()));
    }

    private ResultActions page() throws Exception {
        return mockMvc.perform(get("/sales").session(cart).with(admin()))
            .andExpect(status().isOk());
    }

    private String cartItemId() throws Exception {
        var html = page().andReturn().getResponse().getContentAsString();
        var matcher = Pattern
            .compile("name=\"cartItemId\"\\s+value=\"([^\"]+)\"").matcher(html);

        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }

    private static void runTogether(List<? extends Callable<?>> tasks)
            throws Exception {

        try (var executor = Executors.newFixedThreadPool(tasks.size())) {
            var results = new ArrayList<java.util.concurrent.Future<?>>();
            tasks.forEach(task -> results.add(executor.submit(task)));

            for (var result : results) {
                result.get();
            }
        }
    }

    private Batch addBatch(long quantity) {
        return batchRepository.save(new Batch(
                productId, "BH-" + UUID.randomUUID(), LocalDate.now(),
                LocalDate.now().minusDays(1), LocalDate.now().plusDays(30),
                quantity));
    }

    private long remaining() {
        return batchService.getBatchById(batch.getId()).getRemainingQuantity();
    }

    private OrderStatus statusOf(String orderId) {
        return orderManagement.get(OrderIdentifier.of(orderId))
            .orElseThrow().getOrderStatus();
    }

    private static RequestPostProcessor admin() {
        return user("admin").roles("ADMIN");
    }

    private static RequestPostProcessor staff(String username) {
        return user(username).roles("STAFF");
    }
}
