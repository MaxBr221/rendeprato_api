package br.com.rendeprato.api.billing;

import br.com.rendeprato.api.auth.UserAccount;
import br.com.rendeprato.api.auth.UserAccountRepository;
import br.com.rendeprato.api.auth.UserProfileService;
import br.com.rendeprato.api.billing.PaymentGatewayClient.CreateCheckoutCommand;
import br.com.rendeprato.api.billing.PaymentGatewayClient.GatewayCheckoutResult;
import br.com.rendeprato.api.common.ResourceNotFoundException;
import br.com.rendeprato.api.common.UnauthorizedException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Orquestra criacao de Checkout de Assinatura B2C (PIX e Cartao) sem reter locks durante I/O externo.
 */
@Service
public class PaymentCheckoutService {

    private final UserProfileService userProfileService;
    private final UserAccountRepository userAccountRepository;
    private final PaymentCheckoutRepository paymentCheckoutRepository;
    private final PaymentGatewayClient paymentGatewayClient;
    private final TransactionTemplate readTransaction;
    private final TransactionTemplate writeTransaction;
    private final Clock clock;

    @Autowired
    public PaymentCheckoutService(
            UserProfileService userProfileService,
            UserAccountRepository userAccountRepository,
            PaymentCheckoutRepository paymentCheckoutRepository,
            PaymentGatewayClient paymentGatewayClient,
            PlatformTransactionManager transactionManager
    ) {
        this(
                userProfileService,
                userAccountRepository,
                paymentCheckoutRepository,
                paymentGatewayClient,
                transactionManager,
                Clock.systemUTC());
    }

    public PaymentCheckoutService(
            UserProfileService userProfileService,
            UserAccountRepository userAccountRepository,
            PaymentCheckoutRepository paymentCheckoutRepository,
            PaymentGatewayClient paymentGatewayClient,
            PlatformTransactionManager transactionManager,
            Clock clock
    ) {
        this.userProfileService = userProfileService;
        this.userAccountRepository = userAccountRepository;
        this.paymentCheckoutRepository = paymentCheckoutRepository;
        this.paymentGatewayClient = paymentGatewayClient;
        this.readTransaction = new TransactionTemplate(transactionManager);
        this.readTransaction.setReadOnly(true);
        this.writeTransaction = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    public CheckoutResponse createCheckout(Jwt jwt, CreateCheckoutRequest request) {
        CreateCheckoutCommand command = readTransaction.execute(status -> {
            UserAccount user = userProfileService.requireActiveUser(jwt);
            BigDecimal authoritativeAmount = request.billingCycle().amountBrl();
            String normalizedCpfCnpj = request.cpfCnpj() != null && !request.cpfCnpj().isBlank()
                    ? request.cpfCnpj().trim()
                    : null;
            return new CreateCheckoutCommand(
                    user.getId(),
                    user.getName(),
                    user.getEmail(),
                    normalizedCpfCnpj,
                    request.billingCycle(),
                    request.paymentMethod(),
                    authoritativeAmount);
        });

        // Chamada HTTP ao gateway ocorre fora da transacao para nao reter conexoes de banco.
        GatewayCheckoutResult gatewayResult = paymentGatewayClient.createSubscriptionCheckout(command);

        return writeTransaction.execute(status -> {
            UserAccount lockedUser = userAccountRepository.findByIdForUpdate(command.userId())
                    .orElseThrow(() -> new ResourceNotFoundException("Usuario nao encontrado: " + command.userId()));
            if (!lockedUser.isActive()) {
                throw new UnauthorizedException("Usuario inativo.");
            }
            OffsetDateTime now = OffsetDateTime.now(clock).withOffsetSameInstant(ZoneOffset.UTC);

            PaymentCheckout entity = new PaymentCheckout(
                    lockedUser,
                    gatewayResult.provider(),
                    gatewayResult.externalSubscriptionId(),
                    gatewayResult.externalPaymentId(),
                    command.billingCycle(),
                    command.paymentMethod(),
                    command.amountBrl(),
                    gatewayResult.checkoutUrl(),
                    gatewayResult.pixCopyPaste(),
                    gatewayResult.pixQrCodeBase64(),
                    now);
            PaymentCheckout saved = paymentCheckoutRepository.saveAndFlush(entity);
            return toResponse(saved);
        });
    }

    private CheckoutResponse toResponse(PaymentCheckout entity) {
        return new CheckoutResponse(
                entity.getId(),
                entity.getProvider(),
                entity.getExternalSubscriptionId(),
                entity.getExternalPaymentId(),
                entity.getBillingCycle(),
                entity.getPaymentMethod(),
                entity.getAmountBrl(),
                entity.getStatus(),
                entity.getCheckoutUrl(),
                entity.getPixCopyPaste(),
                entity.getPixQrCodeBase64(),
                entity.getCreatedAt());
    }
}
