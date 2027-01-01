# Packaged Food Store

Hệ thống quản lý cửa hàng thực phẩm đóng gói: sản phẩm, kho theo lô và hạn sử
dụng, bán hàng. Xây dựng trên Spring Boot 4.1 và Salespoint Framework 11.

## Chạy ứng dụng

1. Cài JDK 25 và SQL Server 2019 trở lên (cổng 1433).
2. Thiết lập database và biến môi trường theo
   [docs/database-setup.md](docs/database-setup.md).
3. Chạy `PackagedFoodStoreApplication` trong Eclipse.
4. Mở <http://localhost:8080> và đăng nhập bằng tài khoản ADMIN đã khai báo.

Test dùng H2 trong bộ nhớ, không kết nối SQL Server. Trong Eclipse: chuột phải
vào project > Run As > JUnit Test.

## Luồng demo

1. **Sản phẩm** > Thêm sản phẩm.
2. **Quản lý kho** > Nhập kho: nhập hai lô cùng sản phẩm, hạn sử dụng khác nhau.
3. **Bán hàng**: thêm vào giỏ, tạo đơn, xác nhận thanh toán, hoàn tất đơn.
4. **Quản lý kho** > Danh sách lô hàng: lô gần hết hạn bị trừ trước.

## Phần dùng của Salespoint và phần tự viết

| Module | Dùng của Salespoint | Tự viết và lý do |
|---|---|---|
| Sản phẩm | `Product`, `Catalog` | Kiểm tra dữ liệu, tìm không dấu |
| Kho | Không dùng `Inventory` để trừ kho | `Batch` và phiếu xuất: Salespoint không quản lý hạn sử dụng theo lô và FEFO. Đã tắt cập nhật kho của Salespoint (`salespoint.inventory.disable-updates=true`) để không trừ kho hai lần |
| Bán hàng | `Cart`, `Order`, `OrderManagement`, `Cash` | Kiểm tra tồn kho theo lô, định dạng tiền VND |
| Tài khoản | `UserAccountManagement`, `Role` | Tạo tài khoản ADMIN khi khởi động |

Hướng dẫn cho module khác: [docs/product-lookup.md](docs/product-lookup.md).
