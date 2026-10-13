"""POST /study/sync: Phase 2 study participants' runs and feedback, stored in the study database (study_db.py).

Only people who entered a study code (P01-P999) in the app are synced; everyone else's data stays on their phone.
Contract: docs/ML_PIPELINE.md section 7 ("Study sync"). Mounted on the app in serve.py.

  header X-PathFinder-Key must equal $STUDY_API_KEY (compared in constant time). Missing or wrong: 401. If
  STUDY_API_KEY is not set on the server (or empty), every request is 503: writes are never accepted without a key.
  The key is checked before the body is read, so a caller without it learns nothing about what a valid body looks like.

A request is validated whole and written in one transaction: either every run and feedback item is stored or none is.
Neither the key nor a request body is ever logged (this module logs only that the database was not ready at startup,
naming the kind of error and nothing else).
"""
import hmac
import logging
import os
import threading
from datetime import datetime, timezone
from typing import Annotated, Literal

from fastapi import APIRouter, Depends, HTTPException, Request
from fastapi.routing import APIRoute
from pydantic import AfterValidator, BaseModel, Field, StringConstraints
from sqlalchemy.engine import Engine

import study_db
from features import FAMILIES

MAX_ITEMS = 500         # runs, and separately feedback items, in one request
MAX_SKILLS = 300        # skills in one run
MAX_YEARS = 60
KEY_HEADER = "X-PathFinder-Key"

logger = logging.getLogger(__name__)

CAREERS = list(FAMILIES)        # the six model classes (serve.py checks the bundle's classes equal these)
Career = Literal[tuple(CAREERS)]


def _storable(text):
    """Text both PostgreSQL and UTF-8 can hold: no NUL character, no lone surrogate (JSON can spell both)."""
    if "\x00" in text:
        raise ValueError("must not contain a NUL character")
    try:
        text.encode("utf-8")
    except UnicodeEncodeError:
        raise ValueError("must be valid Unicode text") from None
    return text


def _uuid_form(text):
    if not study_db.UUID_PATTERN.fullmatch(text):
        raise ValueError("must be a UUID: 32 hex digits, hyphenated 8-4-4-4-12 or not")
    return text


Text = Annotated[str, StringConstraints(max_length=study_db.MAX_TEXT), AfterValidator(_storable)]
Uuid = Annotated[str, AfterValidator(_uuid_form)]
# [0-9] and not \d: the pattern engine's \d also matches other scripts' digits.
ParticipantCode = Annotated[str, Field(pattern=r"^P[0-9]{2,3}$")]
EpochMillis = Annotated[int, Field(strict=True, ge=0, le=study_db.MAX_MS)]


class Result(BaseModel):
    career: Career
    score: Annotated[float, Field(strict=True, ge=0, le=100, allow_inf_nan=False)]


class Run(BaseModel):
    uuid: Uuid
    created_at: EpochMillis
    model_version: Text
    education: Text
    years: Annotated[int, Field(strict=True, ge=0, le=MAX_YEARS)]
    skills: Annotated[list[Text], Field(max_length=MAX_SKILLS)]
    results: Annotated[list[Result], Field(max_length=len(CAREERS))]


class Feedback(BaseModel):
    uuid: Uuid
    run_uuid: Uuid | None = None
    career: Career
    fits: Annotated[bool, Field(strict=True)]
    reason: Text | None = None
    created_at: EpochMillis
    deleted: Annotated[bool, Field(strict=True)] = False


class SyncRequest(BaseModel):
    participant_code: ParticipantCode
    runs: Annotated[list[Run], Field(max_length=MAX_ITEMS)] = []
    feedback: Annotated[list[Feedback], Field(max_length=MAX_ITEMS)] = []


class SyncResponse(BaseModel):
    accepted_runs: list[str]
    accepted_feedback: list[str]


def require_key(provided):
    """401 unless provided (the X-PathFinder-Key header, or None) equals $STUDY_API_KEY; 503 if no key is configured.
    The environment is read per request, so the key can be set or changed without touching the code."""
    expected = os.environ.get("STUDY_API_KEY", "")
    if not expected:
        raise HTTPException(status_code=503, detail="study sync not configured")
    # Bytes, because compare_digest on a str refuses non-ASCII text: a header such as "é" must be a 401, not a crash.
    if provided is None or not hmac.compare_digest(provided.encode("utf-8"), expected.encode("utf-8")):
        raise HTTPException(status_code=401, detail="invalid key")


class KeyedRoute(APIRoute):
    """A route that checks the key before FastAPI reads the body. (A dependency would run after the body is parsed, so
    a body that is not even JSON would get 422 from a caller with no key, or while the server has none.)"""

    def get_route_handler(self):
        handler = super().get_route_handler()

        async def guarded(request: Request):
            require_key(request.headers.get(KEY_HEADER))
            return await handler(request)

        return guarded


_engines = {}                   # database URL -> engine whose tables exist
_engines_lock = threading.Lock()


def get_engine():
    """The engine for $DATABASE_URL, built with its tables on first use and kept for later requests. One per URL, so
    a changed DATABASE_URL (as in the tests) gets its own. A failure to connect or create the tables is raised and
    nothing is kept, so the next request tries again."""
    url = study_db.database_url()
    with _engines_lock:
        engine = _engines.get(url)
        if engine is None:
            engine = study_db.make_engine(url)
            try:
                study_db.create_tables(engine)
            except Exception:
                engine.dispose()
                raise
            _engines[url] = engine
        return engine


def dispose_engines():
    """Close every pooled connection (at shutdown, and between tests)."""
    with _engines_lock:
        for engine in _engines.values():
            engine.dispose()
        _engines.clear()


def startup():
    """Create the tables when the server starts, so a wrong DATABASE_URL shows up at deploy time and not at the first
    student's sync. It never stops the API from starting: /recommend does not need this database, and the next sync
    will try again. With no STUDY_API_KEY the database is left alone (a local run of the API makes no study.db)."""
    if not os.environ.get("STUDY_API_KEY"):
        return
    try:
        get_engine()
    except Exception as exc:    # the message could name the host or the URL, so only the kind of error is logged
        logger.warning("Study database not ready (%s); /study/sync will try again on its next request",
                       type(exc).__name__)


router = APIRouter(prefix="/study", tags=["study"], route_class=KeyedRoute)


@router.post("/sync", response_model=SyncResponse)
def sync(payload: SyncRequest, engine: Annotated[Engine, Depends(get_engine)]):
    """Store the participant's runs and feedback. A row already stored (same uuid) is replaced, which makes a retry
    harmless and lets feedback go up again with deleted = true. The response names every row of the request, each uuid
    spelled as the app sent it."""
    received_at = datetime.now(timezone.utc)
    with engine.begin() as conn:
        study_db.upsert_runs(conn, payload.participant_code, [run.model_dump() for run in payload.runs], received_at)
        study_db.upsert_feedback(conn, payload.participant_code, [item.model_dump() for item in payload.feedback],
                                 received_at)
    return {"accepted_runs": [run.uuid for run in payload.runs],
            "accepted_feedback": [item.uuid for item in payload.feedback]}
