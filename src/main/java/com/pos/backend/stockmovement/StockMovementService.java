package com.pos.backend.stockmovement;

import com.pos.backend.common.exception.ResourceNotFoundException;
import com.pos.backend.product.Product;
import com.pos.backend.product.ProductRepository;
import com.pos.backend.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StockMovementService {

    private final StockMovementRepository stockMovementRepository;
    private final ProductRepository productRepository;
    private final UserRepository userRepository;

    // MANDATORY: caller ගේ transaction එකක් ඇතුළේ විතරයි run වෙන්නේ
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(Product product, int changeQty, StockMovementReason reason, UUID userId) {
        record(product, changeQty, reason, userId, null);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void record(Product product, int changeQty, StockMovementReason reason,
                       UUID userId, String note) {
        if (reason == StockMovementReason.SALE || reason == StockMovementReason.RETURN) {
            throw new IllegalArgumentException("SALE/RETURN need a reference id");
        }
        stockMovementRepository.save(StockMovement.builder()
                .product(product)
                .changeQty(changeQty)
                .reason(reason)
                .note(note)
                .createdBy(userRepository.getReferenceById(userId))
                .build());
    }

    public Page<StockMovementResponse> getByProduct(UUID productId, int page, int size) {
        if (!productRepository.existsById(productId)) {
            throw new ResourceNotFoundException("Product not found");
        }
        var pageable = PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, 100),
                Sort.by(Sort.Direction.DESC, "createdAt"));
        return stockMovementRepository.findByProductId(productId, pageable)
                .map(StockMovementResponse::from);
    }

    public Page<StockMovementResponse> getMovements(UUID productId, int page, int size) {
        var pageable = PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, 100),
                Sort.by(Sort.Direction.DESC, "createdAt"));

        if (productId == null) {
            return stockMovementRepository.findAllBy(pageable)
                    .map(StockMovementResponse::from);
        }
        if (!productRepository.existsById(productId)) {
            throw new ResourceNotFoundException("Product not found");
        }
        return stockMovementRepository.findByProductId(productId, pageable)
                .map(StockMovementResponse::from);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void recordSale(Product product, int quantitySold, UUID saleId, UUID userId) {
        stockMovementRepository.save(StockMovement.builder()
                .product(product)
                .changeQty(-quantitySold)          // stock අඩු වෙන නිසා සෘණ
                .reason(StockMovementReason.SALE)
                .saleId(saleId)
                .createdBy(userRepository.getReferenceById(userId))
                .build());
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void recordVoid(Product product, int quantityPutBack, UUID saleId, UUID userId) {
        stockMovementRepository.save(StockMovement.builder()
                .product(product)
                .changeQty(quantityPutBack)        // stock වැඩි වෙන නිසා ධන
                .reason(StockMovementReason.VOID)
                .saleId(saleId)
                .createdBy(userRepository.getReferenceById(userId))
                .build());
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void recordReturn(Product product, int quantityReturned, UUID returnId, UUID userId) {
        stockMovementRepository.save(StockMovement.builder()
                .product(product)
                .changeQty(quantityReturned)       // stock වැඩි වෙන නිසා ධන
                .reason(StockMovementReason.RETURN)
                .returnId(returnId)
                .createdBy(userRepository.getReferenceById(userId))
                .build());
    }
}