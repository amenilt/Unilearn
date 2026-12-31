from datetime import datetime, timezone
from typing import Any
from uuid import uuid4

from sqlalchemy.orm import Session

from app.models.async_analysis_task import AsyncAnalysisTask
from app.repositories.async_analysis_tasks import AsyncAnalysisTaskRepository
from app.schemas.async_analysis import AsyncAnalysisTaskType


class AsyncAnalysisTaskService:
    def __init__(
        self,
        session: Session,
        repository: AsyncAnalysisTaskRepository,
    ) -> None:
        self.session = session
        self.repository = repository

    def create(
        self,
        subject_id: str,
        task_type: AsyncAnalysisTaskType,
        request_data: dict[str, Any],
    ) -> AsyncAnalysisTask:
        task = AsyncAnalysisTask(
            id=str(uuid4()),
            subject_id=subject_id,
            task_type=task_type,
            status="queued",
            request_data=request_data,
        )
        self.repository.add(task)
        self.session.commit()
        self.session.refresh(task)
        return task

    def get_for_subject(
        self,
        task_id: str,
        subject_id: str,
    ) -> AsyncAnalysisTask | None:
        return self.repository.get_for_subject(task_id, subject_id)

    def mark_publish_failed(self, task_id: str) -> None:
        task = self.repository.get(task_id)
        if task is None or task.status != "queued":
            return
        now = datetime.now(timezone.utc)
        task.status = "failed"
        task.error_code = "queue_unavailable"
        task.updated_at = now
        task.completed_at = now
        self.session.commit()
