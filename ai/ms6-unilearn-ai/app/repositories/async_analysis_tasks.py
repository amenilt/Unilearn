from sqlalchemy import select
from sqlalchemy.orm import Session

from app.models.async_analysis_task import AsyncAnalysisTask


class AsyncAnalysisTaskRepository:
    def __init__(self, session: Session) -> None:
        self.session = session

    def add(self, task: AsyncAnalysisTask) -> AsyncAnalysisTask:
        self.session.add(task)
        return task

    def get(self, task_id: str) -> AsyncAnalysisTask | None:
        return self.session.get(AsyncAnalysisTask, task_id)

    def get_for_subject(
        self,
        task_id: str,
        subject_id: str,
    ) -> AsyncAnalysisTask | None:
        statement = select(AsyncAnalysisTask).where(
            AsyncAnalysisTask.id == task_id,
            AsyncAnalysisTask.subject_id == subject_id,
        )
        return self.session.scalar(statement)
