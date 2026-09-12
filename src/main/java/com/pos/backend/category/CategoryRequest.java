package com.pos.backend.category;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.*;

// No `status` field, deliberately: state transitions only ever happen
// through the dedicated deactivate/reactivate endpoints below, never
// through a general create/update payload.
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CategoryRequest {

    @NotBlank
    @Size(max = 100)
    private String name;
}