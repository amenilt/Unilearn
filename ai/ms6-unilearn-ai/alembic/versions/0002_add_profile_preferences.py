"""Add learning preferences to profiles.

Revision ID: 0002_profile_preferences
Revises: 0001_learning_profiles
"""
from typing import Sequence

from alembic import op
import sqlalchemy as sa

revision: str = "0002_profile_preferences"
down_revision: str | None = "0001_learning_profiles"
branch_labels: str | Sequence[str] | None = None
depends_on: str | Sequence[str] | None = None


def upgrade() -> None:
    op.add_column(
        "learning_profiles",
        sa.Column(
            "preferences",
            sa.JSON(),
            server_default=sa.text("'[]'"),
            nullable=False,
        ),
    )


def downgrade() -> None:
    op.drop_column("learning_profiles", "preferences")
