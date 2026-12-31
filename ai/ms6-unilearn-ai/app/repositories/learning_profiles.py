from sqlalchemy.orm import Session

from app.models.learning_profile import LearningProfile


class LearningProfileRepository:
    def __init__(self, session: Session) -> None:
        self.session = session

    def get(self, subject_id: str) -> LearningProfile | None:
        return self.session.get(LearningProfile, subject_id)

    def add(self, profile: LearningProfile) -> LearningProfile:
        self.session.add(profile)
        return profile

    def delete(self, profile: LearningProfile) -> None:
        self.session.delete(profile)
