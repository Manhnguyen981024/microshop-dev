package com.microshop.order.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AddCartItemRequest {

    @NotNull
    @Schema(example = "a0000000-0000-0000-0000-000000000001", description = "Id san pham ben product-service")
    private UUID productId;

    @Min(1)
    @Max(99)
    @Schema(example = "1")
    private int quantity;
}
