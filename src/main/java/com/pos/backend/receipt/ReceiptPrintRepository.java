package com.pos.backend.receipt;

import org.springframework.data.repository.Repository;

import java.util.UUID;

public interface ReceiptPrintRepository extends Repository<ReceiptPrint, UUID> {

    ReceiptPrint saveAndFlush(ReceiptPrint print);

    boolean existsBySaleIdAndPrintType(UUID saleId, ReceiptPrintType printType);
}