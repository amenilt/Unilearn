"""Persist MS6 asynchronous AI analysis tasks.

Revision ID: 0005_async_analysis_tasks
Revises: 0004_analysis_history
"""
from typing import Sequence

from alembic import op
import sqlalchemy as sa

revision: str = "0005_async_analysis_tasks"
down_revision: str | None = "0004_analysis_history"
branch_labels: str | Sequence[str] | None = None
depends_on: str | Sequence[str] | None = None


def upgrade() -> None:
    op.create_table(
        "async_analysis_tasks",
        sa.Column("id", sa.String(length=36), nullable=False),
        sa.Column("subject_id", sa.String(length=255), nullable=False),
        sa.Column("task_type", sa.String(length=32), nullable=False),
        sa.Column(
            "status",
            sa.String(length=24),
            server_default="queued",
            nullable=False,
        ),
        sa.Column("request_data", sa.JSON(), nullable=False),
        sa.Column("result_data", sa.JSON(), nullable=True),
        sa.Column("error_code", sa.String(length=64), nullable=True),
        sa.Column("attempt_count", sa.Integer(), server_default="0", nullable=False),
        sa.Column(
            "created_at",
            sa.DateTime(timezone=True),
            server_default=sa.func.now(),
            nullable=False,
        ),
        sa.Column(
            "updated_at",
            sa.DateTime(timezone=True),
            server_default=sa.func.now(),
            nullable=False,
        ),
        sa.Column("completed_at", sa.DateTime(timezone=True), nullable=True),
        sa.CheckConstraint(
            "task_type IN ('performance', 'failure_risk', 'comprehensive')",
            name="ck_async_analysis_task_type",
        ),
        sa.CheckConstraint(
            "status IN ('queued', 'processing', 'succeeded', 'failed')",
            name="ck_async_analysis_task_status",
        ),
        sa.PrimaryKeyConstraint("id"),
    )
    op.create_index(
        "ix_async_analysis_tasks_subject_id",
        "async_analysis_tasks",
        ["subject_id"],
        unique=False,
    )
    op.create_index(
        "ix_async_analysis_tasks_status_created",
        "async_analysis_tasks",
        ["status", "created_at"],
        unique=False,
    )


def downgrade() -> None:
    op.drop_index(
        "ix_async_analysis_tasks_status_created",
        table_name="async_analysis_tasks",
    )
    op.drop_index(
        "ix_async_analysis_tasks_subject_id",
        table_name="async_analysis_tasks",
    )
    op.drop_table("async_analysis_tasks")
