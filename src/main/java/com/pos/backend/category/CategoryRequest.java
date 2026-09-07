package com.pos.backend.category;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.*;

// Status is intentionally not here — activate/deactivate are separate
// endpoints (matches the same pattern as Product's deactivate action),
// not something you slip through an edit form.
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CategoryRequest {

    @NotBlank
    @Size(max = 100)
    private String name;

    @NotBlank
    private String status;
}