package com.packagedfoodstore.account;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import org.salespointframework.useraccount.Password.UnencryptedPassword;
import org.salespointframework.useraccount.Role;
import org.salespointframework.useraccount.UserAccount;
import org.salespointframework.useraccount.UserAccountManagement;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.packagedfoodstore.common.InvalidInputException;
import com.packagedfoodstore.common.ResourceNotFoundException;

/**
 * Quản lý tài khoản nhân viên bán hàng.
 *
 * <p>Việc lưu tài khoản, mã hóa mật khẩu và chặn tài khoản bị khóa do
 * {@link UserAccountManagement} của Salespoint đảm nhiệm.
 */
@Service
@Transactional
public class AccountService {

    /** Quản lý cửa hàng. */
    public static final Role ADMIN = Role.of("ADMIN");

    /** Nhân viên bán hàng. */
    public static final Role STAFF = Role.of("STAFF");

    static final int MIN_PASSWORD_LENGTH = 6;
    static final int MAX_PASSWORD_LENGTH = 64;

    private final UserAccountManagement userAccountManagement;

    public AccountService(UserAccountManagement userAccountManagement) {
        this.userAccountManagement = userAccountManagement;
    }

    /** Mọi tài khoản, xếp theo tên đăng nhập. */
    @Transactional(readOnly = true)
    public List<AccountView> findAll() {
        return userAccountManagement.findAll().stream()
            .map(account -> new AccountView(
                account.getUsername(),
                account.getRoles().map(Role::getName)
                    .stream().sorted().toList(),
                account.isEnabled(),
                account.hasRole(STAFF)))
            .sorted(Comparator.comparing(AccountView::username))
            .toList();
    }

    /** Tạo tài khoản nhân viên bán hàng. */
    public UserAccount createStaff(String username, String password) {

        String validUsername = username == null
            ? "" : username.trim().toLowerCase(Locale.ROOT);

        if (!validUsername.matches("[a-z0-9._-]{3,50}")) {
            throw new InvalidInputException(
                "Tên đăng nhập dài 3 đến 50 ký tự, chỉ gồm chữ không dấu, "
                    + "số, dấu chấm, gạch dưới và gạch ngang");
        }

        if (password == null || password.isBlank()
                || password.length() < MIN_PASSWORD_LENGTH
                || password.length() > MAX_PASSWORD_LENGTH) {
            throw new InvalidInputException(
                "Mật khẩu phải dài từ " + MIN_PASSWORD_LENGTH
                    + " đến " + MAX_PASSWORD_LENGTH + " ký tự");
        }

        if (userAccountManagement.findByUsername(validUsername).isPresent()) {
            throw new InvalidInputException(
                "Tên đăng nhập đã tồn tại: " + validUsername);
        }

        return userAccountManagement.create(
            validUsername, UnencryptedPassword.of(password), STAFF);
    }

    /**
     * Khóa hoặc mở khóa tài khoản nhân viên. Không khóa được quản lý,
     * để cửa hàng luôn còn người quản trị.
     */
    public void setEnabled(String username, boolean enabled) {

        UserAccount account = userAccountManagement.findByUsername(username)
            .orElseThrow(() -> new ResourceNotFoundException(
                "Không tìm thấy tài khoản: " + username));

        if (!account.hasRole(STAFF)) {
            throw new InvalidInputException(
                "Chỉ khóa hoặc mở khóa được tài khoản nhân viên");
        }

        // Không gọi enable(): ở Salespoint 11.0.0 hàm này không lưu thay đổi
        account.setEnabled(enabled);
        userAccountManagement.save(account);
    }

    /** Một dòng trong bảng tài khoản, không chứa mật khẩu. */
    public record AccountView(
        String username,
        List<String> roles,
        boolean enabled,
        boolean staff
    ) {}
}
