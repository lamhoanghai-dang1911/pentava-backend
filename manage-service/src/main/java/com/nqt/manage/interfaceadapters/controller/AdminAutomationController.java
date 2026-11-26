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
            summary = "Tự động hóa toàn bộ quy trình người dùng từ danh sách email và tên",
            description = "Đầu vào có thể là:\n" +
                    "1. Mảng đối tượng kèm tên: `[{\"email\": \"a@gmail.com\", \"name\": \"Nguyễn Văn A\"}, ...]`\n" +
                    "2. Hoặc Object cấu hình: `{\"users\": [...], \"spreadDays\": 14, \"simulatePurchase\": true}`.\n" +
                    "Hệ thống sẽ:\n" +
                    "1. Quét kiểm tra trùng lặp trên DB server VPS 42.96.2.76, nếu có rồi sẽ bỏ qua.\n" +
                    "2. Tự động đăng ký và kích hoạt verified trực tiếp không gửi mail rác qua SMTP.\n" +
                    "3. Tự động hoàn thành khảo sát Onboarding với 60 task phong phú sinh ngẫu nhiên từ kho DynamicTaskPool (không nghẽn Groq).\n" +
                    "4. Tự động kích hoạt mua gói cước (45% Basic, 30% Gold, 25% Premium) và nạp Ruby mua vật phẩm.\n" +
                    "5. XÁO TRỘN XEN KẼ các hành động và RẢI RÁC TRONG 14 NGÀY QUA theo các khung giờ sinh hoạt tự nhiên của con người để Dashboard chân thực tuyệt đối.",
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
                    description = "Danh sách email và tên người dùng (dạng mảng JSON hoặc Object cấu hình)",
                    required = true,
                    content = @Content(schema = @Schema(implementation = SeedUsersRequestDTO.class))
            )
            @RequestBody JsonNode rootNode) {

        List<com.nqt.manage.usecase.dto.SeedUserItemDTO> userItems = new ArrayList<>();
        String defaultPassword = "User@123";
        Boolean simulatePurchase = true;
        Integer spreadDays = 14;

        if (rootNode.isArray()) {
            for (JsonNode item : rootNode) {
                if (item.isTextual() && !item.asText().isBlank()) {
                    userItems.add(com.nqt.manage.usecase.dto.SeedUserItemDTO.builder().email(item.asText().trim()).build());
                } else if (item.isObject() && item.hasNonNull("email")) {
                    String email = item.get("email").asText().trim();
                    String name = item.hasNonNull("name") ? item.get("name").asText().trim() : null;
                    if (!email.isBlank()) {
                        userItems.add(com.nqt.manage.usecase.dto.SeedUserItemDTO.builder().email(email).name(name).build());
                    }
                }
            }
        } else if (rootNode.isObject()) {
            if (rootNode.hasNonNull("users") && rootNode.get("users").isArray()) {
                for (JsonNode item : rootNode.get("users")) {
                    if (item.isObject() && item.hasNonNull("email")) {
                        String email = item.get("email").asText().trim();
                        String name = item.hasNonNull("name") ? item.get("name").asText().trim() : null;
                        if (!email.isBlank()) {
                            userItems.add(com.nqt.manage.usecase.dto.SeedUserItemDTO.builder().email(email).name(name).build());
                        }
                    } else if (item.isTextual() && !item.asText().isBlank()) {
                        userItems.add(com.nqt.manage.usecase.dto.SeedUserItemDTO.builder().email(item.asText().trim()).build());
                    }
                }
            } else if (rootNode.hasNonNull("emails") && rootNode.get("emails").isArray()) {
                for (JsonNode item : rootNode.get("emails")) {
                    if (item.isTextual() && !item.asText().isBlank()) {
                        userItems.add(com.nqt.manage.usecase.dto.SeedUserItemDTO.builder().email(item.asText().trim()).build());
                    }
                }
            }

            if (rootNode.hasNonNull("defaultPassword")) {
                defaultPassword = rootNode.get("defaultPassword").asText();
            }
            if (rootNode.hasNonNull("simulatePurchase")) {
                simulatePurchase = rootNode.get("simulatePurchase").asBoolean();
            }
            if (rootNode.hasNonNull("spreadDays")) {
                spreadDays = rootNode.get("spreadDays").asInt(14);
            }
        }

        log.info("Nhận yêu cầu tự động hóa cho {} user, spreadDays={}, simulatePurchase={}",
                userItems.size(), spreadDays, simulatePurchase);
        SeedUsersReportResponseDTO report = automationSeedService.executeSeed(userItems, spreadDays, defaultPassword, simulatePurchase);
        return ResponseEntity.ok(report);
    }
}
