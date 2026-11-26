package com.nqt.manage.usecase.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SeedUsersRequestDTO {

    @Schema(description = "Danh sách người dùng kèm tên (Ưu tiên dùng)", example = "[{\"email\": \"user1@gmail.com\", \"name\": \"Nguyễn Văn An\"}]")
    private List<SeedUserItemDTO> users;

    @Schema(description = "Danh sách email (tương thích ngược)", example = "[\"user1@gmail.com\", \"user2@gmail.com\"]")
    private List<String> emails;

    @Schema(description = "Số ngày muốn rải dữ liệu về quá khứ (mặc định 14 ngày)", example = "14")
    private Integer spreadDays;

    @Schema(description = "Mật khẩu mặc định cho tài khoản mới tạo (mặc định: User@123)", example = "User@123")
    private String defaultPassword;

    @Schema(description = "Tự động kích hoạt mua gói cước và nạp/tiêu Ruby để hiển thị Dashboard", example = "true")
    private Boolean simulatePurchase;
}
