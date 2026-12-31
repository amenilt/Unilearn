from typing import Literal

from sqlalchemy import select
from sqlalchemy.orm import Session

from app.models.analysis_record import LearningAnalysisRecord


class AnalysisRecordRepository:
    def __init__(self, session: Session) -> None:
        self.session = session

    def add(self, record: LearningAnalysisRecord) -> LearningAnalysisRecord:
        self.session.add(record)
        return record

    def list_for_subject(
        self,
        subject_id: str,
        analysis_type: Literal["performance", "failure_risk"] | None,
        limit: int,
        offset: int,
    ) -> list[LearningAnalysisRecord]:
        statement = select(LearningAnalysisRecord).where(
            LearningAnalysisRecord.subject_id == subject_id
        )
        if analysis_type is not None:
            statement = statement.where(
                LearningAnalysisRecord.analysis_type == analysis_type
            )
        statement = statement.order_by(
            LearningAnalysisRecord.created_at.desc(),
            LearningAnalysisRecord.id.desc(),
        ).limit(limit).offset(offset)
        return list(self.session.scalars(statement))

    def get_for_subject(
        self,
        record_id: int,
        subject_id: str,
    ) -> LearningAnalysisRecord | None:
        statement = select(LearningAnalysisRecord).where(
            LearningAnalysisRecord.id == record_id,
            LearningAnalysisRecord.subject_id == subject_id,
        )
        return self.session.scalar(statement)
