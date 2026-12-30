package com.unilearn.ms1.courses.config;

import com.unilearn.ms1.courses.domain.Category;
import com.unilearn.ms1.courses.domain.Chapter;
import com.unilearn.ms1.courses.domain.Course;
import com.unilearn.ms1.courses.domain.CourseStatus;
import com.unilearn.ms1.courses.domain.Lesson;
import com.unilearn.ms1.courses.domain.Subject;
import com.unilearn.ms1.courses.repository.CategoryRepository;
import com.unilearn.ms1.courses.repository.ChapterRepository;
import com.unilearn.ms1.courses.repository.CourseRepository;
import com.unilearn.ms1.courses.repository.LessonRepository;
import com.unilearn.ms1.courses.repository.SubjectRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Demo courses for the team platform (unilearn.demo-data=true), inserted only in an empty database.
 * Same ids, titles and teachers as the former ms1-cours-test: other services refer to courses 1, 2 and 3.
 */
@Component
@ConditionalOnProperty(name = "unilearn.demo-data", havingValue = "true")
public class DemoDataInitializer implements ApplicationRunner {

    private final CategoryRepository categoryRepository;
    private final SubjectRepository subjectRepository;
    private final CourseRepository courseRepository;
    private final ChapterRepository chapterRepository;
    private final LessonRepository lessonRepository;

    public DemoDataInitializer(
            CategoryRepository categoryRepository,
            SubjectRepository subjectRepository,
            CourseRepository courseRepository,
            ChapterRepository chapterRepository,
            LessonRepository lessonRepository
    ) {
        this.categoryRepository = categoryRepository;
        this.subjectRepository = subjectRepository;
        this.courseRepository = courseRepository;
        this.chapterRepository = chapterRepository;
        this.lessonRepository = lessonRepository;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments arguments) {
        if (categoryRepository.count() > 0) {
            return;
        }
        Category category = categoryRepository.save(new Category("Informatique", "Developpement et architecture"));
        Subject distributed = subjectRepository.save(
                new Subject(category, "Applications web distribuees", "Microservices et communication"));
        Subject java = subjectRepository.save(new Subject(category, "Java", "Langage et frameworks"));

        Course architecture = courseRepository.save(new Course(distributed, "ens-010",
                "Architecture web distribuee", "Microservices, Eureka, Gateway, Feign", CourseStatus.PUBLISHED));
        courseRepository.save(new Course(java, "ens-011",
                "Spring Boot avance", "JPA, securite, tests", CourseStatus.PUBLISHED));
        courseRepository.save(new Course(java, "ens-012",
                "Java EE (archive)", "Ancien cours, ferme", CourseStatus.ARCHIVED));

        Chapter introduction = chapterRepository.save(new Chapter(architecture, "Introduction aux microservices", 1));
        lessonRepository.save(new Lesson(introduction, "Du monolithe aux microservices", 1,
                "Un monolithe est decoupe en petits services independants, chacun avec sa propre base de donnees."));
        lessonRepository.save(new Lesson(introduction, "Decouverte de services avec Eureka", 2,
                "Chaque service s'inscrit dans Eureka sous son nom ; les autres le trouvent sans connaitre son adresse."));
    }
}
