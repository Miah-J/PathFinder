"""Train the shipped PathFinder career-family model on the Stack Overflow surveys.

Usage (from ml/):
    python train.py --csv survey_results_public.csv --extra-csv survey_2024.csv survey_2023.csv \\
        --questions all --older-weight 1.0 --version 2026-10-13-hgb-sqrt-2023-25-allq

--csv is the 2025 survey. Each --extra-csv is an earlier year whose file name holds the year (survey_2024.csv).
--questions all  learns from every technology question any year asked; a question a year did not ask is missing (NaN).
--questions 2025 learns only from the options the 2025 survey asked (missing becomes 0).
--older-weight   sample-weight multiplier for rows older than 2025 (1.0 = no down-weighting).
--weights        sqrt (default, the shipped model) = square-root class weights; none = every row weighs the same.
--adjust-prior   with --weights none: cross-fit the training rows (5 folds), choose tau with adjust.choose_tau on the
                 out-of-fold predictions, store tau and the training prior in the bundle ("prior_adjust"), and skip the
                 test sets (a candidate is scored by evaluate.py at its gate). Write it under models/candidates/.
--compare        optional: also fit Logistic Regression, Random Forest and the other HGB weightings on the same split and
                 print and record their scores on both test sets (model selection, docs/ML_PIPELINE.md 4g). Without it
                 the output is unchanged.
The default flags are the winning variant of the A1 comparison (docs/ML_PIPELINE.md 4d): 2023-25, all questions, x1.0.

The 2025 and 2024 surveys are each split 80/20, stratified on family (seed 42), and the model is scored on both test
sets. Every 2023 row (and any earlier year) trains the model. The model that ships is the one that was scored.
Prints a report (save it with `| tee train_report.txt`), writes the model bundle and metrics.json.
"""
import argparse
import hashlib
import json
import os
import re
import sys
from dataclasses import dataclass

import joblib
import numpy as np
import pandas as pd
from sklearn.ensemble import HistGradientBoostingClassifier, RandomForestClassifier
from sklearn.impute import SimpleImputer
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import accuracy_score, classification_report, confusion_matrix, f1_score, top_k_accuracy_score
from sklearn.model_selection import train_test_split
from sklearn.pipeline import Pipeline

from augment import thinned_copies
from features import (ASKED_PREFIX, COUNT_COLS, ROLE_FAMILY, QUESTION_COLS, TARGET_COL, WANT_COLS, YEAR_SECTIONS, YEARS_COL,
                      build_all_questions_matrix, count_cells, load_survey, mask_unasked_sections, role_mapper,
                      years_numeric)

MIN_POSITIVES = 50
SEED = 42
PRIMARY_YEAR = 2025              # --csv is always this year
TEST_YEARS = (2025, 2024)        # the years that get a held-out test set; every other year only trains
YEAR_2026 = 2026                 # trains only through --csv-2026, with its own 20% held out (candidates since 11 Nov)
DEFAULT_OUT = os.path.join("models", "pathfinder_model.joblib")
BANDS = [("0-2", -1, 2), ("3-5", 2, 5), ("6-10", 5, 10), ("11+", 10, 100)]


# --- helpers (pure; tested in tests/test_train.py) -----------------------------------------------------------------

def sqrt_weights(y):
    counts = pd.Series(y).value_counts()
    k = len(counts)
    return pd.Series(y).map(lambda v: np.sqrt(len(y) / (k * counts[v]))).to_numpy()


def inverse_weights(y):
    counts = pd.Series(y).value_counts()
    k = len(counts)
    return pd.Series(y).map(lambda v: len(y) / (k * counts[v])).to_numpy()


def row_weights(y, years, older_weight, scheme="sqrt"):
    """Class weights, times `older_weight` for every row older than the 2025 survey.

    scheme: "sqrt" = square-root class weights (the shipped model), "inverse" = inverse class frequency, "none" = 1.
    """
    class_part = {"sqrt": sqrt_weights, "inverse": inverse_weights, "none": lambda labels: np.ones(len(labels))}[scheme]
    return class_part(y) * np.where(np.asarray(years) == PRIMARY_YEAR, 1.0, older_weight)


def year_from_path(path):
    """The survey year in a file name such as survey_2024.csv."""
    match = re.search(r"(?<!\d)(20\d\d)(?!\d)", os.path.basename(path))
    if not match:
        raise ValueError(f"Cannot read a survey year from {os.path.basename(path)!r}; "
                         "name earlier years like survey_2024.csv")
    return int(match.group(1))


def extra_csv_years(paths):
    """{year: path} for the --extra-csv files. The 2025 survey comes from --csv, and a year may appear only once."""
    files = {}
    for path in paths:
        year = year_from_path(path)
        if year == PRIMARY_YEAR:
            raise ValueError(f"{path!r} is a {PRIMARY_YEAR} file; the {PRIMARY_YEAR} survey is the --csv argument")
        if year in files:
            raise ValueError(f"Two files for {year}: {files[year]!r} and {path!r}")
        files[year] = path
    return files


def split_by_year(years, families):
    """Row positions to train on and to test on, per survey year.

    The TEST_YEARS get a stratified 80/20 split of their own rows (seed 42), so the 2025 hold-out is exactly the one the
    2025-only model was scored on. Any other year has no test set and trains on all of its rows.
    """
    years, families = np.asarray(years), np.asarray(families)
    train, test = {}, {}
    for year in sorted({int(y) for y in years}, reverse=True):
        rows = np.flatnonzero(years == year)
        if year in TEST_YEARS:
            tr, te = train_test_split(np.arange(len(rows)), test_size=0.2, stratify=families[rows], random_state=SEED)
            train[year], test[year] = rows[tr], rows[te]
        else:
            train[year] = rows
    return train, test


def training_years_median(df, train_idx):
    """Median years of coding over the training rows only. Fills a blank YearsCode in training and in served requests."""
    return float(years_numeric(df[YEARS_COL].iloc[np.asarray(train_idx)]).median())


def split_column(name):
    """('LanguageHaveWorkedWith', 'Python') for a technology feature column, or None for education and years."""
    for question in QUESTION_COLS:
        if name.startswith(question + "_"):
            return question, name[len(question) + 1:]
    return None


def skill_share_and_lift(X, y):
    """Per family: the share of respondents who ticked each option, and that share minus everyone's share.

    X holds technology columns only, with NaN where the respondent's year did not ask the question. NaN means "unknown",
    not "no", so those rows are left out of both the family share and the overall share. A family with no asked row for
    an option has no share (NaN) and a lift of 0.
    """
    skills = X.astype("float64")
    share = skills.groupby(np.asarray(y)).mean()   # the mean skips NaN
    lift = (share - skills.mean()).fillna(0.0)
    return share, lift


def count_options(X):
    """{question column: {option: number of rows that ticked it}} for the technology columns of X."""
    counts = {}
    for column, ticks in X.eq(1).sum().items():
        parts = split_column(column)
        if parts:
            counts.setdefault(parts[0], {})[parts[1]] = int(ticks)
    return counts


def model_input(X, questions):
    """What the model sees. With --questions 2025 a missing answer is 0; with all questions it stays NaN."""
    return X.fillna(0.0) if questions == "2025" else X


HGB_INNER_VALIDATION = 0.1   # share of a fit's own rows held back for early stopping when hgb settings are given
HGB_NO_CHANGE = 20           # rounds without improvement before stopping


def fit_model(X, y, years, older_weight, weights="sqrt", thin_copies=0, hgb=None, skip_wants=0.0):
    """HistGradientBoosting with square-root class weights (weights="none": unweighted). X must already be passed
    through model_input. thin_copies: add that many thinned copies of every row (augment.thinned_copies, generator
    seeded with SEED per fit), so the model also sees short profiles; skip_wants: the share of copy rows whose wants
    are set to missing.

    hgb: settings for HistGradientBoosting (learning_rate, max_leaf_nodes, max_depth, l2_regularization,
    min_samples_leaf, max_iter). With them, early stopping uses an inner validation split of HGB_INNER_VALIDATION of
    the fit's own original rows, stratified, made before any copies: copies of a validation row are only ever in the
    validation set. Without them the fit is exactly what it always was (scikit-learn's own split).
    """
    w = row_weights(y, years, older_weight, weights)
    if hgb is None:
        if thin_copies:
            X, y, w = thinned_copies(X, y, w, thin_copies, np.random.default_rng(SEED), skip_wants=skip_wants)
        return HistGradientBoostingClassifier(random_state=SEED).fit(X, y, sample_weight=w)
    y = np.asarray(y)
    fit_rows, val_rows = train_test_split(np.arange(len(y)), test_size=HGB_INNER_VALIDATION, stratify=y,
                                          random_state=SEED)
    parts = []
    for rows, seed in ((fit_rows, SEED), (val_rows, SEED + 1)):
        Xp, yp, wp = X.iloc[rows], y[rows], w[rows]
        if thin_copies:
            Xp, yp, wp = thinned_copies(Xp, yp, wp, thin_copies, np.random.default_rng(seed), skip_wants=skip_wants)
        parts.append((Xp, yp, wp))
    (Xf, yf, wf), (Xv, yv, wv) = parts
    model = HistGradientBoostingClassifier(random_state=SEED, early_stopping=True, n_iter_no_change=HGB_NO_CHANGE,
                                           **hgb)
    return model.fit(Xf, yf, sample_weight=wf, X_val=Xv, y_val=yv, sample_weight_val=wv)


class RoleSummed:
    """A model fitted on roles (features.ROLE_FAMILY), read as families: each family's probability is the sum of its
    roles' probabilities. classes_ are the families in sorted order, as for a family model."""

    def __init__(self, model, role_family):
        self.model, self.role_family = model, dict(role_family)
        self.classes_ = np.array(sorted(set(self.role_family[str(r)] for r in model.classes_)))
        self._sum = np.array([[self.role_family[str(r)] == f for f in self.classes_] for r in model.classes_],
                             dtype=float)

    def role_proba(self, X):
        """(role keys in the model's order, their probabilities)."""
        return np.asarray(self.model.classes_), self.model.predict_proba(X)

    def predict_proba(self, X):
        return self.model.predict_proba(X) @ self._sum


def recipe(older_weight, weights="none", thin_copies=0, target="family", hgb=None, skip_wants=0.0):
    """make_model(X, labels, years) for cross-fitting. With target "role" the labels are roles (evaluate.cross_fit
    passes data.role when the function's target attribute says role) and the fitted model reads as families."""
    if target == "role":
        def make(X, labels, years):
            return RoleSummed(fit_model(X, labels, years, older_weight, weights, thin_copies, hgb, skip_wants),
                              ROLE_FAMILY)
    else:
        def make(X, labels, years):
            return fit_model(X, labels, years, older_weight, weights, thin_copies, hgb, skip_wants)
    make.target = target
    return make


def choose_prior_adjustment(data, older_weight, thin_copies=0, target="family", hgb=None, skip_wants=0.0):
    """Cross-fit the unweighted model on the training rows only and choose tau on its out-of-fold predictions.

    Returns the bundle's "prior_adjust" entry: tau, the training prior (log, in sorted class order) and the tau table.
    """
    from adjust import ACCURACY_SLACK, TAU_GRID, choose_tau, log_prior_of, tau_table
    from evaluate import cross_fit   # evaluate imports this module, so import it here

    train = data.train_rows
    classes = np.unique(data.y[train])
    log_prior = log_prior_of(data.y[train], classes)
    oof = cross_fit(recipe(older_weight, "none", thin_copies, target, hgb, skip_wants), data)
    table = tau_table(oof, data.y[train], classes, log_prior)
    tau = choose_tau(oof, data.y[train], classes, log_prior)
    print("\nPrior adjustment, out-of-fold over the training rows (tau: accuracy / macro F1)")
    for t, acc, f1 in table:
        print(f"  {t:.2f}  {acc:.4f}  {f1:.4f}{'   <- chosen' if t == tau else ''}")
    return {"tau": float(tau), "classes": [str(c) for c in classes], "log_prior": [float(v) for v in log_prior],
            "grid": [float(t) for t in TAU_GRID], "accuracy_slack": ACCURACY_SLACK,
            "rule": "highest out-of-fold macro F1 among taus within the accuracy slack of tau 0; ties to the smaller tau",
            "out_of_fold": [{"tau": t, "accuracy": acc, "macro_f1": f1} for t, acc, f1 in table]}


def file_sha256(path):
    digest = hashlib.sha256()
    with open(path, "rb") as f:
        for block in iter(lambda: f.read(1 << 20), b""):
            digest.update(block)
    return digest.hexdigest()


# --- model comparison (--compare) ----------------------------------------------------------------------------------

LR_MAX_ITER = 2000
COMPARE_METRICS = ("accuracy", "macro_f1", "top3", "top5")


def candidate_models():
    """(name, class-weight scheme, factory) for the model comparison. The last one is the shipped model.

    Logistic Regression cannot take NaN, so a Pipeline imputes "not asked" as 0 first. Random Forest and
    HistGradientBoosting take NaN natively (scikit-learn 1.4 and later), so they see the same matrix as the shipped model.
    """
    lr = lambda: Pipeline([("impute", SimpleImputer(strategy="constant", fill_value=0.0, keep_empty_features=True)),
                           ("clf", LogisticRegression(max_iter=LR_MAX_ITER))])
    rf = lambda: RandomForestClassifier(n_estimators=300, min_samples_leaf=2, n_jobs=-1, random_state=SEED)
    hgb = lambda: HistGradientBoostingClassifier(random_state=SEED)
    return [("Logistic Regression", "none", lr), ("Random Forest (300 trees)", "none", rf),
            ("HGB, no weights", "none", hgb), ("HGB, inverse-frequency weights", "inverse", hgb),
            ("HGB, sqrt-dampened weights (shipped)", "sqrt", hgb)]


def fit_weighted(model, X, y, weight):
    """Fit with sample weights; a Pipeline passes them to its final step. All-ones weights are the same as none."""
    if np.all(weight == 1.0):
        return model.fit(X, y)
    key = "clf__sample_weight" if isinstance(model, Pipeline) else "sample_weight"
    return model.fit(X, y, **{key: weight})


def compare_models(data, older_weight, shipped=None):
    """Fit and score the candidate models on the shipped model's training rows and test sets.

    Returns (rows, baselines). Each row is {"model", "class_weights", "test_sets": {year: {accuracy, macro_f1, top3,
    top5}}}, plus "iterations" and "converged" for Logistic Regression. baselines is {year: (rows, majority family, its
    share)}. `shipped`, if given, is the already fitted HGB with sqrt weights: it is scored instead of refitted, and
    since the fit is deterministic the numbers are the same.
    """
    train = data.train_rows
    X_train = model_input(data.X.iloc[train], data.questions)
    y_train, year_train = data.y[train], data.year[train]
    tests, baselines = {}, {}
    for year in TEST_YEARS:
        if year in data.test_idx:
            rows = data.test_idx[year]
            majority = pd.Series(data.y[data.train_idx[year]]).value_counts().idxmax()
            tests[year] = (model_input(data.X.iloc[rows], data.questions), data.y[rows], majority)
            baselines[year] = (len(rows), str(majority), float((data.y[rows] == majority).mean()))
    results = []
    for name, scheme, make in candidate_models():
        if scheme == "sqrt" and shipped is not None:
            model = shipped
        else:
            model = fit_weighted(make(), X_train, y_train, row_weights(y_train, year_train, older_weight, scheme))
        row = {"model": name, "class_weights": scheme, "test_sets": {}}
        for year, (X, y, majority) in tests.items():
            metrics = score(model, X, y, majority)[0]
            row["test_sets"][year] = {k: metrics[k] for k in COMPARE_METRICS}
        if isinstance(model, Pipeline):
            row["iterations"] = int(model.named_steps["clf"].n_iter_.max())
            row["converged"] = row["iterations"] < LR_MAX_ITER
        results.append(row)
        del model   # a fitted Random Forest is large
        print(f"  compared {name}", file=sys.stderr, flush=True)
    return results, baselines


def print_comparison(results, baselines, n_train, older_weight):
    print(f"\n=== Model comparison: the same {n_train:,} training rows and test sets as the shipped model ===")
    print("Class weights: none = 1, inverse = n / (k * class count), sqrt = its square root; every older-year row is "
          f"x{older_weight:g} on top.\nLogistic Regression imputes a missing answer as 0 inside a Pipeline; "
          "Random Forest and HGB take missing values as they are.")
    for year, (n, majority, baseline) in baselines.items():
        print(f"\n{year} test set: {n:,} rows, majority baseline ({majority}) {baseline:.3f}")
        print(f"  {'Model':<40}{'acc':>7}{'macroF1':>9}{'top3':>7}{'top5':>7}")
        for row in results:
            m = row["test_sets"][year]
            print(f"  {row['model']:<40}{m['accuracy']:>7.3f}{m['macro_f1']:>9.3f}{m['top3']:>7.3f}{m['top5']:>7.3f}")
    for row in results:
        if "converged" in row:
            print(f"\n{row['model']}: {'converged' if row['converged'] else 'DID NOT CONVERGE'} after "
                  f"{row['iterations']} iterations (max_iter {LR_MAX_ITER}).")


# --- data ----------------------------------------------------------------------------------------------------------

@dataclass
class Dataset:
    X: pd.DataFrame          # model features, NaN = the question was not asked that year
    y: np.ndarray            # family per row
    year: np.ndarray         # survey year per row
    country: np.ndarray      # Country per row, only for slicing results (never a feature)
    asked: dict              # {year: {question column: options asked that year}}
    train_idx: dict          # {year: row positions}
    test_idx: dict           # {year: row positions}, TEST_YEARS only (plus 2026 when it trains)
    years_median: float
    questions: str
    min_positives: int
    files: dict              # {year: path}
    csv_sha256: dict         # {file name: SHA-256}
    asked_any: np.ndarray = None   # per row: asked at least one technology question (False only for some 2026 rows)
    role: np.ndarray = None        # per row: one of features.ROLE_FAMILY's 15 roles

    @property
    def train_rows(self):
        return np.concatenate([self.train_idx[y] for y in sorted(self.train_idx, reverse=True)])


def print_roles(path, year, sha256):
    """Say what a survey file holds and which DevType answers the family mapping does not use."""
    roles = pd.read_csv(path, usecols=[TARGET_COL], low_memory=False)[TARGET_COL]
    n_columns = len(pd.read_csv(path, nrows=0).columns)
    unused = roles[roles.map(role_mapper(year)).isna()].fillna("<blank>").value_counts()
    print(f"\n{year}: {os.path.basename(path)}  {len(roles):,} rows x {n_columns} columns  sha256 {sha256}")
    print(f"DevType answers NOT used in {year} (review this list):")
    print(unused.head(40).to_string())
    if len(unused) > 40:
        print(f"... and {len(unused) - 40} rarer answers")


def load_dataset(csv, extra_csv=(), questions="all", min_positives=MIN_POSITIVES, verbose=True, csv_2026=None,
                 counts=False, wants=False):
    """Read the surveys, split them and encode the model matrix. verbose=False skips the printed audit.

    csv_2026: also train on the 2026 survey, with 20% of its usable rows held out as a third test set (stratified on
    family, seed 42; both parts kept in file order). The 2023-2025 rows, columns and blank-years median are built
    exactly as without it; 2026 rows come after them, encoded with those columns, with every option of a section the
    respondent skipped missing (features.mask_unasked_sections) and options 2026 did not offer missing.
    wants: also encode the "want to work with" questions (features.WANT_COLS), pruned like the have options.
    counts: append features.COUNT_COLS (ticks per have question and in all), computed from the kept columns.
    Without csv_2026, counts and wants the result is exactly what it was before these options existed.
    """
    log = print if verbose else (lambda *args, **kwargs: None)
    files = {PRIMARY_YEAR: csv, **extra_csv_years(extra_csv)}
    frames, asked, hashes = [], {}, {}
    for year in sorted(files, reverse=True):
        hashes[os.path.basename(files[year])] = file_sha256(files[year])
        if verbose:
            print_roles(files[year], year, hashes[os.path.basename(files[year])])
        frame, asked[year] = load_survey(files[year], year, wants=wants)
        frames.append(frame)
    df = pd.concat(frames, ignore_index=True)
    year = df["year"].to_numpy()
    y = df["family"].to_numpy()
    log("\nUsable rows (a role that maps to one of the six families):")
    for yr in sorted(files, reverse=True):
        log(f"  {yr}: {int((year == yr).sum()):>6,}  {df.loc[year == yr, 'family'].value_counts().to_dict()}")

    train_idx, test_idx = split_by_year(year, y)
    train = np.concatenate(list(train_idx.values()))
    years_median = training_years_median(df, train)
    log(f"\nA blank YearsCode takes the median of the training rows: {years_median:g} "
        f"(median of all rows: {float(years_numeric(df[YEARS_COL]).median()):g})")

    X = build_all_questions_matrix(df, asked, years_median=years_median)
    # Rare options are dropped. The count uses every row, test rows included, but no label: it only decides which
    # columns exist. NaN is skipped by sum(), so an option only counts the rows whose year asked about it.
    X = X[[c for c in X.columns if c == YEARS_COL or X[c].sum() >= min_positives]]
    if questions == "2025":
        X = X[[c for c in X.columns if not X.loc[year == PRIMARY_YEAR, c].isna().all()]]
    if counts:
        X = pd.concat([X, pd.DataFrame(count_cells(X), index=X.index)], axis=1)
    country = df["Country"].to_numpy() if "Country" in df.columns else np.full(len(df), "")
    data = Dataset(X=X, y=y, year=year, country=country, asked=asked, train_idx=train_idx, test_idx=test_idx,
                   years_median=years_median, questions=questions, min_positives=min_positives, files=files,
                   csv_sha256=hashes, asked_any=np.ones(len(X), dtype=bool),
                   role=df["role"].to_numpy() if "role" in df.columns else None)
    return add_2026(data, csv_2026, log) if csv_2026 else data


def add_2026(data, path, log=lambda *a, **k: None):
    """data with the 2026 survey's usable rows appended: 80% train, 20% a third test set (see load_dataset)."""
    frame, asked = load_survey(path, YEAR_2026, wants=any(c.split("_")[0] in WANT_COLS for c in data.X.columns))
    X26 = mask_unasked_sections(build_all_questions_matrix(frame, {YEAR_2026: asked}, columns=list(data.X.columns),
                                                           years_median=data.years_median), frame)
    y26 = frame["family"].to_numpy()
    asked_any = frame[[ASKED_PREFIX + q for q in YEAR_SECTIONS[YEAR_2026]]].any(axis=1).to_numpy()
    train, test = train_test_split(np.arange(len(y26)), test_size=0.2, stratify=y26, random_state=SEED)
    n0 = len(data.X)
    country = frame["Country"].to_numpy() if "Country" in frame.columns else np.full(len(frame), "")
    log(f"\n2026: {len(y26):,} usable rows, {len(train):,} train and {len(test):,} held out "
        f"({int(asked_any[test].sum()):,} of them asked at least one technology question)")
    return Dataset(X=pd.concat([data.X, X26[data.X.columns]], ignore_index=True), y=np.concatenate([data.y, y26]),
                   year=np.concatenate([data.year, np.full(len(y26), YEAR_2026)]),
                   country=np.concatenate([data.country, country]), asked={**data.asked, YEAR_2026: asked},
                   train_idx={YEAR_2026: n0 + np.sort(train), **data.train_idx},
                   test_idx={**data.test_idx, YEAR_2026: n0 + np.sort(test)},
                   years_median=data.years_median, questions=data.questions, min_positives=data.min_positives,
                   files={**data.files, YEAR_2026: path},
                   csv_sha256={**data.csv_sha256, os.path.basename(path): file_sha256(path)},
                   asked_any=np.concatenate([data.asked_any, asked_any]),
                   role=None if data.role is None else np.concatenate([data.role, frame["role"].to_numpy()]))


# --- scoring -------------------------------------------------------------------------------------------------------

def score(model, X, y, majority):
    """Headline metrics on one test set, with that set's own majority-class baseline. Returns (metrics, pred, proba)."""
    proba = model.predict_proba(X)
    pred = model.classes_[proba.argmax(axis=1)]
    metrics = {
        "n": int(len(y)),
        "accuracy": float(accuracy_score(y, pred)),
        "macro_f1": float(f1_score(y, pred, average="macro", zero_division=0)),
        "top3": float(top_k_accuracy_score(y, proba, k=3, labels=model.classes_)),
        "top5": float(top_k_accuracy_score(y, proba, k=5, labels=model.classes_)),
        "majority": str(majority),
        "baseline": float((y == majority).mean()),
    }
    return metrics, pred, proba


def report_test_set(year, model, X, y, country, majority):
    """Print and return everything we report for one test set."""
    m, pred, proba = score(model, X, y, majority)
    print(f"\n=== {year} test set: {m['n']:,} held-out rows ===")
    print(f"Majority baseline ({majority}): {m['baseline']:.3f}   Random guess: {1 / len(model.classes_):.3f}")
    print(f"HistGradientBoosting                   acc {m['accuracy']:.3f}  macroF1 {m['macro_f1']:.3f}  "
          f"top3 {m['top3']:.3f}  top5 {m['top5']:.3f}")

    print("\nPer-class report:")
    print(classification_report(y, pred, digits=3, zero_division=0))
    per_class = {k: {s: round(v, 4) for s, v in d.items()} for k, d in
                 classification_report(y, pred, output_dict=True, zero_division=0).items() if k in model.classes_}
    cm = pd.DataFrame(confusion_matrix(y, pred, labels=model.classes_), index=model.classes_, columns=model.classes_)
    print("Confusion matrix (rows = true, cols = predicted):")
    print(cm.to_string())

    # Accuracy by experience band, the key limitation for students. Each band has its own majority baseline.
    years = X[YEARS_COL].to_numpy()
    bands = []
    print("\nBy years coding:")
    for name, low, high in BANDS:
        in_band = (years > low) & (years <= high)
        if in_band.sum() == 0:
            continue
        row = {"band": name, "n": int(in_band.sum()),
               "accuracy": round(float(accuracy_score(y[in_band], pred[in_band])), 4),
               "top3": round(float(top_k_accuracy_score(y[in_band], proba[in_band], k=3, labels=model.classes_)), 4),
               "baseline": round(float((y[in_band] == majority).mean()), 4)}
        bands.append(row)
        print(f"  {name:>5} yrs  n={row['n']:>5}  acc {row['accuracy']:.3f}  top3 {row['top3']:.3f}  "
              f"baseline {row['baseline']:.3f}")

    # Kenya slice (evidence for the gap sentence). Small n: report with care.
    kenya = {}
    in_kenya = country == "Kenya"
    if in_kenya.sum() > 0:
        kenya = {"n": int(in_kenya.sum()),
                 "accuracy": round(float(accuracy_score(y[in_kenya], pred[in_kenya])), 4),
                 "top3": round(float(top_k_accuracy_score(y[in_kenya], proba[in_kenya], k=3, labels=model.classes_)), 4),
                 "baseline": round(float((y[in_kenya] == majority).mean()), 4)}
        print(f"\nKenya test respondents: {kenya}")
    return m, {"metrics": m, "per_class": per_class,
               "confusion_matrix": {"labels": [str(c) for c in model.classes_], "rows_true": cm.values.tolist()},
               "bands": bands, "kenya": kenya}


# --- command line --------------------------------------------------------------------------------------------------

def build_parser():
    ap = argparse.ArgumentParser(description="Train the PathFinder model (see the module docstring).")
    ap.add_argument("--csv", required=True, help="the 2025 survey, survey_results_public.csv")
    ap.add_argument("--extra-csv", nargs="*", default=[], help="earlier years, e.g. survey_2024.csv survey_2023.csv")
    ap.add_argument("--questions", choices=["all", "2025"], default="all",
                    help="all = every technology question any year asked (default); 2025 = only the options 2025 asked")
    ap.add_argument("--older-weight", type=float, default=1.0, help="sample weight for rows older than 2025 (default 1.0)")
    ap.add_argument("--version", required=True, help="model version recorded in the bundle, e.g. 2026-10-13-hgb-sqrt-2023-25-allq")
    ap.add_argument("--out", default=DEFAULT_OUT)
    ap.add_argument("--metrics", default="metrics.json", help="where to write the machine-readable results (gitignored)")
    ap.add_argument("--weights", choices=["sqrt", "none"], default="sqrt",
                    help="class weights: sqrt (default, the shipped model) or none")
    ap.add_argument("--hgb", help='HistGradientBoosting settings as JSON, e.g. {"learning_rate": 0.05, "max_iter": 1000}; '
                                  "early stopping then uses an inner split of each fit's own rows")
    ap.add_argument("--skip-wants", type=float, default=0.0,
                    help="share of thinned copies whose wants are set to missing (a skipped Interests step)")
    ap.add_argument("--target", choices=["family", "role"], default="family",
                    help="role = train on the 15 roles and sum their probabilities into families")
    ap.add_argument("--thin-copies", type=int, default=0,
                    help="add N thinned copies of every training row (short profiles; augment.py)")
    ap.add_argument("--counts", action="store_true", help="add ticks per question and in all (n_ columns)")
    ap.add_argument("--wants", action="store_true", help="add the 'want to work with' questions")
    ap.add_argument("--csv-2026", help="also train on the 2026 survey, holding out 20%% of its usable rows as a third "
                                       "test set (candidates only)")
    ap.add_argument("--adjust-prior", action="store_true",
                    help="with --weights none: choose tau on out-of-fold predictions and store it; skips the test sets")
    ap.add_argument("--compare", action="store_true",
                    help="also fit Logistic Regression, Random Forest and the HGB weightings on the same split and "
                         "print and record their scores on both test sets (several minutes)")
    return ap


def run(csv, extra_csv, questions, older_weight, version, out, metrics_path, min_positives=MIN_POSITIVES,
        compare=False, weights="sqrt", adjust_prior=False, csv_2026=None, counts=False, wants=False,
        thin_copies=0, target="family", hgb=None, skip_wants=0.0):
    if (hgb or skip_wants) and os.path.abspath(out) == os.path.abspath(DEFAULT_OUT):
        raise ValueError(f"{DEFAULT_OUT} is the shipped model; write a candidate under models/candidates/")
    if skip_wants and not (wants and thin_copies):
        raise ValueError("--skip-wants needs --wants and --thin-copies (it acts on the copies)")
    if target == "role" and compare:
        raise ValueError("--compare fits family models only")
    if target != "family" and os.path.abspath(out) == os.path.abspath(DEFAULT_OUT):
        raise ValueError(f"{DEFAULT_OUT} is the shipped model; write a candidate under models/candidates/")
    if adjust_prior and weights != "none":
        raise ValueError("--adjust-prior goes with --weights none (a weighted model is already adjusted)")
    if adjust_prior and compare:
        raise ValueError("--compare scores the test sets; a prior-adjusted candidate is scored at its gate instead")
    if weights != "sqrt" and os.path.abspath(out) == os.path.abspath(DEFAULT_OUT):
        raise ValueError(f"{DEFAULT_OUT} is the shipped model; write a candidate under models/candidates/")
    if csv_2026 and os.path.abspath(out) == os.path.abspath(DEFAULT_OUT):
        raise ValueError(f"{DEFAULT_OUT} is the shipped model and never trains on 2026; write under models/candidates/")
    if (counts or wants or thin_copies) and os.path.abspath(out) == os.path.abspath(DEFAULT_OUT):
        raise ValueError(f"{DEFAULT_OUT} is the shipped model; write a candidate under models/candidates/")
    data = load_dataset(csv, extra_csv, questions, min_positives, csv_2026=csv_2026, counts=counts, wants=wants)
    X, y = data.X, data.y
    train = data.train_rows
    print(f"\nFeatures: {X.shape[1]}   Train rows: {len(train):,}   "
          f"Test rows: {', '.join(f'{len(i):,} ({yr})' for yr, i in data.test_idx.items())}")

    prior_adjust = (choose_prior_adjustment(data, older_weight, thin_copies, target, hgb, skip_wants)
                    if adjust_prior else None)
    labels = data.role if target == "role" else y
    model = fit_model(model_input(X.iloc[train], questions), labels[train], data.year[train], older_weight, weights,
                      thin_copies, hgb, skip_wants)
    print(f"Trained HistGradientBoosting: {model.n_iter_} boosting rounds x {len(model.classes_)} classes")
    family_model = RoleSummed(model, ROLE_FAMILY) if target == "role" else model

    metrics, detail = {}, {}
    for year in data.test_idx:
        if adjust_prior:
            continue
        rows = data.test_idx[year]
        majority = pd.Series(y[data.train_idx[year]]).value_counts().idxmax()   # that year's own training rows
        metrics[year], detail[year] = report_test_set(year, family_model, model_input(X.iloc[rows], questions), y[rows],
                                                      data.country[rows], majority)

    comparison = None
    if compare:
        comparison, baselines = compare_models(data, older_weight, shipped=model)
        print_comparison(comparison, baselines, len(train), older_weight)

    share, lift = skill_share_and_lift(X.iloc[train][[c for c in X.columns if split_column(c)]], y[train])
    meta = {
        "model_version": version, "train_rows": int(len(train)), "rows": int(len(X)), "features": int(X.shape[1]),
        "seed": SEED, "questions": questions, "older_weight": older_weight, "weights": weights, "counts": counts, "wants": wants, "thin_copies": thin_copies, "target": target,
        "hgb": hgb, "skip_wants": skip_wants,
        "min_positives": min_positives,
        "data_files": {yr: os.path.basename(p) for yr, p in data.files.items()},
        "csv_sha256": data.csv_sha256,
        "rows_by_year": {yr: int((data.year == yr).sum()) for yr in data.files},
        "train_rows_by_year": {yr: int(len(i)) for yr, i in data.train_idx.items()},
        "test_rows_by_year": {yr: int(len(i)) for yr, i in data.test_idx.items()},
        "metrics": metrics,
    }
    bundle = {
        "model": model,
        "columns": list(X.columns),
        "classes": [str(c) for c in family_model.classes_],
        "years_median": data.years_median,
        "lift": lift,                  # family x option: share of the family minus everyone's share, over asked rows
        "family_share": share,         # family x option: share of the family that ticked it, over asked rows
        "asked": data.asked,           # {year: {question column: options that year asked}}
        "option_counts": count_options(X.iloc[train]),   # {question column: {option: ticks in the training rows}}
        "meta": meta,
    }
    if target == "role":
        bundle["role_family"] = {str(r): ROLE_FAMILY[str(r)] for r in model.classes_}   # model = the role model
    if prior_adjust:
        bundle["prior_adjust"] = prior_adjust   # apply with adjust.adjust(proba, log_prior, tau)
    os.makedirs(os.path.dirname(os.path.abspath(out)), exist_ok=True)
    joblib.dump(bundle, out)
    with open(metrics_path, "w") as f:
        json.dump({"meta": {k: v for k, v in meta.items() if k != "metrics"}, "test_sets": detail,
                   **({"model_comparison": comparison} if compare else {})}, f, indent=2)
    print(f"\nSaved {out} and {metrics_path}")
    return bundle


def main(argv=None):
    args = build_parser().parse_args(argv)
    run(args.csv, args.extra_csv, args.questions, args.older_weight, args.version, args.out, args.metrics,
        compare=args.compare, weights=args.weights, adjust_prior=args.adjust_prior,
        csv_2026=args.csv_2026, counts=args.counts, wants=args.wants,
        thin_copies=args.thin_copies, target=args.target, hgb=json.loads(args.hgb) if args.hgb else None,
        skip_wants=args.skip_wants)


if __name__ == "__main__":
    main()
