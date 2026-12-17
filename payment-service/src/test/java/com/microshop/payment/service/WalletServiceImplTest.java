package com.microshop.payment.service;

import com.microshop.payment.dto.WalletResponse;
import com.microshop.payment.entity.Wallet;
import com.microshop.payment.entity.WalletTransaction;
import com.microshop.payment.event.OrderEvent.PaymentRequested;
import com.microshop.payment.event.PaymentEvent;
import com.microshop.payment.exception.InvalidRequestException;
import com.microshop.payment.repository.WalletRepository;
import com.microshop.payment.repository.WalletTransactionRepository;
import com.microshop.payment.service.impl.WalletServiceImpl;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Test tang service doc lap voi DB: repository duoc mock. */
@ExtendWith(MockitoExtension.class)
class WalletServiceImplTest {

    @Mock
    WalletRepository walletRepository;
    @Mock
    WalletTransactionRepository transactionRepository;

    WalletServiceImpl service;
    SimpleMeterRegistry metrics;

    @BeforeEach
    void setUp() {
        metrics = new SimpleMeterRegistry();
        service = new WalletServiceImpl(walletRepository, transactionRepository,
                new BigDecimal("20000000"), new BigDecimal("50000000"), metrics);
    }

    private PaymentRequested request(long amount) {
        return new PaymentRequested(UUID.randomUUID(), UUID.randomUUID(), "u1", BigDecimal.valueOf(amount), Instant.now());
    }

    private Wallet givenWallet(long balance) {
        Wallet wallet = new Wallet("u1", BigDecimal.valueOf(balance));
        lenient().when(walletRepository.findById("u1")).thenReturn(Optional.of(wallet));
        lenient().when(walletRepository.findForUpdate("u1")).thenReturn(Optional.of(wallet));
        return wallet;
    }

    @Test
    void payDebitsWalletAndReturnsSucceeded() {
        Wallet wallet = givenWallet(20_000_000);
        PaymentRequested req = request(3_000_000);
        when(transactionRepository.findByEventId(req.eventId())).thenReturn(Optional.empty());

        Optional<PaymentEvent> result = service.pay(req);

        assertThat(result).get().isInstanceOf(PaymentEvent.PaymentSucceeded.class);
        var ok = (PaymentEvent.PaymentSucceeded) result.get();
        assertThat(ok.balanceAfter()).isEqualByComparingTo("17000000");
        assertThat(wallet.getBalance()).isEqualByComparingTo("17000000");
        var saved = ArgumentCaptor.forClass(WalletTransaction.class);
        verify(transactionRepository).save(saved.capture());
        assertThat(saved.getValue().getStatus()).isEqualTo(WalletTransaction.Status.SUCCESS);
        assertThat(saved.getValue().getEventId()).isEqualTo(req.eventId());
        assertThat(metrics.counter("microshop.payments", "result", "success").count()).isEqualTo(1.0);
    }

    @Test
    void insufficientBalanceReturnsFailedAndKeepsBalance() {
        Wallet wallet = givenWallet(20_000_000);
        PaymentRequested req = request(25_990_000);
        when(transactionRepository.findByEventId(req.eventId())).thenReturn(Optional.empty());

        Optional<PaymentEvent> result = service.pay(req);

        assertThat(result).get().isInstanceOf(PaymentEvent.PaymentFailed.class);
        assertThat(((PaymentEvent.PaymentFailed) result.get()).reason()).contains("Số dư không đủ");
        assertThat(wallet.getBalance()).isEqualByComparingTo("20000000");
        assertThat(metrics.counter("microshop.payments", "result", "failed").count()).isEqualTo(1.0);
    }

    @Test
    void duplicateEventResendsPreviousResultWithoutDebitingAgain() {
        Wallet wallet = givenWallet(17_000_000);
        PaymentRequested req = request(3_000_000);
        when(transactionRepository.findByEventId(req.eventId())).thenReturn(Optional.of(
                WalletTransaction.payment("u1", req.amount(), req.orderId(), req.eventId())));

        Optional<PaymentEvent> result = service.pay(req);

        assertThat(result).get().isInstanceOf(PaymentEvent.PaymentSucceeded.class);
        assertThat(wallet.getBalance()).isEqualByComparingTo("17000000");
        verify(transactionRepository, never()).save(any());
    }

    @Test
    void alreadyPaidOrderIsSkipped() {
        PaymentRequested req = request(3_000_000);
        when(transactionRepository.findByEventId(req.eventId())).thenReturn(Optional.empty());
        when(transactionRepository.existsByOrderIdAndTypeAndStatus(req.orderId(), WalletTransaction.Type.PAYMENT,
                WalletTransaction.Status.SUCCESS)).thenReturn(true);

        assertThat(service.pay(req)).isEmpty();
        verify(walletRepository, never()).findForUpdate(any());
    }

    @Test
    void newUserGetsWalletWithInitialBalance() {
        when(walletRepository.findById("u2")).thenReturn(Optional.empty());
        when(walletRepository.saveAndFlush(any(Wallet.class))).thenAnswer(inv -> inv.getArgument(0));

        WalletResponse wallet = service.getWallet("u2");

        assertThat(wallet.getBalance()).isEqualByComparingTo("20000000");
    }

    @Test
    void topUpCreditsWalletAndRecordsTransaction() {
        Wallet wallet = givenWallet(1_000_000);

        WalletResponse result = service.topUp("u1", new BigDecimal("5000000"));

        assertThat(result.getBalance()).isEqualByComparingTo("6000000");
        assertThat(wallet.getBalance()).isEqualByComparingTo("6000000");
        verify(transactionRepository).save(any(WalletTransaction.class));
    }

    @Test
    void topUpOverMaxIsRejected() {
        assertThatThrownBy(() -> service.topUp("u1", new BigDecimal("50000001")))
                .isInstanceOf(InvalidRequestException.class);
        verify(walletRepository, never()).findForUpdate(any());
    }
}
