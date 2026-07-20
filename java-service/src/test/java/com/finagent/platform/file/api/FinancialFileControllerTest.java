package com.finagent.platform.file.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.finagent.platform.auth.service.AuthenticatedActor;
import com.finagent.platform.common.api.GlobalExceptionHandler;
import com.finagent.platform.config.SecurityConfig;
import com.finagent.platform.file.service.FileQueryService;
import com.finagent.platform.file.service.FileUploadAttemptService;
import com.finagent.platform.file.service.FileUploadService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(FinancialFileController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class FinancialFileControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private FileUploadService uploadService;

    @MockitoBean
    private FileQueryService queryService;

    @MockitoBean
    private FileUploadAttemptService attemptService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    void shouldUploadWithFileUploadPermission() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "finance.xlsx",
                "application/octet-stream",
                "content".getBytes());
        FileUploadResponse response = new FileUploadResponse(
                40L,
                20L,
                30L,
                1,
                "finance.xlsx",
                "abc123",
                7,
                "application/octet-stream");
        when(uploadService.createFile(
                eq(new AuthenticatedActor(100L, 10L)),
                any())).thenReturn(response);

        mockMvc.perform(multipart("/api/v1/files")
                        .file(file)
                        .with(jwt().jwt(token -> token
                                        .subject("100")
                                        .claim("organization_id", 10L))
                                .authorities(new SimpleGrantedAuthority(
                                        "file:upload"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.uploadAttemptId").value(40))
                .andExpect(jsonPath("$.fileId").value(20))
                .andExpect(jsonPath("$.versionNumber").value(1));
    }

    @Test
    void shouldRejectUploadWithoutFileUploadPermission() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "finance.xlsx",
                "application/octet-stream",
                "content".getBytes());

        mockMvc.perform(multipart("/api/v1/files")
                        .file(file)
                        .with(jwt().jwt(token -> token
                                        .subject("100")
                                        .claim("organization_id", 10L))
                                .authorities(new SimpleGrantedAuthority(
                                        "file:read"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void shouldListFilesWithReadPermission() throws Exception {
        when(queryService.listFiles(
                new AuthenticatedActor(100L, 10L)))
                .thenReturn(List.of());

        mockMvc.perform(get("/api/v1/files")
                        .with(jwt().jwt(token -> token
                                        .subject("100")
                                        .claim("organization_id", 10L))
                                .authorities(new SimpleGrantedAuthority(
                                        "file:read"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void shouldRejectAnonymousFileAccess() throws Exception {
        mockMvc.perform(get("/api/v1/files"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }
}
