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

    // Create a new Product  //test done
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

//    // Get all products, optionally filtered by categoryId  //test done
//    @GetMapping
//    public List<ProductResponse> getProducts(@RequestParam(required = false) UUID categoryId) {
//        return productService.getProducts(categoryId);
//    }
//
//    // Get all products that are in stock, optionally filtered by categoryId  //test done
//    @GetMapping("/in-stock")
//    public List<ProductResponse> getInStock(@RequestParam(required = false) UUID categoryId) {
//        return productService.getInStockProducts(categoryId);
//    }
//
//    // Get all products that are sellable (in stock and active), optionally filtered by categoryId  //test done
//    @GetMapping("/sellable")
//    public List<ProductResponse> getSellable(@RequestParam(required = false) UUID categoryId) {
//        return productService.getSellableProducts(categoryId);
//    }
//
//    // Get product by barcode  //test done
//    @GetMapping("/barcode/{barcode}")
//    public ProductResponse getByBarcode(@PathVariable String barcode) {
//        return productService.getByBarcode(barcode);
//    }
//
//    // Get product by SKU  //test done
//    @GetMapping("/{id}")
//    public ProductResponse getProduct(@PathVariable UUID id) {
//        return productService.getProduct(id);
//    }

    @GetMapping
    public List<ProductResponse> getProducts(@RequestParam(required = false) UUID categoryId,
                                             @AuthenticationPrincipal CustomUserDetails currentUser) {
        return productService.getProducts(categoryId, currentUser.getRole());
    }

    @GetMapping("/in-stock")
    public List<ProductResponse> getInStock(@RequestParam(required = false) UUID categoryId,
                                            @AuthenticationPrincipal CustomUserDetails currentUser) {
        return productService.getInStockProducts(categoryId, currentUser.getRole());
    }

    @GetMapping("/sellable")
    public List<ProductResponse> getSellable(@RequestParam(required = false) UUID categoryId,
                                             @AuthenticationPrincipal CustomUserDetails currentUser) {
        return productService.getSellableProducts(categoryId, currentUser.getRole());
    }

    @GetMapping("/barcode/{barcode}")
    public ProductResponse getByBarcode(@PathVariable String barcode,
                                        @AuthenticationPrincipal CustomUserDetails currentUser) {
        return productService.getByBarcode(barcode, currentUser.getRole());
    }

    @GetMapping("/{id}")
    public ProductResponse getProduct(@PathVariable UUID id,
                                      @AuthenticationPrincipal CustomUserDetails currentUser) {
        return productService.getProduct(id, currentUser.getRole());
    }

    // Update product details (except stock and status) //test done
    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ProductResponse updateProduct(@PathVariable UUID id,
                                         @Valid @RequestBody ProductUpdateRequest request) {
        return productService.updateProduct(id, request);
    }

    // Restock a product by adding to its stock quantity  //test done
    @PatchMapping("/{id}/restock")
    @PreAuthorize("hasRole('ADMIN')")
    public ProductResponse restockProduct(@PathVariable UUID id,
                                          @Valid @RequestBody RestockRequest request,
                                          @AuthenticationPrincipal CustomUserDetails principal) {
        return productService.restockProduct(id, request, principal.getId());
    }

    // Bulk restock multiple products  //not tested yet
    @PostMapping("/restock")
    @PreAuthorize("hasRole('ADMIN')")
    public List<ProductResponse> bulkRestock(@Valid @RequestBody BulkRestockRequest request,
                                             @AuthenticationPrincipal CustomUserDetails principal) {
        return productService.bulkRestock(request, principal.getId());
    }

    @PatchMapping("/{id}/adjust-stock")
    @PreAuthorize("hasRole('ADMIN')")
    public ProductResponse adjustStock(@PathVariable UUID id,
                                       @Valid @RequestBody StockAdjustmentRequest request,
                                       @AuthenticationPrincipal CustomUserDetails principal) {
        return productService.adjustStock(id, request, principal.getId());
    }

    // Deactivate a product (mark as inactive)  //test done
    @PatchMapping("/{id}/deactivate")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> deactivate(@PathVariable UUID id) {
        productService.deactivateProduct(id);
        return ResponseEntity.noContent().build();
    }

    // Reactivate a product (mark as active)  //test done
    @PatchMapping("/{id}/reactivate")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> reactivate(@PathVariable UUID id) {
        productService.reactivateProduct(id);
        return ResponseEntity.noContent().build();
    }
}