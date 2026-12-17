package com.pos.backend.product;

import com.pos.backend.auth.CustomUserDetails;
import com.pos.backend.product.dto.*;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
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

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ProductResponse> createProduct(
            @Valid @RequestBody ProductCreateRequest request,
            @AuthenticationPrincipal CustomUserDetails principal) {
        ProductResponse response = productService.createProduct(request, principal.getId());
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(response.getId()).toUri();
        return ResponseEntity.created(location).body(response);
    }

    @GetMapping
    public List<ProductResponse> getProducts(@RequestParam(required = false) UUID categoryId) {
        return productService.getProducts(categoryId);
    }

    @GetMapping("/in-stock")
    public List<ProductResponse> getInStock(@RequestParam(required = false) UUID categoryId) {
        return productService.getInStockProducts(categoryId);
    }

    @GetMapping("/sellable")
    public List<ProductResponse> getSellable(@RequestParam(required = false) UUID categoryId) {
        return productService.getSellableProducts(categoryId);
    }

    @GetMapping("/barcode/{barcode}")
    public ProductResponse getByBarcode(@PathVariable String barcode) {
        return productService.getByBarcode(barcode);
    }

    @GetMapping("/{id}")
    public ProductResponse getProduct(@PathVariable UUID id) {
        return productService.getProduct(id);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ProductResponse updateProduct(@PathVariable UUID id,
                                         @Valid @RequestBody ProductUpdateRequest request) {
        return productService.updateProduct(id, request);
    }

    @PatchMapping("/{id}/restock")
    @PreAuthorize("hasRole('ADMIN')")
    public ProductResponse restockProduct(@PathVariable UUID id,
                                          @Valid @RequestBody RestockRequest request,
                                          @AuthenticationPrincipal CustomUserDetails principal) {
        return productService.restockProduct(id, request, principal.getId());
    }

    @PostMapping("/restock")
    @PreAuthorize("hasRole('ADMIN')")
    public List<ProductResponse> bulkRestock(@Valid @RequestBody BulkRestockRequest request,
                                             @AuthenticationPrincipal CustomUserDetails principal) {
        return productService.bulkRestock(request, principal.getId());
    }

    @PatchMapping("/{id}/deactivate")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> deactivate(@PathVariable UUID id) {
        productService.deactivateProduct(id);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{id}/reactivate")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> reactivate(@PathVariable UUID id) {
        productService.reactivateProduct(id);
        return ResponseEntity.noContent().build();
    }
}