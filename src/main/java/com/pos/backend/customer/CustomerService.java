package com.pos.backend.customer;

import com.pos.backend.common.exception.DuplicateResourceException;
import com.pos.backend.common.exception.ResourceNotFoundException;
import com.pos.backend.common.util.TextUtils;
import com.pos.backend.customer.dto.CustomerRequest;
import com.pos.backend.customer.dto.CustomerResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(readOnly = true)
public class CustomerService {

    private static final String ACTIVE = "ACTIVE";
    private static final String INACTIVE = "INACTIVE";

    private final CustomerRepository customerRepository;

    // ---------------- CREATE ----------------

    @Transactional
    public CustomerResponse createCustomer(CustomerRequest request) {
        String phone = TextUtils.blankToNull(request.getPhone());
        if (phone != null && customerRepository.existsByPhone(phone)) {
            throw new DuplicateResourceException("A customer with this phone number already exists");
        }

        Customer customer = Customer.builder()
                .name(TextUtils.collapseSpaces(request.getName()))
                .phone(phone)
                .email(normalizeEmail(request.getEmail()))
                .address(TextUtils.blankToNull(request.getAddress()))
                .status(ACTIVE)
                .build();

        Customer saved = customerRepository.saveAndFlush(customer);   // flush so createdAt/updatedAt are filled
        log.info("Created customer {}", saved.getId());               // personal data (phone/email) is never logged
        return toResponse(saved);
    }

    // ---------------- READ ----------------

    public CustomerResponse getCustomer(UUID id) {
        return toResponse(findCustomerOrThrow(id));
    }

    // Every customer, any status
    public List<CustomerResponse> getAllCustomers() {
        return customerRepository.findAllByOrderByNameAsc().stream().map(this::toResponse).toList();
    }

    public List<CustomerResponse> getActiveCustomers() {
        return customerRepository.findByStatusOrderByNameAsc(ACTIVE).stream().map(this::toResponse).toList();
    }

    // Checkout search: ACTIVE customers only, by name or phone
    public List<CustomerResponse> searchActiveCustomers(String keyword) {
        return customerRepository.searchByStatus(ACTIVE, keyword.trim()).stream().map(this::toResponse).toList();
    }

    // ---------------- UPDATE ----------------

    @Transactional
    public CustomerResponse updateCustomer(UUID id, CustomerRequest request) {
        Customer customer = findCustomerOrThrow(id);

        String phone = TextUtils.blankToNull(request.getPhone());
        if (phone != null && customerRepository.existsByPhoneAndIdNot(phone, id)) {
            throw new DuplicateResourceException("A customer with this phone number already exists");
        }

        customer.setName(TextUtils.collapseSpaces(request.getName()));
        customer.setPhone(phone);
        customer.setEmail(normalizeEmail(request.getEmail()));
        customer.setAddress(TextUtils.blankToNull(request.getAddress()));

        log.info("Updated customer {}", id);
        return toResponse(customerRepository.saveAndFlush(customer));
    }

    // ---------------- STATUS ----------------

    @Transactional
    public void deactivateCustomer(UUID id) {
        findCustomerOrThrow(id).setStatus(INACTIVE);
        log.info("Deactivated customer {}", id);
    }

    @Transactional
    public void reactivateCustomer(UUID id) {
        findCustomerOrThrow(id).setStatus(ACTIVE);
        log.info("Reactivated customer {}", id);
    }

    // ---------------- helpers ----------------

    private Customer findCustomerOrThrow(UUID id) {
        return customerRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found: " + id));
    }

    // blank -> null, otherwise trimmed and lower-case
    private String normalizeEmail(String raw) {
        String email = TextUtils.blankToNull(raw);
        return email == null ? null : email.toLowerCase(Locale.ROOT);
    }

    private CustomerResponse toResponse(Customer c) {
        return CustomerResponse.builder()
                .id(c.getId())
                .name(c.getName())
                .phone(c.getPhone())
                .email(c.getEmail())
                .address(c.getAddress())
                .status(c.getStatus())
                .createdAt(c.getCreatedAt())
                .updatedAt(c.getUpdatedAt())
                .build();
    }
}