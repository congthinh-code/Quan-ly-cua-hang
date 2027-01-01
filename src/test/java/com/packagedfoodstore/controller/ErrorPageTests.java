package com.packagedfoodstore.controller;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.RequestDispatcher;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ErrorPageTests {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void forbiddenPageUsesSharedLayout() throws Exception {
        mockMvc.perform(errorPage(403).with(user("khach").roles("CUSTOMER")))
            .andExpect(status().isForbidden())
            .andExpect(view().name("error/403"))
            .andExpect(content().string(containsString("Không có quyền truy cập")))
            .andExpect(content().string(containsString("Đăng xuất")));
    }

    @Test
    void notFoundPageUsesSharedLayout() throws Exception {
        mockMvc.perform(errorPage(404))
            .andExpect(status().isNotFound())
            .andExpect(view().name("error/404"))
            .andExpect(content().string(containsString("Không tìm thấy trang")))
            .andExpect(content().string(containsString("Đăng nhập")));
    }

    @Test
    void serverErrorPageUsesSharedLayout() throws Exception {
        mockMvc.perform(errorPage(500))
            .andExpect(status().isInternalServerError())
            .andExpect(view().name("error/500"))
            .andExpect(content().string(containsString("Hệ thống gặp lỗi")));
    }

    @Test
    void deniedWebPageDoesNotReturnApiJson() throws Exception {
        // Nội dung rỗng nghĩa là để máy chủ hiện trang error/403
        mockMvc.perform(get("/admin/products/new")
                .with(user("khach").roles("CUSTOMER")))
            .andExpect(status().isForbidden())
            .andExpect(content().string(""));
    }

    // MockMvc không tự chuyển sang /error như máy chủ thật,
    // nên gửi thẳng yêu cầu mà máy chủ sẽ tạo ra khi có lỗi
    private static MockHttpServletRequestBuilder errorPage(int status) {
        return get("/error")
            .accept(MediaType.TEXT_HTML)
            .requestAttr(RequestDispatcher.ERROR_STATUS_CODE, status)
            .with(request -> {
                request.setDispatcherType(DispatcherType.ERROR);
                return request;
            });
    }
}
