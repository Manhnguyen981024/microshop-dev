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

import java.math.BigDecimal;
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
        log.info("action=PRODUCT_SEARCH keyword=\"{}\" page={} size={} resultCount={} totalElements={}",
                keyword, page, size, result.getNumberOfElements(), result.getTotalElements());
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
        Product product = findOrThrow(id);
        log.info("action=PRODUCT_GET productId={} sku={} active={}", id, product.getSku(), product.isActive());
        return toResponse(product);
    }

    @Override
    public List<ProductResponse> getByIds(List<UUID> ids) {
        List<ProductResponse> result = productRepository.findAllById(ids).stream().map(this::toResponse).toList();
        // API noi bo (order-service goi): log so luong de phat hien id khong ton tai
        log.info("action=PRODUCT_GET_BY_IDS requestedCount={} foundCount={} productIds={}", ids.size(), result.size(), ids);
        return result;
    }

    @Override
    @Transactional
    public ProductResponse create(ProductRequest request) {
        log.info("action=PRODUCT_CREATE_START sku={} name=\"{}\" price={} category={}",
                request.getSku(), request.getName(), request.getPrice(), request.getCategory());
        if (productRepository.existsBySku(request.getSku())) {
            log.warn("action=PRODUCT_CREATE_REJECTED sku={} reason=DUPLICATE_SKU", request.getSku());
            throw new DuplicateSkuException(request.getSku());
        }
        Product saved = productRepository.save(new Product(request.getSku(), request.getName(),
                request.getDescription(), request.getPrice(), request.getCategory()));
        log.info("action=PRODUCT_CREATE_SUCCESS productId={} sku={} price={}", saved.getId(), saved.getSku(), saved.getPrice());
        return toResponse(saved);
    }

    @Override
    @Transactional
    public ProductResponse update(UUID id, ProductRequest request) {
        log.info("action=PRODUCT_UPDATE_START productId={}", id);
        Product product = findOrThrow(id);
        BigDecimal oldPrice = product.getPrice();
        // Entity dang duoc JPA quan ly: doi field xong, commit transaction se tu UPDATE (dirty checking)
        product.update(request.getName(), request.getDescription(), request.getPrice(), request.getCategory());
        log.info("action=PRODUCT_UPDATE_SUCCESS productId={} sku={} oldPrice={} newPrice={}",
                id, product.getSku(), oldPrice, product.getPrice());
        return toResponse(product);
    }

    @Override
    @Transactional
    public void delete(UUID id) {
        log.info("action=PRODUCT_DELETE_START productId={}", id);
        Product product = findOrThrow(id);
        product.deactivate();
        log.info("action=PRODUCT_DELETE_SUCCESS productId={} sku={} note=SOFT_DELETE", id, product.getSku());
    }

    private Product findOrThrow(UUID id) {
        return productRepository.findById(id).orElseThrow(() -> {
            log.warn("action=PRODUCT_NOT_FOUND productId={}", id);
            return new ProductNotFoundException(id);
        });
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
