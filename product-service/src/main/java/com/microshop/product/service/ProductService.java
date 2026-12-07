package com.microshop.product.service;

import com.microshop.product.dto.PageResponse;
import com.microshop.product.dto.ProductRequest;
import com.microshop.product.dto.ProductResponse;

import java.util.List;
import java.util.UUID;

/**
 * Tang nghiep vu cua san pham. Controller chi phu thuoc vao interface nay, khong biet lop cai dat.
 * Nho vay co the doi cach cai dat (vd: them cache) hoac mock trong test ma khong sua controller.
 */
public interface ProductService {

    /** Tim san pham dang ban theo ten (khong phan biet hoa thuong), sap xep theo ten. */
    PageResponse<ProductResponse> search(String keyword, int page, int size);

    /** @throws com.microshop.product.exception.ProductNotFoundException khong tim thay */
    ProductResponse getById(UUID id);

    /** Lay nhieu san pham trong 1 lan (API noi bo cho service khac), ke ca san pham da ngung ban. */
    List<ProductResponse> getByIds(List<UUID> ids);

    /** @throws com.microshop.product.exception.DuplicateSkuException SKU da ton tai */
    ProductResponse create(ProductRequest request);

    /** Cap nhat ten, mo ta, gia, danh muc. SKU khong doi. */
    ProductResponse update(UUID id, ProductRequest request);

    /** Xoa mem: chi danh dau active = false. */
    void delete(UUID id);
}
