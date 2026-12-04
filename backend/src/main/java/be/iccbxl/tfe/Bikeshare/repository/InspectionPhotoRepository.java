package be.iccbxl.tfe.Bikeshare.repository;

import be.iccbxl.tfe.Bikeshare.model.InspectionPhoto;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface InspectionPhotoRepository extends JpaRepository<InspectionPhoto, Long> {

    /** Photos d'état des lieux d'une réservation, les plus anciennes d'abord. */
    List<InspectionPhoto> findByReservationIdOrderByIdAsc(Long reservationId);
}
