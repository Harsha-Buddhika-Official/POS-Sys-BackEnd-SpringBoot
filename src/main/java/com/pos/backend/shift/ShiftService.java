package com.pos.backend.shift;

import com.pos.backend.common.exception.BusinessRuleException;
import com.pos.backend.common.exception.ResourceNotFoundException;
import com.pos.backend.shift.dto.CloseShiftRequest;
import com.pos.backend.shift.dto.OpenShiftRequest;
import com.pos.backend.shift.dto.ShiftResponse;
import com.pos.backend.storesettings.StoreSettingsService;
import com.pos.backend.user.Role;
import com.pos.backend.user.User;
import com.pos.backend.user.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.pos.backend.payment.PaymentMethod;
import com.pos.backend.payment.PaymentRepository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

// HTTP-agnostic: knows nothing about requests, responses, cookies or Spring Security types.
// The caller tells it WHO is acting (userId + role).
// A shift is independent of the login session: logging out or an expired session never closes it.
@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(readOnly = true)
public class ShiftService {

    private static final String OPEN = "OPEN";
    private static final String CLOSED = "CLOSED";
    private static final String ACTIVE = "ACTIVE";

    private final ShiftRepository shiftRepository;
    private final UserRepository userRepository;
    private final StoreSettingsService storeSettingsService;
    private final PaymentRepository paymentRepository;


    // ---------------- OPEN ----------------

    @Transactional
    public ShiftResponse openShift(UUID userId, OpenShiftRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));
        if (!ACTIVE.equals(user.getStatus())) {
            throw new BusinessRuleException("Inactive users cannot open a shift");
        }
        // The DB partial unique index is the final safety net if two requests race
        if (shiftRepository.existsByUserIdAndStatus(userId, OPEN)) {
            throw new BusinessRuleException("You already have an open shift. Close it first.");
        }

        Shift shift = Shift.builder()
                .user(user)
                .openingCash(cashAmount(request.getOpeningCash(), "Opening cash"))
                .status(OPEN)
                .build();

        Shift saved = shiftRepository.saveAndFlush(shift);   // flush so openedAt is filled
        log.info("Shift {} opened by user {}", saved.getId(), userId);
        return toResponse(saved);
    }

    // ---------------- CLOSE ----------------

//    // The shift's owner closes it; an ADMIN may force-close anyone's (forgotten) shift
//    @Transactional
//    public ShiftResponse closeShift(UUID shiftId, UUID actingUserId, Role actingRole, CloseShiftRequest request) {
//        Shift shift = findAccessibleShift(shiftId, actingUserId, actingRole);
//        if (!OPEN.equals(shift.getStatus())) {
//            throw new BusinessRuleException("Shift is already closed");
//        }
//
////        shift.setClosingCash(cashAmount(request.getClosingCash(), "Closing cash"));
//        if (shift.getOpeningCash() != null) {
//            if (request.getClosingCash() == null) {
//                throw new BusinessRuleException("Closing cash is required for this shift");
//            }
//            shift.setClosingCash(request.getClosingCash());
//        }
//        shift.setStatus(CLOSED);
//        shift.setClosedAt(LocalDateTime.now());
//        // TODO (Payments module): expectedCash = openingCash + CASH payments of this shift
//
//        if (shift.getUser().getId().equals(actingUserId)) {
//            log.info("Shift {} closed by user {}", shiftId, actingUserId);
//        } else {
//            log.info("Shift {} force-closed by admin {}", shiftId, actingUserId);
//        }
//        return toResponse(shift);   // dirty checking saves the changes on commit
//    }

    @Transactional
    public ShiftResponse closeShift(UUID shiftId, UUID actingUserId, Role actingRole, CloseShiftRequest request) {
        Shift shift = findAccessibleShift(shiftId, actingUserId, actingRole);
        if (!OPEN.equals(shift.getStatus())) {
            throw new BusinessRuleException("Shift is already closed");
        }
        // Cash counting depends on how THIS shift was opened, not on today's drawer setting
        if (shift.getOpeningCash() != null) {
            if (request.getClosingCash() == null) {
                throw new BusinessRuleException("Closing cash is required for this shift");
            }
            BigDecimal cashSales = paymentRepository.sumByShiftAndMethod(shiftId, PaymentMethod.CASH);
            shift.setClosingCash(request.getClosingCash());
            shift.setExpectedCash(shift.getOpeningCash().add(cashSales));
        }
        shift.setStatus(CLOSED);
        shift.setClosedAt(LocalDateTime.now());
        if (shift.getUser().getId().equals(actingUserId)) {
            log.info("Shift {} closed by user {}", shiftId, actingUserId);
        } else {
            log.info("Shift {} force-closed by admin {}", shiftId, actingUserId);
        }
        return toResponse(shift);   // dirty checking saves the changes on commit
    }

    // ---------------- READ ----------------

    // Empty if the user has no open shift (the Controller decides what HTTP status that means)
    public Optional<ShiftResponse> getCurrentShift(UUID userId) {
        return shiftRepository.findByUserIdAndStatus(userId, OPEN).map(this::toResponse);
    }

    public ShiftResponse getShift(UUID shiftId, UUID actingUserId, Role actingRole) {
        return toResponse(findAccessibleShift(shiftId, actingUserId, actingRole));
    }

    public List<ShiftResponse> getMyShifts(UUID userId) {
        return shiftRepository.findByUserIdOrderByOpenedAtDesc(userId).stream().map(this::toResponse).toList();
    }

    // Admin lists. WHO may call them is enforced by the Controller (@PreAuthorize).
    public List<ShiftResponse> getAllShifts() {
        return shiftRepository.findAllByOrderByOpenedAtDesc().stream().map(this::toResponse).toList();
    }

    public List<ShiftResponse> getOpenShifts() {
        return shiftRepository.findByStatusOrderByOpenedAtDesc(OPEN).stream().map(this::toResponse).toList();
    }

    // ---------------- helpers ----------------

    // Ownership rule: a cashier sees only their own shifts, an ADMIN sees all.
    // Someone else's shift gives 404 (not 403) so its existence is not revealed.
    private Shift findAccessibleShift(UUID shiftId, UUID actingUserId, Role actingRole) {
        Shift shift = shiftRepository.findWithUserById(shiftId)
                .orElseThrow(() -> new ResourceNotFoundException("Shift not found: " + shiftId));
        boolean isOwner = shift.getUser().getId().equals(actingUserId);
        if (actingRole != Role.ADMIN && !isOwner) {
            throw new ResourceNotFoundException("Shift not found: " + shiftId);
        }
        return shift;
    }

    // Cash counting only applies when the store's cash drawer setting is on; otherwise stored as null
    private BigDecimal cashAmount(BigDecimal value, String label) {
        if (!storeSettingsService.isCashDrawerEnabled()) {
            return null;
        }
        if (value == null) {
            throw new BusinessRuleException(label + " is required when the cash drawer is enabled");
        }
        return value;
    }

    private ShiftResponse toResponse(Shift s) {
        return ShiftResponse.builder()
                .id(s.getId())
                .userId(s.getUser().getId())
                .username(s.getUser().getUsername())
                .userFullName(s.getUser().getFullName())
                .openingCash(s.getOpeningCash())
                .closingCash(s.getClosingCash())
                .expectedCash(s.getExpectedCash())
                .status(s.getStatus())
                .openedAt(s.getOpenedAt())
                .closedAt(s.getClosedAt())
                .cashDifference(s.getClosingCash() != null && s.getExpectedCash() != null
                        ? s.getClosingCash().subtract(s.getExpectedCash())
                        : null)
                .build();
    }
}