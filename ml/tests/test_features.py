"""Tests for the multi-year, all-questions feature pipeline in features.py.

They build tiny survey CSVs in a temporary folder, so they need none of the real (gitignored) survey files.
Run from ml/:  .venv/Scripts/python -m pytest tests/test_features.py -v
"""
import os
import sys

import numpy as np
import pandas as pd
import pytest

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))

from features import (EDU_COL, QUESTION_COLS, YEARS_COL, build_all_questions_matrix, load_survey, to_family,
                      to_family_multiselect)

SURVEY_COLUMNS = ["ResponseId", "DevType", EDU_COL, YEARS_COL, "LanguageHaveWorkedWith", "DatabaseHaveWorkedWith",
                  "PlatformHaveWorkedWith", "WebframeHaveWorkedWith"]


def write_survey(tmp_path, name, rows, extra_cols=()):
    """Write a survey-shaped CSV. Each row is a dict; columns it leaves out stay blank."""
    cols = SURVEY_COLUMNS + list(extra_cols)
    path = tmp_path / name
    pd.DataFrame(rows, columns=cols).to_csv(path, index=False)
    return str(path)


def row(rid, devtype="Developer, back-end", **answers):
    base = {"ResponseId": rid, "DevType": devtype, EDU_COL: "Bachelor’s degree (B.A., B.S., B.Eng., etc.)",
            YEARS_COL: "5"}
    base.update(answers)
    return base


@pytest.fixture
def survey_2024(tmp_path):
    return write_survey(tmp_path, "survey_2024.csv", [
        row(1, LanguageHaveWorkedWith="Python;SQL", MiscTechHaveWorkedWith="NumPy;Pandas",
            PlatformHaveWorkedWith="AWS", ToolsTechHaveWorkedWith="Docker;npm"),
        row(2, LanguageHaveWorkedWith="Python", MiscTechHaveWorkedWith="NumPy",
            PlatformHaveWorkedWith="Azure", ToolsTechHaveWorkedWith="Unity 3D"),
        row(3, devtype="Student", LanguageHaveWorkedWith="Python"),
        row(4, devtype="Developer, AI", LanguageHaveWorkedWith="Python"),
    ], extra_cols=["MiscTechHaveWorkedWith", "ToolsTechHaveWorkedWith"])


@pytest.fixture
def survey_2025(tmp_path):
    # 2025 has no MiscTech or ToolsTech question; tools such as Docker already sit in the platform question.
    return write_survey(tmp_path, "survey_2025.csv", [
        row(10, LanguageHaveWorkedWith="Python;SQL", PlatformHaveWorkedWith="AWS;Docker"),
        row(11, devtype="Developer, mobile", LanguageHaveWorkedWith="Kotlin"),
    ])


def test_tools_fold_into_platform(survey_2024):
    df, asked = load_survey(survey_2024, 2024)
    first = df.loc[df["ResponseId"] == 1, "PlatformHaveWorkedWith"].iloc[0].split(";")
    assert sorted(first) == ["AWS", "Docker", "npm"]
    assert {"AWS", "Azure", "Docker", "npm", "Unity 3D"} <= asked["PlatformHaveWorkedWith"]


def test_load_survey_keeps_usable_rows_with_family_and_year(survey_2024):
    df, asked = load_survey(survey_2024, 2024)
    # The student and the "Developer, AI" respondent have no family, so they are dropped.
    assert df["ResponseId"].tolist() == [1, 2]
    assert df["family"].tolist() == ["Web Developer", "Web Developer"]
    assert df["year"].tolist() == [2024, 2024]
    assert asked["MiscTechHaveWorkedWith"] == {"NumPy", "Pandas"}


def test_question_missing_from_a_year_is_asked_of_nobody(survey_2025):
    df, asked = load_survey(survey_2025, 2025)
    assert asked["MiscTechHaveWorkedWith"] == set()
    assert set(QUESTION_COLS) <= set(df.columns)


def test_not_asked_is_nan_and_unticked_is_zero(survey_2024, survey_2025):
    d24, a24 = load_survey(survey_2024, 2024)
    d25, a25 = load_survey(survey_2025, 2025)
    df = pd.concat([d25, d24], ignore_index=True)
    X = build_all_questions_matrix(df, {2025: a25, 2024: a24})

    pandas_col = "MiscTechHaveWorkedWith_Pandas"
    by_id = X.set_axis(df["ResponseId"])
    assert np.isnan(by_id.loc[10, pandas_col])        # 2025 never asked about libraries
    assert by_id.loc[1, pandas_col] == 1.0            # 2024, ticked
    assert by_id.loc[2, pandas_col] == 0.0            # 2024, asked and not ticked
    assert by_id.loc[11, "LanguageHaveWorkedWith_Python"] == 0.0     # 2025, asked and not ticked
    assert np.isnan(by_id.loc[1, "LanguageHaveWorkedWith_Kotlin"])   # Kotlin appears only in the 2025 file here


def test_edlevel_something_else_maps_to_2025_wording(tmp_path):
    path = write_survey(tmp_path, "survey_2024.csv", [row(1, **{EDU_COL: "Something else"})],
                        extra_cols=["ToolsTechHaveWorkedWith"])
    df, _ = load_survey(path, 2024)
    assert df[EDU_COL].tolist() == ["Other (please specify):"]


def test_to_family_excludes_developer_ai():
    assert to_family("Developer, AI") is None                       # 2024 wording
    assert to_family("Developer, AI apps or physical AI") is None  # 2025 wording
    assert to_family("AI/ML engineer") == "Data/AI"                # real Data/AI roles stay
    assert to_family("Engineer, site reliability") == "DevOps/Cloud"
    assert to_family("Hardware Engineer") == "Systems/Embedded"


def test_option_names_match_case_insensitively_and_use_the_latest_spelling(tmp_path):
    p25 = write_survey(tmp_path, "survey_2025.csv", [
        row(1, WebframeHaveWorkedWith="Node.js", PlatformHaveWorkedWith="IBM Cloud")])
    p24 = write_survey(tmp_path, "survey_2024.csv", [
        row(2, WebframeHaveWorkedWith="Node.JS", PlatformHaveWorkedWith="IBM Cloud Or Watson")],
        extra_cols=["ToolsTechHaveWorkedWith"])
    d25, a25 = load_survey(p25, 2025)
    d24, a24 = load_survey(p24, 2024)
    df = pd.concat([d25, d24], ignore_index=True)
    X = build_all_questions_matrix(df, {2025: a25, 2024: a24})

    assert "WebframeHaveWorkedWith_Node.js" in X.columns
    assert "WebframeHaveWorkedWith_Node.JS" not in X.columns
    assert "PlatformHaveWorkedWith_IBM Cloud" in X.columns
    assert not any(c.startswith("PlatformHaveWorkedWith_IBM Cloud Or") for c in X.columns)
    assert X["WebframeHaveWorkedWith_Node.js"].tolist() == [1.0, 1.0]
    assert X["PlatformHaveWorkedWith_IBM Cloud"].tolist() == [1.0, 1.0]


def test_columns_argument_reproduces_training_layout(survey_2024, survey_2025):
    d24, a24 = load_survey(survey_2024, 2024)
    d25, a25 = load_survey(survey_2025, 2025)
    asked = {2025: a25, 2024: a24}
    X_train = build_all_questions_matrix(pd.concat([d25, d24], ignore_index=True), asked)

    # Serve time: one 2025-style request. Python is ticked, everything else the user was asked about is 0.
    request = pd.DataFrame([{"LanguageHaveWorkedWith": "Python", "DatabaseHaveWorkedWith": "",
                             "PlatformHaveWorkedWith": "", "WebframeHaveWorkedWith": "",
                             "MiscTechHaveWorkedWith": "", EDU_COL: "Some other degree", YEARS_COL: "3",
                             "year": 2025}])
    X = build_all_questions_matrix(request, asked, columns=list(X_train.columns))
    assert list(X.columns) == list(X_train.columns)
    assert X.loc[0, "LanguageHaveWorkedWith_Python"] == 1.0
    assert X.loc[0, "LanguageHaveWorkedWith_SQL"] == 0.0      # asked in 2025, not ticked: 0, not missing
    assert np.isnan(X.loc[0, "MiscTechHaveWorkedWith_Pandas"])  # a 2025 request cannot answer a 2024-only question
    assert X.loc[0, YEARS_COL] == 3.0
    assert X.loc[0, f"{EDU_COL}_Bachelor’s degree (B.A., B.S., B.Eng., etc.)"] == 0.0


def test_unknown_column_name_is_rejected(survey_2025):
    d25, a25 = load_survey(survey_2025, 2025)
    with pytest.raises(ValueError, match="Mystery_column"):
        build_all_questions_matrix(d25, {2025: a25}, columns=["Mystery_column"])


def test_years_are_clipped_and_missing_years_take_the_median(tmp_path):
    path = write_survey(tmp_path, "survey_2025.csv", [
        row(1, **{YEARS_COL: "Less than 1 year"}), row(2, **{YEARS_COL: "More than 50 years"}),
        row(3, **{YEARS_COL: "10"}), row(4, **{YEARS_COL: None}),
    ])
    df, asked = load_survey(path, 2025)
    X = build_all_questions_matrix(df, {2025: asked})
    assert X[YEARS_COL].tolist() == [0.0, 50.0, 10.0, 10.0]   # median of 0, 10, 51 is 10


def test_explicit_years_median_overrides_the_median_of_the_rows(tmp_path):
    # A 2025-only model fills a blank YearsCode with the 2025 median it saved, not with the median of the rows it is given.
    path = write_survey(tmp_path, "survey_2025.csv", [
        row(1, **{YEARS_COL: "2"}), row(2, **{YEARS_COL: "4"}), row(3, **{YEARS_COL: None}),
    ])
    df, asked = load_survey(path, 2025)
    assert build_all_questions_matrix(df, {2025: asked})[YEARS_COL].tolist() == [2.0, 4.0, 3.0]
    assert build_all_questions_matrix(df, {2025: asked}, years_median=14)[YEARS_COL].tolist() == [2.0, 4.0, 14.0]


def test_multiselect_keeps_single_family_only():
    # 2021 and 2022 let people tick several roles. Keep a respondent only if every role maps to one family.
    assert to_family_multiselect("Developer, front-end;Developer, back-end;Developer, full-stack") == "Web Developer"
    assert to_family_multiselect("Developer, mobile") == "Mobile Developer"
    assert to_family_multiselect("Developer, mobile;Developer, back-end") is None       # two families
    assert to_family_multiselect("Developer, back-end;Student") is None                 # a role outside the six
    assert to_family_multiselect("Developer, back-end;Developer, QA or test") is None   # an excluded role
    assert to_family_multiselect("") is None
    assert to_family_multiselect(float("nan")) is None


def test_load_survey_uses_multiselect_roles_before_2023(tmp_path):
    path = write_survey(tmp_path, "survey_2022.csv", [
        row(1, devtype="Developer, back-end;Developer, front-end"),
        row(2, devtype="Developer, mobile;Developer, back-end"),
        row(3, devtype="Engineer, data;Data scientist or machine learning specialist"),
    ], extra_cols=["ToolsTechHaveWorkedWith"])
    df, _ = load_survey(path, 2022)
    assert dict(zip(df["ResponseId"], df["family"])) == {1: "Web Developer", 3: "Data/AI"}


def test_edlevel_2021_2022_wording_maps_to_the_merged_2023_on_wording(tmp_path):
    path = write_survey(tmp_path, "survey_2022.csv", [
        row(1, **{EDU_COL: "Other doctoral degree (Ph.D., Ed.D., etc.)"}),
        row(2, **{EDU_COL: "Professional degree (JD, MD, etc.)"}),
    ], extra_cols=["ToolsTechHaveWorkedWith"])
    df, _ = load_survey(path, 2022)
    assert set(df[EDU_COL]) == {"Professional degree (JD, MD, Ph.D, Ed.D, etc.)"}


def test_options_renamed_since_2022_share_one_column(tmp_path):
    p25 = write_survey(tmp_path, "survey_2025.csv", [
        row(1, PlatformHaveWorkedWith="Amazon Web Services (AWS)", WebframeHaveWorkedWith="React",
            LanguageHaveWorkedWith="Bash/Shell (all shells)")])
    p22 = write_survey(tmp_path, "survey_2022.csv", [
        row(2, devtype="Developer, back-end", PlatformHaveWorkedWith="AWS", WebframeHaveWorkedWith="React.js",
            LanguageHaveWorkedWith="Bash/Shell")], extra_cols=["ToolsTechHaveWorkedWith"])
    d25, a25 = load_survey(p25, 2025)
    d22, a22 = load_survey(p22, 2022)
    X = build_all_questions_matrix(pd.concat([d25, d22], ignore_index=True), {2025: a25, 2022: a22})
    for column in ("PlatformHaveWorkedWith_Amazon Web Services (AWS)", "WebframeHaveWorkedWith_React",
                   "LanguageHaveWorkedWith_Bash/Shell (all shells)"):
        assert X[column].tolist() == [1.0, 1.0], column
    assert not [c for c in X.columns if c.endswith(("_AWS", "_React.js", "_Bash/Shell"))]


# --- 2026: renamed columns and values, and sections respondents chose (docs/ML_PIPELINE.md 4e) --------------------

from features import SECTION_CHOOSER_COL, YEAR_SECTIONS, mask_unasked_sections

SECTION = YEAR_SECTIONS[2026]   # {model question: the TechDropDown text that opens it}
COLUMNS_2026 = ["ResponseId", "Role", "Education", "YearsCode", "Country", SECTION_CHOOSER_COL,
                "LanguagesHaveWorkedWith", "DatabasesHaveWorkedWith", "CloudPlatHaveWorkedWith",
                "WebFrameworkHaveWorkedWith"]


def write_2026(tmp_path, rows):
    path = tmp_path / "survey_2026.csv"
    pd.DataFrame(rows, columns=COLUMNS_2026).to_csv(path, index=False)
    return str(path)


def row_2026(rid, role="Developer, back-end", sections=(), **answers):
    base = {"ResponseId": rid, "Role": role, "Education": "Bachelor's degree (B.A., B.S., B.Eng., etc.)",
            "YearsCode": 5, "Country": "Kenya", SECTION_CHOOSER_COL: ";".join(SECTION[q] for q in sections) or None}
    base.update(answers)
    return base


def test_2026_columns_map_to_the_model_questions(tmp_path):
    path = write_2026(tmp_path, [row_2026(1, LanguagesHaveWorkedWith="Python;SQL", DatabasesHaveWorkedWith="Redis",
                                          CloudPlatHaveWorkedWith="Amazon Web Services (AWS)",
                                          WebFrameworkHaveWorkedWith="Django")])
    df, asked = load_survey(path, 2026)
    r = df.iloc[0]
    assert (r["LanguageHaveWorkedWith"], r["DatabaseHaveWorkedWith"], r["PlatformHaveWorkedWith"],
            r["WebframeHaveWorkedWith"]) == ("Python;SQL", "Redis", "Amazon Web Services (AWS)", "Django")
    assert r["family"] == "Web Developer" and r["year"] == 2026
    assert asked["MiscTechHaveWorkedWith"] == set()   # 2026 has no library question


@pytest.mark.parametrize("raw, wording", [
    ("Bachelor's degree (B.A., B.S., B.Eng., etc.)", "Bachelor’s degree (B.A., B.S., B.Eng., etc.)"),
    ("Master's degree (M.A., M.S., M.Eng., MBA, etc.)", "Master’s degree (M.A., M.S., M.Eng., MBA, etc.)"),
    ("Other, please specify", "Other (please specify):"),
])
def test_2026_education_maps_to_the_2025_wording(tmp_path, raw, wording):
    df, _ = load_survey(write_2026(tmp_path, [row_2026(1, Education=raw)]), 2026)
    assert df[EDU_COL].iloc[0] == wording


@pytest.mark.parametrize("question, name_2026, column", [
    ("CloudPlatHaveWorkedWith", "Docker / Docker Compose", "PlatformHaveWorkedWith_Docker"),
    ("CloudPlatHaveWorkedWith", "Hetzner Cloud", "PlatformHaveWorkedWith_Hetzner"),
    ("CloudPlatHaveWorkedWith", "OVHcloud", "PlatformHaveWorkedWith_OVH"),
    ("CloudPlatHaveWorkedWith", "Maven", "PlatformHaveWorkedWith_Maven (build tool)"),
    ("WebFrameworkHaveWorkedWith", "SolidJS", "WebframeHaveWorkedWith_Solid.js"),
])
def test_2026_renamed_option_lands_in_its_model_column(tmp_path, question, name_2026, column):
    path = write_2026(tmp_path, [row_2026(1, **{question: name_2026 + ";Nix"}), row_2026(2, **{question: "Nix"})])
    df, asked = load_survey(path, 2026)
    X = build_all_questions_matrix(df, {2026: asked}, columns=[column, YEARS_COL])
    assert X[column].tolist() == [1.0, 0.0]


def test_2023_to_2025_matrices_are_byte_identical_without_the_2026_rules(tmp_path, monkeypatch):
    # Earlier years whose answers use the 2026 spellings must load as before: the 2026 maps apply to 2026 rows only.
    import features
    p25 = write_survey(tmp_path, "survey_2025.csv", [
        row(1, PlatformHaveWorkedWith="Docker / Docker Compose;Hetzner Cloud;Maven;AWS", WebframeHaveWorkedWith="SolidJS",
            **{EDU_COL: "Bachelor's degree (B.A., B.S., B.Eng., etc.)"}),
        row(2, devtype="Developer, mobile", LanguageHaveWorkedWith="Kotlin", PlatformHaveWorkedWith="OVHcloud")])
    p24 = write_survey(tmp_path, "survey_2024.csv", [
        row(3, LanguageHaveWorkedWith="Python", MiscTechHaveWorkedWith="NumPy", ToolsTechHaveWorkedWith="Maven;Docker",
            **{EDU_COL: "Other, please specify"})], extra_cols=["MiscTechHaveWorkedWith", "ToolsTechHaveWorkedWith"])
    p23 = write_survey(tmp_path, "survey_2023.csv", [row(4, PlatformHaveWorkedWith="Hetzner;OVH")])

    def build():
        frames, asked = zip(*[load_survey(p, y) for p, y in ((p25, 2025), (p24, 2024), (p23, 2023))])
        X = build_all_questions_matrix(pd.concat(frames, ignore_index=True), dict(zip((2025, 2024, 2023), asked)))
        return list(X.columns), X.to_numpy().tobytes(), [list(f.columns) for f in frames]

    with_rules = build()
    for name in ("YEAR_COLUMN_RENAMES", "YEAR_EDU_RENAMES", "YEAR_OPTION_RENAMES", "YEAR_SECTIONS"):
        monkeypatch.setattr(features, name, {})
    assert build() == with_rules


def test_2026_renames_leave_older_years_alone(tmp_path):
    # the 2026 renames apply to 2026 only: an older year's answer is read exactly as before
    path = write_survey(tmp_path, "survey_2025.csv", [row(1, PlatformHaveWorkedWith="Hetzner Cloud;Docker")])
    df, _ = load_survey(path, 2025)
    assert df["PlatformHaveWorkedWith"].iloc[0] == "Hetzner Cloud;Docker"
    assert not any(c.startswith("asked:") for c in df.columns)


def test_2026_skipped_section_is_missing_and_opened_but_empty_is_zero(tmp_path):
    path = write_2026(tmp_path, [
        # opened Languages and Databases, ticked a language, no database; never opened Cloud or Web
        row_2026(1, sections=["LanguageHaveWorkedWith", "DatabaseHaveWorkedWith"], LanguagesHaveWorkedWith="Python"),
        # chooser blank, but answered the cloud question: answering counts as asked
        row_2026(2, CloudPlatHaveWorkedWith="Docker / Docker Compose"),
        # chose nothing and answered nothing
        row_2026(3),
    ])
    df, asked = load_survey(path, 2026)
    columns = ["LanguageHaveWorkedWith_Python", "LanguageHaveWorkedWith_Go", "DatabaseHaveWorkedWith_Redis",
               "PlatformHaveWorkedWith_Docker", "WebframeHaveWorkedWith_Django", "MiscTechHaveWorkedWith_NumPy",
               YEARS_COL]
    asked = {2026: {**asked, "LanguageHaveWorkedWith": {"Python", "Go"}, "DatabaseHaveWorkedWith": {"Redis"},
                    "WebframeHaveWorkedWith": {"Django"}}}   # options the year offered (other respondents ticked them)
    X = mask_unasked_sections(build_all_questions_matrix(df, asked, columns=columns), df)
    nan = np.nan
    expected = [[1.0, 0.0, 0.0, nan, nan, nan],
                [nan, nan, nan, 1.0, nan, nan],
                [nan, nan, nan, nan, nan, nan]]
    assert np.array_equal(X.iloc[:, :6].to_numpy(), np.array(expected), equal_nan=True)
    assert X[YEARS_COL].tolist() == [5.0, 5.0, 5.0]     # years and education are never masked


def test_mask_unasked_sections_leaves_older_years_alone(survey_2025):
    df, asked = load_survey(survey_2025, 2025)
    X = build_all_questions_matrix(df, {2025: asked})
    assert mask_unasked_sections(X, df).equals(X)


# Every Role answer in the 2026 file (41 values plus blank, checked 11 Nov 2026), with the family the keyword rules
# give it. Roles mapped as their earlier wording was; the rest were reviewed and stay out of the six families.
ROLES_2026_USED = {
    "Developer, full-stack": "Web Developer", "Developer, back-end": "Web Developer",
    "Developer, front-end": "Web Developer",
    "Developer, desktop or enterprise applications": "Systems/Embedded",
    "Developer, embedded applications or devices": "Systems/Embedded", "Hardware engineer": "Systems/Embedded",
    "Developer, mobile": "Mobile Developer", "Developer, game or graphics": "Game/Graphics",
    "DevOps engineer or professional": "DevOps/Cloud", "System administrator": "DevOps/Cloud",
    "Cloud infrastructure engineer": "DevOps/Cloud", "Site reliability engineer": "DevOps/Cloud",
    "AI/ML engineer": "Data/AI", "Data engineer": "Data/AI", "Data scientist": "Data/AI",
    "Data or business analyst": "Data/AI",
}
ROLES_2026_NOT_USED = [
    # excluded on purpose, as in 2025 (docs/ML_PIPELINE.md 5)
    "Architect, software or solutions", "Developer, QA or test", "Cybersecurity or InfoSec professional",
    "Developer, AI apps or physical AI", "Applied scientist", "Database administrator or engineer",
    # outside the six families, as in earlier years
    "Student", "Academic researcher", "Engineering manager", "Other", "Senior executive (C-suite, VP, etc.)",
    "Founder or entrepreneur", "Retired", "Project manager", "Product manager", "Support engineer or analyst",
    "UX, research, or UI design professional", "Developer advocate or developer relations professional",
    "Financial analyst or engineer", "Technical writer or documentation professional", "Marketing/Sales professional",
    # new in 2026, left out of the families for this forward test (ruling 3)
    "Software engineer", "Solutions engineer, implementation engineer, or forward-deployed engineer",
    "Platform engineer", "Educator or instructor",
]


def test_every_2026_role_is_mapped_as_before_or_reviewed_as_not_used():
    assert len(ROLES_2026_USED) + len(ROLES_2026_NOT_USED) == 41
    for role, family in ROLES_2026_USED.items():
        assert to_family(role) == family, role
    for role in ROLES_2026_NOT_USED:
        assert to_family(role) is None, role
    assert to_family(None) is None


# --- counts and wants (optional inputs) ---------------------------------------------------------------------------

from features import (COUNT_ALL, COUNT_COLS, COUNT_PREFIX, WANT_COLS, count_cells, encode_profile,   # noqa: E402
                      with_counts)

WANT_COLUMNS_2023_24 = ["MiscTechHaveWorkedWith", "ToolsTechHaveWorkedWith", "LanguageWantToWorkWith",
                        "PlatformWantToWorkWith", "MiscTechWantToWorkWith", "ToolsTechWantToWorkWith"]


def test_counts_are_ticks_per_question_and_missing_when_the_year_did_not_ask(survey_2024, survey_2025):
    df24, asked24 = load_survey(survey_2024, 2024)
    df25, asked25 = load_survey(survey_2025, 2025)
    df = pd.concat([df24, df25], ignore_index=True)
    X = build_all_questions_matrix(df, {2024: asked24, 2025: asked25})
    counts = pd.DataFrame(count_cells(X))
    assert list(counts.columns) == COUNT_COLS
    # rows: 2024 r1 (Python;SQL, NumPy;Pandas, AWS+Docker;npm), 2024 r2, 2025 r10 (Python;SQL, AWS;Docker), 2025 r11
    assert counts[COUNT_PREFIX + "LanguageHaveWorkedWith"].tolist() == [2, 1, 2, 1]
    assert counts[COUNT_PREFIX + "PlatformHaveWorkedWith"].tolist() == [3, 2, 2, 0]
    misc = counts[COUNT_PREFIX + "MiscTechHaveWorkedWith"]
    assert misc[:2].tolist() == [2, 1] and misc[2:].isna().all()          # 2025 did not ask libraries
    assert counts[COUNT_ALL].tolist() == [7, 4, 4, 1]                       # a missing question adds nothing


def test_count_columns_requested_by_name_are_computed_and_only_count_model_columns(survey_2025):
    df, asked = load_survey(survey_2025, 2025)
    cols = ["LanguageHaveWorkedWith_Python", YEARS_COL, COUNT_PREFIX + "LanguageHaveWorkedWith", COUNT_ALL]
    X = build_all_questions_matrix(df, {2025: asked}, columns=cols)
    assert list(X.columns) == cols
    assert X[COUNT_PREFIX + "LanguageHaveWorkedWith"].tolist() == [1, 0]   # SQL and Kotlin are not model columns
    assert X[COUNT_ALL].tolist() == [1, 0]


def test_2026_counts_are_missing_for_a_skipped_section_and_zero_for_an_empty_one(tmp_path):
    path = write_2026(tmp_path, [
        row_2026(1, sections=["LanguageHaveWorkedWith"], LanguagesHaveWorkedWith="Python;Go"),
        row_2026(2, sections=["LanguageHaveWorkedWith"]),
        row_2026(3),
    ])
    df, asked = load_survey(path, 2026)
    cols = ["LanguageHaveWorkedWith_Python", "LanguageHaveWorkedWith_Go", "DatabaseHaveWorkedWith_Redis", YEARS_COL,
            *COUNT_COLS]
    X = mask_unasked_sections(build_all_questions_matrix(df, {2026: {**asked, "DatabaseHaveWorkedWith": {"Redis"}}},
                                                         columns=cols), df)
    n_lang, n_db = X[COUNT_PREFIX + "LanguageHaveWorkedWith"], X[COUNT_PREFIX + "DatabaseHaveWorkedWith"]
    assert n_lang.tolist()[:2] == [2, 0] and np.isnan(n_lang[2])
    assert n_db.isna().all()                     # nobody opened databases
    assert X[COUNT_ALL].tolist()[:2] == [2, 0] and np.isnan(X[COUNT_ALL][2])


def test_with_counts_leaves_a_frame_without_count_columns_alone():
    X = pd.DataFrame({"LanguageHaveWorkedWith_Python": [1.0]})
    assert with_counts(X) is X


def survey_with_wants(tmp_path, name, rows):
    return write_survey(tmp_path, name, rows, extra_cols=WANT_COLUMNS_2023_24)


def test_wants_are_read_with_tools_folded_into_platforms(tmp_path):
    path = survey_with_wants(tmp_path, "survey_2024.csv", [
        row(1, LanguageWantToWorkWith="Rust;Go", PlatformWantToWorkWith="AWS", ToolsTechWantToWorkWith="Docker",
            MiscTechWantToWorkWith="PyTorch"),
        row(2, LanguageHaveWorkedWith="Python"),
    ])
    df, asked = load_survey(path, 2024, wants=True)
    assert asked["PlatformWantToWorkWith"] == {"AWS", "Docker"}
    assert asked["MiscTechWantToWorkWith"] == {"PyTorch"}
    X = build_all_questions_matrix(df, {2024: asked})
    assert X.loc[0, "PlatformWantToWorkWith_Docker"] == 1 and X.loc[1, "LanguageWantToWorkWith_Rust"] == 0
    _, asked_plain = load_survey(path, 2024)
    assert not any(q in asked_plain for q in WANT_COLS)       # wants=False does not read them


def test_wants_merge_option_spellings_across_years_and_are_missing_where_a_year_did_not_ask(tmp_path):
    p24 = survey_with_wants(tmp_path, "survey_2024.csv", [row(1, LanguageWantToWorkWith="Node.JS",
                                                              MiscTechWantToWorkWith="NumPy")])
    p25 = write_survey(tmp_path, "survey_2025.csv", [row(2, LanguageWantToWorkWith="Node.js")],
                       extra_cols=["LanguageWantToWorkWith"])
    d24, a24 = load_survey(p24, 2024, wants=True)
    d25, a25 = load_survey(p25, 2025, wants=True)
    X = build_all_questions_matrix(pd.concat([d24, d25], ignore_index=True), {2024: a24, 2025: a25})
    assert [c for c in X.columns if "Node" in c] == ["LanguageWantToWorkWith_Node.js"]   # newest spelling
    assert X["LanguageWantToWorkWith_Node.js"].tolist() == [1, 1]
    assert X.loc[0, "MiscTechWantToWorkWith_NumPy"] == 1 and np.isnan(X.loc[1, "MiscTechWantToWorkWith_NumPy"])


def test_2026_wants_are_renamed_and_asked_by_their_sections_rule(tmp_path):
    rows = [row_2026(1, sections=["LanguageHaveWorkedWith"], LanguagesHaveWorkedWith="Python"),
            row_2026(2, LanguagesWantToWorkWith="Rust"),           # answered the want only
            row_2026(3, LanguagesHaveWorkedWith="Go"),              # answered the have only, no chooser
            row_2026(4)]
    path = tmp_path / "survey_2026.csv"
    pd.DataFrame(rows, columns=COLUMNS_2026 + ["LanguagesWantToWorkWith"]).to_csv(path, index=False)
    df, asked = load_survey(str(path), 2026, wants=True)
    assert asked["LanguageWantToWorkWith"] == {"Rust"}
    lang = {"Python", "Go"}
    cols = ["LanguageHaveWorkedWith_Python", "LanguageHaveWorkedWith_Go", "LanguageWantToWorkWith_Rust", YEARS_COL]
    X = mask_unasked_sections(build_all_questions_matrix(df, {2026: {**asked, "LanguageHaveWorkedWith": lang}},
                                                         columns=cols), df)
    want = X["LanguageWantToWorkWith_Rust"].tolist()
    assert want[0] == 0 and want[1] == 1 and np.isnan(want[2]) and np.isnan(want[3])
    # the have cells are exactly what they are without wants
    df0, asked0 = load_survey(str(path), 2026)
    have_cols = cols[:2] + [YEARS_COL]
    X0 = mask_unasked_sections(build_all_questions_matrix(df0, {2026: {**asked0, "LanguageHaveWorkedWith": lang}},
                                                          columns=have_cols), df0)
    pd.testing.assert_frame_equal(X[have_cols], X0)


ENCODER_COLUMNS = ["LanguageHaveWorkedWith_Python", "LanguageHaveWorkedWith_SQL", "MiscTechHaveWorkedWith_NumPy",
                   "LanguageWantToWorkWith_Rust", "EdLevel_Unknown", YEARS_COL, *COUNT_COLS]


def test_encode_profile_counts_only_known_have_options():
    row_, ignored = encode_profile({"LanguageHaveWorkedWith": ["Python", "Cobol"],
                                    "MiscTechHaveWorkedWith": ["NumPy"]}, 3, ENCODER_COLUMNS, wants={})
    assert row_.loc[0, COUNT_PREFIX + "LanguageHaveWorkedWith"] == 1 and ignored == ["Cobol"]
    assert row_.loc[0, COUNT_PREFIX + "MiscTechHaveWorkedWith"] == 1 and row_.loc[0, COUNT_ALL] == 2


def test_encode_profile_wants_are_missing_unless_asked():
    r_none, _ = encode_profile({"LanguageHaveWorkedWith": ["Python"]}, 3, ENCODER_COLUMNS)
    assert np.isnan(r_none.loc[0, "LanguageWantToWorkWith_Rust"])
    r_empty, _ = encode_profile({"LanguageHaveWorkedWith": ["Python"]}, 3, ENCODER_COLUMNS, wants={})
    assert r_empty.loc[0, "LanguageWantToWorkWith_Rust"] == 0
    r_rust, ignored = encode_profile({}, 3, ENCODER_COLUMNS, wants={"LanguageWantToWorkWith": ["Rust", "Zig"]})
    assert r_rust.loc[0, "LanguageWantToWorkWith_Rust"] == 1 and ignored == ["Zig"]
    assert r_rust.loc[0, COUNT_ALL] == 0                      # wants never count as skills
    _, ignored = encode_profile({"LanguageWantToWorkWith": ["Rust"]}, 3, ENCODER_COLUMNS, wants={})
    assert ignored == ["Rust"]                                # wants go in their own argument



# --- roles: the 15 roles inside the six families -----------------------------------------------------------------

from features import FAMILIES, ROLE_FAMILY, to_role   # noqa: E402

ROLE_WORDINGS = {   # every wording 2023 to 2026 uses for a mapped role -> its role key
    "Developer, full-stack": "full-stack", "Developer, back-end": "back-end", "Developer, front-end": "front-end",
    "Developer, desktop or enterprise applications": "desktop", "Developer, embedded applications or devices": "embedded",
    "Hardware Engineer": "hardware", "Hardware engineer": "hardware", "Developer, mobile": "mobile",
    "Developer, game or graphics": "game", "DevOps engineer or professional": "devops", "DevOps specialist": "devops",
    "System administrator": "sysadmin", "Cloud infrastructure engineer": "cloud", "Engineer, site reliability": "sre",
    "Site reliability engineer": "sre", "Data engineer": "data-engineer", "Engineer, data": "data-engineer",
    "Data scientist": "data-scientist", "Data scientist or machine learning specialist": "data-scientist",
    "AI/ML engineer": "data-scientist", "Data or business analyst": "analyst",
}


def test_there_are_15_roles_and_each_belongs_to_one_family():
    assert len(ROLE_FAMILY) == 15
    assert set(ROLE_FAMILY.values()) == set(FAMILIES)


@pytest.mark.parametrize("wording, role", sorted(ROLE_WORDINGS.items()))
def test_every_years_wording_maps_to_its_role_and_the_roles_family(wording, role):
    for year in (2023, 2024, 2025, 2026):
        assert to_role(wording, year) == role
        assert ROLE_FAMILY[role] == to_family(wording)


def test_roles_cover_exactly_the_rows_with_a_family():
    for wording in ["Developer, QA or test", "Student", "Developer, AI", "Applied scientist", None, ""]:
        assert to_role(wording, 2025) is None
    for wording in ROLES_2026_USED:
        assert to_role(wording, 2026) is not None


def test_load_survey_adds_the_role_column(survey_2024):
    df, _ = load_survey(survey_2024, 2024)
    assert df["role"].tolist() == ["back-end", "back-end"]
