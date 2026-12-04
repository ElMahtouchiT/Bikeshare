package be.iccbxl.tfe.Bikeshare.service;

/**
 * Levée lorsqu'une création de réservation est rejetée parce que la période demandée
 * chevauche une réservation déjà validée, détectée au sein de la transaction verrouillée
 * (parade à la condition de course de double réservation). Non vérifiée : son déclenchement
 * provoque le rollback de la transaction de création.
 */
public class ReservationOverlapException extends RuntimeException {
    public ReservationOverlapException(String message) {
        super(message);
    }
}
