from typing import Literal

from fastapi import APIRouter, Depends, HTTPException, Query

from app.api.dependencies import get_analysis_service
from app.api.openapi_responses import (
    authentication_errors,
    documented_error,
    validation_error,
    with_errors,
)
from app.core.config import Settings, get_settings
from app.core.security import UserContext, require_student
from app.schemas.analysis import (
    AnalysisHistoryItem,
    FailureRiskRequest,
    FailureRiskResponse,
    PerformanceAnalysisRequest,
    PerformanceAnalysisResponse,
)
from app.services.analysis_history import AnalysisHistoryService

router = APIRouter(prefix="/api/v1/analysis", tags=["performance analysis"])


@router.post(
    "/results",
    response_model=PerformanceAnalysisResponse,
    summary="Summarize student assessment results",
    description="Returns overall and per-course averages, median, and chronological score change, and persists the submitted input and result with unverified provenance.",
    responses=with_errors(
        authentication_errors(), validation_error("body", "results")
    ),
)
def analyze_my_results(
    body: PerformanceAnalysisRequest,
    user: UserContext = Depends(require_student),
    analyses: AnalysisHistoryService = Depends(get_analysis_service),
) -> PerformanceAnalysisResponse:
    return analyses.analyze_results(user.subject, body)


@router.post(
    "/failure-risk",
    response_model=FailureRiskResponse,
    summary="Estimate an explainable failure-risk indicator",
    description="Applies configurable heuristic thresholds and persists the submitted input and result with unverified provenance. This is not a calibrated probability or an academic decision.",
    responses=with_errors(
        authentication_errors(), validation_error("body", "results")
    ),
)
def estimate_my_failure_risk(
    body: FailureRiskRequest,
    user: UserContext = Depends(require_student),
    settings: Settings = Depends(get_settings),
    analyses: AnalysisHistoryService = Depends(get_analysis_service),
) -> FailureRiskResponse:
    return analyses.predict_failure_risk(user.subject, body, settings)


@router.get(
    "/history",
    response_model=list[AnalysisHistoryItem],
    summary="List saved performance and risk analyses",
    description="Returns this student's persisted submissions and results, marked as student-submitted and unverified against MS2.",
    responses=with_errors(
        {
            200: {
                "description": "Newest analysis records first.",
                "content": {
                    "application/json": {
                        "schema": {
                            "type": "array",
                            "items": {"$ref": "#/components/schemas/AnalysisHistoryItem"},
                            "examples": [[]],
                        }
                    }
                },
            }
        },
        authentication_errors(),
        validation_error("query", "limit"),
    ),
)
def list_analysis_history(
    analysis_type: Literal["performance", "failure_risk"] | None = Query(
        default=None,
        description="Optional analysis type filter.",
        examples=["performance"],
    ),
    limit: int = Query(default=20, ge=1, le=100, examples=[20]),
    offset: int = Query(default=0, ge=0, examples=[0]),
    user: UserContext = Depends(require_student),
    analyses: AnalysisHistoryService = Depends(get_analysis_service),
) -> list[AnalysisHistoryItem]:
    return analyses.list_history(user.subject, analysis_type, limit, offset)


@router.get(
    "/history/{record_id}",
    response_model=AnalysisHistoryItem,
    summary="Get one saved analysis record",
    description="Returns the submitted data, computed result, and provenance for a record owned by the authenticated student.",
    responses=with_errors(
        authentication_errors(),
        validation_error("path", "record_id"),
        {
            404: documented_error(
                "Record does not exist or is owned by another student",
                "Analysis record not found",
            )
        },
    ),
)
def get_analysis_history_item(
    record_id: int,
    user: UserContext = Depends(require_student),
    analyses: AnalysisHistoryService = Depends(get_analysis_service),
) -> AnalysisHistoryItem:
    record = analyses.get_history_item(record_id, user.subject)
    if record is None:
        raise HTTPException(status_code=404, detail="Analysis record not found")
    return record
