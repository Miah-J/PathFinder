"""FastAPI server for the PathFinder app.

Run:  uvicorn serve:app --host 0.0.0.0 --port 8000
Emulator base URL: http://10.0.2.2:8000/     Docs: http://localhost:8000/docs
"""
import os

import joblib
import pandas as pd
from fastapi import FastAPI
from pydantic import BaseModel

from features import EDU_COL, SKILL_COLS, YEARS_COL, build_matrix

BUNDLE = joblib.load(os.environ.get("PATHFINDER_MODEL", "pathfinder_model.joblib"))
MODEL = BUNDLE["model"]
COLUMNS = BUNDLE["columns"]
LIFT = BUNDLE["lift"]

app = FastAPI(title="PathFinder")


class Profile(BaseModel):
    answers: dict[str, list[str]]
    years_code: float = 0


def reasons_for(row: pd.Series, family: str, top_n: int = 3) -> list[str]:
    if family not in LIFT.index:
        return []
    have = [c for c in LIFT.columns if row.get(c, 0) > 0]
    ranked = LIFT.loc[family, have].sort_values(ascending=False) if have else pd.Series(dtype=float)
    return [c.split("_", 1)[1] for c, v in ranked.head(top_n).items() if v > 0]


@app.get("/health")
def health():
    return {"ok": True, "classes": BUNDLE["classes"], "features": len(COLUMNS)}


@app.post("/recommend")
def recommend(p: Profile):
    record = {col: ";".join(p.answers.get(col, [])) for col in SKILL_COLS}
    edu = p.answers.get(EDU_COL, [])
    record[EDU_COL] = edu[0] if edu else None
    record[YEARS_COL] = p.years_code
    X, _ = build_matrix(pd.DataFrame([record]), columns=COLUMNS, years_median=BUNDLE["years_median"])
    proba = MODEL.predict_proba(X)[0]
    row = X.iloc[0]
    ranked = sorted(zip(MODEL.classes_, proba), key=lambda t: t[1], reverse=True)
    return {
        "recommendations": [
            {"career": str(c), "match_score": round(float(s) * 100, 1), "reasons": reasons_for(row, str(c))}
            for c, s in ranked
        ]
    }
