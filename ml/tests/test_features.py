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
