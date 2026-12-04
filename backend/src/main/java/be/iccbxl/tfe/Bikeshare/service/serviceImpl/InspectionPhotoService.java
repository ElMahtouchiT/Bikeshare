package be.iccbxl.tfe.Bikeshare.service.serviceImpl;

import be.iccbxl.tfe.Bikeshare.model.InspectionMoment;
import be.iccbxl.tfe.Bikeshare.model.InspectionPhoto;
import be.iccbxl.tfe.Bikeshare.model.Reservation;
import be.iccbxl.tfe.Bikeshare.model.User;
import be.iccbxl.tfe.Bikeshare.repository.InspectionPhotoRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/** État des lieux photographiques d'une location (ajout, consultation, suppression). */
@Service
public class InspectionPhotoService {

    @Autowired private InspectionPhotoRepository inspectionPhotoRepository;
    @Autowired private FileStorageService fileStorageService;

    /** Toutes les photos d'une réservation (les deux moments confondus), les plus anciennes d'abord. */
    public List<InspectionPhoto> getForReservation(Long reservationId) {
        return inspectionPhotoRepository.findByReservationIdOrderByIdAsc(reservationId);
    }

    /**
     * Stocke les fichiers non vides et les rattache à la réservation pour le moment donné.
     * @return le nombre de photos effectivement enregistrées
     */
    public int addPhotos(Reservation reservation, InspectionMoment moment, User author, MultipartFile[] files) {
        if (files == null) return 0;
        int saved = 0;
        for (MultipartFile file : files) {
            if (file == null || file.isEmpty()) continue;
            String filename = fileStorageService.store(file, "inspections");
            InspectionPhoto photo = new InspectionPhoto();
            photo.setUrl("/uploads/inspections/" + filename);
            photo.setMoment(moment);
            photo.setReservation(reservation);
            photo.setUploadedBy(author);
            inspectionPhotoRepository.save(photo);
            saved++;
        }
        return saved;
    }

    public InspectionPhoto getById(Long id) {
        return inspectionPhotoRepository.findById(id).orElse(null);
    }

    /** Supprime la photo (fichier physique + enregistrement). */
    public void delete(InspectionPhoto photo) {
        if (photo == null) return;
        fileStorageService.delete(photo.getUrl());
        inspectionPhotoRepository.delete(photo);
    }
}
