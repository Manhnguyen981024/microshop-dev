package com.microshop.product.service.impl;

import com.microshop.product.dto.PageResponse;
import com.microshop.product.dto.ProductRequest;
import com.microshop.product.dto.ProductResponse;
import com.microshop.product.entity.Product;
import com.microshop.product.exception.DuplicateSkuException;
import com.microshop.product.exception.ProductNotFoundException;
import com.microshop.product.repository.ProductRepository;
import com.microshop.product.service.ProductService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor                 // Lombok sinh constructor cho field final -> constructor injection
@Transactional(readOnly = true)          // mac dinh chi doc; method ghi tu dat @Transactional rieng
public class ProductServiceImpl implements ProductService {

    private final ProductRepository productRepository;

    @Override
    public PageResponse<ProductResponse> search(String keyword, int page, int size) {
        Page<Product> result = productRepository.findByActiveTrueAndNameContainingIgnoreCase(
                keyword, PageRequest.of(page, size, Sort.by("name")));
        return PageResponse.<ProductResponse>builder()
                .content(result.map(this::toResponse).getContent())
                .page(page)
                .size(size)
                .totalElements(result.getTotalElements())
                .totalPages(result.getTotalPages())
                .build();
    }

    @Override
    public ProductResponse getById(UUID id) {
        return toResponse(findOrThrow(id));
    }

    @Override
    public List<ProductResponse> getByIds(List<UUID> ids) {
        return productRepository.findAllById(ids).stream().map(this::toResponse).toList();
    }

    @Override
    @Transactional
    public ProductResponse create(ProductRequest request) {
        if (productRepository.existsBySku(request.getSku())) {
            throw new DuplicateSkuException(request.getSku());
        }
        Product saved = productRepository.save(new Product(request.getSku(), request.getName(),
                request.getDescription(), request.getPrice(), request.getCategory()));
        log.info("Created product {} sku={}", saved.getId(), saved.getSku());
        return toResponse(saved);
    }

    @Override
    @Transactional
    public ProductResponse update(UUID id, ProductRequest request) {
        Product product = findOrThrow(id);
        // Entity dang duoc JPA quan ly: doi field xong, commit transaction se tu UPDATE (dirty checking)
        product.update(request.getName(), request.getDescription(), request.getPrice(), request.getCategory());
        log.info("Updated product {}", id);
        return toResponse(product);
    }

    @Override
    @Transactional
    public void delete(UUID id) {
        findOrThrow(id).deactivate();
        log.info("Deactivated product {}", id);
    }

    private Product findOrThrow(UUID id) {
        return productRepository.findById(id).orElseThrow(() -> new ProductNotFoundException(id));
    }

    private ProductResponse toResponse(Product p) {
        return ProductResponse.builder()
                .id(p.getId())
                .sku(p.getSku())
                .name(p.getName())
                .description(p.getDescription())
                .price(p.getPrice())
                .category(p.getCategory())
                .active(p.isActive())
                .build();
    }
}
