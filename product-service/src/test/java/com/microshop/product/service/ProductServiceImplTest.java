package com.microshop.product.service;

import com.microshop.product.dto.ProductRequest;
import com.microshop.product.dto.ProductResponse;
import com.microshop.product.entity.Product;
import com.microshop.product.exception.DuplicateSkuException;
import com.microshop.product.exception.ProductNotFoundException;
import com.microshop.product.repository.ProductRepository;
import com.microshop.product.service.impl.ProductServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Test tang service doc lap voi DB: repository duoc mock. */
@ExtendWith(MockitoExtension.class)
class ProductServiceImplTest {

    @Mock
    ProductRepository repository;

    @InjectMocks
    ProductServiceImpl service;

    private final ProductRequest request = ProductRequest.builder()
            .sku("KB-02").name("Ban phim").description("USB-C").price(new BigDecimal("1590000")).category("Phu kien")
            .build();

    @Test
    void createSavesNewProduct() {
        when(repository.existsBySku("KB-02")).thenReturn(false);
        when(repository.save(any(Product.class))).thenAnswer(inv -> inv.getArgument(0));

        ProductResponse created = service.create(request);

        assertThat(created.getId()).isNotNull();
        assertThat(created.getSku()).isEqualTo("KB-02");
        assertThat(created.isActive()).isTrue();
    }

    @Test
    void createRejectsDuplicateSku() {
        when(repository.existsBySku("KB-02")).thenReturn(true);

        assertThatThrownBy(() -> service.create(request)).isInstanceOf(DuplicateSkuException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void getByIdThrowsWhenMissing() {
        UUID id = UUID.randomUUID();
        when(repository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getById(id)).isInstanceOf(ProductNotFoundException.class);
    }

    @Test
    void deleteIsSoftDelete() {
        Product product = new Product("KB-02", "Ban phim", null, BigDecimal.TEN, "Phu kien");
        when(repository.findById(product.getId())).thenReturn(Optional.of(product));

        service.delete(product.getId());

        assertThat(product.isActive()).isFalse();
    }
}
