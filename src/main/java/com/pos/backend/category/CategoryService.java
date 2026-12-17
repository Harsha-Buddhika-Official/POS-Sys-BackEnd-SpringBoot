package com.pos.backend.category;

import com.pos.backend.category.dto.CategoryRequest;
import com.pos.backend.category.dto.CategoryResponse;
import com.pos.backend.common.exception.BusinessRuleException;
import com.pos.backend.common.exception.DuplicateResourceException;
import com.pos.backend.common.exception.ResourceNotFoundException;
import com.pos.backend.common.util.TextUtils;
import com.pos.backend.product.ProductRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class CategoryService {

    private final CategoryRepository categoryRepository;
    private final ProductRepository productRepository;

    // Create a new category with the given name, ensuring it is unique (case-insensitive).
    @Transactional
    public CategoryResponse createCategory(CategoryRequest request) {
        String name = TextUtils.capitalize(TextUtils.collapseSpaces(request.getName()));
        log.info("Creating category — name: {}", name);

        if (categoryRepository.existsByNameIgnoreCase(name)) {
            throw new DuplicateResourceException("Category already exists: " + name);
        }

        Category category = Category.builder()
                .name(name)
                .status("ACTIVE")
                .build();

        return toResponse(categoryRepository.save(category));
    }

    public CategoryResponse getCategory(UUID id) {
        return toResponse(findCategoryOrThrow(id));
    }

    // Admin category list — every status, full detail.
    public List<CategoryResponse> getAllCategories() {
        return categoryRepository.findAll().stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    // Used by the Product form's category dropdown — active only.
    public List<CategoryResponse> getActiveCategories() {
        return categoryRepository.findByStatus("ACTIVE").stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    @Transactional
    public CategoryResponse updateCategory(UUID id, CategoryRequest request) {
        Category category = findCategoryOrThrow(id);
        String newName = TextUtils.capitalize(TextUtils.collapseSpaces(request.getName()));

        boolean nameChanged = !category.getName().equalsIgnoreCase(newName);
        if (nameChanged && categoryRepository.existsByNameIgnoreCase(newName)) {
            throw new DuplicateResourceException("Category already exists: " + newName);
        }

        category.setName(newName);
        return toResponse(categoryRepository.save(category));
    }

//    // Deactivate, never delete — products.category_id references this row,
//    // and hard-deleting it would break that historical/active data.
//    @Transactional
//    public void deactivateCategory(UUID id) {
//        Category category = findCategoryOrThrow(id);
//        category.setStatus("INACTIVE");
//        categoryRepository.save(category);
//    }

    @Transactional
    public void reactivateCategory(UUID id) {
        Category category = findCategoryOrThrow(id);
        category.setStatus("ACTIVE");
        categoryRepository.save(category);
    }

    // Helper method to find a category by ID or throw an exception if not found.
    private Category findCategoryOrThrow(UUID id) {
        return categoryRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found: " + id));
    }

    // Helper method to convert a Category entity to a CategoryResponse DTO.
    private CategoryResponse toResponse(Category category) {
        return CategoryResponse.builder()
                .id(category.getId())
                .name(category.getName())
                .status(category.getStatus())
                .build();
    }

    // Deactivate, never delete: products.category_id references this row.
    // Blocked while any ACTIVE product still uses the category.
    @Transactional
    public void deactivateCategory(UUID id) {
        Category category = findCategoryOrThrow(id);

        long activeProducts = productRepository.countByCategoryIdAndStatus(id, "ACTIVE");
        if (activeProducts > 0) {
            throw new BusinessRuleException(
                    "Cannot deactivate: " + activeProducts + " active product(s) use this category");
        }

        category.setStatus("INACTIVE");   // dirty checking
    }
}