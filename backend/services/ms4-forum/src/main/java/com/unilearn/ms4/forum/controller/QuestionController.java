package com.unilearn.ms4.forum.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import com.unilearn.ms4.forum.dto.ForumDtos.AnswerRequest;
import com.unilearn.ms4.forum.dto.ForumDtos.QuestionRequest;
import com.unilearn.ms4.forum.entity.Answer;
import com.unilearn.ms4.forum.entity.Question;
import com.unilearn.ms4.forum.security.CurrentUser;
import com.unilearn.ms4.forum.service.ForumService;
import com.unilearn.ms4.forum.exception.BadRequestException;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/questions")
@Tag(name = "Questions", description = "Gestion des questions du forum et de leurs reponses")
public class QuestionController {

    private final ForumService service;

    @Value("${server.port}")
    private String port;

    public QuestionController(ForumService service) {
        this.service = service;
    }

    /** Permet de voir quelle instance repond (utile avec 2 instances). */
    @Operation(summary = "Indique le port de l'instance qui repond (test du load balancing)")
    @GetMapping("/hello")
    public Map<String, String> hello() {
        return Map.of("service", "ms4-forum", "port", port, "message", "Hello from MS4 Forum");
    }

    @Operation(summary = "Creer une question")
    @ApiResponse(responseCode = "201", description = "Question creee")
    @ApiResponse(responseCode = "400", description = "Donnees invalides")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Question create(@Valid @RequestBody QuestionRequest req) {
        return service.createQuestion(req.withAuthorId(requireAuthor(req.authorId())));
    }

    /** GET /api/questions            -> toutes les questions
     *  GET /api/questions?course=1   -> questions d'un cours */
    @Operation(summary = "Lister les questions (filtre optionnel par cours)")
    @GetMapping
    public List<Question> list(@RequestParam(name = "course", required = false) Long courseId) {
        return service.listQuestions(courseId);
    }

    @Operation(summary = "Recuperer une question par ID")
    @ApiResponse(responseCode = "200", description = "Question trouvee")
    @ApiResponse(responseCode = "404", description = "Question introuvable")
    @GetMapping("/{id}")
    public Question get(@PathVariable String id) {
        return service.getQuestion(id);
    }

    @Operation(summary = "Modifier une question")
    @ApiResponse(responseCode = "200", description = "Question modifiee")
    @ApiResponse(responseCode = "404", description = "Question introuvable")
    @PutMapping("/{id}")
    public Question update(@PathVariable String id, @Valid @RequestBody QuestionRequest req) {
        return service.updateQuestion(id, req);
    }

    @Operation(summary = "Supprimer une question")
    @ApiResponse(responseCode = "204", description = "Question supprimee")
    @ApiResponse(responseCode = "404", description = "Question introuvable")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String id) {
        service.deleteQuestion(id);
    }

    // ----- reponses d'une question -----

    @Operation(summary = "Ajouter une reponse a une question")
    @ApiResponse(responseCode = "201", description = "Reponse ajoutee")
    @ApiResponse(responseCode = "404", description = "Question introuvable")
    @PostMapping("/{id}/answers")
    @ResponseStatus(HttpStatus.CREATED)
    public Answer addAnswer(@PathVariable String id, @Valid @RequestBody AnswerRequest req) {
        return service.addAnswer(id, req.withAuthorId(requireAuthor(req.authorId())));
    }

    @Operation(summary = "Lister les reponses d'une question")
    @GetMapping("/{id}/answers")
    public List<Answer> answers(@PathVariable String id) {
        return service.listAnswers(id);
    }

    /** Auteur = utilisateur du jeton Keycloak (le champ authorId du corps est ignore). */
    static String requireAuthor(String fromBody) {
        String author = CurrentUser.authorOr(fromBody);
        if (author == null || author.isBlank()) {
            throw new BadRequestException("authorId manquant");
        }
        return author;
    }
}
