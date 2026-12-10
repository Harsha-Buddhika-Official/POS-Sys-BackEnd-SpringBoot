package com.pos.backend.product;

import com.pos.backend.category.Category;
import com.pos.backend.category.CategoryRepository;
import com.pos.backend.common.exception.BusinessRuleException;
import com.pos.backend.common.exception.ResourceNotFoundException;
import com.pos.backend.common.util.TextUtils;
import com.pos.backend.product.dto.ProductCreateRequest;
import com.pos.backend.product.dto.ProductResponse;
import com.pos.backend.product.dto.ProductUpdateRequest;
import com.pos.backend.product.dto.RestockRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;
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
    private final SecureRandom random = new SecureRandom();

    // ---------------- CREATE ----------------
    @Transactional
    public ProductResponse createProduct(ProductCreateRequest request) {
        String name = normalizeName(request.getName());
        Category category = requireActiveCategory(request.getCategoryId());
        String sku = generateSku(category);
        log.info("Creating product — sku: {}", sku);

        Product product = Product.builder()
                .sku(sku)
                .barcode(generateBarcode())
                .name(name)
                .description(cleanOptional(request.getDescription()))
                .category(category)
                .costPrice(request.getCostPrice())
                .sellingPrice(request.getSellingPrice())
                .stockQuantity(request.getInitialStock())   // TODO: write an INITIAL stock_movement when that module exists
                .minimumStock(request.getMinimumStock())
                .status(ACTIVE)
                .imageUrl(cleanOptional(request.getImageUrl()))
                .build();

        // saveAndFlush so createdAt/updatedAt are filled before we build the response
        return toResponse(productRepository.saveAndFlush(product));
    }

    // ---------------- READ ----------------

    public ProductResponse getProduct(UUID id) {
        return toResponse(findProductOrThrow(id));
    }

    // All products (every status, any stock); categoryId optional filter
    public List<ProductResponse> getProducts(UUID categoryId) {
        List<Product> products = (categoryId == null)
                ? productRepository.findAllByOrderByNameAsc()
                : productRepository.findByCategoryIdOrderByNameAsc(categoryId);
        return products.stream().map(this::toResponse).toList();
    }

    // Only stock > 0 (any status); categoryId optional filter
    public List<ProductResponse> getInStockProducts(UUID categoryId) {
        List<Product> products = (categoryId == null)
                ? productRepository.findByStockQuantityGreaterThanOrderByNameAsc(0)
                : productRepository.findByStockQuantityGreaterThanAndCategoryIdOrderByNameAsc(0, categoryId);
        return products.stream().map(this::toResponse).toList();
    }

    // Sale screen: ACTIVE and stock > 0; categoryId optional filter
    public List<ProductResponse> getSellableProducts(UUID categoryId) {
        List<Product> products = (categoryId == null)
                ? productRepository.findByStatusAndStockQuantityGreaterThanOrderByNameAsc(ACTIVE, 0)
                : productRepository.findByStatusAndStockQuantityGreaterThanAndCategoryIdOrderByNameAsc(ACTIVE, 0, categoryId);
        return products.stream().map(this::toResponse).toList();
    }

    // Scanner lookup (exact match). Status is NOT checked here; the Sale module must reject INACTIVE products.
    public ProductResponse getByBarcode(String barcode) {
        String code = barcode.trim();
        return productRepository.findByBarcode(code)
                .map(this::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found for barcode: " + code));
    }

    // ---------------- UPDATE ----------------

    @Transactional
    public ProductResponse updateProduct(UUID id, ProductUpdateRequest request) {
        Product product = findProductOrThrow(id);

        // An ACTIVE category is required only when the category actually changes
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
    public ProductResponse restockProduct(UUID id, RestockRequest request) {
        Product product = findProductOrThrow(id);
        if (!ACTIVE.equals(product.getStatus())) {
            throw new BusinessRuleException("Cannot restock an inactive product. Reactivate it first.");
        }

        int quantity = request.getQuantity();
        if ((long) product.getStockQuantity() + quantity > Integer.MAX_VALUE) {
            throw new BusinessRuleException("Resulting stock quantity is too large");
        }

        productRepository.increaseStock(id, quantity, LocalDateTime.now());
        log.info("Restocked product {} by {}", id, quantity);
        // TODO: write a RESTOCK stock_movement when that module exists

        return toResponse(findProductOrThrow(id));   // re-read: the DB now holds the new quantity
    }

    // ---------------- helpers ----------------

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

    // 12-digit numeric code: "200" + 9 random digits; retried if it already exists
    // (the DB UNIQUE constraint is the final safety net)
    private String generateBarcode() {
        for (int attempt = 0; attempt < BARCODE_MAX_ATTEMPTS; attempt++) {
            String candidate = "200" + String.format("%09d", random.nextInt(1_000_000_000));
            if (!productRepository.existsByBarcode(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Could not generate a unique barcode");
    }

    // The DB UNIQUE constraint is the final safety net if two products are created at the same instant.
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

    // First 3 English letters of the category name, upper-case, plus "-". Falls back to "GEN-".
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
        return (letters.length() == 0 ? "GEN" : letters.toString()) + "-";
    }

    private String normalizeName(String raw) {
        return TextUtils.capitalize(TextUtils.collapseSpaces(raw));
    }

    // blank -> null, otherwise trimmed
    private String cleanOptional(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private ProductResponse toResponse(Product p) {
        return ProductResponse.builder()
                .id(p.getId())
                .sku(p.getSku())
                .barcode(p.getBarcode())
                .name(p.getName())
                .description(p.getDescription())
                .categoryId(p.getCategory().getId())
                .categoryName(p.getCategory().getName())
                .costPrice(p.getCostPrice())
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