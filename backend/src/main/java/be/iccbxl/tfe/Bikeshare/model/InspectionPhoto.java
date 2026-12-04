package be.iccbxl.tfe.Bikeshare.model;

import jakarta.persistence.*;
import lombok.Data;
import java.time.LocalDateTime;

/**
 * Photo d'état des lieux d'une location (constat contradictoire).
 *
 * <p>Chaque participant (propriétaire comme locataire) peut en ajouter, au départ
 * ({@link InspectionMoment#BEFORE}) comme au retour ({@link InspectionMoment#AFTER}).
 * Elles servent de preuve en cas de litige (cf. dispositifs de tiers de confiance).</p>
 */
@Data
@Entity
@Table(name = "inspection_photos")
public class InspectionPhoto {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Chemin web du fichier (ex. « /uploads/inspections/xxx.jpg »). */
    private String url;

    @Enumerated(EnumType.STRING)
    private InspectionMoment moment;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @ManyToOne
    @JoinColumn(name = "reservation_id", nullable = false)
    private Reservation reservation;

    /** Auteur du cliché : permet d'afficher qui a constaté quoi et de limiter la suppression. */
    @ManyToOne
    @JoinColumn(name = "uploaded_by")
    private User uploadedBy;

    @PrePersist
    public void prePersist() { if (createdAt == null) createdAt = LocalDateTime.now(); }
}
