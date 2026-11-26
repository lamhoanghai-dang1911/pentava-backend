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

    @Schema(description = "Danh sách các email cần tự động hóa quy trình", example = "[\"user1@gmail.com\", \"user2@gmail.com\"]")
    private List<String> emails;

    @Schema(description = "Mật khẩu mặc định cho tài khoản mới tạo (nếu để trống sẽ là User@123)", example = "User@123")
    private String defaultPassword;

    @Schema(description = "Tự động kích hoạt mua gói cước và nạp/tiêu Ruby để hiển thị Dashboard", example = "true")
    private Boolean simulatePurchase;
}
