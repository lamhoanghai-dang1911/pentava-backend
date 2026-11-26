package com.nqt.manage.usecase.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SeedUserItemDTO {

    @Schema(description = "Email người dùng", example = "nguyenvana@gmail.com")
    private String email;

    @Schema(description = "Tên đầy đủ của người dùng", example = "Nguyễn Văn An")
    private String name;
}
