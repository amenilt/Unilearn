package tn.esprit.unilearn.reclamation.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import tn.esprit.unilearn.reclamation.dto.*;
import tn.esprit.unilearn.reclamation.dto.remote.CourseDto;
import tn.esprit.unilearn.reclamation.dto.remote.StudentDto;
import tn.esprit.unilearn.reclamation.entity.Claim;
import tn.esprit.unilearn.reclamation.entity.ClaimComment;
import tn.esprit.unilearn.reclamation.entity.ClaimPriority;
import tn.esprit.unilearn.reclamation.entity.ClaimStatus;
import tn.esprit.unilearn.reclamation.entity.ClaimType;
import tn.esprit.unilearn.reclamation.service.ClaimService;
import tn.esprit.unilearn.reclamation.service.ForumReportService;
import tn.esprit.unilearn.reclamation.service.QuizContestService;
import tn.esprit.unilearn.reclamation.service.StudentDossierService;

import java.util.List;
import java.util.Map;

/** Contrat d'API de MS3 (cf. diapo "MS3 Reclamations" de la conception). */
@RestController
@RequestMapping("/api/claims")
@Tag(name = "Reclamations", description = "Depot, suivi et traitement des reclamations des etudiants")
public class ClaimController {

    private final ClaimService service;
    private final QuizContestService quizContestService;
    private final ForumReportService forumReportService;
    private final StudentDossierService dossierService;

    @Value("${server.port}")
    private String port;

    public ClaimController(ClaimService service, QuizContestService quizContestService,
                           ForumReportService forumReportService, StudentDossierService dossierService) {
        this.service = service;
        this.quizContestService = quizContestService;
        this.forumReportService = forumReportService;
        this.dossierService = dossierService;
    }

    @Operation(summary = "Port de l'instance qui repond",
            description = "Permet de voir quelle instance (8083 ou 8093) traite la requete : utile pour observer le load balancing via la Gateway.")
    @GetMapping("/hello")
    public Map<String, String> hello() {
        return Map.of("service", "MS3-RECLAMATIONS", "port", port);
    }

    // ===== Atelier 3 - demonstration guidee : un appel Feign brut =====

    @Operation(summary = "[Feign] Recuperer un etudiant via MS-ETUDIANTS",
            description = "Demonstration OpenFeign : MS3 appelle http://MS-ETUDIANTS/api/students/{id} (nom Eureka, pas d'URL en dur).")
    @GetMapping("/remote/students/{id}")
    public StudentDto remoteStudent(@PathVariable String id) {
        return service.getStudent(id);
    }

    @Operation(summary = "[Feign] Recuperer un cours via MS1-COURS",
            description = "Le champ servedBy montre quelle instance de MS1 a repondu (round robin si 2 instances).")
    @GetMapping("/remote/courses/{id}")
    public CourseDto remoteCourse(@PathVariable Long id) {
        return service.getCourse(id);
    }

    // ===== CRUD des reclamations =====

    @Operation(summary = "Lister les reclamations", description = "Filtres optionnels : statut, etudiant, cours, type, priorite.")
    @ApiResponse(responseCode = "200", description = "Liste des reclamations")
    @GetMapping
    public List<Claim> findAll(@Parameter(description = "OPEN, IN_PROGRESS, RESOLVED ou REJECTED")
                               @RequestParam(required = false) ClaimStatus status,
                               @Parameter(description = "Identifiant de l'etudiant, ex. etu-001")
                               @RequestParam(required = false) String studentId,
                               @Parameter(description = "Identifiant du cours, ex. 1")
                               @RequestParam(required = false) Long courseId,
                               @Parameter(description = "COURSE, QUIZ_GRADE, FORUM_REPORT ou DUEL_DISPUTE")
                               @RequestParam(required = false) ClaimType type,
                               @Parameter(description = "LOW, NORMAL, HIGH ou URGENT")
                               @RequestParam(required = false) ClaimPriority priority) {
        return service.findAll(status, studentId, courseId, type, priority);
    }

    // ===== Fonctionnalites synchrones (Feign) =====

    @Operation(summary = "[Sync 1 - MS2] Contester une note de quiz",
            description = "MS3 verifie dans MS2 Quiz que l'etudiant a passe le quiz et copie sa note officielle. "
                    + "404 quiz ou tentative introuvable ; 409 delai depasse (7 j), note maximale ou deja contestee. "
                    + "Priorite HIGH si la note est sous la moyenne.")
    @ApiResponse(responseCode = "201", description = "Contestation enregistree")
    @PostMapping("/quiz-contest")
    @ResponseStatus(HttpStatus.CREATED)
    public Claim contestQuiz(@Valid @RequestBody QuizContestRequest req) {
        return quizContestService.contest(req);
    }

    @Operation(summary = "[Sync 2 - MS4] Signaler un message du forum",
            description = "MS3 verifie dans MS4 Forum que la question (ou la reponse) existe et recupere son auteur. "
                    + "409 si on signale son propre message ou deux fois le meme. "
                    + "Priorite : NORMAL, puis HIGH au 2e signalement, URGENT au 3e ; harcelement toujours HIGH.")
    @ApiResponse(responseCode = "201", description = "Signalement enregistre")
    @PostMapping("/forum-report")
    @ResponseStatus(HttpStatus.CREATED)
    public Claim reportForum(@Valid @RequestBody ForumReportRequest req) {
        return forumReportService.report(req);
    }

    @Operation(summary = "[Sync 4 - MS1 + MS2 + MS4] Dossier d'un etudiant pour un cours",
            description = "Notes de quiz (MS2), activite au forum (MS4), reclamations (MS3) et alertes calculees "
                    + "(moyenne faible, risque de decrochage, reclamations repetees). "
                    + "Si MS2 ou MS4 est en panne, sa section est marquee disponible=false.")
    @GetMapping("/dossier")
    public Map<String, Object> dossier(@RequestParam String studentId, @RequestParam Long courseId) {
        return dossierService.dossier(studentId, courseId);
    }

    @Operation(summary = "Score de fair-play d'un joueur (appele par MS5 avant un duel)",
            description = "Calcule a partir des litiges de duel visant ce joueur. allowedToDuel=false a partir de 2 litiges confirmes.")
    @GetMapping("/fair-play/{userId}")
    public Map<String, Object> fairPlay(@PathVariable String userId) {
        return service.fairPlay(userId);
    }

    @Operation(summary = "Recuperer une reclamation enrichie",
            description = "La reclamation + l'etudiant (Feign -> MS-ETUDIANTS) + le cours (Feign -> MS1-COURS).")
    @ApiResponse(responseCode = "200", description = "Reclamation trouvee")
    @ApiResponse(responseCode = "404", description = "Reclamation, etudiant ou cours introuvable")
    @ApiResponse(responseCode = "503", description = "Service distant indisponible")
    @GetMapping("/{id}")
    public ClaimDetails findById(@PathVariable Long id) {
        return service.findDetails(id);
    }

    @Operation(summary = "Deposer une reclamation",
            description = "Regles : 1) etudiant existe (404) 2) cours existe (404) 3) cours disponible (409) "
                    + "4) une seule reclamation par etudiant et par cours (409) 5) incidentDate pas dans le futur (400).")
    @ApiResponse(responseCode = "201", description = "Reclamation creee (statut OPEN)")
    @ApiResponse(responseCode = "400", description = "Champ manquant ou date dans le futur")
    @ApiResponse(responseCode = "404", description = "Etudiant ou cours introuvable")
    @ApiResponse(responseCode = "409", description = "Cours ferme ou reclamation deja deposee")
    @ApiResponse(responseCode = "503", description = "MS-ETUDIANTS ou MS1-COURS indisponible")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Claim create(@Valid @RequestBody ClaimRequest req) {
        return service.create(req);
    }

    @Operation(summary = "Modifier le sujet, la description ou la date (seulement si OPEN)")
    @ApiResponse(responseCode = "200", description = "Reclamation modifiee")
    @ApiResponse(responseCode = "400", description = "Date dans le futur")
    @ApiResponse(responseCode = "404", description = "Reclamation introuvable")
    @ApiResponse(responseCode = "409", description = "Reclamation deja prise en charge")
    @PutMapping("/{id}")
    public Claim update(@PathVariable Long id, @Valid @RequestBody ClaimUpdateRequest req) {
        return service.update(id, req);
    }

    @Operation(summary = "Retirer une reclamation")
    @ApiResponse(responseCode = "204", description = "Reclamation supprimee")
    @ApiResponse(responseCode = "404", description = "Reclamation introuvable")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Changer le statut",
            description = "Transitions autorisees : OPEN -> IN_PROGRESS ou REJECTED ; IN_PROGRESS -> RESOLVED ou REJECTED.")
    @ApiResponse(responseCode = "200", description = "Statut modifie")
    @ApiResponse(responseCode = "404", description = "Reclamation introuvable")
    @ApiResponse(responseCode = "409", description = "Transition interdite")
    @PatchMapping("/{id}/status")
    public Claim changeStatus(@PathVariable Long id, @Valid @RequestBody StatusRequest req) {
        return service.changeStatus(id, req.status());
    }

    @Operation(summary = "Ajouter un commentaire")
    @ApiResponse(responseCode = "201", description = "Commentaire ajoute")
    @ApiResponse(responseCode = "404", description = "Reclamation introuvable")
    @PostMapping("/{id}/comments")
    @ResponseStatus(HttpStatus.CREATED)
    public ClaimComment addComment(@PathVariable Long id, @Valid @RequestBody CommentRequest req) {
        return service.addComment(id, req);
    }

    @Operation(summary = "Lister les commentaires d'une reclamation")
    @ApiResponse(responseCode = "200", description = "Commentaires")
    @ApiResponse(responseCode = "404", description = "Reclamation introuvable")
    @GetMapping("/{id}/comments")
    public List<ClaimComment> comments(@PathVariable Long id) {
        return service.findById(id).getComments();
    }
}
