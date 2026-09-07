package com.pos.backend.category;

import com.pos.backend.common.exception.DuplicateResourceException;
import com.pos.backend.common.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import lombok.extern.slf4j.Slf4j;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

// HTTP-agnostic on purpose — same reasoning as ProductService: this logic
// can be reused later (e.g. a sync endpoint) without any changes here.
@Service
@RequiredArgsConstructor
@Slf4j
public class CategoryService {

    private final CategoryRepository categoryRepository;

    @Transactional
    public CategoryResponse createCategory(CategoryRequest request) {
        if (categoryRepository.existsByNameIgnoreCase(request.getName())) {
            throw new DuplicateResourceException("Category already exists: " + request.getName());
        }
        Category category = Category.builder()
                .name(request.getName())
                .status(request.getStatus())
                .build();

        return toResponse(categoryRepository.save(category));
    }

    public CategoryResponse getCategory(UUID id) {
        return toResponse(findCategoryOrThrow(id));
    }

    // Admin category list — shows both ACTIVE and INACTIVE, with the UI
    // responsible for visually muting inactive ones (never hidden entirely).
    public List<CategoryResponse> getAllCategories() {
        return categoryRepository.findAll().stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    // Used by the Product form's category dropdown — only sellable categories.
    public List<CategoryResponse> getActiveCategories() {
        return categoryRepository.findByStatus("ACTIVE").stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    @Transactional
    public CategoryResponse updateCategory(UUID id, CategoryRequest request) {
        Category category = findCategoryOrThrow(id);

        boolean nameChanged = !category.getName().equalsIgnoreCase(request.getName());
        if (nameChanged && categoryRepository.existsByNameIgnoreCase(request.getName())) {
            throw new DuplicateResourceException("Category already exists: " + request.getName());
        }

        category.setName(request.getName());
        return toResponse(categoryRepository.save(category));
    }

    // Deactivate, never delete — products.category_id references this row,
    // and hard-deleting it would break that historical/active data.
    @Transactional
    public void deactivateCategory(UUID id) {
        Category category = findCategoryOrThrow(id);
        category.setStatus("INACTIVE");
        categoryRepository.save(category);
    }

    @Transactional
    public void reactivateCategory(UUID id) {
        Category category = findCategoryOrThrow(id);
        category.setStatus("ACTIVE");
        categoryRepository.save(category);
    }

    @Transactional
    public void deleteCategory(UUID id) {
        Category category = findCategoryOrThrow(id);
//        log.info(id);
        System.out.println(id);
        categoryRepository.delete(category);
    }

    private Category findCategoryOrThrow(UUID id) {
        return categoryRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found: " + id));
    }

    private CategoryResponse toResponse(Category category) {
        return CategoryResponse.builder()
                .id(category.getId())
                .name(category.getName())
                .status(category.getStatus())
                .build();
    }
}