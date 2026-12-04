package be.iccbxl.tfe.Bikeshare.service.serviceImpl;

import be.iccbxl.tfe.Bikeshare.model.ReservationStatus;

import be.iccbxl.tfe.Bikeshare.DTO.MapperDTO;
import be.iccbxl.tfe.Bikeshare.DTO.ReservationDTO;
import be.iccbxl.tfe.Bikeshare.model.Bike;
import be.iccbxl.tfe.Bikeshare.model.Reservation;
import be.iccbxl.tfe.Bikeshare.model.User;
import be.iccbxl.tfe.Bikeshare.repository.BikeRepository;
import be.iccbxl.tfe.Bikeshare.repository.ReservationRepository;
import be.iccbxl.tfe.Bikeshare.service.ReservationOverlapException;
import be.iccbxl.tfe.Bikeshare.service.ReservationServiceI;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class ReservationService implements ReservationServiceI {

    /** « Maintenant » se calcule à l'heure de Bruxelles : le serveur tourne en UTC. */
    private static final ZoneId FUSEAU = ZoneId.of("Europe/Brussels");

    /** Statuts considérés comme « en cours » : bloquent la suppression du vélo. */
    private static final List<ReservationStatus> ACTIVE_STATUSES =
            List.of(ReservationStatus.PENDING, ReservationStatus.CONFIRMED);

    /** Statuts qui bloquent le calendrier : une demande en attente réserve déjà les dates. */
    private static final List<ReservationStatus> BOOKED_STATUSES =
            List.of(ReservationStatus.PENDING, ReservationStatus.CONFIRMED);

    @Autowired private ReservationRepository reservationRepository;
    @Autowired private BikeRepository bikeRepository;

    @Override public List<Reservation> getAllReservations() { return reservationRepository.findAll(); }

    @Override
    public List<ReservationDTO> getAllReservationsDTOs() {
        return reservationRepository.findAll().stream()
                .map(MapperDTO::toReservationDTO).collect(Collectors.toList());
    }

    @Override public Reservation getReservationById(Long id) { return reservationRepository.findById(id).orElse(null); }
    @Override public Reservation addReservation(Reservation r) { return reservationRepository.save(r); }
    @Override public Reservation saveReservation(Reservation r) { return reservationRepository.save(r); }

    @Override
    public int terminerLocationsPassees(LocalDate aujourdhui) {
        int terminees = 0;
        for (Reservation r : reservationRepository.findAll()) {
            if (r.doitEtreTerminee(aujourdhui)) {
                r.setStatut(ReservationStatus.COMPLETED);
                reservationRepository.save(r);
                terminees++;
            }
        }
        return terminees;
    }

    /**
     * Crée une réservation : construit l'objet, calcule la durée en jours et fixe le statut
     * initial (AUTOMATIC = confirmée d'office, sinon PENDING en attente du propriétaire),
     * puis l'enregistre. Règles centralisées, appelées par le site ET l'API.
     *
     * <p>Transactionnelle et protégée contre la condition de course de double réservation :
     * le vélo est d'abord chargé avec un verrou pessimiste (premier accès BDD de la transaction),
     * ce qui sérialise les demandes concurrentes sur le même vélo ; le chevauchement est ensuite
     * revérifié <em>dans</em> la transaction, donc après avoir vu les réservations déjà validées.
     * En cas de chevauchement, {@link ReservationOverlapException} est levée et la transaction
     * est annulée.</p>
     */
    @Override
    @Transactional
    public Reservation createReservation(User user, Bike bike, LocalDate start, LocalDate end, String assurance) {
        // 1) Verrou pessimiste sur la ligne du vélo : premier accès BDD de la transaction.
        //    Les créations concurrentes pour ce vélo s'exécutent désormais l'une après l'autre.
        Bike locked = bikeRepository.findByIdForUpdate(bike.getId())
                .orElseThrow(() -> new IllegalStateException("Vélo introuvable : " + bike.getId()));

        // 2) Revérification du chevauchement une fois le verrou acquis : à ce stade, une réservation
        //    concurrente déjà validée est visible, ce que le pré-contrôle du contrôleur ne garantit pas.
        if (hasBookingOverlap(locked.getId(), start, end)) {
            throw new ReservationOverlapException(
                    "Ces dates ne sont plus disponibles : le vélo vient d'être réservé sur cette période.");
        }

        // 3) Création proprement dite.
        Reservation r = new Reservation();
        r.setBike(locked);
        r.setUser(user);
        r.setStartLocation(start);
        r.setEndLocation(end);
        r.setDuration((int) ChronoUnit.DAYS.between(start, end));
        r.setAssurance(assurance);
        if ("AUTOMATIC".equalsIgnoreCase(locked.getReservationMode())) {
            r.confirmer(LocalDateTime.now(FUSEAU));
        } else {
            r.setStatut(ReservationStatus.PENDING);
        }
        return reservationRepository.save(r);
    }

    /** Vrai si l'utilisateur est le locataire OU le propriétaire du vélo de cette réservation. */
    @Override
    public boolean isParticipant(Reservation r, User user) {
        if (r == null || user == null || user.getId() == null) return false;
        boolean isRenter = r.getUser() != null && user.getId().equals(r.getUser().getId());
        boolean isOwner = r.getBike() != null && r.getBike().getUser() != null
                && user.getId().equals(r.getBike().getUser().getId());
        return isRenter || isOwner;
    }

    /** Une réservation ne se paie que si elle est confirmée et pas encore payée (refusée ou annulée : jamais). */
    @Override
    public boolean isPayable(Reservation r) {
        return r != null && ReservationStatus.CONFIRMED == r.getStatut() && r.getPayment() == null;
    }

    @Override
    public Reservation updateReservation(Long id, Reservation r) {
        r.setId(id);
        return reservationRepository.save(r);
    }

    @Override public void deleteReservation(Long id) { reservationRepository.deleteById(id); }

    @Override
    public List<ReservationDTO> getReservationsByUser(User user) {
        return reservationRepository.findByUser(user).stream()
                .map(MapperDTO::toReservationDTO).collect(Collectors.toList());
    }

    @Override
    public List<Reservation> getReservationsByStatusesAndUser(List<ReservationStatus> statuses, User user) {
        return reservationRepository.findByStatutInAndUser(statuses, user);
    }

    @Override
    public long getTotalConfirmedReservations() {
        return reservationRepository.countByStatut(ReservationStatus.CONFIRMED);
    }

    @Override
    public boolean hasActiveReservations(Long bikeId) {
        return reservationRepository.existsByBikeIdAndStatutIn(bikeId, ACTIVE_STATUSES);
    }

    @Override
    public List<Reservation> getReservationsOnOwnerBikes(User owner) {
        return reservationRepository.findByBikeUserId(owner.getId());
    }

    @Override
    public List<Reservation> getBookedReservationsForBike(Long bikeId) {
        return reservationRepository.findByBikeIdAndStatutIn(bikeId, BOOKED_STATUSES);
    }

    @Override
    public boolean hasBookingOverlap(Long bikeId, LocalDate start, LocalDate end) {
        return hasOverlapWithOthers(bikeId, start, end, null);
    }

    @Override
    public boolean hasOverlapWithOthers(Long bikeId, LocalDate start, LocalDate end, Long excludedReservationId) {
        if (start == null || end == null) return false;
        return getBookedReservationsForBike(bikeId).stream()
                .filter(r -> excludedReservationId == null || !excludedReservationId.equals(r.getId()))
                .anyMatch(r -> r.getStartLocation() != null && r.getEndLocation() != null
                        && !r.getStartLocation().isAfter(end)
                        && !r.getEndLocation().isBefore(start));
    }
}
