"""Persist submitted performance and risk analyses.

Revision ID: 0004_analysis_history
Revises: 0003_learning_paths
"""
from typing import Sequence

from alembic import op
import sqlalchemy as sa

revision: str = "0004_analysis_history"
down_revision: str | None = "0003_learning_paths"
branch_labels: str | Sequence[str] | None = None
depends_on: str | Sequence[str] | None = None


def upgrade() -> None:
    op.create_table(
        "learning_analysis_records",
        sa.Column("id", sa.Integer(), autoincrement=True, nullable=False),
        sa.Column("subject_id", sa.String(length=255), nullable=False),
        sa.Column("analysis_type", sa.String(length=24), nullable=False),
        sa.Column("input_data", sa.JSON(), nullable=False),
        sa.Column("result_data", sa.JSON(), nullable=False),
        sa.Column(
            "provenance",
            sa.String(length=40),
            server_default="student_submitted_unverified",
            nullable=False,
        ),
        sa.Column(
            "created_at",
            sa.DateTime(timezone=True),
            server_default=sa.func.now(),
            nullable=False,
        ),
        sa.CheckConstraint(
            "analysis_type IN ('performance', 'failure_risk')",
            name="ck_learning_analysis_type",
        ),
        sa.PrimaryKeyConstraint("id"),
    )
    op.create_index(
        "ix_learning_analysis_subject_created",
        "learning_analysis_records",
        ["subject_id", "created_at"],
        unique=False,
    )
    op.create_index(
        "ix_learning_analysis_subject_type_created",
        "learning_analysis_records",
        ["subject_id", "analysis_type", "created_at"],
        unique=False,
    )


def downgrade() -> None:
    op.drop_index(
        "ix_learning_analysis_subject_type_created",
        table_name="learning_analysis_records",
    )
    op.drop_index(
        "ix_learning_analysis_subject_created",
        table_name="learning_analysis_records",
    )
    op.drop_table("learning_analysis_records")
