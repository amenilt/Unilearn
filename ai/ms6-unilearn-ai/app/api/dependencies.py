from fastapi import Depends
from sqlalchemy.orm import Session

from app.core.config import Settings, get_settings
from app.db.session import get_db
from app.repositories.analysis_records import AnalysisRecordRepository
from app.repositories.async_analysis_tasks import AsyncAnalysisTaskRepository
from app.repositories.learning_paths import LearningPathRepository
from app.repositories.learning_profiles import LearningProfileRepository
from app.services.analysis_history import AnalysisHistoryService
from app.services.async_analysis_tasks import AsyncAnalysisTaskService
from app.services.learning_paths import LearningPathService
from app.services.learning_profiles import LearningProfileService
from app.services.demo_data import DemoQuizInsightsClient
from app.services.quiz_insights import QuizInsightsClient
from app.services.service_discovery import create_ms2_service_resolver


def get_path_service(
    session: Session = Depends(get_db),
) -> LearningPathService:
    return LearningPathService(session, LearningPathRepository(session))


def get_analysis_service(
    session: Session = Depends(get_db),
) -> AnalysisHistoryService:
    return AnalysisHistoryService(session, AnalysisRecordRepository(session))


def get_async_analysis_task_service(
    session: Session = Depends(get_db),
) -> AsyncAnalysisTaskService:
    return AsyncAnalysisTaskService(
        session,
        AsyncAnalysisTaskRepository(session),
    )


def get_profile_service(
    session: Session = Depends(get_db),
) -> LearningProfileService:
    return LearningProfileService(session, LearningProfileRepository(session))


def get_quiz_insights_client(
    settings: Settings = Depends(get_settings),
) -> QuizInsightsClient | DemoQuizInsightsClient:
    if settings.demo_mode:
        return DemoQuizInsightsClient()
    return QuizInsightsClient(
        settings.ms2_quizzes_url,
        timeout=settings.ms2_request_timeout_seconds,
        service_resolver=create_ms2_service_resolver(settings),
    )
