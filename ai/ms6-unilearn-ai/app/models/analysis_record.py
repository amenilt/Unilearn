from datetime import datetime
from typing import Any, Literal

from sqlalchemy import (
    CheckConstraint,
    DateTime,
    Index,
    JSON,
    String,
    func,
    text,
)
from sqlalchemy.orm import Mapped, mapped_column

from app.db.base import Base


class LearningAnalysisRecord(Base):
    __tablename__ = "learning_analysis_records"
    __table_args__ = (
        CheckConstraint(
            "analysis_type IN ('performance', 'failure_risk')",
            name="ck_learning_analysis_type",
        ),
        Index(
            "ix_learning_analysis_subject_created",
            "subject_id",
            "created_at",
        ),
        Index(
            "ix_learning_analysis_subject_type_created",
            "subject_id",
            "analysis_type",
            "created_at",
        ),
    )

    id: Mapped[int] = mapped_column(primary_key=True, autoincrement=True)
    subject_id: Mapped[str] = mapped_column(String(255), nullable=False)
    analysis_type: Mapped[Literal["performance", "failure_risk"]] = mapped_column(
        String(24), nullable=False
    )
    input_data: Mapped[dict[str, Any]] = mapped_column(JSON, nullable=False)
    result_data: Mapped[dict[str, Any]] = mapped_column(JSON, nullable=False)
    provenance: Mapped[str] = mapped_column(
        String(40),
        nullable=False,
        default="student_submitted_unverified",
        server_default=text("'student_submitted_unverified'"),
    )
    created_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), nullable=False, server_default=func.now()
    )
