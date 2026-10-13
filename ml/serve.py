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
import pandas as pd
from fastapi import FastAPI, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse
from pydantic import BaseModel, Field, StringConstraints, model_validator

import study_api
from features import EDU_COL, FAMILIES, QUESTION_COLS, YEARS_COL

MAX_OPTIONS = 300       # options in one request, over all questions
MAX_TEXT = 200          # characters in one option name
MAX_YEARS_INPUT = 60    # years_code above this is rejected (422); up to 60 is accepted and then clipped to 50
MAX_YEARS_MODEL = 50    # the model's own range for YearsCode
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

# Where each answer goes in the model row. Column names are '<Question>_<option>' (question names hold no underscore).
_SKILL_COLUMN = {}      # (question, option) -> position in COLUMNS
_EDU_COLUMN = {}        # EdLevel value -> position in COLUMNS
for _i, _name in enumerate(COLUMNS):
    _question, _, _option = _name.partition("_")
    if _question in QUESTION_COLS:
        _SKILL_COLUMN[(_question, _option)] = _i
    elif _question == EDU_COL:
        _EDU_COLUMN[_option] = _i
_YEARS_POSITION = COLUMNS.index(YEARS_COL)
_UNKNOWN_EDU = "Unknown"
if _UNKNOWN_EDU not in _EDU_COLUMN:
    raise RuntimeError("The model bundle has no EdLevel_Unknown column")


def encode_request(answers, years_code):
    """Turn an app request into one model row and the option names the model does not know.

    Returns (DataFrame with one row and exactly the bundle's columns, in order; ignored option names in request order,
    without repeats). The app asks about every option, so every skill column is "asked": 1 if sent under that
    question, else 0, never NaN (training leaves a question NaN only for years that did not ask it). Names are
    matched exactly and case-sensitively against the survey wording; a name that is no column of the question it was
    sent under (an old spelling, a typo, a name from another question) is ignored, never an error. EdLevel is single
    choice: the first entry that is a model value is used and the others are ignored; with none, education is
    EdLevel_Unknown, the value training gave rows without an answer. Blank names are skipped. years_code is clipped
    to 0-50.
    """
    row = np.zeros(len(COLUMNS), dtype=np.float32)
    ignored = {}                                    # insertion-ordered set
    education = _UNKNOWN_EDU

    for question, options in answers.items():
        entries = [option for option in options if option.strip()]
        if question == EDU_COL:
            known = next((e for e in entries if e in _EDU_COLUMN), None)
            education = known or _UNKNOWN_EDU
            ignored.update(dict.fromkeys(e for e in entries if e != known))
            continue
        for option in entries:
            position = _SKILL_COLUMN.get((question, option))
            if position is None:
                ignored[option] = None
            else:
                row[position] = 1.0

    row[_EDU_COLUMN[education]] = 1.0
    row[_YEARS_POSITION] = min(max(float(years_code), 0.0), float(MAX_YEARS_MODEL))
    return pd.DataFrame(row.reshape(1, -1), columns=COLUMNS), list(ignored)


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
