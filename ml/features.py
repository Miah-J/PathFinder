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
# "Want to work with" (optional input, wants=True): the same five questions, asked of the same people. 2025 dropped the
# libraries question here too; 2023 and 2024 asked tools separately, folded into platforms as for the have questions.
WANT_COLS = ["LanguageWantToWorkWith", "DatabaseWantToWorkWith", "PlatformWantToWorkWith", "WebframeWantToWorkWith",
             "MiscTechWantToWorkWith"]
WANT_OF = dict(zip(QUESTION_COLS, WANT_COLS))   # have question -> its want question
TOOLS_WANT_COL = "ToolsTechWantToWorkWith"
# Counts (optional input, counts=True): ticks per have question and in all of them, over the model's own options.
COUNT_PREFIX = "n_"
COUNT_ALL = COUNT_PREFIX + "all"
COUNT_COLS = [COUNT_PREFIX + q for q in QUESTION_COLS] + [COUNT_ALL]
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


# The 15 roles inside the six families (optional training target, train.py --target role). Every role belongs to
# exactly one family. AI/ML engineer (2025 on) joins data scientist because 2023 and 2024 asked "Data scientist or
# machine learning specialist" as one role. Hardware and site reliability exist in 2023, 2024 and 2026, not 2025.
ROLE_FAMILY = {
    "full-stack": "Web Developer", "back-end": "Web Developer", "front-end": "Web Developer",
    "desktop": "Systems/Embedded", "embedded": "Systems/Embedded", "hardware": "Systems/Embedded",
    "mobile": "Mobile Developer", "game": "Game/Graphics",
    "devops": "DevOps/Cloud", "sysadmin": "DevOps/Cloud", "cloud": "DevOps/Cloud", "sre": "DevOps/Cloud",
    "data-engineer": "Data/AI", "data-scientist": "Data/AI", "analyst": "Data/AI",
}
_ROLE_OF = {   # lower-case wording, any year 2023 to 2026 -> role
    "developer, full-stack": "full-stack", "developer, back-end": "back-end", "developer, front-end": "front-end",
    "developer, desktop or enterprise applications": "desktop", "developer, embedded applications or devices": "embedded",
    "hardware engineer": "hardware", "developer, mobile": "mobile", "developer, game or graphics": "game",
    "devops engineer or professional": "devops", "devops specialist": "devops", "system administrator": "sysadmin",
    "cloud infrastructure engineer": "cloud", "engineer, site reliability": "sre", "site reliability engineer": "sre",
    "data engineer": "data-engineer", "engineer, data": "data-engineer", "data scientist": "data-scientist",
    "data scientist or machine learning specialist": "data-scientist", "ai/ml engineer": "data-scientist",
    "data or business analyst": "analyst",
}


def to_role(devtype, year):
    """The role key of a single-choice DevType answer whose family is one of the six, else None.

    Raises if a wording maps to a family but has no role, or to a role of another family, so a new survey wording
    cannot slip into the wrong role unnoticed.
    """
    family = role_mapper(year)(devtype) if year > ROLE_MULTISELECT_THROUGH else None
    if family is None:
        return None
    role = _ROLE_OF.get(devtype.split(";")[0].strip().lower())
    if role is None or ROLE_FAMILY[role] != family:
        raise ValueError(f"No role for {devtype!r} ({year}) in family {family}")
    return role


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

# 2026 renamed the columns, reworded some values and let respondents choose which technology sections to answer.
# Each rename below applies to its year only, so earlier years load exactly as before. Checked against the 2026 file
# on 11 Nov 2026. 2026 has no library question and no game engines among its options.
YEAR_COLUMN_RENAMES = {2026: {
    "Role": TARGET_COL, "Education": EDU_COL,
    "LanguagesHaveWorkedWith": "LanguageHaveWorkedWith", "DatabasesHaveWorkedWith": "DatabaseHaveWorkedWith",
    "CloudPlatHaveWorkedWith": "PlatformHaveWorkedWith", "WebFrameworkHaveWorkedWith": "WebframeHaveWorkedWith",
    "LanguagesWantToWorkWith": "LanguageWantToWorkWith", "DatabasesWantToWorkWith": "DatabaseWantToWorkWith",
    "CloudPlatWantToWorkWith": "PlatformWantToWorkWith", "WebFrameworkWantToWorkWith": "WebframeWantToWorkWith",
}}
YEAR_EDU_RENAMES = {2026: {
    "Bachelor's degree (B.A., B.S., B.Eng., etc.)": "Bachelor’s degree (B.A., B.S., B.Eng., etc.)",
    "Master's degree (M.A., M.S., M.Eng., MBA, etc.)": "Master’s degree (M.A., M.S., M.Eng., MBA, etc.)",
    "Other, please specify": "Other (please specify):",
}}
YEAR_OPTION_RENAMES = {2026: {   # 2026 name -> the name earlier years used for the same option
    "Docker / Docker Compose": "Docker",
    "Hetzner Cloud": "Hetzner",
    "OVHcloud": "OVH",
    "Maven": "Maven (build tool)",
    "SolidJS": "Solid.js",
}}
SECTION_CHOOSER_COL = "TechDropDown"
YEAR_SECTIONS = {2026: {   # model question -> the chooser answer that opens it
    "LanguageHaveWorkedWith": "I used a programming, scripting, or markup language for any reason",
    "DatabaseHaveWorkedWith": "I used a database for storage, querying, deployment",
    "PlatformHaveWorkedWith": "I used a cloud platform or any tools related to cloud technologies",
    "WebframeHaveWorkedWith": "I built, maintained or learned about web technologies",
}}
ASKED_PREFIX = "asked:"   # per-respondent "was this question asked of them?" columns, for years with a chooser


def role_mapper(year):
    """The function that turns one respondent's DevType answer into a family, for that survey year."""
    return to_family_multiselect if year <= ROLE_MULTISELECT_THROUGH else to_family


def _option_key(option):
    """Case-insensitive identity of an option, so 'Node.JS' (2024) and 'Node.js' (2025) are the same option."""
    key = option.strip().lower()
    return OPTION_ALIASES.get(key, key)


def _split_options(answer):
    return [o.strip() for o in answer.split(";") if o.strip()] if isinstance(answer, str) else []


def load_survey(path, year, wants=False):
    """Read one survey year and return (usable rows, options asked that year per question).

    wants=True also reads the "want to work with" questions (WANT_COLS), with tools folded into platforms and the
    2026 renames, as for the have questions. A 2026 want section counts as asked of a respondent who answered it or
    whose chooser names the section of its have question.

    Usable rows have a career `family` and a `year` column. The returned dict maps each question column to the set
    of options that year's respondents saw (survey spelling). A question the year did not ask has an empty set.
    2021-2024 asked tools (Docker, npm, Unity...) separately; they are folded into the platform question, as the 2025
    survey does itself. 2021 and 2022 let respondents tick several roles, so they use to_family_multiselect.
    """
    renames = YEAR_COLUMN_RENAMES.get(year, {})
    sections = YEAR_SECTIONS.get(year, {})
    questions = QUESTION_COLS + (WANT_COLS if wants else [])
    wanted = (_READ_COLS | set(renames) | ({SECTION_CHOOSER_COL} if sections else set())
              | (set(WANT_COLS) | {TOOLS_WANT_COL} if wants else set()))
    df = pd.read_csv(path, usecols=lambda c: c in wanted, low_memory=False).rename(columns=renames)
    if TOOLS_COL in df.columns:
        df["PlatformHaveWorkedWith"] = (df["PlatformHaveWorkedWith"].fillna("") + ";" + df[TOOLS_COL].fillna("")
                                        ).str.strip(";")
    if wants and TOOLS_WANT_COL in df.columns:
        df["PlatformWantToWorkWith"] = (df.get("PlatformWantToWorkWith", pd.Series("", index=df.index)).fillna("")
                                        + ";" + df[TOOLS_WANT_COL].fillna("")).str.strip(";")
    for col in questions:
        if col not in df.columns:
            df[col] = ""
        df[col] = df[col].fillna("")
    df[EDU_COL] = df[EDU_COL].replace(EDU_RENAMES).replace(YEAR_EDU_RENAMES.get(year, {}))
    option_renames = YEAR_OPTION_RENAMES.get(year)
    if option_renames:
        for col in questions:
            df[col] = df[col].map(lambda a: ";".join(option_renames.get(o, o) for o in _split_options(a)))
    if sections:
        # A question was asked of a respondent who answered it or whose chooser names its section (2026 ruling 1).
        chooser = df[SECTION_CHOOSER_COL].fillna("").map(lambda a: set(_split_options(a)))
        have_of = {want: have for have, want in WANT_OF.items()}
        for col in questions:
            section = sections.get(have_of.get(col, col))
            opened = chooser.map(lambda chosen, text=section: text is not None and text in chosen)
            df[ASKED_PREFIX + col] = opened | df[col].ne("")

    # "Asked" is read from every respondent, including those dropped below: they saw the same question.
    asked = {col: {o for answer in df[col] for o in _split_options(answer)} for col in questions}

    df["family"] = df[TARGET_COL].map(role_mapper(year))
    df = df[df["family"].notna()].reset_index(drop=True)
    df["year"] = year
    if year > ROLE_MULTISELECT_THROUGH:
        df["role"] = df[TARGET_COL].map(lambda answer: to_role(answer, year))
    return df, asked


def mask_unasked_sections(X, df):
    """Set every option of a question to missing (NaN) for the rows of df that were not asked it.

    Only years with a section chooser (2026) carry the per-respondent columns load_survey adds; for every other year
    X is returned unchanged. Education and years are never masked. X and df share their row order.
    """
    asked_cols = [c for c in df.columns if c.startswith(ASKED_PREFIX)]
    if not asked_cols:
        return X
    X = X.copy()
    for col in asked_cols:
        question = col[len(ASKED_PREFIX):]
        skipped = ~df[col].to_numpy(dtype=bool)
        options = [c for c in X.columns if c.startswith(question + "_")]
        if options and skipped.any():
            X.loc[skipped, options] = np.nan
    return with_counts(X)


def count_cells(X):
    """{count column: values} from the have-question columns of X.

    n_<question> is the number of the model's options ticked in that question, and missing (NaN) for a row that was
    not asked the question (every option cell of it missing). n_all adds the questions a row was asked, and is missing
    only when it was asked none.
    """
    out = {}
    for question in QUESTION_COLS:
        block = X[[c for c in X.columns if c.startswith(question + "_")]].to_numpy(dtype=np.float64)
        asked = ~np.isnan(block).all(axis=1) if block.shape[1] else np.zeros(len(X), dtype=bool)
        out[COUNT_PREFIX + question] = np.where(asked, np.nansum(block, axis=1) if block.shape[1] else 0.0, np.nan)
    per_question = np.column_stack([out[COUNT_PREFIX + q] for q in QUESTION_COLS])
    any_asked = ~np.isnan(per_question).all(axis=1)
    out[COUNT_ALL] = np.where(any_asked, np.nansum(per_question, axis=1), np.nan)
    return {name: values.astype(np.float32) for name, values in out.items()}


def with_counts(X):
    """X with every count column it has recomputed from its own option cells (unchanged if it has none)."""
    present = [c for c in COUNT_COLS if c in X.columns]
    if not present:
        return X
    X = X.copy()
    cells = count_cells(X)
    for name in present:
        X[name] = cells[name]
    return X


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

    questions = QUESTION_COLS + [c for c in WANT_COLS if any(c in asked[y] for y in asked)
                                 or any(name.startswith(c + "_") for name in (columns or ()))]
    spelling = {col: {} for col in questions}  # option key -> display name, newest year first
    for y in sorted(asked, reverse=True):
        for col in questions:
            for option in sorted(asked[y].get(col, ())):
                spelling[col].setdefault(_option_key(option), option.strip())

    edu = df[EDU_COL].fillna("Unknown").astype(str)
    if columns is None:
        keys = {col: sorted({_option_key(o) for y in set(years.tolist()) for o in asked[int(y)].get(col, ())})
                for col in questions}
        columns = [f"{col}_{spelling[col][k]}" for col in questions for k in keys[col]]
        columns += [f"{EDU_COL}_{v}" for v in sorted(edu.unique())] + [YEARS_COL]

    wanted = {col: [] for col in questions}  # question -> [(option key, output column name)]
    for name in columns:
        prefix = next((col for col in questions if name.startswith(col + "_")), None)
        if prefix:
            wanted[prefix].append((_option_key(name[len(prefix) + 1:]), name))
        elif not (name == YEARS_COL or name.startswith(EDU_COL + "_") or name in COUNT_COLS):
            raise ValueError(f"Unknown feature column {name!r}")

    cells = {}
    for col in questions:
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
    if any(name in COUNT_COLS for name in columns):
        cells.update(count_cells(pd.DataFrame({n: v for n, v in cells.items() if n not in COUNT_COLS})))

    return pd.DataFrame({name: cells[name] for name in columns}, index=df.index)


# --- one app request -> one model row (the API and the phone's golden file both use this) -------------------------

MAX_YEARS_MODEL = 50    # the model's own range for YearsCode
UNKNOWN_EDU = "Unknown"
_ENCODER_MAPS = {}      # tuple(columns) -> (skill positions, education positions, years position)


def _encoder_maps(columns):
    key = tuple(columns)
    if key not in _ENCODER_MAPS:
        skill, edu = {}, {}
        for i, name in enumerate(columns):
            question, _, option = name.partition("_")   # question names hold no underscore
            if question in QUESTION_COLS or question in WANT_COLS:
                skill[(question, option)] = i
            elif question == EDU_COL:
                edu[option] = i
        if UNKNOWN_EDU not in edu:
            raise RuntimeError("The model columns have no EdLevel_Unknown column")
        _ENCODER_MAPS[key] = (skill, edu, list(columns).index(YEARS_COL))
    return _ENCODER_MAPS[key]


def encode_profile(answers, years_code, columns, wants=None):
    """Turn an app request into one model row and the option names the model does not know.

    Returns (DataFrame with one row and exactly the given columns, in order; ignored option names in request order,
    without repeats). The app asks about every option, so every skill column is "asked": 1 if sent under that
    question, else 0, never NaN (training leaves a question NaN only for years that did not ask it). Names are
    matched exactly and case-sensitively against the survey wording; a name that is no column of the question it was
    sent under (an old spelling, a typo, a name from another question) is ignored, never an error. EdLevel is single
    choice: the first entry that is a model value is used and the others are ignored; with none, education is
    EdLevel_Unknown, the value training gave rows without an answer. Blank names are skipped. years_code is clipped
    to 0-50.

    wants: {want question (WANT_COLS): options}, for a model with want columns. Given (even empty), every want column
    is asked: 1 if sent, else 0. None (the app did not ask) leaves every want column missing. Count columns, if the
    model has them, are computed from the have columns (features.count_cells), so ignored names never count.
    A want question sent inside answers is ignored like any unknown name; wants go in their own argument.
    """
    skill_column, edu_column, years_position = _encoder_maps(columns)
    row = np.zeros(len(columns), dtype=np.float32)
    ignored = {}                                    # insertion-ordered set
    education = UNKNOWN_EDU

    have = {q: o for q, o in answers.items() if q not in WANT_COLS}
    ignored.update(dict.fromkeys(o for q, opts in answers.items() if q in WANT_COLS for o in opts if o.strip()))
    if wants is None:
        row[[i for (question, _), i in skill_column.items() if question in WANT_COLS]] = np.nan
    else:
        have.update({q: o for q, o in wants.items() if q in WANT_COLS})
        ignored.update(dict.fromkeys(o for q, opts in wants.items() if q not in WANT_COLS for o in opts if o.strip()))
    for question, options in have.items():
        entries = [option for option in options if option.strip()]
        if question == EDU_COL:
            known = next((e for e in entries if e in edu_column), None)
            education = known or UNKNOWN_EDU
            ignored.update(dict.fromkeys(e for e in entries if e != known))
            continue
        for option in entries:
            position = skill_column.get((question, option))
            if position is None:
                ignored[option] = None
            else:
                row[position] = 1.0

    row[edu_column[education]] = 1.0
    row[years_position] = min(max(float(years_code), 0.0), float(MAX_YEARS_MODEL))
    return with_counts(pd.DataFrame(row.reshape(1, -1), columns=list(columns))), list(ignored)
