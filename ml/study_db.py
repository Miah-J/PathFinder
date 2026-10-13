"""Study database for Phase 2 (SQLAlchemy 2 Core): the tables, the engine, and the upserts behind POST /study/sync.

The database is the one in $DATABASE_URL: Azure Database for PostgreSQL in production
(postgresql+psycopg://user:pass@host:5432/pathfinder?sslmode=require), and ml/study.db (SQLite) when it is not set.
The URL holds the password: it is never logged or printed, and engines are built with hide_parameters=True so that
neither engine logging nor a database error ever carries a row's values.

Both tables are keyed by the uuid the app generated, so a row sent twice is one row. Each upsert replaces every other
column (the participant code too: the last send wins) and sets received_at to the server's clock. The one exception is
feedback's deleted flag: deletion is final, so a copy sent later with deleted = false cannot undo it, and a changed answer
is always a new row with a new uuid. There are no foreign keys: feedback names its run by run_uuid, but the run may have
been synced in an earlier request or not at all.
"""
import os
import re
import uuid
from pathlib import Path

import sqlalchemy as sa
from sqlalchemy.dialects import postgresql, sqlite

MAX_TEXT = 200                  # characters in any string the app sends
MAX_MS = 2 ** 63 - 1            # created_at is a BIGINT of epoch milliseconds
CONNECT_TIMEOUT = 10            # seconds; with ~30 s of imports it keeps a worker's start under gunicorn's 120 s limit

# A uuid is 32 hex digits, either hyphenated 8-4-4-4-12 or not, in either case. It is stored lower case and
# hyphenated, so the same row sent in two spellings is still one row.
UUID_PATTERN = re.compile(r"[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}|[0-9a-fA-F]{32}")

DEFAULT_URL = "sqlite:///" + (Path(__file__).resolve().parent / "study.db").as_posix()

metadata = sa.MetaData()

study_runs = sa.Table(
    "study_runs", metadata,
    sa.Column("uuid", sa.String(36), primary_key=True),
    sa.Column("participant_code", sa.String(3), nullable=False),
    sa.Column("created_at", sa.BigInteger, nullable=False),             # epoch milliseconds, from the phone
    sa.Column("model_version", sa.String(MAX_TEXT), nullable=False),
    sa.Column("education", sa.String(MAX_TEXT), nullable=False),
    sa.Column("years", sa.Integer, nullable=False),
    sa.Column("skills", sa.JSON, nullable=False),                       # ["Python", ...]
    sa.Column("results", sa.JSON, nullable=False),                      # [{"career": "Data/AI", "score": 64}, ...]
    sa.Column("received_at", sa.DateTime(timezone=True), nullable=False),   # the server's clock, UTC
)

study_feedback = sa.Table(
    "study_feedback", metadata,
    sa.Column("uuid", sa.String(36), primary_key=True),
    sa.Column("participant_code", sa.String(3), nullable=False),
    sa.Column("run_uuid", sa.String(36), nullable=True),
    sa.Column("career", sa.String(MAX_TEXT), nullable=False),
    sa.Column("fits", sa.Boolean, nullable=False),
    sa.Column("reason", sa.String(MAX_TEXT), nullable=True),
    sa.Column("created_at", sa.BigInteger, nullable=False),
    sa.Column("deleted", sa.Boolean, nullable=False),                   # soft delete: the answer was changed
    sa.Column("received_at", sa.DateTime(timezone=True), nullable=False),
)


def database_url():
    """$DATABASE_URL if it is set and not empty, else SQLite in ml/study.db (whatever the working directory)."""
    return os.environ.get("DATABASE_URL") or DEFAULT_URL


def make_engine(url):
    """An engine for url. A plain postgresql:// or postgres:// URL (what Azure's connection strings look like) is
    read as postgresql+psycopg://, the psycopg 3 driver in requirements.txt. No connection is made until first use.
    PostgreSQL connections give up after CONNECT_TIMEOUT seconds: Azure's firewall silently drops a blocked client, which
    would otherwise wait for minutes, past gunicorn's limit for a worker to start (--timeout 120 on Azure)."""
    parsed = sa.engine.make_url(url)
    if parsed.drivername in ("postgresql", "postgres"):
        parsed = parsed.set(drivername="postgresql+psycopg")
    connect_args = {"connect_timeout": CONNECT_TIMEOUT} if parsed.get_backend_name() == "postgresql" else {}
    return sa.create_engine(parsed, hide_parameters=True, pool_pre_ping=True, connect_args=connect_args)


def create_tables(engine):
    """Create study_runs and study_feedback if they are missing. There are no migrations: a change to a table is a
    new column added by hand, or a new table here."""
    metadata.create_all(engine)


def canonical_uuid(value):
    """The stored form of a uuid string that matches UUID_PATTERN: lower case, hyphenated 8-4-4-4-12."""
    return str(uuid.UUID(value))


def upsert_statement(table, dialect_name):
    """INSERT ... ON CONFLICT (uuid) DO UPDATE SET <every other column> = excluded.<column>, for 'postgresql' or
    'sqlite'. Run it with a list of row dicts. The exception is study_feedback.deleted, which is final:
    deleted = deleted OR excluded.deleted, so a late, older copy of a row (sent while the app still thought the answer
    stood) can never bring a deleted answer back."""
    if dialect_name == "postgresql":
        insert = postgresql.insert
    elif dialect_name == "sqlite":
        insert = sqlite.insert
    else:
        raise RuntimeError(f"Study data needs PostgreSQL or SQLite, not {dialect_name}")
    statement = insert(table)
    changes = {column.name: statement.excluded[column.name] for column in table.columns if column.name != "uuid"}
    if table is study_feedback:
        changes["deleted"] = sa.or_(table.c.deleted, statement.excluded.deleted)
    return statement.on_conflict_do_update(index_elements=[table.c.uuid], set_=changes)


def _one_row_per_uuid(rows, final=()):
    """rows with canonical uuids, reduced to one per uuid: the last one sent, in the position of the first. A column
    named in final is true if it is true in any copy, so a row deleted anywhere in a request stays deleted. PostgreSQL
    refuses an INSERT ... ON CONFLICT DO UPDATE that would touch one row twice, and whether the driver sends the rows
    as one statement or many is its business, so duplicates are merged here, whatever the driver does."""
    merged = {}
    for row in rows:
        earlier = merged.get(row["uuid"])
        merged[row["uuid"]] = row if earlier is None else {**row, **{c: earlier[c] or row[c] for c in final}}
    return list(merged.values())


def _upsert(conn, table, rows, final=()):
    """Apply rows (dicts of column values, each with a canonical uuid) in the connection's transaction, one row per
    uuid (see _one_row_per_uuid)."""
    rows = _one_row_per_uuid(rows, final)
    if rows:
        conn.execute(upsert_statement(table, conn.dialect.name), rows)


def upsert_runs(conn, participant_code, runs, received_at):
    """Insert or replace runs (dicts with the sync contract's keys: uuid, created_at, model_version, education, years,
    skills, results), all under participant_code, with received_at (a timezone-aware datetime) as the server's time."""
    _upsert(conn, study_runs, [
        {"uuid": canonical_uuid(run["uuid"]), "participant_code": participant_code, "created_at": run["created_at"],
         "model_version": run["model_version"], "education": run["education"], "years": run["years"],
         "skills": run["skills"], "results": run["results"], "received_at": received_at}
        for run in runs])


def upsert_feedback(conn, participant_code, feedback, received_at):
    """Insert or replace feedback items (dicts with uuid, run_uuid, career, fits, reason, created_at, deleted)."""
    _upsert(conn, study_feedback, [
        {"uuid": canonical_uuid(item["uuid"]), "participant_code": participant_code,
         "run_uuid": canonical_uuid(item["run_uuid"]) if item.get("run_uuid") else None,
         "career": item["career"], "fits": item["fits"], "reason": item.get("reason"),
         "created_at": item["created_at"], "deleted": item.get("deleted", False), "received_at": received_at}
        for item in feedback], final=("deleted",))
