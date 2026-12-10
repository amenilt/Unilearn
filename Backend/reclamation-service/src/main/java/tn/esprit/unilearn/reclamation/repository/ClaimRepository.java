package tn.esprit.unilearn.reclamation.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.esprit.unilearn.reclamation.entity.Claim;
import tn.esprit.unilearn.reclamation.entity.ClaimStatus;
import tn.esprit.unilearn.reclamation.entity.ClaimType;

import java.time.LocalDateTime;
import java.util.List;

public interface ClaimRepository extends JpaRepository<Claim, Long> {

    /** Doublon : cet etudiant a-t-il deja depose cette reclamation (meme type, meme objet) ? */
    boolean existsByStudentIdAndTypeAndReferenceId(String studentId, ClaimType type, String referenceId);

    /** Nombre de signalements deja recus par un meme message du forum. */
    long countByTypeAndReferenceId(ClaimType type, String referenceId);

    List<Claim> findByStudentIdAndCourseId(String studentId, Long courseId);

    /** Candidates a l'escalade automatique : encore OPEN, pas encore escaladees, trop anciennes. */
    List<Claim> findByStatusAndEscalatedFalseAndCreatedAtBefore(ClaimStatus status, LocalDateTime limit);

    /** Fair-play (appele par MS5) : litiges de duel visant un joueur. */
    List<Claim> findByTypeAndTargetUserId(ClaimType type, String targetUserId);

    /** Litiges deja deposes par un joueur, par statut (detection des plaintes abusives). */
    long countByTypeAndStudentIdAndStatus(ClaimType type, String studentId, ClaimStatus status);

    long countByStatus(ClaimStatus status);
}
