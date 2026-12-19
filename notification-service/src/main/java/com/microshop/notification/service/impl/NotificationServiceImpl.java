package com.microshop.notification.service.impl;

import com.microshop.notification.dto.NotificationResponse;
import com.microshop.notification.entity.Notification;
import com.microshop.notification.event.OrderEvent;
import com.microshop.notification.repository.NotificationRepository;
import com.microshop.notification.service.NotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;

@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationServiceImpl implements NotificationService {

    private static final NumberFormat VND = NumberFormat.getInstance(Locale.of("vi", "VN"));

    private final NotificationRepository notifications;

    @Override
    @Transactional(readOnly = true)
    public List<NotificationResponse> findMine(String userId) {
        return notifications.findTop30ByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(NotificationServiceImpl::toResponse)
                .toList();
    }

    @Override
    @Transactional
    public void handle(OrderEvent event) {
        if (notifications.existsByEventId(event.eventId())) {
            return;   // event giao lai -> bo qua
        }
        switch (event) {
            case OrderEvent.OrderPlaced e -> save(e, "ORDER_PLACED", "Đặt hàng thành công",
                    "Đơn " + shortId(e) + " gồm " + e.itemCount() + " sản phẩm, tổng " + VND.format(e.totalAmount()) + " đ đang chờ thanh toán.");
            case OrderEvent.OrderPaid e -> save(e, "ORDER_PAID", "Thanh toán thành công",
                    "Đơn " + shortId(e) + " đã thanh toán " + VND.format(e.amount()) + " đ. Cảm ơn " + e.username() + "!");
            case OrderEvent.OrderPaymentFailed e -> save(e, "PAYMENT_FAILED", "Thanh toán thất bại",
                    "Đơn " + shortId(e) + ": " + e.reason() + ". Hãy nạp thêm tiền và thử lại.");
            case OrderEvent.PaymentRequested _ -> {
                // event noi bo giua order va payment, khong bao cho user
            }
        }
    }

    private void save(OrderEvent event, String type, String title, String message) {
        notifications.save(new Notification(event.userId(), event.orderId(), type, title, message, event.eventId()));
        // Thuc te: gui email (SMTP/SES), push notification, SMS... O day chi ghi log.
        log.info("[NOTIFY user={}] {} - {}", event.userId(), title, message);
    }

    private static String shortId(OrderEvent event) {
        return "#" + event.orderId().toString().substring(0, 8);
    }

    private static NotificationResponse toResponse(Notification n) {
        return NotificationResponse.builder()
                .id(n.getId())
                .orderId(n.getOrderId())
                .type(n.getType())
                .title(n.getTitle())
                .message(n.getMessage())
                .createdAt(n.getCreatedAt())
                .build();
    }
}
