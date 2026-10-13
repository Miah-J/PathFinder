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
# The five technology questions the model learns from. MiscTech (libraries such as pandas, NumPy, Flutter) was asked
# in 2023 and 2024 only; 2025 dropped it, and 2025 folded the ToolsTech question into the platform question.
QUESTION_COLS = SKILL_COLS + ["MiscTechHaveWorkedWith"]
TOOLS_COL = "ToolsTechHaveWorkedWith"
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
    if s == "developer, ai":  # 2024 wording; the predecessor of the excluded 2025 "Developer, AI apps or physical AI"
        return None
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


def to_family_multiselect(devtype):
    """Family of a respondent who could tick several roles (2021, 2022), or None.

    Kept only when every ticked role maps to the same family; one role outside the six families, or two families,
    drops the respondent. This favours specialists, which is what a skill profile can identify.
    """
    if not isinstance(devtype, str):
        return None
    families = {to_family(role) for role in devtype.split(";")}
    return families.pop() if len(families) == 1 else None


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


# --- Multi-year, all-questions pipeline (docs/ML_PIPELINE.md §4d) ---------------------------------------------
# Several survey years are stacked. A question one year did not ask is "unknown" (NaN), which is different from
# "asked and not ticked" (0); HistGradientBoosting handles NaN natively.

# Option wording that changed between years. Keys are lower case; values are the lower-case current name.
OPTION_ALIASES = {
    "ibm cloud or watson": "ibm cloud",  # 2023/2024
    # 2021/2022 wording
    "bash/shell": "bash/shell (all shells)",
    "couchdb": "couch db",
    "aws": "amazon web services (aws)",
    "digitalocean": "digital ocean",
    "google cloud platform": "google cloud",
    "linode": "linode, now akamai",
    "oracle cloud infrastructure": "oracle cloud infrastructure (oci)",
    "react.js": "react",
    "angular.js": "angularjs",
    ".net core / .net 5": ".net (5+)",
    ".net framework": ".net framework (1.0 - 4.8)",
}
EDU_RENAMES = {  # older wording -> 2025 wording
    "Something else": "Other (please specify):",  # 2021-2024
    "Other doctoral degree (Ph.D., Ed.D., etc.)": "Professional degree (JD, MD, Ph.D, Ed.D, etc.)",  # 2021/2022 split
    "Professional degree (JD, MD, etc.)": "Professional degree (JD, MD, Ph.D, Ed.D, etc.)",           # what 2023 on merged
}
ROLE_MULTISELECT_THROUGH = 2022  # the role question allowed several answers up to and including this year
_READ_COLS = {"ResponseId", "Country", TARGET_COL, EDU_COL, YEARS_COL, TOOLS_COL, *QUESTION_COLS}


def role_mapper(year):
    """The function that turns one respondent's DevType answer into a family, for that survey year."""
    return to_family_multiselect if year <= ROLE_MULTISELECT_THROUGH else to_family


def _option_key(option):
    """Case-insensitive identity of an option, so 'Node.JS' (2024) and 'Node.js' (2025) are the same option."""
    key = option.strip().lower()
    return OPTION_ALIASES.get(key, key)


def _split_options(answer):
    return [o.strip() for o in answer.split(";") if o.strip()] if isinstance(answer, str) else []


def load_survey(path, year):
    """Read one survey year and return (usable rows, options asked that year per question).

    Usable rows have a career `family` and a `year` column. The returned dict maps each question column to the set
    of options that year's respondents saw (survey spelling). A question the year did not ask has an empty set.
    2021-2024 asked tools (Docker, npm, Unity...) separately; they are folded into the platform question, as the 2025
    survey does itself. 2021 and 2022 let respondents tick several roles, so they use to_family_multiselect.
    """
    df = pd.read_csv(path, usecols=lambda c: c in _READ_COLS, low_memory=False)
    if TOOLS_COL in df.columns:
        df["PlatformHaveWorkedWith"] = (df["PlatformHaveWorkedWith"].fillna("") + ";" + df[TOOLS_COL].fillna("")
                                        ).str.strip(";")
    for col in QUESTION_COLS:
        if col not in df.columns:
            df[col] = ""
        df[col] = df[col].fillna("")
    df[EDU_COL] = df[EDU_COL].replace(EDU_RENAMES)

    # "Asked" is read from every respondent, including those dropped below: they saw the same question.
    asked = {col: {o for answer in df[col] for o in _split_options(answer)} for col in QUESTION_COLS}

    df["family"] = df[TARGET_COL].map(role_mapper(year))
    df = df[df["family"].notna()].reset_index(drop=True)
    df["year"] = year
    return df, asked


def build_all_questions_matrix(df, asked, columns=None, years_median=None):
    """Encode rows from one or more survey years into the model matrix.

    df: survey-shaped rows with a `year` column (as load_survey returns).
    asked: {year: {question column: options asked}}. A cell is 1 if the option was ticked, 0 if the row's year asked
        about it and it was not ticked, and NaN if that year never asked. Options ticked but not in `asked` are ignored.
    columns: the column list saved at training time (serve time). The result then has exactly those columns, in that
        order, and an option nobody ticked still comes out as 0 or NaN rather than disappearing.
        None = learn the columns from `asked` (train time). Rare columns are not pruned here; callers do that.
    years_median: fills missing YearsCode; None = the median of df.

    Option names are matched case-insensitively and named in the spelling of the most recent year that asked them.
    """
    years = df["year"].to_numpy()
    unseen = {int(y) for y in np.unique(years)} - set(asked)
    if unseen:
        raise ValueError(f"No 'asked' options for survey year(s) {sorted(unseen)}")

    spelling = {col: {} for col in QUESTION_COLS}  # option key -> display name, newest year first
    for y in sorted(asked, reverse=True):
        for col in QUESTION_COLS:
            for option in sorted(asked[y].get(col, ())):
                spelling[col].setdefault(_option_key(option), option.strip())

    edu = df[EDU_COL].fillna("Unknown").astype(str)
    if columns is None:
        keys = {col: sorted({_option_key(o) for y in set(years.tolist()) for o in asked[int(y)].get(col, ())})
                for col in QUESTION_COLS}
        columns = [f"{col}_{spelling[col][k]}" for col in QUESTION_COLS for k in keys[col]]
        columns += [f"{EDU_COL}_{v}" for v in sorted(edu.unique())] + [YEARS_COL]

    wanted = {col: [] for col in QUESTION_COLS}  # question -> [(option key, output column name)]
    for name in columns:
        prefix = next((col for col in QUESTION_COLS if name.startswith(col + "_")), None)
        if prefix:
            wanted[prefix].append((_option_key(name[len(prefix) + 1:]), name))
        elif not (name == YEARS_COL or name.startswith(EDU_COL + "_")):
            raise ValueError(f"Unknown feature column {name!r}")

    cells = {}
    for col in QUESTION_COLS:
        if not wanted[col]:
            continue
        position = {key: j for j, (key, _) in enumerate(wanted[col])}
        block = np.zeros((len(df), len(wanted[col])), dtype=np.float32)
        for r, answer in enumerate(df[col].tolist()):
            for option in _split_options(answer):
                j = position.get(_option_key(option))
                if j is not None:
                    block[r, j] = 1.0
        for y in {int(v) for v in years}:
            offered = {_option_key(o) for o in asked[y].get(col, ())}
            not_asked = [j for key, j in position.items() if key not in offered]
            block[np.ix_(years == y, not_asked)] = np.nan
        for j, (_, name) in enumerate(wanted[col]):
            cells[name] = block[:, j]
    for name in columns:
        if name.startswith(EDU_COL + "_"):
            cells[name] = (edu == name[len(EDU_COL) + 1:]).to_numpy(dtype=np.float32)
    y_code = years_numeric(df[YEARS_COL])
    if years_median is None:
        years_median = float(y_code.median())
    cells[YEARS_COL] = y_code.fillna(years_median).clip(0, 50).to_numpy(dtype=np.float32)

    return pd.DataFrame({name: cells[name] for name in columns}, index=df.index)
