package br.com.rendeprato.api.billing;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PaymentCheckoutRepository extends JpaRepository<PaymentCheckout, Long> {

    Optional<PaymentCheckout> findByProviderAndExternalPaymentId(String provider, String externalPaymentId);

    Optional<PaymentCheckout> findFirstByProviderAndExternalSubscriptionIdOrderByCreatedAtDesc(
            String provider, String externalSubscriptionId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM PaymentCheckout c WHERE c.provider = :provider AND c.externalPaymentId = :externalPaymentId")
    Optional<PaymentCheckout> findByProviderAndExternalPaymentIdForUpdate(
            @Param("provider") String provider,
            @Param("externalPaymentId") String externalPaymentId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM PaymentCheckout c WHERE c.provider = :provider AND c.externalSubscriptionId = :externalSubscriptionId ORDER BY c.createdAt DESC LIMIT 1")
    Optional<PaymentCheckout> findFirstByProviderAndExternalSubscriptionIdOrderByCreatedAtDescForUpdate(
            @Param("provider") String provider,
            @Param("externalSubscriptionId") String externalSubscriptionId);
}
