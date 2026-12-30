package com.pos.backend.returns;

import com.pos.backend.common.exception.BusinessRuleException;
import com.pos.backend.common.exception.ResourceNotFoundException;
import com.pos.backend.product.ProductRepository;
import com.pos.backend.returns.dto.*;
import com.pos.backend.sale.Sale;
import com.pos.backend.sale.SaleItem;
import com.pos.backend.sale.SaleItemRepository;
import com.pos.backend.sale.SaleRepository;
import com.pos.backend.sale.SaleService;
import com.pos.backend.sale.dto.SaleResponse;
import com.pos.backend.stockmovement.StockMovementService;
import com.pos.backend.user.Role;
import com.pos.backend.user.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

// Exchange only: the customer brings items back and takes other items instead.
// No cash refund. The new items must be worth at least as much as the returned ones.
@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(readOnly = true)
public class ReturnService {

    private static final int RETURN_WINDOW_DAYS = 7;   // later: move to store settings
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);

    private final SaleRepository saleRepository;
    private final SaleItemRepository saleItemRepository;
    private final ReturnItemRepository returnItemRepository;
    private final SaleReturnRepository saleReturnRepository;
    private final ProductRepository productRepository;
    private final StockMovementService stockMovementService;
    private final SaleService saleService;
    private final UserRepository userRepository;

    // one returned line, already priced
    private record Line(SaleItem item, int qty, BigDecimal credit) {}

    // ---------------- LOOKUP ----------------
    // ANY cashier may look up ANY sale here (a return often comes to a different cashier)
    public ReturnLookupResponse lookup(String invoiceNo) {
        String no = invoiceNo.trim().toUpperCase(Locale.ROOT);
        Sale sale = saleRepository.findWithDetailsByInvoiceNo(no)
                .orElseThrow(() -> new ResourceNotFoundException("Sale not found: " + no));

        List<ReturnLookupItemResponse> items = sale.getItems().stream()
                .map(i -> ReturnLookupItemResponse.builder()
                        .saleItemId(i.getId())
                        .productId(i.getProduct().getId())
                        .productName(i.getProductName())
                        .productSku(i.getProductSku())
                        .quantity(i.getQuantity())
                        .returnedQuantity(i.getReturnedQuantity())
                        .returnableQuantity(i.getQuantity() - i.getReturnedQuantity())
                        .lineTotal(i.getLineTotal())
                        .paidPerUnit(i.getLineTotal().divide(
                                BigDecimal.valueOf(i.getQuantity()), 2, RoundingMode.HALF_UP))
                        .creditedSoFar(returnItemRepository.sumCreditedBySaleItemId(i.getId()))
                        .build())
                .toList();

        String blocked = notReturnableReason(sale);
        if (blocked == null && items.stream().allMatch(i -> i.getReturnableQuantity() == 0)) {
            blocked = "All items of this sale were already returned";
        }

        return ReturnLookupResponse.builder()
                .saleId(sale.getId())
                .invoiceNo(sale.getInvoiceNo())
                .customerName(sale.getCustomer() == null ? null : sale.getCustomer().getName())
                .soldAt(sale.getCreatedAt())
                .returnDeadline(sale.getCreatedAt().plusDays(RETURN_WINDOW_DAYS))
                .returnable(blocked == null)
                .notReturnableReason(blocked)
                .items(items)
                .build();
    }

    // ---------------- EXCHANGE ----------------
    // ONE transaction: if anything fails, NOTHING is saved
    @Transactional
    public ReturnResponse createExchange(UUID userId, CreateExchangeRequest request) {

        // 1. Validate everything first
        Sale sale = saleRepository.findWithDetailsById(request.saleId())
                .orElseThrow(() -> new ResourceNotFoundException("Sale not found: " + request.saleId()));
        String blocked = notReturnableReason(sale);
        if (blocked != null) {
            throw new BusinessRuleException(blocked);
        }

        List<Line> lines = buildLines(sale, request.returnedItems());
        BigDecimal totalCredit = lines.stream().map(Line::credit).reduce(ZERO, BigDecimal::add);

        // Defective items are NOT put back on the shelf
        boolean restock = request.reason() != ReturnReason.DEFECTIVE;

        // 2. Mark as returned (atomic) and restock BEFORE the exchange sale,
        //    so the customer can swap for the same product even when its stock is 0
        LocalDateTime now = LocalDateTime.now();
        for (Line l : lines) {
            if (saleItemRepository.increaseReturnedQuantity(l.item().getId(), l.qty()) == 0) {
                throw new BusinessRuleException("Item was already returned: " + l.item().getProductName());
            }
            if (restock) {
                productRepository.restoreStock(l.item().getProduct().getId(), l.qty(), now);
            }
        }

        // 3. The replacement items = a normal checkout; the customer pays only (total - credit)
        SaleResponse exchange = saleService.checkout(
                userId, request.customerId(), request.newItems(), request.payments(), totalCredit);
        Sale exchangeSale = saleRepository.findById(exchange.getId())
                .orElseThrow(() -> new IllegalStateException("Exchange sale was not saved"));

        // 4. The return record
        SaleReturn saleReturn = SaleReturn.builder()
                .sale(sale)
                .exchangeSale(exchangeSale)
                .user(userRepository.getReferenceById(userId))
                .reason(request.reason())
                .status("COMPLETED")
                .totalCreditedAmount(totalCredit)
                .build();
        lines.forEach(l -> saleReturn.addItem(ReturnItem.builder()
                .saleItem(l.item())
                .quantityReturned(l.qty())
                .creditedAmount(l.credit())
                .build()));
        SaleReturn saved = saleReturnRepository.saveAndFlush(saleReturn);

        // 5. Stock history (only when the items went back on the shelf)
        if (restock) {
            lines.forEach(l -> stockMovementService.recordReturn(
                    l.item().getProduct(), l.qty(), saved.getId(), userId));
        }

        log.info("Exchange {} for sale {} by user {}: credited {}, new sale {}",
                saved.getId(), sale.getInvoiceNo(), userId, totalCredit, exchange.getInvoiceNo());

        return ReturnResponse.builder()
                .id(saved.getId())
                .saleId(sale.getId())
                .originalInvoiceNo(sale.getInvoiceNo())
                .reason(request.reason())
                .cashierName(exchange.getCashierName())
                .items(lines.stream().map(l -> ReturnItemResponse.builder()
                        .saleItemId(l.item().getId())
                        .productName(l.item().getProductName())
                        .productSku(l.item().getProductSku())
                        .quantityReturned(l.qty())
                        .creditedAmount(l.credit())
                        .build()).toList())
                .restockedToStock(restock)
                .totalCredited(totalCredit)
                .exchangeTotal(exchange.getTotal())
                .amountPaid(exchange.getTotal().subtract(totalCredit))
                .exchangeSale(exchange)
                .createdAt(saved.getCreatedAt())
                .build();
    }

    // ---------------- ADMIN READ ----------------
    public Page<ReturnSummaryResponse> getReturns(int page, int size) {
        PageRequest pageable = PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, 100),
                Sort.by(Sort.Direction.DESC, "createdAt"));

        return saleReturnRepository.findAllBy(pageable)
                .map(r -> ReturnSummaryResponse.builder()
                        .id(r.getId())
                        .originalInvoiceNo(r.getSale().getInvoiceNo())
                        .exchangeInvoiceNo(r.getExchangeSale().getInvoiceNo())
                        .reason(r.getReason())
                        .cashierName(r.getUser().getFullName())
                        .totalCredited(r.getTotalCreditedAmount())
                        .exchangeTotal(r.getExchangeSale().getTotal())
                        .amountPaid(r.getExchangeSale().getTotal().subtract(r.getTotalCreditedAmount()))
                        .createdAt(r.getCreatedAt())
                        .build());
    }

    public ReturnResponse getReturn(UUID id, UUID adminId) {
        SaleReturn r = saleReturnRepository.findWithDetailsById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Return not found: " + id));
        SaleResponse exchange = saleService.getSale(r.getExchangeSale().getId(), adminId, Role.ADMIN);

        return ReturnResponse.builder()
                .id(r.getId())
                .saleId(r.getSale().getId())
                .originalInvoiceNo(r.getSale().getInvoiceNo())
                .reason(r.getReason())
                .cashierName(r.getUser().getFullName())
                .items(r.getItems().stream().map(i -> ReturnItemResponse.builder()
                        .saleItemId(i.getSaleItem().getId())
                        .productName(i.getSaleItem().getProductName())
                        .productSku(i.getSaleItem().getProductSku())
                        .quantityReturned(i.getQuantityReturned())
                        .creditedAmount(i.getCreditedAmount())
                        .build()).toList())
                .restockedToStock(r.getReason() != ReturnReason.DEFECTIVE)
                .totalCredited(r.getTotalCreditedAmount())
                .exchangeTotal(exchange.getTotal())
                .amountPaid(exchange.getTotal().subtract(r.getTotalCreditedAmount()))
                .exchangeSale(exchange)
                .createdAt(r.getCreatedAt())
                .build();
    }

    // ---------------- helpers ----------------

    // null = the sale can be returned; otherwise the reason it can't
    private String notReturnableReason(Sale sale) {
        if (!"COMPLETED".equals(sale.getStatus())) {
            return "This sale is not completed";
        }
        if (LocalDateTime.now().isAfter(sale.getCreatedAt().plusDays(RETURN_WINDOW_DAYS))) {
            return "The return period (" + RETURN_WINDOW_DAYS + " days) has ended";
        }
        return null;
    }

    // Checks every returned line and works out its credit
    private List<Line> buildLines(Sale sale, List<CreateExchangeRequest.ReturnedItem> requested) {
        Map<UUID, SaleItem> saleLines = sale.getItems().stream()
                .collect(Collectors.toMap(SaleItem::getId, Function.identity()));

        Set<UUID> seen = new HashSet<>();
        List<Line> lines = new ArrayList<>();

        for (CreateExchangeRequest.ReturnedItem r : requested) {
            if (!seen.add(r.saleItemId())) {
                throw new BusinessRuleException("The same item appears more than once");
            }
            SaleItem item = saleLines.get(r.saleItemId());
            if (item == null) {
                throw new ResourceNotFoundException("Item does not belong to this sale: " + r.saleItemId());
            }

            int remaining = item.getQuantity() - item.getReturnedQuantity();
            if (r.quantity() > remaining) {
                throw new BusinessRuleException("Only " + remaining + " of '" + item.getProductName()
                        + "' can still be returned");
            }

            // Credit = what the customer actually paid for these units (discount included)
            BigDecimal credit = ReturnCreditCalculator.credit(
                    item.getLineTotal(), item.getQuantity(), r.quantity(), remaining,
                    () -> returnItemRepository.sumCreditedBySaleItemId(item.getId()));
            lines.add(new Line(item, r.quantity(), credit));
        }

        // same order every time (by product) so two returns can't deadlock each other
        lines.sort(Comparator.comparing(l -> l.item().getProduct().getId()));
        return lines;
    }
}