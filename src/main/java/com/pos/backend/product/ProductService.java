package com.pos.backend.product;

import com.pos.backend.category.Category;
import com.pos.backend.category.CategoryRepository;
import com.pos.backend.common.exception.BusinessRuleException;
import com.pos.backend.common.exception.ResourceNotFoundException;
import com.pos.backend.common.util.TextUtils;
import com.pos.backend.product.dto.*;
import com.pos.backend.stockmovement.StockMovementReason;
import com.pos.backend.stockmovement.StockMovementService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.pos.backend.user.Role;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(readOnly = true)
public class ProductService {

    private static final String ACTIVE = "ACTIVE";
    private static final String INACTIVE = "INACTIVE";
    private static final int BARCODE_MAX_ATTEMPTS = 10;

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final StockMovementService stockMovementService;
    private final SecureRandom random = new SecureRandom();

    // ---------------- CREATE ----------------
    @Transactional
    public ProductResponse createProduct(ProductCreateRequest request, UUID userId) {
        String name = normalizeName(request.getName());
        Category category = requireActiveCategory(request.getCategoryId());
        String sku = generateSku(category);
        log.info("Creating product, sku: {}", sku);

        Product product = Product.builder()
                .sku(sku)
                .barcode(generateBarcode())
                .name(name)
                .description(cleanOptional(request.getDescription()))
                .category(category)
                .costPrice(request.getCostPrice())
                .sellingPrice(request.getSellingPrice())
                .stockQuantity(request.getInitialStock())
                .minimumStock(request.getMinimumStock())
                .status(ACTIVE)
                .imageUrl(cleanOptional(request.getImageUrl()))
                .build();

        Product saved = productRepository.saveAndFlush(product);
        if (saved.getStockQuantity() > 0) {
            stockMovementService.record(saved, saved.getStockQuantity(),
                    StockMovementReason.INITIAL, userId);
        }
        return toResponse(saved);
    }

    // ---------------- READ ----------------
//    public ProductResponse getProduct(UUID id) {
//        return toResponse(findProductOrThrow(id));
//    }
//
//    public List<ProductResponse> getProducts(UUID categoryId) {
//        List<Product> products = (categoryId == null)
//                ? productRepository.findAllByOrderByNameAsc()
//                : productRepository.findByCategoryIdOrderByNameAsc(categoryId);
//        return products.stream().map(this::toResponse).toList();
//    }
//
//    public List<ProductResponse> getInStockProducts(UUID categoryId) {
//        List<Product> products = (categoryId == null)
//                ? productRepository.findByStockQuantityGreaterThanOrderByNameAsc(0)
//                : productRepository.findByStockQuantityGreaterThanAndCategoryIdOrderByNameAsc(0, categoryId);
//        return products.stream().map(this::toResponse).toList();
//    }
//
//    public List<ProductResponse> getSellableProducts(UUID categoryId) {
//        List<Product> products = (categoryId == null)
//                ? productRepository.findByStatusAndStockQuantityGreaterThanOrderByNameAsc(ACTIVE, 0)
//                : productRepository.findByStatusAndStockQuantityGreaterThanAndCategoryIdOrderByNameAsc(ACTIVE, 0, categoryId);
//        return products.stream().map(this::toResponse).toList();
//    }
//
//    public ProductResponse getByBarcode(String barcode) {
//        String code = barcode.trim();
//        return productRepository.findByBarcode(code)
//                .map(this::toResponse)
//                .orElseThrow(() -> new ResourceNotFoundException("Product not found for barcode: " + code));
//    }

    public ProductResponse getProduct(UUID id, Role viewer) {
        return toResponse(findProductOrThrow(id), viewer);
    }

    public List<ProductResponse> getProducts(UUID categoryId, Role viewer) {
        List<Product> products = (categoryId == null)
                ? productRepository.findAllByOrderByNameAsc()
                : productRepository.findByCategoryIdOrderByNameAsc(categoryId);
        return products.stream().map(p -> toResponse(p, viewer)).toList();
    }

    public List<ProductResponse> getInStockProducts(UUID categoryId, Role viewer) {
        List<Product> products = (categoryId == null)
                ? productRepository.findByStockQuantityGreaterThanOrderByNameAsc(0)
                : productRepository.findByStockQuantityGreaterThanAndCategoryIdOrderByNameAsc(0, categoryId);
        return products.stream().map(p -> toResponse(p, viewer)).toList();
    }

    public List<ProductResponse> getSellableProducts(UUID categoryId, Role viewer) {
        List<Product> products = (categoryId == null)
                ? productRepository.findByStatusAndStockQuantityGreaterThanOrderByNameAsc(ACTIVE, 0)
                : productRepository.findByStatusAndStockQuantityGreaterThanAndCategoryIdOrderByNameAsc(ACTIVE, 0, categoryId);
        return products.stream().map(p -> toResponse(p, viewer)).toList();
    }

    public ProductResponse getByBarcode(String barcode, Role viewer) {
        String code = barcode.trim();
        return productRepository.findByBarcode(code)
                .map(p -> toResponse(p, viewer))
                .orElseThrow(() -> new ResourceNotFoundException("Product not found for barcode: " + code));
    }

    // ---------------- UPDATE ----------------
    @Transactional
    public ProductResponse updateProduct(UUID id, ProductUpdateRequest request) {
        Product product = findProductOrThrow(id);

        if (!product.getCategory().getId().equals(request.getCategoryId())) {
            product.setCategory(requireActiveCategory(request.getCategoryId()));
        }

        product.setName(normalizeName(request.getName()));
        product.setDescription(cleanOptional(request.getDescription()));
        product.setCostPrice(request.getCostPrice());
        product.setSellingPrice(request.getSellingPrice());
        product.setMinimumStock(request.getMinimumStock());
        product.setImageUrl(cleanOptional(request.getImageUrl()));

        log.info("Updated product {}", id);
        return toResponse(productRepository.saveAndFlush(product));
    }

    // ---------------- STATUS ----------------
    @Transactional
    public void deactivateProduct(UUID id) {
        findProductOrThrow(id).setStatus(INACTIVE);
        log.info("Deactivated product {}", id);
    }

    @Transactional
    public void reactivateProduct(UUID id) {
        Product product = findProductOrThrow(id);
        if (!ACTIVE.equals(product.getCategory().getStatus())) {
            throw new BusinessRuleException(
                    "Cannot reactivate: category is inactive: " + product.getCategory().getName());
        }
        product.setStatus(ACTIVE);
        log.info("Reactivated product {}", id);
    }

    // ---------------- RESTOCK ----------------
    @Transactional
    public ProductResponse restockProduct(UUID id, RestockRequest request, UUID userId) {
        return applyRestock(id, request.getQuantity(), userId);
    }

    @Transactional
    public List<ProductResponse> bulkRestock(BulkRestockRequest request, UUID userId) {
        long distinct = request.items().stream()
                .map(BulkRestockRequest.Item::productId).distinct().count();
        if (distinct != request.items().size()) {
            throw new BusinessRuleException("Same product appears more than once");
        }
        // හැම වෙලේම එකම order එකට lock කිරීමෙන් deadlock වළකිනවා
        return request.items().stream()
                .sorted(Comparator.comparing(BulkRestockRequest.Item::productId))
                .map(i -> applyRestock(i.productId(), i.quantity(), userId))
                .toList();
    }

    @Transactional
    public ProductResponse adjustStock(UUID id, StockAdjustmentRequest request, UUID userId) {
        int delta = request.getQuantityChange();
        if (delta == 0) {
            throw new BusinessRuleException("Quantity change cannot be zero");
        }

        Product product = findProductOrThrow(id);
        if (delta > 0 && (long) product.getStockQuantity() + delta > Integer.MAX_VALUE) {
            throw new BusinessRuleException("Resulting stock quantity is too large");
        }

        int updated = productRepository.adjustStock(id, delta, LocalDateTime.now());
        if (updated == 0) {
            throw new BusinessRuleException("Adjustment would make stock negative");
        }

        Product fresh = findProductOrThrow(id);
        String note = TextUtils.collapseSpaces(request.getNote().trim());
        stockMovementService.record(fresh, delta, StockMovementReason.ADJUSTMENT, userId, note);
        log.info("Adjusted stock of product {} by {}", id, delta);
        return toResponse(fresh);
    }

    // ---------------- helpers ----------------
    private ProductResponse applyRestock(UUID id, int quantity, UUID userId) {
        Product product = findProductOrThrow(id);
        if (!ACTIVE.equals(product.getStatus())) {
            throw new BusinessRuleException("Cannot restock an inactive product: " + product.getName());
        }
        if ((long) product.getStockQuantity() + quantity > Integer.MAX_VALUE) {
            throw new BusinessRuleException("Resulting stock quantity is too large");
        }

        productRepository.increaseStock(id, quantity, LocalDateTime.now());
        Product updated = findProductOrThrow(id);
        stockMovementService.record(updated, quantity, StockMovementReason.RESTOCK, userId);
        log.info("Restocked product {} by {}", id, quantity);
        return toResponse(updated);
    }

    private Category requireActiveCategory(UUID categoryId) {
        Category category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found: " + categoryId));
        if (!ACTIVE.equals(category.getStatus())) {
            throw new BusinessRuleException("Category is inactive: " + category.getName());
        }
        return category;
    }

    private Product findProductOrThrow(UUID id) {
        return productRepository.findWithCategoryById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + id));
    }

    private String generateBarcode() {
        for (int attempt = 0; attempt < BARCODE_MAX_ATTEMPTS; attempt++) {
            String candidate = "200" + String.format("%09d", random.nextInt(1_000_000_000));
            if (!productRepository.existsByBarcode(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Could not generate a unique barcode");
    }

    private String generateSku(Category category) {
        String prefix = skuPrefix(category.getName());
        int next = productRepository.findTopBySkuStartingWithOrderBySkuDesc(prefix)
                .map(p -> Integer.parseInt(p.getSku().substring(prefix.length())) + 1)
                .orElse(1);
        if (next > 999_999) {
            throw new BusinessRuleException("SKU numbers are exhausted for prefix " + prefix);
        }
        return prefix + String.format("%06d", next);
    }

    private String skuPrefix(String categoryName) {
        StringBuilder letters = new StringBuilder();
        for (char c : categoryName.toCharArray()) {
            if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z')) {
                letters.append(Character.toUpperCase(c));
                if (letters.length() == 3) {
                    break;
                }
            }
        }
        return (letters.isEmpty() ? "GEN" : letters.toString()) + "-";
    }

    private String normalizeName(String raw) {
        return TextUtils.capitalize(TextUtils.collapseSpaces(raw));
    }

    private String cleanOptional(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

//    private ProductResponse toResponse(Product p) {
//        return ProductResponse.builder()
//                .id(p.getId())
//                .sku(p.getSku())
//                .barcode(p.getBarcode())
//                .name(p.getName())
//                .description(p.getDescription())
//                .categoryId(p.getCategory().getId())
//                .categoryName(p.getCategory().getName())
//                .costPrice(p.getCostPrice())
//                .sellingPrice(p.getSellingPrice())
//                .stockQuantity(p.getStockQuantity())
//                .minimumStock(p.getMinimumStock())
//                .status(p.getStatus())
//                .imageUrl(p.getImageUrl())
//                .createdAt(p.getCreatedAt())
//                .updatedAt(p.getUpdatedAt())
//                .build();
//    }

    // admin-only paths (create, update, restock, adjust): everything is shown
    private ProductResponse toResponse(Product p) {
        return toResponse(p, true);
    }

    // read paths: the cost price is shown to ADMIN only
    private ProductResponse toResponse(Product p, Role viewer) {
        return toResponse(p, viewer == Role.ADMIN);
    }

    private ProductResponse toResponse(Product p, boolean showCost) {
        return ProductResponse.builder()
                .id(p.getId())
                .sku(p.getSku())
                .barcode(p.getBarcode())
                .name(p.getName())
                .description(p.getDescription())
                .categoryId(p.getCategory().getId())
                .categoryName(p.getCategory().getName())
                .costPrice(showCost ? p.getCostPrice() : null)
                .sellingPrice(p.getSellingPrice())
                .stockQuantity(p.getStockQuantity())
                .minimumStock(p.getMinimumStock())
                .status(p.getStatus())
                .imageUrl(p.getImageUrl())
                .createdAt(p.getCreatedAt())
                .updatedAt(p.getUpdatedAt())
                .build();
    }
}