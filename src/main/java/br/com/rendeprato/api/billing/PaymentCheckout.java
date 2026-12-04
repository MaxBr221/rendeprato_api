package br.com.rendeprato.api.billing;

import br.com.rendeprato.api.auth.UserAccount;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.math.BigDecimal;
import java.time.OffsetDateTime;

@Entity
@Table(
        name = "payment_checkouts",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_payment_checkouts_provider_payment",
                columnNames = {"provider", "external_payment_id"}))
public class PaymentCheckout {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private UserAccount user;

    @Column(nullable = false, length = 32)
    private String provider;

    @Column(name = "external_subscription_id", length = 120)
    private String externalSubscriptionId;

    @Column(name = "external_payment_id", nullable = false, length = 120)
    private String externalPaymentId;

    @Enumerated(EnumType.STRING)
    @Column(name = "billing_cycle", nullable = false, length = 16)
    private BillingCycle billingCycle;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_method", nullable = false, length = 24)
    private PaymentMethod paymentMethod;

    @Column(name = "amount_brl", nullable = false, precision = 10, scale = 2)
    private BigDecimal amountBrl;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private CheckoutStatus status;

    @Column(name = "checkout_url", length = 500)
    private String checkoutUrl;

    @Column(name = "pix_copy_paste", length = 2000)
    private String pixCopyPaste;

    @Column(name = "pix_qr_code_base64", columnDefinition = "TEXT")
    private String pixQrCodeBase64;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    protected PaymentCheckout() {
    }

    public PaymentCheckout(
            UserAccount user,
            String provider,
            String externalSubscriptionId,
            String externalPaymentId,
            BillingCycle billingCycle,
            PaymentMethod paymentMethod,
            BigDecimal amountBrl,
            String checkoutUrl,
            String pixCopyPaste,
            String pixQrCodeBase64,
            OffsetDateTime now
    ) {
        this.user = user;
        this.provider = provider;
        this.externalSubscriptionId = externalSubscriptionId;
        this.externalPaymentId = externalPaymentId;
        this.billingCycle = billingCycle;
        this.paymentMethod = paymentMethod;
        this.amountBrl = amountBrl;
        this.status = CheckoutStatus.PENDING;
        this.checkoutUrl = checkoutUrl;
        this.pixCopyPaste = pixCopyPaste;
        this.pixQrCodeBase64 = pixQrCodeBase64;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void updateStatus(CheckoutStatus nextStatus, OffsetDateTime now) {
        this.status = nextStatus;
        this.updatedAt = now;
    }

    public Long getId() {
        return id;
    }

    public UserAccount getUser() {
        return user;
    }

    public String getProvider() {
        return provider;
    }

    public String getExternalSubscriptionId() {
        return externalSubscriptionId;
    }

    public String getExternalPaymentId() {
        return externalPaymentId;
    }

    public BillingCycle getBillingCycle() {
        return billingCycle;
    }

    public PaymentMethod getPaymentMethod() {
        return paymentMethod;
    }

    public BigDecimal getAmountBrl() {
        return amountBrl;
    }

    public CheckoutStatus getStatus() {
        return status;
    }

    public String getCheckoutUrl() {
        return checkoutUrl;
    }

    public String getPixCopyPaste() {
        return pixCopyPaste;
    }

    public String getPixQrCodeBase64() {
        return pixQrCodeBase64;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }
}
