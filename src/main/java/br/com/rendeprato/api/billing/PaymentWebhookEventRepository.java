package br.com.rendeprato.api.billing;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentWebhookEventRepository extends JpaRepository<PaymentWebhookEvent, Long> {

    Optional<PaymentWebhookEvent> findByProviderAndExternalEventId(String provider, String externalEventId);

    boolean existsByProviderAndExternalPaymentIdAndProcessingOutcome(
            String provider,
            String externalPaymentId,
            String processingOutcome);
}
