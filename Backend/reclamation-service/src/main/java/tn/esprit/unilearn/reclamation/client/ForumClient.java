package tn.esprit.unilearn.reclamation.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import tn.esprit.unilearn.reclamation.dto.remote.ForumQuestionDto;

import java.util.List;

/** Client OpenFeign vers MS4 Forum (nom Eureka du service d'Akrem : MS4-FORUM). */
@FeignClient(name = "MS4-FORUM")
public interface ForumClient {

    @GetMapping("/api/questions/{id}")
    ForumQuestionDto findById(@PathVariable("id") String id);

    /** Questions du forum d'un cours (parametre "course" dans l'API de MS4). */
    @GetMapping("/api/questions")
    List<ForumQuestionDto> findByCourse(@RequestParam("course") Long courseId);
}
