from typing import Any, Literal

from sqlalchemy.orm import Session

from app.core.config import Settings
from app.models.analysis_record import LearningAnalysisRecord
from app.repositories.analysis_records import AnalysisRecordRepository
from app.schemas.analysis import (
    AnalysisHistoryItem,
    FailureRiskRequest,
    FailureRiskResponse,
    PerformanceAnalysisRequest,
    PerformanceAnalysisResponse,
)
from app.services.analysis import analyze_results, predict_failure_risk


class AnalysisHistoryService:
    provenance = "student_submitted_unverified"

    def __init__(
        self,
        session: Session,
        repository: AnalysisRecordRepository,
    ) -> None:
        self.session = session
        self.repository = repository

    def analyze_results(
        self,
        subject_id: str,
        request: PerformanceAnalysisRequest,
    ) -> PerformanceAnalysisResponse:
        result = analyze_results(request)
        self._save(
            subject_id,
            "performance",
            request.model_dump(mode="json"),
            result.model_dump(mode="json"),
        )
        return result

    def predict_failure_risk(
        self,
        subject_id: str,
        request: FailureRiskRequest,
        settings: Settings,
    ) -> FailureRiskResponse:
        result = predict_failure_risk(request, settings)
        self._save(
            subject_id,
            "failure_risk",
            request.model_dump(mode="json"),
            result.model_dump(mode="json"),
        )
        return result

    def list_history(
        self,
        subject_id: str,
        analysis_type: Literal["performance", "failure_risk"] | None,
        limit: int,
        offset: int,
    ) -> list[AnalysisHistoryItem]:
        return [
            AnalysisHistoryItem.model_validate(record)
            for record in self.repository.list_for_subject(
                subject_id,
                analysis_type,
                limit,
                offset,
            )
        ]

    def get_history_item(
        self,
        record_id: int,
        subject_id: str,
    ) -> AnalysisHistoryItem | None:
        record = self.repository.get_for_subject(record_id, subject_id)
        return AnalysisHistoryItem.model_validate(record) if record is not None else None

    def _save(
        self,
        subject_id: str,
        analysis_type: Literal["performance", "failure_risk"],
        input_data: dict[str, Any],
        result_data: dict[str, Any],
    ) -> None:
        record = LearningAnalysisRecord(
            subject_id=subject_id,
            analysis_type=analysis_type,
            input_data=input_data,
            result_data=result_data,
            provenance=self.provenance,
        )
        self.repository.add(record)
        self.session.commit()
        self.session.refresh(record)
