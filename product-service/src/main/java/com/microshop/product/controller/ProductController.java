package com.microshop.product.controller;

import com.microshop.product.dto.PageResponse;
import com.microshop.product.dto.ProductRequest;
import com.microshop.product.dto.ProductResponse;
import com.microshop.product.service.ProductService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.UUID;

/**
 * Tang controller: chi nhan request, validate, goi service va tra HTTP status. Khong chua nghiep vu.
 * <pre>
 * GET    /api/products?q=&page=0&size=20   200                   
 * GET    /api/products/{id}                200 | 404             
 * POST   /api/products                     201 + Location        
 * PUT    /api/products/{id}                200 | 404             
 * DELETE /api/products/{id}                204 | 404      (xoa mem)
 * </pre>
 */
@RestController
@RequestMapping("/api/products")
@RequiredArgsConstructor
@Tag(name = "Products", description = "Danh muc san pham")
public class ProductController {

    private final ProductService productService;

    @GetMapping
    @Operation(summary = "Tim san pham dang ban theo ten, co phan trang")
    public PageResponse<ProductResponse> search(
            @Parameter(description = "Tu khoa trong ten san pham") @RequestParam(defaultValue = "") String q,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return productService.search(q, page, size);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Chi tiet san pham")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "404", description = "Khong tim thay")
    public ProductResponse get(@PathVariable UUID id) {
        return productService.getById(id);
    }

    @PostMapping
    @Operation(summary = "Tao san pham")
    @ApiResponse(responseCode = "201", description = "Da tao, header Location tro toi san pham moi")
    @ApiResponse(responseCode = "409", description = "SKU da ton tai")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ProductResponse> create(@Valid @RequestBody ProductRequest request) {
        ProductResponse created = productService.create(request);
        var location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(created.getId()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Cap nhat san pham (khong doi SKU)")
    @PreAuthorize("hasRole('ADMIN')")
    public ProductResponse update(@PathVariable UUID id, @Valid @RequestBody ProductRequest request) {
        return productService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Ngung ban san pham (xoa mem)")
    @ApiResponse(responseCode = "204", description = "Da ngung ban")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        productService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
