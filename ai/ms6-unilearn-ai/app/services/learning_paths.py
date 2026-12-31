from datetime import datetime, timezone

from sqlalchemy.orm import Session

from app.models.learning_path import LearningPath
from app.models.learning_path_step import LearningPathStep
from app.repositories.learning_paths import LearningPathRepository
from app.schemas.recommendation import CourseRecommendation


class LearningPathService:
    def __init__(
        self,
        session: Session,
        repository: LearningPathRepository,
    ) -> None:
        self.session = session
        self.repository = repository

    def create(
        self,
        subject_id: str,
        title: str,
        recommendations: list[CourseRecommendation],
    ) -> LearningPath:
        path = LearningPath(
            subject_id=subject_id,
            title=title,
            prerequisites_available=False,
            steps=[
                LearningPathStep(
                    position=position,
                    course_id=item.course_id,
                    course_title=item.title,
                    objectives=item.matched_terms,
                )
                for position, item in enumerate(recommendations, start=1)
            ],
        )
        self.repository.add(path)
        self.session.commit()
        self.session.refresh(path)
        return path

    def get(self, path_id: int, subject_id: str) -> LearningPath | None:
        return self.repository.get_for_subject(path_id, subject_id)

    def list(self, subject_id: str) -> list[LearningPath]:
        return self.repository.list_for_subject(subject_id)

    def set_step_completion(
        self,
        path_id: int,
        step_id: int,
        subject_id: str,
        completed: bool,
    ) -> LearningPath | None:
        path = self.repository.get_for_subject(path_id, subject_id)
        if path is None or not any(step.id == step_id for step in path.steps):
            return None

        step = next(step for step in path.steps if step.id == step_id)
        step.completed = completed
        step.completed_at = datetime.now(timezone.utc) if completed else None
        path.updated_at = datetime.now(timezone.utc)
        path.status = (
            "completed"
            if path.steps and all(path_step.completed for path_step in path.steps)
            else "active"
        )
        self.session.commit()
        self.session.refresh(path)
        return path

    def delete(self, path_id: int, subject_id: str) -> bool:
        path = self.repository.get_for_subject(path_id, subject_id)
        if path is None:
            return False
        self.repository.delete(path)
        self.session.commit()
        return True
