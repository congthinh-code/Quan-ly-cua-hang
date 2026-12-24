package com.packagedfoodstore.common;

import static org.mockito.Mockito.doThrow;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.packagedfoodstore.product.ProductService;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ApiExceptionHandlerTests {

    @Autowired
    private MockMvc mockMvc;

    // ProductService thật, chỉ giả lập lỗi ở những test cần thiết
    @MockitoSpyBean
    private ProductService productService;

    @Test
    void invalidProductReturns400() throws Exception {
        createProduct("{\"name\": \" \", \"price\": 15000}")
            .andExpect(status().isBadRequest())
            .andExpect(content().contentTypeCompatibleWith(
                    MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.detail")
                    .value("Tên sản phẩm không được để trống"));
    }

    @Test
    void malformedJsonReturns400() throws Exception {
        createProduct("{\"name\": \"Bánh\", \"price\": \"abc\"}")
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.detail")
                    .value("Nội dung JSON không hợp lệ"));
    }

    @Test
    void missingResourceReturns404() throws Exception {
        doThrow(new ResourceNotFoundException("Không tìm thấy"))
            .when(productService).findAll();

        mockMvc.perform(get("/products"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.detail").value("Không tìm thấy"));
    }

    @Test
    void unexpectedErrorReturns500WithoutInternalDetails() throws Exception {
        doThrow(new IllegalStateException("chi tiết nội bộ"))
            .when(productService).findAll();

        mockMvc.perform(get("/products"))
            .andExpect(status().isInternalServerError())
            .andExpect(jsonPath("$.detail")
                    .value("Hệ thống gặp lỗi, vui lòng thử lại sau"));
    }

    @Test
    void accessDeniedIsLeftToSpringSecurity() throws Exception {
        doThrow(new AccessDeniedException("denied"))
            .when(productService).findAll();

        mockMvc.perform(get("/products").with(user("khach").roles("CUSTOMER")))
            .andExpect(status().isForbidden());
    }

    private ResultActions createProduct(String json) throws Exception {
        return mockMvc.perform(post("/products")
                .with(user("admin").roles("ADMIN")).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }
}