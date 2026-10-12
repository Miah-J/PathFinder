"""Feature building shared by train.py and serve.py so training and serving encode inputs identically."""
import re

import numpy as np
import pandas as pd

SKILL_COLS = [
    "LanguageHaveWorkedWith",
    "DatabaseHaveWorkedWith",
    "PlatformHaveWorkedWith",
    "WebframeHaveWorkedWith",
]
EDU_COL = "EdLevel"
YEARS_COL = "YearsCode"
TARGET_COL = "DevType"

FAMILIES = ["Web Developer", "Data/AI", "DevOps/Cloud", "Systems/Embedded", "Mobile Developer", "Game/Graphics"]


def to_family(devtype):
    """Map a raw DevType answer to one of the six families, or None to exclude it.

    Keyword rules, so they survive small wording changes between survey years.
    Review the 'unmapped' list that train.py prints and adjust if needed.
    """
    if not isinstance(devtype, str) or not devtype.strip():
        return None
    s = devtype.split(";")[0].strip().lower()
    # Excluded on purpose (docs/ML_PIPELINE.md §5): seniority roles, roles outside the six families, and
    # 2025 roles whose skills don't resemble one family (AI apps devs look like web devs; applied scientists split three ways).
    excluded = ("architect", "qa", "test", "security", "database administrator",
                "ai apps", "physical ai", "applied scientist")
    if any(k in s for k in excluded):
        return None
    if "full-stack" in s or "front-end" in s or "back-end" in s:
        return "Web Developer"
    if "mobile" in s:
        return "Mobile Developer"
    if "game" in s or "graphics" in s:
        return "Game/Graphics"
    if "embedded" in s or "desktop" in s or "hardware" in s:
        return "Systems/Embedded"
    if "devops" in s or "cloud" in s or "site reliability" in s or "system administrator" in s:
        return "DevOps/Cloud"
    if "data" in s or "machine learning" in s or re.search(r"\bai\b", s) or "ai/ml" in s:
        return "Data/AI"
    return None


def years_numeric(series):
    s = series.replace({"Less than 1 year": 0, "More than 50 years": 51})
    return pd.to_numeric(s, errors="coerce")


def build_matrix(df, columns=None, years_median=None):
    """Turn survey-shaped rows into the model matrix.

    columns: fixed column list from training (serve time); None = learn columns (train time).
    """
    parts = []
    for col in SKILL_COLS:
        dummies = df[col].fillna("").astype(str).str.get_dummies(sep=";")
        dummies = dummies.loc[:, [c for c in dummies.columns if c.strip()]]
        parts.append(dummies.add_prefix(col + "_"))
    edu = df[EDU_COL].fillna("Unknown").astype(str)
    parts.append(pd.get_dummies(edu, prefix=EDU_COL, prefix_sep="_").astype(int))
    years = years_numeric(df[YEARS_COL])
    if years_median is None:
        years_median = float(years.median())
    parts.append(years.fillna(years_median).clip(0, 50).rename(YEARS_COL).to_frame())
    X = pd.concat(parts, axis=1).astype(np.float32)
    if columns is not None:
        X = X.reindex(columns=columns, fill_value=0.0)
    return X, years_median
