package com.unilearn.ms4.forum.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import com.unilearn.ms4.forum.dto.ForumDtos.AnswerRequest;
import com.unilearn.ms4.forum.dto.ForumDtos.VoteRequest;
import com.unilearn.ms4.forum.entity.Answer;
import com.unilearn.ms4.forum.entity.Question;
import com.unilearn.ms4.forum.service.ForumService;

@RestController
@RequestMapping("/api/answers")
@Tag(name = "Reponses", description = "Modification, vote et acceptation des reponses")
public class AnswerController {

    private final ForumService service;

    public AnswerController(ForumService service) {
        this.service = service;
    }

    @Operation(summary = "Modifier une reponse")
    @PutMapping("/{id}")
    public Answer update(@PathVariable String id, @Valid @RequestBody AnswerRequest req) {
        return service.updateAnswer(id, req);
    }

    @Operation(summary = "Supprimer une reponse")
    @ApiResponse(responseCode = "204", description = "Reponse supprimee")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String id) {
        service.deleteAnswer(id);
    }

    /** 200 si le vote est pris en compte, 409 si l'utilisateur a deja vote. */
    @Operation(summary = "Voter pour une reponse (un vote par utilisateur)")
    @ApiResponse(responseCode = "200", description = "Vote enregistre")
    @ApiResponse(responseCode = "409", description = "L'utilisateur a deja vote")
    @PostMapping("/{id}/vote")
    public Answer vote(@PathVariable String id, @RequestBody(required = false) VoteRequest req) {
        return service.vote(id, QuestionController.requireAuthor(req == null ? null : req.userId()));
    }

    /** Marque la reponse comme acceptee et la question comme resolue. */
    @Operation(summary = "Accepter une reponse (la question devient resolue)")
    @PatchMapping("/{id}/accept")
    public Question accept(@PathVariable String id) {
        return service.accept(id);
    }
}
