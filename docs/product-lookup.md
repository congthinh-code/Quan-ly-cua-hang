# Tra cứu và sử dụng sản phẩm từ module khác

Module kho và bán hàng luôn đi qua `ProductService`, không gọi thẳng
`ProductRepository` và không tạo entity sản phẩm riêng. Sản phẩm là lớp
`org.salespointframework.catalog.Product` có sẵn của Salespoint.

## Các hàm dùng chung

| Hàm | Kết quả |
|---|---|
| `getById(id)` | Sản phẩm; báo `ResourceNotFoundException` (404) nếu không có |
| `findById(id)` | `Optional<Product>`, dùng khi sản phẩm có thể đã bị xóa |
| `findAll()` | Toàn bộ sản phẩm |
| `search(nameOrCode, category)` | Tìm theo tên (không phân biệt dấu, chữ hoa) hoặc mã, và danh mục; để trống thì bỏ qua |
| `searchForSale(nameOrCode, category)` | Như trên nhưng chỉ lấy sản phẩm đang bán |
| `isActive(id)` | `false` khi sản phẩm đã ngừng kinh doanh |
| `findCodes()` | Mã của mọi sản phẩm, tra theo ID |
| `findAllCategories()` | Các danh mục đang có sản phẩm |

Ví dụ:

```java
Product product = productService.getById(productId);
String id = product.getId().toString();
```

ID sản phẩm là chuỗi UUID. Lô hàng và đơn hàng lưu ID này để liên kết với
sản phẩm. Mã ngắn như `SP001` dành cho người dùng, lưu cùng trạng thái trong
bảng `product_sale_info`.

## Ngừng kinh doanh và xóa

`discontinue(id)` là cách ngừng kinh doanh: sản phẩm vẫn xem được, đơn cũ còn
nguyên, nhưng không bán và không nhập thêm. `resume(id)` để bán lại.

`deleteProduct(id)` chỉ dành cho sản phẩm tạo nhầm. Module nào đang dùng sản
phẩm thì cài đặt `ProductDeletionGuard` để từ chối:

```java
@Component
class MyGuard implements ProductDeletionGuard {
    public Optional<String> reasonNotToDelete(Product product) {
        // trả về lý do, hoặc Optional.empty() nếu xóa được
    }
}
```

`ProductService` tự tìm mọi lớp cài đặt interface này. Người dùng thấy lý do
trên trang xóa, còn API trả về 409.
