package com.nqt.manage.interfaceadapters.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.nqt.manage.usecase.dto.SeedUsersReportResponseDTO;
import com.nqt.manage.usecase.dto.SeedUsersRequestDTO;
import com.nqt.manage.usecase.service.AutomationSeedService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;

@Slf4j
@Tag(name = "Manage - Automation (Admin)", description = "Tự động hóa quy trình người dùng (Đăng ký bỏ qua OTP, Onboarding động, Mua gói cước & Nạp Ruby)")
@RestController
@RequestMapping("/api/manage/automation")
@RequiredArgsConstructor
public class AdminAutomationController {

    private final AutomationSeedService automationSeedService;

    @Operation(
            summary = "Tự động hóa toàn bộ quy trình người dùng từ danh sách email",
            description = "Đầu vào có thể là mảng JSON thuần `[\"email1@gmail.com\", \"email2@...\"]` hoặc Object `{\"emails\": [...], \"defaultPassword\": \"User@123\", \"simulatePurchase\": true}`.\n" +
                    "Hệ thống sẽ:\n" +
                    "1. Quét kiểm tra trùng lặp trên DB server VPS 42.96.2.76, nếu có rồi sẽ bỏ qua.\n" +
                    "2. Tự động đăng ký và kích hoạt verified trực tiếp không gửi mail rác qua SMTP.\n" +
                    "3. Tự động hoàn thành khảo sát Onboarding với 60 task phong phú sinh ngẫu nhiên từ kho DynamicTaskPool (không nghẽn Groq).\n" +
                    "4. Tự động kích hoạt mua gói cước (45% Basic, 30% Gold, 25% Premium) và nạp Ruby mua vật phẩm để hiển thị số liệu Dashboard đầy đủ.",
            responses = {
                    @ApiResponse(
                            responseCode = "200",
                            description = "Báo cáo tổng kết toàn bộ quá trình tự động hóa",
                            content = @Content(schema = @Schema(implementation = SeedUsersReportResponseDTO.class))
                    )
            }
    )
    @PostMapping("/seed-users")
    public ResponseEntity<SeedUsersReportResponseDTO> seedUsers(
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    description = "Danh sách email (dạng mảng JSON hoặc Object cấu hình)",
                    required = true,
                    content = @Content(schema = @Schema(implementation = SeedUsersRequestDTO.class))
            )
            @RequestBody JsonNode rootNode) {

        List<String> emails = new ArrayList<>();
        String defaultPassword = "User@123";
        Boolean simulatePurchase = true;

        if (rootNode.isArray()) {
            for (JsonNode item : rootNode) {
                if (item.isTextual() && !item.asText().isBlank()) {
                    emails.add(item.asText().trim());
                }
            }
        } else if (rootNode.isObject()) {
            JsonNode emailsNode = rootNode.get("emails");
            if (emailsNode != null && emailsNode.isArray()) {
                for (JsonNode item : emailsNode) {
                    if (item.isTextual() && !item.asText().isBlank()) {
                        emails.add(item.asText().trim());
                    }
                }
            }
            if (rootNode.hasNonNull("defaultPassword")) {
                defaultPassword = rootNode.get("defaultPassword").asText();
            }
            if (rootNode.hasNonNull("simulatePurchase")) {
                simulatePurchase = rootNode.get("simulatePurchase").asBoolean();
            }
        }

        log.info("Nhận yêu cầu tự động hóa cho {} email, simulatePurchase={}", emails.size(), simulatePurchase);
        SeedUsersReportResponseDTO report = automationSeedService.executeSeed(emails, defaultPassword, simulatePurchase);
        return ResponseEntity.ok(report);
    }
}
