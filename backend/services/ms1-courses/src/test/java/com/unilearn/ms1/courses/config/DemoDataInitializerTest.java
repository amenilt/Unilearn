package com.unilearn.ms1.courses.config;

import com.unilearn.ms1.courses.domain.Course;
import com.unilearn.ms1.courses.repository.ChapterRepository;
import com.unilearn.ms1.courses.repository.CourseRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "unilearn.demo-data=true",
        "spring.datasource.url=jdbc:h2:mem:ms1-demo-data;MODE=MySQL;DB_CLOSE_DELAY=-1"
})
@ActiveProfiles("test")
class DemoDataInitializerTest {

    @Autowired
    private DemoDataInitializer initializer;

    @Autowired
    private CourseRepository courseRepository;

    @Autowired
    private ChapterRepository chapterRepository;

    @Test
    void createsTheThreeCoursesKnownByTheOtherServicesOnlyOnce() {
        initializer.run(null); // a restart must not duplicate the data

        assertThat(courseRepository.findAll()).extracting(Course::getId).containsExactlyInAnyOrder(1L, 2L, 3L);
        assertThat(courseRepository.findById(1L).orElseThrow().getTeacherId()).isEqualTo("ens-010");
        assertThat(chapterRepository.findAllByCourseIdOrderByPositionAsc(1L)).hasSize(1);
    }
}
