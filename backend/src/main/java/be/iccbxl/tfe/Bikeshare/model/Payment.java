package be.iccbxl.tfe.Bikeshare.model;

import jakarta.persistence.*;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@Entity
@Table(name = "payments")
public class Payment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "created_at")    private LocalDateTime createdAt;
    @Column(name = "payment_mode")  private String paymentMode;
    @Column(name = "total_price")   private double totalPrice;
    @Enumerated(EnumType.STRING)
    private PaymentStatus statut;
    @Column(name = "part_bikeshare") private double partBikeshare; // commission

    /**
     * Identifiant du PaymentIntent Stripe lié à ce paiement (ex. « pi_3Q... »).
     * Indispensable pour déclencher un remboursement automatique via l'API Stripe.
     * Nul pour les paiements antérieurs à cette fonctionnalité (remboursement alors manuel).
     */
    @Column(name = "stripe_payment_intent_id")
    private String stripePaymentIntentId;

    @OneToOne
    @JoinColumn(name = "reservation_id")
    private Reservation reservation;

    @OneToOne(mappedBy = "payment", cascade = CascadeType.ALL)
    private Refund refund;

    @OneToOne(mappedBy = "payment", cascade = CascadeType.ALL)
    private Gain gain;

    @PrePersist
    public void prePersist() { if (createdAt == null) createdAt = LocalDateTime.now(); }
}
