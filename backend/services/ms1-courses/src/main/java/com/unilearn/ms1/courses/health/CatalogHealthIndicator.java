package com.unilearn.ms1.courses.health;

import com.unilearn.ms1.courses.domain.CourseStatus;
import com.unilearn.ms1.courses.repository.CourseRepository;
import org.springframework.boot.actuate.health.AbstractHealthIndicator;
import org.springframework.boot.actuate.health.Health;
import org.springframework.stereotype.Component;

/**
 * Adds a "catalog" component to /actuator/health: can MS1 really read its courses?
 * If the query fails (MySQL stopped, table missing), AbstractHealthIndicator answers DOWN.
 */
@Component
public class CatalogHealthIndicator extends AbstractHealthIndicator {

    private final CourseRepository courseRepository;

    public CatalogHealthIndicator(CourseRepository courseRepository) {
        super("The course catalog cannot be read");
        this.courseRepository = courseRepository;
    }

    @Override
    protected void doHealthCheck(Health.Builder builder) {
        builder.up()
                .withDetail("courses", courseRepository.count())
                .withDetail("publishedCourses", courseRepository.countByStatus(CourseStatus.PUBLISHED));
    }
}
