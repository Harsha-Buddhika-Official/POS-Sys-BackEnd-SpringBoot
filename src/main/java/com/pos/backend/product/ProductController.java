package com.pos.backend.product;

import com.pos.backend.product.dto.ProductCreateRequest;
import com.pos.backend.product.dto.ProductResponse;
import com.pos.backend.product.dto.ProductUpdateRequest;
import com.pos.backend.product.dto.RestockRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/products")
@RequiredArgsConstructor
public class ProductController {

    private final ProductService productService;

    // create product
    @PostMapping
    public ResponseEntity<ProductResponse> create(@Valid @RequestBody ProductCreateRequest request) {
        ProductResponse created = productService.createProduct(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.getId())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    // all products (every status, any stock); optional ?categoryId=
    @GetMapping
    public ResponseEntity<List<ProductResponse>> getAll(@RequestParam(required = false) UUID categoryId) {
        return ResponseEntity.ok(productService.getProducts(categoryId));
    }

    // only stock > 0 (any status); optional ?categoryId=
    @GetMapping("/in-stock")
    public ResponseEntity<List<ProductResponse>> getInStock(@RequestParam(required = false) UUID categoryId) {
        return ResponseEntity.ok(productService.getInStockProducts(categoryId));
    }

    // sale screen: ACTIVE and stock > 0; optional ?categoryId=
    @GetMapping("/sellable")
    public ResponseEntity<List<ProductResponse>> getSellable(@RequestParam(required = false) UUID categoryId) {
        return ResponseEntity.ok(productService.getSellableProducts(categoryId));
    }

    // POS scanner: exact barcode lookup
    @GetMapping("/barcode/{barcode}")
    public ResponseEntity<ProductResponse> getByBarcode(@PathVariable String barcode) {
        return ResponseEntity.ok(productService.getByBarcode(barcode));
    }

    // get product by id
    @GetMapping("/{id}")
    public ResponseEntity<ProductResponse> getById(@PathVariable UUID id) {
        return ResponseEntity.ok(productService.getProduct(id));
    }

    // update product details (no stock / barcode / status)
    @PutMapping("/{id}")
    public ResponseEntity<ProductResponse> update(@PathVariable UUID id,
                                                  @Valid @RequestBody ProductUpdateRequest request) {
        return ResponseEntity.ok(productService.updateProduct(id, request));
    }

    // add stock
    @PatchMapping("/{id}/restock")
    public ResponseEntity<ProductResponse> restock(@PathVariable UUID id,
                                                   @Valid @RequestBody RestockRequest request) {
        return ResponseEntity.ok(productService.restockProduct(id, request));
    }

    // "delete" product by deactivating it
    @PatchMapping("/{id}/deactivate")
    public ResponseEntity<Void> deactivate(@PathVariable UUID id) {
        productService.deactivateProduct(id);
        return ResponseEntity.noContent().build();
    }

    // reactivate product
    @PatchMapping("/{id}/reactivate")
    public ResponseEntity<Void> reactivate(@PathVariable UUID id) {
        productService.reactivateProduct(id);
        return ResponseEntity.noContent().build();
    }
}