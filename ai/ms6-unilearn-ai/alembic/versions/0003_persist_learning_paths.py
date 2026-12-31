"""Persist learning paths and progress.

Revision ID: 0003_learning_paths
Revises: 0002_profile_preferences
"""
from typing import Sequence

from alembic import op
import sqlalchemy as sa

revision: str = "0003_learning_paths"
down_revision: str | None = "0002_profile_preferences"
branch_labels: str | Sequence[str] | None = None
depends_on: str | Sequence[str] | None = None


def upgrade() -> None:
    op.create_table(
        "learning_paths",
        sa.Column("id", sa.Integer(), autoincrement=True, nullable=False),
        sa.Column("subject_id", sa.String(length=255), nullable=False),
        sa.Column("title", sa.String(length=200), nullable=False),
        sa.Column("status", sa.String(length=20), server_default="active", nullable=False),
        sa.Column(
            "prerequisites_available",
            sa.Boolean(),
            server_default=sa.text("false"),
            nullable=False,
        ),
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
        sa.PrimaryKeyConstraint("id"),
    )
    op.create_index(
        "ix_learning_paths_subject_id",
        "learning_paths",
        ["subject_id"],
        unique=False,
    )
    op.create_table(
        "learning_path_steps",
        sa.Column("id", sa.Integer(), autoincrement=True, nullable=False),
        sa.Column("path_id", sa.Integer(), nullable=False),
        sa.Column("position", sa.Integer(), nullable=False),
        sa.Column("course_id", sa.Integer(), nullable=False),
        sa.Column("course_title", sa.String(length=255), nullable=False),
        sa.Column("objectives", sa.JSON(), server_default=sa.text("'[]'"), nullable=False),
        sa.Column(
            "prerequisite_course_ids",
            sa.JSON(),
            server_default=sa.text("'[]'"),
            nullable=False,
        ),
        sa.Column("completed", sa.Boolean(), server_default=sa.text("false"), nullable=False),
        sa.Column("completed_at", sa.DateTime(timezone=True), nullable=True),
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
        sa.ForeignKeyConstraint(["path_id"], ["learning_paths.id"], ondelete="CASCADE"),
        sa.PrimaryKeyConstraint("id"),
        sa.UniqueConstraint("path_id", "position", name="uq_learning_path_step_position"),
    )
    op.create_index(
        "ix_learning_path_steps_path_id",
        "learning_path_steps",
        ["path_id"],
        unique=False,
    )


def downgrade() -> None:
    op.drop_index("ix_learning_path_steps_path_id", table_name="learning_path_steps")
    op.drop_table("learning_path_steps")
    op.drop_index("ix_learning_paths_subject_id", table_name="learning_paths")
    op.drop_table("learning_paths")
