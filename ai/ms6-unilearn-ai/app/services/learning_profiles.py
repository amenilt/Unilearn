from sqlalchemy.orm import Session

from app.models.learning_profile import LearningProfile
from app.repositories.learning_profiles import LearningProfileRepository
from app.schemas.profile import LearningProfileInput


class LearningProfileService:
    def __init__(
        self,
        session: Session,
        repository: LearningProfileRepository,
    ) -> None:
        self.session = session
        self.repository = repository

    def get(self, subject_id: str) -> LearningProfile | None:
        return self.repository.get(subject_id)

    def save(
        self,
        subject_id: str,
        profile_input: LearningProfileInput,
    ) -> LearningProfile:
        profile = self.repository.get(subject_id)
        if profile is None:
            profile = LearningProfile(
                subject_id=subject_id,
                **profile_input.model_dump(),
            )
        else:
            profile.interests = profile_input.interests
            profile.goals = profile_input.goals
            profile.preferences = profile_input.preferences

        self.repository.add(profile)
        self.session.commit()
        self.session.refresh(profile)
        return profile

    def delete(self, subject_id: str) -> None:
        profile = self.repository.get(subject_id)
        if profile is not None:
            self.repository.delete(profile)
            self.session.commit()
