package com.pos.backend.sale;

import com.pos.backend.common.exception.BusinessRuleException;
import com.pos.backend.common.exception.ResourceNotFoundException;
import com.pos.backend.customer.Customer;
import com.pos.backend.customer.CustomerRepository;
import com.pos.backend.payment.Payment;
import com.pos.backend.payment.PaymentMethod;
import com.pos.backend.payment.PaymentRepository;
import com.pos.backend.product.Product;
import com.pos.backend.product.ProductRepository;
import com.pos.backend.sale.dto.*;
import com.pos.backend.shift.Shift;
import com.pos.backend.shift.ShiftRepository;
import com.pos.backend.stockmovement.StockMovementService;
import com.pos.backend.user.Role;
import com.pos.backend.user.User;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.pos.backend.returns.SaleReturnRepository;
import com.pos.backend.common.util.TextUtils;
import com.pos.backend.user.UserRepository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Function;

// HTTP-agnostic: the caller tells it WHO is acting (userId + role).
@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(readOnly = true)
public class SaleService {

    private static final String ACTIVE = "ACTIVE";
    private static final String OPEN = "OPEN";
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);
    private static final DateTimeFormatter INVOICE_DATE = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final SaleRepository saleRepository;
    private final PaymentRepository paymentRepository;
    private final ProductRepository productRepository;
    private final CustomerRepository customerRepository;
    private final ShiftRepository shiftRepository;
    private final StockMovementService stockMovementService;
    private final UserRepository userRepository;
    private final SaleReturnRepository saleReturnRepository;

    // ---------------- CHECKOUT ----------------
    // ONE transaction: if anything fails, NOTHING is saved
    // (no sale, no stock change, no movement, no payment, no invoice number used).
    @Transactional
    public SaleResponse createSale(UUID userId, CreateSaleRequest request) {
        return checkout(userId, request.customerId(), request.items(), request.payments(), ZERO);
    }

    // Used by a normal checkout AND by an exchange.
    // credit = value already covered by the returned items (ZERO for a normal sale).
    // The customer pays only (total - credit); the payments must add up to exactly that.
    @Transactional
    public SaleResponse checkout(UUID userId, UUID customerId,
                                 List<CreateSaleRequest.Item> itemRequests,
                                 List<CreateSaleRequest.Payment> paymentRequests,
                                 BigDecimal credit) {

        // 1. Rules that need no writing: validate everything first
        Shift shift = shiftRepository.findByUserIdAndStatus(userId, OPEN)
                .orElseThrow(() -> new BusinessRuleException("Open a shift before making a sale"));
        User cashier = shift.getUser();
        if (!ACTIVE.equals(cashier.getStatus())) {
            throw new BusinessRuleException("Inactive users cannot make sales");
        }

        Customer customer = resolveCustomer(customerId);
        List<SaleItem> items = buildItems(itemRequests);

        BigDecimal subtotal = sum(items, SaleItem::getSubtotal);
        BigDecimal discount = sum(items, SaleItem::getDiscount);
        BigDecimal total = subtotal.subtract(discount);
        if (total.signum() <= 0) {
            throw new BusinessRuleException("Sale total must be greater than zero");
        }
        if (total.compareTo(credit) < 0) {
            throw new BusinessRuleException(
                    "The new items must be worth at least as much as the returned items (Rs. " + credit + ")");
        }

//        PaymentPlan plan = planPayments(total.subtract(credit),
//                paymentRequests == null ? List.of() : paymentRequests);

        PaymentPlanner.Plan plan = PaymentPlanner.plan(total.subtract(credit),
                paymentRequests == null ? List.of() : paymentRequests);

        // 2. Writing starts here
        LocalDate today = LocalDate.now();
        String invoiceNo = "INV-%s-%04d".formatted(
                today.format(INVOICE_DATE), saleRepository.nextInvoiceNumber(today));

        Sale sale = Sale.builder()
                .invoiceNo(invoiceNo)
                .customer(customer)
                .user(cashier)
                .shift(shift)
                .subtotal(subtotal)
                .discount(discount)
                .total(total)
                .paymentStatus("PAID")
                .status("COMPLETED")
                .build();
        items.forEach(sale::addItem);
        Sale saved = saleRepository.saveAndFlush(sale);

        // 3. Take the stock (same order every time so two sales can't deadlock)
        LocalDateTime now = LocalDateTime.now();
        items.stream()
                .sorted(Comparator.comparing((SaleItem i) -> i.getProduct().getId()))
                .forEach(item -> {
                    if (productRepository.decreaseStock(item.getProduct().getId(), item.getQuantity(), now) == 0) {
                        throw new BusinessRuleException("Not enough stock for: " + item.getProductName());
                    }
                    stockMovementService.recordSale(item.getProduct(), item.getQuantity(), saved.getId(), userId);
                });

        // 4. Payments
        plan.payments().forEach(p -> {
            p.setSale(saved);
            paymentRepository.save(p);
        });

        log.info("Sale {} completed by user {}, total {}, credit {}", invoiceNo, userId, total, credit);
        return toResponse(saved, plan.payments(), plan.change());
    }

    // ---------------- VOID ----------------
    // Cancels a sale made by mistake. ADMIN only (the Controller enforces that).
    // Allowed only while the sale's shift is still open, and only if nothing was returned from it.
    // ONE transaction: the sale is marked voided AND all its stock goes back, or nothing happens.
    @Transactional
    public SaleResponse voidSale(UUID saleId, UUID actingUserId, String reason) {
        // the row stays locked until we finish: a second void of the same sale has to wait, then sees "voided"
        Sale sale = saleRepository.findByIdForUpdate(saleId)
                .orElseThrow(() -> new ResourceNotFoundException("Sale not found: " + saleId));

        if (!"COMPLETED".equals(sale.getStatus())) {
            throw new BusinessRuleException("This sale is already voided");
        }
        if (!OPEN.equals(sale.getShift().getStatus())) {
            throw new BusinessRuleException(
                    "The shift of this sale is already closed. Use a return/exchange instead.");
        }
        if (sale.getItems().stream().anyMatch(i -> i.getReturnedQuantity() > 0)) {
            throw new BusinessRuleException("Items of this sale were already returned, so it cannot be voided");
        }
        if (saleReturnRepository.existsByExchangeSaleId(saleId)) {
            throw new BusinessRuleException("This sale is an exchange sale, so it cannot be voided");
        }

        // all four void fields together (the database requires that)
        sale.setStatus("VOIDED");
        sale.setVoidReason(TextUtils.collapseSpaces(reason.trim()));
        sale.setVoidedBy(userRepository.getReferenceById(actingUserId));
        sale.setVoidedAt(LocalDateTime.now());
        saleRepository.saveAndFlush(sale);

        // everything that was sold goes back on the shelf (same order every time: no deadlocks)
        LocalDateTime now = LocalDateTime.now();
        sale.getItems().stream()
                .sorted(Comparator.comparing((SaleItem i) -> i.getProduct().getId()))
                .forEach(item -> {
                    productRepository.restoreStock(item.getProduct().getId(), item.getQuantity(), now);
                    stockMovementService.recordVoid(item.getProduct(), item.getQuantity(), saleId, actingUserId);
                });

        log.info("Sale {} voided by user {}", sale.getInvoiceNo(), actingUserId);
        return toResponse(sale, paymentRepository.findBySaleId(saleId), null);
    }

    // ---------------- READ ----------------

    // A cashier sees only their own sales (someone else's gives 404); an ADMIN sees all
    public SaleResponse getSale(UUID saleId, UUID actingUserId, Role actingRole) {
        Sale sale = saleRepository.findWithDetailsById(saleId)
                .orElseThrow(() -> new ResourceNotFoundException("Sale not found: " + saleId));
        if (actingRole != Role.ADMIN && !sale.getUser().getId().equals(actingUserId)) {
            throw new ResourceNotFoundException("Sale not found: " + saleId);
        }
        return toResponse(sale, paymentRepository.findBySaleId(saleId), null);
    }

    public Page<SaleSummaryResponse> getSales(UUID actingUserId, Role actingRole, int page, int size) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, 100),
                Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<Sale> sales = (actingRole == Role.ADMIN)
                ? saleRepository.findAllBy(pageable)
                : saleRepository.findByUserId(actingUserId, pageable);
        return sales.map(this::toSummary);
    }

    // ---------------- helpers ----------------

    private Customer resolveCustomer(UUID customerId) {
        if (customerId == null) {
            return null;   // walk-in customer
        }
        Customer customer = customerRepository.findById(customerId)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found: " + customerId));
        if (!ACTIVE.equals(customer.getStatus())) {
            throw new BusinessRuleException("Customer is inactive");
        }
        return customer;
    }

    // Price comes from the DATABASE, never from the request (the client can't set its own price)
    private List<SaleItem> buildItems(List<CreateSaleRequest.Item> requested) {
        Set<UUID> seen = new HashSet<>();
        List<SaleItem> items = new ArrayList<>();

        for (CreateSaleRequest.Item r : requested) {
            if (!seen.add(r.productId())) {
                throw new BusinessRuleException("The same product appears more than once. Increase its quantity instead.");
            }
            Product product = productRepository.findById(r.productId())
                    .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + r.productId()));
            if (!ACTIVE.equals(product.getStatus())) {
                throw new BusinessRuleException("Product is inactive: " + product.getName());
            }

            BigDecimal gross = product.getSellingPrice().multiply(BigDecimal.valueOf(r.quantity()));
            BigDecimal discount = (r.discount() == null) ? ZERO : r.discount();
            if (discount.compareTo(gross) > 0) {
                throw new BusinessRuleException("Discount is more than the item amount: " + product.getName());
            }

            items.add(SaleItem.builder()
                    .product(product)
                    .productName(product.getName())
                    .productSku(product.getSku())
                    .quantity(r.quantity())
                    .returnedQuantity(0)
                    .unitPrice(product.getSellingPrice())
                    .unitCost(product.getCostPrice())
                    .subtotal(gross)
                    .discount(discount)
                    .lineTotal(gross.subtract(discount))
                    .build());
        }
        return items;
    }

//    private record PaymentPlan(List<Payment> payments, BigDecimal change) {}

    // CARD/OTHER: the amount is exactly what was charged.
    // CASH: the amount is what the customer handed over; we keep (total - non-cash) and give the rest back.
//    private PaymentPlan planPayments(BigDecimal amountDue, List<CreateSaleRequest.Payment> requested) {
//        Set<PaymentMethod> seen = EnumSet.noneOf(PaymentMethod.class);
//        List<Payment> payments = new ArrayList<>();
//        BigDecimal nonCash = ZERO;
//        BigDecimal cashHanded = null;
//
//        for (CreateSaleRequest.Payment p : requested) {
//            if (!seen.add(p.method())) {
//                throw new BusinessRuleException("Payment method used twice: " + p.method());
//            }
//            if (p.method() == PaymentMethod.CASH) {
//                cashHanded = p.amount();
//            } else {
//                nonCash = nonCash.add(p.amount());
//                payments.add(newPayment(p.method(), p.amount(), p.referenceNo()));
//            }
//        }
//        if (nonCash.compareTo(amountDue) > 0) {
//            throw new BusinessRuleException("Card/other payments are more than the amount due");
//        }
//
//        BigDecimal cashDue = amountDue.subtract(nonCash);
//        BigDecimal change = ZERO;
//        if (cashDue.signum() == 0) {
//            if (cashHanded != null) {
//                throw new BusinessRuleException("Cash is not needed: other payments already cover the amount due");
//            }
//        } else {
//            if (cashHanded == null || cashHanded.compareTo(cashDue) < 0) {
//                throw new BusinessRuleException("Payments are less than the amount due");
//            }
//            change = cashHanded.subtract(cashDue);
//            payments.add(0, newPayment(PaymentMethod.CASH, cashDue, null));   // net cash kept
//        }
//        return new PaymentPlan(payments, change);
//    }

//    private Payment newPayment(PaymentMethod method, BigDecimal amount, String referenceNo) {
//        String ref = (referenceNo == null || referenceNo.isBlank()) ? null : referenceNo.trim();
//        return Payment.builder().method(method).amount(amount).status("COMPLETED").referenceNo(ref).build();
//    }

    private BigDecimal sum(List<SaleItem> items, Function<SaleItem, BigDecimal> field) {
        return items.stream().map(field).reduce(ZERO, BigDecimal::add);
    }

    private SaleResponse toResponse(Sale s, List<Payment> payments, BigDecimal change) {
        return SaleResponse.builder()
                .id(s.getId())
                .invoiceNo(s.getInvoiceNo())
                .status(s.getStatus())
                .paymentStatus(s.getPaymentStatus())
                .customerId(s.getCustomer() == null ? null : s.getCustomer().getId())
                .customerName(s.getCustomer() == null ? null : s.getCustomer().getName())
                .cashierId(s.getUser().getId())
                .cashierName(s.getUser().getFullName())
                .shiftId(s.getShift().getId())
                .subtotal(s.getSubtotal())
                .discount(s.getDiscount())
                .total(s.getTotal())
                .items(s.getItems().stream().map(this::toItemResponse).toList())
                .payments(payments.stream().map(this::toPaymentResponse).toList())
                .changeGiven(change)
                .voidReason(s.getVoidReason())
                .voidedByName(s.getVoidedBy() == null ? null : s.getVoidedBy().getFullName())
                .voidedAt(s.getVoidedAt())
                .createdAt(s.getCreatedAt())
                .build();
    }

    private SaleItemResponse toItemResponse(SaleItem i) {
        return SaleItemResponse.builder()
                .id(i.getId())
                .productId(i.getProduct().getId())
                .productName(i.getProductName())
                .productSku(i.getProductSku())
                .quantity(i.getQuantity())
                .returnedQuantity(i.getReturnedQuantity())
                .unitPrice(i.getUnitPrice())
                .subtotal(i.getSubtotal())
                .discount(i.getDiscount())
                .lineTotal(i.getLineTotal())
                .build();
    }

    private PaymentResponse toPaymentResponse(Payment p) {
        return PaymentResponse.builder()
                .id(p.getId())
                .method(p.getMethod())
                .amount(p.getAmount())
                .status(p.getStatus())
                .referenceNo(p.getReferenceNo())
                .build();
    }

    private SaleSummaryResponse toSummary(Sale s) {
        return SaleSummaryResponse.builder()
                .id(s.getId())
                .invoiceNo(s.getInvoiceNo())
                .status(s.getStatus())
                .customerName(s.getCustomer() == null ? null : s.getCustomer().getName())
                .cashierName(s.getUser().getFullName())
                .total(s.getTotal())
                .createdAt(s.getCreatedAt())
                .build();
    }
}