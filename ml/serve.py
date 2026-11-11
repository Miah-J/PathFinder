"""FastAPI server for the PathFinder app (API v2; contract in docs/ML_PIPELINE.md section 7).

Run from ml/:   uvicorn serve:app --host 0.0.0.0 --port 8000
Azure (from ml/): gunicorn -w 2 -k uvicorn.workers.UvicornWorker --timeout 120 -b 0.0.0.0:8000 serve:app
  (a worker takes about 30 s to start on B1, mostly imports; gunicorn's default 30 s would kill it on a slow start)
Emulator base URL: http://10.0.2.2:8000/     Docs: http://localhost:8000/docs

The model bundle is models/pathfinder_model.joblib (next to this file) unless PATHFINDER_MODEL names another path.
Only load a bundle this team trained: joblib is pickle, and loading someone else's file can run their code.
Request bodies are never logged: this module has no logging, and uvicorn's access log records only the path.
POST /study/sync (Phase 2 study data, study_api.py) is mounted below; it is off (503) unless STUDY_API_KEY is set.
"""
import os
from contextlib import asynccontextmanager
from typing import Annotated

import joblib
import numpy as np
from fastapi import FastAPI, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse
from pydantic import BaseModel, Field, StringConstraints, model_validator

import study_api
from features import FAMILIES, encode_profile

MAX_OPTIONS = 300       # options in one request, over all questions
MAX_TEXT = 200          # characters in one option name
MAX_YEARS_INPUT = 60    # years_code above this is rejected (422); up to 60 is accepted and then clipped to 50
MAX_REASONS = 3


def model_path():
    """The bundle to load: $PATHFINDER_MODEL if set, else models/pathfinder_model.joblib beside this file."""
    return os.environ.get("PATHFINDER_MODEL") or os.path.join(
        os.path.dirname(os.path.abspath(__file__)), "models", "pathfinder_model.joblib")


# Safe: the bundle is this team's own artefact, committed in the repo (joblib is pickle).
BUNDLE = joblib.load(model_path())
MODEL = BUNDLE["model"]
COLUMNS = list(BUNDLE["columns"])
LIFT = BUNDLE["lift"]
CLASSES = [str(c) for c in BUNDLE["classes"]]
META = BUNDLE["meta"]

if list(MODEL.classes_) != CLASSES or sorted(CLASSES) != sorted(FAMILIES):
    raise RuntimeError(f"Model classes {CLASSES} do not match the career families {FAMILIES}")

encode_profile({}, 0, COLUMNS)   # fails at start-up if the bundle has no EdLevel_Unknown column


def encode_request(answers, years_code):
    """One model row for an app request and the option names the model does not know (features.encode_profile, the
    single request encoder, which the phone's golden file is also written from)."""
    return encode_profile(answers, years_code, COLUMNS)


# Per family, the lift of each skill column (share of the family who ticked it minus everyone's share).
_LIFT_POSITION = {column: j for j, column in enumerate(LIFT.columns)}
_LIFT_ROWS = {family: LIFT.loc[family].to_numpy(dtype=float) for family in CLASSES}


def reasons_for(row, family):
    """Up to three of the user's own ticked options that most set this family's developers apart (highest positive
    lift), best first, as survey names. row: the 1-D model row of the request. An option ticked under two questions
    (Supabase) counts once."""
    lift = _LIFT_ROWS[family]
    best = {}                                       # option name -> its highest lift over the columns it is ticked in
    for i in np.flatnonzero(row):
        column = COLUMNS[i]
        j = _LIFT_POSITION.get(column)              # EdLevel and YearsCode have no lift
        if j is not None and lift[j] > 0:
            option = column.partition("_")[2]
            best[option] = max(best.get(option, 0.0), lift[j])
    ranked = sorted(best.items(), key=lambda pair: (-pair[1], pair[0]))
    return [option for option, _ in ranked[:MAX_REASONS]]


class Profile(BaseModel):
    answers: dict[str, list[Annotated[str, StringConstraints(max_length=MAX_TEXT)]]]
    years_code: Annotated[float, Field(ge=0, le=MAX_YEARS_INPUT)] = 0

    @model_validator(mode="after")
    def _limit_options(self):
        if sum(len(options) for options in self.answers.values()) > MAX_OPTIONS:
            raise ValueError(f"at most {MAX_OPTIONS} options per request")
        if any(len(question) > MAX_TEXT for question in self.answers):
            raise ValueError(f"question names are at most {MAX_TEXT} characters")
        return self


class Recommendation(BaseModel):
    career: str
    match_score: float
    reasons: list[str]


class Recommendations(BaseModel):
    model_version: str
    recommendations: list[Recommendation]
    ignored: list[str]


class Health(BaseModel):
    ok: bool
    model_version: str
    classes: list[str]
    train_rows: int


@asynccontextmanager
async def lifespan(app):
    study_api.startup()
    yield
    study_api.dispose_engines()


app = FastAPI(title="PathFinder", lifespan=lifespan)
app.include_router(study_api.router)


@app.exception_handler(RequestValidationError)
def invalid_request(request: Request, exc: RequestValidationError):
    """422 without the default `input` echo: it sends the user's answers back, and a NaN years_code in it cannot
    be written as JSON, which turned that 422 into a 500."""
    problems = [{"loc": list(e["loc"]), "msg": e["msg"], "type": e["type"]} for e in exc.errors()]
    return JSONResponse(status_code=422, content={"detail": problems})


@app.get("/health", response_model=Health)
def health():
    return {"ok": True, "model_version": META["model_version"], "classes": CLASSES,
            "train_rows": int(META["train_rows"])}


@app.post("/recommend", response_model=Recommendations)
def recommend(profile: Profile):
    X, ignored = encode_request(profile.answers, profile.years_code)
    row = X.to_numpy()[0]
    ranked = sorted(zip(CLASSES, MODEL.predict_proba(X)[0]), key=lambda pair: -pair[1])
    return {
        "model_version": META["model_version"],
        "recommendations": [
            {"career": family, "match_score": round(float(p) * 100, 1), "reasons": reasons_for(row, family)}
            for family, p in ranked
        ],
        "ignored": ignored,
    }
