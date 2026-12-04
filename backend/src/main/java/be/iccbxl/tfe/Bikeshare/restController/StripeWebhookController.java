package be.iccbxl.tfe.Bikeshare.restController;

import be.iccbxl.tfe.Bikeshare.model.Reservation;
import be.iccbxl.tfe.Bikeshare.service.serviceImpl.BikeService;
import be.iccbxl.tfe.Bikeshare.service.serviceImpl.PaymentService;
import be.iccbxl.tfe.Bikeshare.service.serviceImpl.ReservationService;
import com.stripe.exception.SignatureVerificationException;
import com.stripe.model.Event;
import com.stripe.model.StripeObject;
import com.stripe.model.checkout.Session;
import com.stripe.net.Webhook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Optional;

/**
 * Point d'entrée des notifications serveur-à-serveur de Stripe (webhook).
 *
 * <p>La confirmation « classique » se fait au retour du navigateur sur {@code /payment/success}.
 * Mais si l'utilisateur ferme l'onglet juste après avoir payé, cette redirection n'a pas lieu :
 * le webhook garantit alors que le paiement est bien enregistré côté BikeShare. Le traitement est
 * <b>idempotent</b> (si le paiement existe déjà, on ne le recrée pas) : les deux chemins — redirection
 * et webhook — peuvent donc se produire sans double enregistrement.</p>
 *
 * <p>Sécurité : l'authenticité de l'appel est vérifiée par la signature Stripe
 * ({@code Stripe-Signature}) et le secret du webhook, et non par une session utilisateur.
 * La route est donc publique mais rejetée (400) si la signature est invalide.</p>
 */
@RestController
@RequestMapping("/api/stripe")
public class StripeWebhookController {

    private static final Logger logger = LoggerFactory.getLogger(StripeWebhookController.class);

    @Autowired private ReservationService reservationService;
    @Autowired private PaymentService paymentService;
    @Autowired private BikeService bikeService;

    @Value("${stripe.webhook.secret}") private String webhookSecret;

    @PostMapping("/webhook")
    public ResponseEntity<String> handle(@RequestBody String payload,
                                         @RequestHeader(value = "Stripe-Signature", required = false) String signature) {
        if (signature == null || webhookSecret == null || webhookSecret.isBlank()
                || webhookSecret.startsWith("whsec_your_")) {
            // Secret non configuré (valeur d'exemple) ou signature absente : on refuse sans traiter.
            logger.warn("Webhook Stripe reçu sans signature exploitable ou secret non configuré.");
            return ResponseEntity.badRequest().body("Signature manquante ou webhook non configuré.");
        }

        Event event;
        try {
            event = Webhook.constructEvent(payload, signature, webhookSecret);
        } catch (SignatureVerificationException e) {
            logger.warn("Signature de webhook Stripe invalide : {}", e.getMessage());
            return ResponseEntity.badRequest().body("Signature invalide.");
        }

        // Seul l'aboutissement d'une session Checkout nous intéresse pour confirmer la location.
        if ("checkout.session.completed".equals(event.getType())
                || "checkout.session.async_payment_succeeded".equals(event.getType())) {
            Optional<StripeObject> objet = event.getDataObjectDeserializer().getObject();
            if (objet.isPresent() && objet.get() instanceof Session session) {
                traiterSession(session);
            } else {
                logger.warn("Événement {} sans objet Session exploitable (version d'API différente ?).", event.getType());
            }
        }

        // Toujours 200 pour les événements reçus et vérifiés (sinon Stripe les renvoie en boucle).
        return ResponseEntity.ok("reçu");
    }

    /** Confirme la réservation liée à la session, de façon idempotente. */
    private void traiterSession(Session session) {
        try {
            if (!"paid".equals(session.getPaymentStatus())) return;

            String ref = session.getClientReferenceId();
            if (ref == null) return;
            Long reservationId = Long.valueOf(ref);

            Reservation r = reservationService.getReservationById(reservationId);
            if (r == null) {
                logger.warn("Webhook : réservation {} introuvable.", reservationId);
                return;
            }
            if (r.getPayment() != null) return;   // déjà confirmée (par la redirection ou un précédent webhook)

            double amount = (session.getAmountTotal() != null) ? session.getAmountTotal() / 100.0
                    : bikeService.computeTotal(r.getBike(), r.getDuration() != null ? r.getDuration() : 1);

            paymentService.confirmPayment(r, amount, session.getPaymentIntent());
            logger.info("Webhook : paiement confirmé pour la réservation {}.", reservationId);
        } catch (NumberFormatException e) {
            logger.warn("Webhook : clientReferenceId non numérique « {} ».", session.getClientReferenceId());
        } catch (Exception e) {
            logger.error("Webhook : échec du traitement de la session {} : {}", session.getId(), e.getMessage());
        }
    }
}
