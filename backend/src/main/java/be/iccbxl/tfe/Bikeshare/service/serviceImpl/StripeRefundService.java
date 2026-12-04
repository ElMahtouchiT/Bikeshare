package be.iccbxl.tfe.Bikeshare.service.serviceImpl;

import com.stripe.Stripe;
import com.stripe.exception.StripeException;
import com.stripe.param.RefundCreateParams;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Remboursements automatiques via l'API Stripe.
 *
 * <p>Isolé des services transactionnels : l'appel réseau à Stripe ne doit PAS être enveloppé
 * dans une transaction de base de données (on ne garde pas une transaction ouverte pendant un
 * appel distant). Le contrôleur orchestre : Stripe d'abord, puis l'écriture en base.</p>
 */
@Service
public class StripeRefundService {

    private static final Logger logger = LoggerFactory.getLogger(StripeRefundService.class);

    @Value("${stripe.api.key}") private String stripeApiKey;

    /**
     * Rembourse intégralement le paiement identifié par son PaymentIntent Stripe.
     *
     * @param paymentIntentId identifiant « pi_... » mémorisé lors du paiement
     * @return l'identifiant du remboursement Stripe (« re_... »)
     * @throws StripeException si l'appel échoue — l'appelant ne doit alors PAS marquer le paiement remboursé
     */
    public String rembourserIntegral(String paymentIntentId) throws StripeException {
        Stripe.apiKey = stripeApiKey;
        RefundCreateParams params = RefundCreateParams.builder()
                .setPaymentIntent(paymentIntentId)   // montant omis = remboursement total
                .build();
        com.stripe.model.Refund refund = com.stripe.model.Refund.create(params);
        logger.info("Remboursement Stripe créé : {} (statut {})", refund.getId(), refund.getStatus());
        return refund.getId();
    }
}
