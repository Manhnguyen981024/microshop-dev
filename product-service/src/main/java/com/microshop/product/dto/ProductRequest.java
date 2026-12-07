package com.microshop.product.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/** Body cua POST/PUT /api/products. Validate o controller bang @Valid. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Du lieu tao hoac cap nhat san pham")
public class ProductRequest {

    @NotBlank
    @Size(max = 50)
    @Schema(example = "KB-02", description = "Ma san pham, duy nhat. Khi PUT thi bi bo qua (khong doi SKU)")
    private String sku;

    @NotBlank
    @Size(max = 200)
    @Schema(example = "Ban phim co 104 phim")
    private String name;

    @Size(max = 1000)
    @Schema(example = "Switch red, ket noi USB-C")
    private String description;

    @NotNull
    @DecimalMin("0")
    @Schema(example = "1590000", description = "Gia VND")
    private BigDecimal price;

    @NotBlank
    @Size(max = 50)
    @Schema(example = "Phu kien")
    private String category;
}
