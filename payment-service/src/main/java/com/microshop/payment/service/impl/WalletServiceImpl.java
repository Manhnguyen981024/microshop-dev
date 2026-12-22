package com.microshop.payment.service.impl;

import com.microshop.payment.dto.TransactionResponse;
import com.microshop.payment.dto.WalletResponse;
import com.microshop.payment.entity.Wallet;
import com.microshop.payment.entity.WalletTransaction;
import com.microshop.payment.event.OrderEvent.PaymentRequested;
import com.microshop.payment.event.PaymentEvent;
import com.microshop.payment.exception.InvalidRequestException;
import com.microshop.payment.repository.WalletRepository;
import com.microshop.payment.repository.WalletTransactionRepository;
import com.microshop.payment.service.WalletService;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@Transactional(readOnly = true)          // mac dinh chi doc; method ghi tu dat @Transactional rieng
public class WalletServiceImpl implements WalletService {

    private final WalletRepository walletRepository;
    private final WalletTransactionRepository transactionRepository;
    private final BigDecimal initialBalance;
    private final BigDecimal maxTopUp;
    private final MeterRegistry metrics;

    public WalletServiceImpl(WalletRepository walletRepository, WalletTransactionRepository transactionRepository,
                             @Value("${microshop.wallet.initial-balance}") BigDecimal initialBalance,
                             @Value("${microshop.wallet.max-top-up}") BigDecimal maxTopUp,
                             MeterRegistry metrics) {
        this.walletRepository = walletRepository;
        this.transactionRepository = transactionRepository;
        this.initialBalance = initialBalance;
        this.maxTopUp = maxTopUp;
        this.metrics = metrics;
    }

    @Override
    @Transactional               // co the INSERT vi moi
    public WalletResponse getWallet(String userId) {
        Wallet wallet = getOrCreate(userId);
        log.info("action=WALLET_GET userId={} balance={}", userId, wallet.getBalance());
        return toResponse(wallet);
    }

    @Override
    public List<TransactionResponse> history(String userId) {
        List<TransactionResponse> transactions = transactionRepository.findTop50ByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(this::toResponse).toList();
        log.info("action=WALLET_HISTORY userId={} resultCount={}", userId, transactions.size());
        return transactions;
    }

    @Override
    @Transactional
    public WalletResponse topUp(String userId, BigDecimal amount) {
        log.info("action=WALLET_TOPUP_START userId={} amount={}", userId, amount);
        if (amount.compareTo(maxTopUp) > 0) {
            log.warn("action=WALLET_TOPUP_REJECTED userId={} amount={} maxTopUp={} reason=EXCEED_MAX_TOPUP",
                    userId, amount, maxTopUp);
            throw new InvalidRequestException("Moi lan nap toi da " + maxTopUp);
        }
        getOrCreate(userId);
        Wallet wallet = walletRepository.findForUpdate(userId).orElseThrow();
        wallet.credit(amount);
        transactionRepository.save(WalletTransaction.topUp(userId, amount));
        log.info("action=WALLET_TOPUP_SUCCESS userId={} amount={} balanceAfter={}", userId, amount, wallet.getBalance());
        return toResponse(wallet);
    }

    /**
     * Xu ly yeu cau thanh toan tu Kafka, tra ve event ket qua de gui lai cho order-service.
     */
    @Override
    @Transactional
    public Optional<PaymentEvent> pay(PaymentRequested request) {
        // 1. Idempotency: Kafka la "at-least-once", cung 1 event co the den 2 lan.
        //    Da xu ly roi -> KHONG tru tien lan nua, chi gui lai ket qua cu
        //    (phong truong hop lan truoc commit DB xong nhung chua kip gui ket qua thi app chet).
        log.info("action=PAYMENT_PROCESS_START orderId={} userId={} eventId={} amount={}",
                request.orderId(), request.userId(), request.eventId(), request.amount());
        var previous = transactionRepository.findByEventId(request.eventId());
        if (previous.isPresent()) {
            log.warn("action=PAYMENT_DUPLICATE_EVENT orderId={} eventId={} previousStatus={} note=RESEND_PREVIOUS_RESULT",
                    request.orderId(), request.eventId(), previous.get().getStatus());
            return Optional.of(toResultEvent(previous.get(), request));
        }
        // 2. Don da tra tien roi (vd: user bam thanh toan 2 lan) -> khong tru nua
        if (transactionRepository.existsByOrderIdAndTypeAndStatus(request.orderId(), WalletTransaction.Type.PAYMENT,
                WalletTransaction.Status.SUCCESS)) {
            log.warn("action=PAYMENT_SKIPPED orderId={} eventId={} reason=ORDER_ALREADY_PAID", request.orderId(), request.eventId());
            return Optional.empty();
        }

        getOrCreate(request.userId());
        Wallet wallet = walletRepository.findForUpdate(request.userId()).orElseThrow();   // khoa dong vi

        if (!wallet.canPay(request.amount())) {
            String reason = "Số dư không đủ (cần " + request.amount() + ", hiện có " + wallet.getBalance() + ")";
            transactionRepository.save(WalletTransaction.failedPayment(request.userId(), request.amount(),
                    request.orderId(), request.eventId(), reason));
            log.warn("action=PAYMENT_FAILED orderId={} userId={} eventId={} amount={} balance={} reason=INSUFFICIENT_BALANCE",
                    request.orderId(), request.userId(), request.eventId(), request.amount(), wallet.getBalance());
            count("failed");
            return Optional.of(new PaymentEvent.PaymentFailed(UUID.randomUUID(), request.orderId(), request.userId(),
                    reason, Instant.now()));
        }

        wallet.debit(request.amount());   // UPDATE wallet SET balance = balance - ? (cung transaction voi INSERT ben duoi)
        transactionRepository.save(WalletTransaction.payment(request.userId(), request.amount(), request.orderId(),
                request.eventId()));
        count("success");
        log.info("action=PAYMENT_SUCCESS orderId={} userId={} eventId={} amount={} balanceAfter={}",
                request.orderId(), request.userId(), request.eventId(), request.amount(), wallet.getBalance());
        return Optional.of(new PaymentEvent.PaymentSucceeded(UUID.randomUUID(), request.orderId(), request.userId(),
                request.amount(), wallet.getBalance(), Instant.now()));
    }

    // ------------------------------------------------------------------ helper

    /** User moi chua co vi -> tu tao vi voi so du demo. 2 request cung tao 1 luc -> ben thua doc lai vi da tao. */
    private Wallet getOrCreate(String userId) {
        return walletRepository.findById(userId).orElseGet(() -> {
            try {
                Wallet created = walletRepository.saveAndFlush(new Wallet(userId, initialBalance));
                log.info("action=WALLET_CREATED userId={} initialBalance={}", userId, initialBalance);
                return created;
            } catch (DataIntegrityViolationException race) {
                log.warn("action=WALLET_CREATE_RACE userId={} note=RELOAD_EXISTING_WALLET", userId);
                return walletRepository.findById(userId).orElseThrow();
            }
        });
    }

    /** Custom metric: microshop.payments{result="success|failed"}. */
    private void count(String result) {
        metrics.counter("microshop.payments", "result", result).increment();
    }

    private PaymentEvent toResultEvent(WalletTransaction tx, PaymentRequested request) {
        return tx.getStatus() == WalletTransaction.Status.SUCCESS
                ? new PaymentEvent.PaymentSucceeded(UUID.randomUUID(), request.orderId(), request.userId(),
                tx.getAmount(), getOrCreate(request.userId()).getBalance(), Instant.now())
                : new PaymentEvent.PaymentFailed(UUID.randomUUID(), request.orderId(), request.userId(),
                tx.getReason(), Instant.now());
    }

    private WalletResponse toResponse(Wallet w) {
        return WalletResponse.builder()
                .userId(w.getUserId())
                .balance(w.getBalance())
                .updatedAt(w.getUpdatedAt())
                .build();
    }

    private TransactionResponse toResponse(WalletTransaction t) {
        return TransactionResponse.builder()
                .id(t.getId())
                .type(t.getType().name())
                .amount(t.getAmount())
                .status(t.getStatus().name())
                .orderId(t.getOrderId())
                .reason(t.getReason())
                .createdAt(t.getCreatedAt())
                .build();
    }
}
