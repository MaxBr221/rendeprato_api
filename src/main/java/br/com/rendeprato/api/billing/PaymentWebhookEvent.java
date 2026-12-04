package br.com.rendeprato.api.billing;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;

@Entity
@Table(name = "payment_webhook_events")
public class PaymentWebhookEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 32)
    private String provider;

    @Column(name = "external_event_id", nullable = false, length = 120)
    private String externalEventId;

    @Column(name = "event_type", nullable = false, length = 64)
    private String eventType;

    @Column(name = "external_payment_id", length = 120)
    private String externalPaymentId;

    @Column(name = "external_subscription_id", length = 120)
    private String externalSubscriptionId;

    @Column(name = "processing_outcome", nullable = false, length = 64)
    private String processingOutcome;

    @Column(name = "processed_at", nullable = false)
    private OffsetDateTime processedAt;

    protected PaymentWebhookEvent() {
    }

    public PaymentWebhookEvent(
            String provider,
            String externalEventId,
            String eventType,
            String externalPaymentId,
            String externalSubscriptionId,
            String processingOutcome,
            OffsetDateTime processedAt
    ) {
        this.provider = provider;
        this.externalEventId = externalEventId;
        this.eventType = eventType;
        this.externalPaymentId = externalPaymentId;
        this.externalSubscriptionId = externalSubscriptionId;
        this.processingOutcome = processingOutcome;
        this.processedAt = processedAt;
    }

    public String getProcessingOutcome() {
        return processingOutcome;
    }
}
