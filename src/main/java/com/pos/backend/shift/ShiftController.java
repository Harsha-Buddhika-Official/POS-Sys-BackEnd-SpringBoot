package com.pos.backend.shift;

import com.pos.backend.auth.CustomUserDetails;
import com.pos.backend.shift.dto.CloseShiftRequest;
import com.pos.backend.shift.dto.OpenShiftRequest;
import com.pos.backend.shift.dto.ShiftResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;
import java.util.UUID;

// HTTP layer only: reads the logged-in user, calls the Service, picks the status code.
@RestController
@RequestMapping("/api/shifts")
@RequiredArgsConstructor
public class ShiftController {

    private final ShiftService shiftService;

    // open my shift (body {} when the cash drawer setting is off)
    @PostMapping
    public ResponseEntity<ShiftResponse> open(@AuthenticationPrincipal CustomUserDetails currentUser,
                                              @Valid @RequestBody OpenShiftRequest request) {
        ShiftResponse created = shiftService.openShift(currentUser.getId(), request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.getId())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    // my currently open shift (204 if I have none): the POS screen calls this after login
    @GetMapping("/current")
    public ResponseEntity<ShiftResponse> current(@AuthenticationPrincipal CustomUserDetails currentUser) {
        return shiftService.getCurrentShift(currentUser.getId())
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    // my shift history (a cashier does not see the expected cash)
    @GetMapping("/mine")
    public ResponseEntity<List<ShiftResponse>> mine(@AuthenticationPrincipal CustomUserDetails currentUser) {
        return ResponseEntity.ok(shiftService.getMyShifts(currentUser.getId(), currentUser.getRole()));
    }

    // ADMIN: every shift
    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<ShiftResponse>> getAll() {
        return ResponseEntity.ok(shiftService.getAllShifts());
    }

    // ADMIN: shifts still open (find forgotten ones)
    @GetMapping("/open")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<ShiftResponse>> getOpen() {
        return ResponseEntity.ok(shiftService.getOpenShifts());
    }

    // one shift (mine, or any if I'm an ADMIN: the Service decides)
    @GetMapping("/{id}")
    public ResponseEntity<ShiftResponse> getById(@PathVariable UUID id,
                                                 @AuthenticationPrincipal CustomUserDetails currentUser) {
        return ResponseEntity.ok(buildShiftResponse(id, currentUser));
    }

    // close my shift (an ADMIN can force-close any shift)
    @PatchMapping("/{id}/close")
    public ResponseEntity<ShiftResponse> close(@PathVariable UUID id,
                                               @AuthenticationPrincipal CustomUserDetails currentUser,
                                               @Valid @RequestBody CloseShiftRequest request) {
        return ResponseEntity.ok(
                shiftService.closeShift(id, currentUser.getId(), currentUser.getRole(), request));
    }

    private ShiftResponse buildShiftResponse(UUID id, CustomUserDetails currentUser) {
        return shiftService.getShift(id, currentUser.getId(), currentUser.getRole());
    }
}