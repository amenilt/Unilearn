from sqlalchemy import select
from sqlalchemy.orm import Session, selectinload

from app.models.learning_path import LearningPath


class LearningPathRepository:
    def __init__(self, session: Session) -> None:
        self.session = session

    def get_for_subject(self, path_id: int, subject_id: str) -> LearningPath | None:
        statement = (
            select(LearningPath)
            .options(selectinload(LearningPath.steps))
            .where(
                LearningPath.id == path_id,
                LearningPath.subject_id == subject_id,
            )
        )
        return self.session.scalar(statement)

    def list_for_subject(self, subject_id: str) -> list[LearningPath]:
        statement = (
            select(LearningPath)
            .options(selectinload(LearningPath.steps))
            .where(LearningPath.subject_id == subject_id)
            .order_by(LearningPath.created_at.desc(), LearningPath.id.desc())
        )
        return list(self.session.scalars(statement))

    def add(self, path: LearningPath) -> LearningPath:
        self.session.add(path)
        return path

    def delete(self, path: LearningPath) -> None:
        self.session.delete(path)
