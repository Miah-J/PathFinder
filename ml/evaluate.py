"""One evaluation harness for every PathFinder model: the same rows, the same thinned profiles, the same slices.

Usage (from ml/):
    python evaluate.py --model models/pathfinder_model.joblib --recipe shipped --data-dir . --name shipped

--model    a saved bundle to score (joblib is pickle: only load a bundle your own team trained). Without it, --recipe is
           fitted once on all training rows and that model is scored.
--recipe   how to refit a model: needed for the early-career set, which is scored from 5-fold cross-fitting over the
           training rows (stratified on family, seed 42; test rows never included). "shipped" = train.fit_model with
           older years weighted 1.0. Without a recipe the early-career set is reported as "not run".
--data-dir the folder holding the survey CSVs (as in check_model.py).
--name     the report name: ml/experiments/reports/<name>.json.
--against  another saved bundle (normally the shipped model) to compare with on the same test rows: a paired bootstrap
           (2,000 resamples, seed 42) of this model minus that one, for accuracy, macro F1 and top-3, per test year.
A bundle that holds "prior_adjust" (train.py --adjust-prior) is scored through adjust.adjust with its stored tau and
training prior, and so are the cross-fit models of its early-career set.

What it scores (ALL_SETS):
  test          the held-out 2025 and 2024 rows, exactly train.py's split (train.load_dataset, train.split_by_year)
  2026          the 2026 survey (--csv-2026, checked against its SHA-256): the usable rows asked at least one
                technology question (headline) and all usable rows. Scored only; nothing is trained on 2026.
  thinned       both test years with each row cut to at most k = 3, 5, 8, 12 ticked skills, at random or keeping the
                respondent's most common skills ("popular"). Drawn once per run from default_rng(42) in a fixed order,
                so every model sees identical rows. Thinning only removes ticks and never touches a missing cell.
  early_career  training rows with at most 2 years of coding, from out-of-fold predictions
  slices        each education level, Kenya and Africa, on the test rows of each year and of both together. A slice
                with fewer than 30 rows reports its n only.
Metrics: accuracy, macro F1, top-3, top-5, log loss, top-label expected calibration error (15 equal-width bins),
per-class precision/recall/F1, and the majority baseline (the majority family of that year's training rows).
"""
import argparse
import datetime as dt
import json
import os
import sys

import numpy as np
import pandas as pd
from sklearn.metrics import accuracy_score, f1_score, log_loss, precision_recall_fscore_support, top_k_accuracy_score
from sklearn.model_selection import StratifiedKFold

from adjust import PriorAdjusted, Tempered
from check_model import bootstrap_intervals, macro_f1_from_codes
from features import (ASKED_PREFIX, EDU_COL, QUESTION_COLS, WANT_COLS, YEAR_COLUMN_RENAMES, YEAR_OPTION_RENAMES, YEAR_SECTIONS,
                      YEARS_COL, _option_key, _split_options, build_all_questions_matrix, load_survey,
                      mask_unasked_sections, role_mapper, with_counts)
from train import (BANDS, PRIMARY_YEAR, SEED, TEST_YEARS, YEAR_2026, RoleSummed, file_sha256, recipe, fit_model, load_dataset, model_input,
                   split_column)

HERE = os.path.dirname(os.path.abspath(__file__))
REPORT_DIR = os.path.join(HERE, "experiments", "reports")
ALL_SETS = ("test", "2026", "thinned", "early_career", "slices", "skills", "roles")
ROLE_GATE_MARGIN = 0.05   # a family shows roles only if its best role beats naming its most common role by this
THIN_KS = (3, 5, 8, 12)
THIN_MODES = ("random", "popular")
THIN_SEED = 42
ECE_BINS = 15
EARLY_CAREER_MAX_YEARS = 2
MIN_SLICE_ROWS = 30
BOOTSTRAP_RESAMPLES = 2000
FORWARD_YEAR = 2026   # scored only, never trained on this semester
SURVEY_2026_SHA256 = "ad520b4d5d71f240141e63f0d6f81a3b1898cbdc69efe9ea985496533b15fc2c"   # official archive file

# African countries as the 2023 to 2025 surveys spell them (checked against every Country answer, 10 Nov 2026), plus
# the rest of the continent in plain names so a later year's respondents are not missed. Côte d'Ivoire is matched by
# in_africa() even when the file's encoding mangles the ô.
AFRICA = frozenset({
    "Algeria", "Angola", "Benin", "Botswana", "Burkina Faso", "Burundi", "Cameroon", "Cape Verde", "Cabo Verde",
    "Central African Republic", "Chad", "Comoros", "Congo, Republic of the...", "Côte d'Ivoire",
    "Democratic Republic of the Congo", "Djibouti", "Egypt", "Equatorial Guinea", "Eritrea", "Eswatini", "Ethiopia",
    "Gabon", "Gambia", "Ghana", "Guinea", "Guinea-Bissau", "Kenya", "Lesotho", "Liberia", "Libya",
    "Libyan Arab Jamahiriya", "Madagascar", "Malawi", "Mali", "Mauritania", "Mauritius", "Morocco", "Mozambique",
    "Namibia", "Niger", "Nigeria", "Rwanda", "Sao Tome and Principe", "Senegal", "Seychelles", "Sierra Leone",
    "Somalia", "South Africa", "South Sudan", "Sudan", "Swaziland", "Togo", "Tunisia", "Uganda",
    "United Republic of Tanzania", "Tanzania", "Zambia", "Zimbabwe",
})


def in_africa(countries):
    """Boolean array: is each Country answer an African country?"""
    def one(name):
        if not isinstance(name, str):
            return False
        return name in AFRICA or (name.startswith("C") and name.endswith("te d'Ivoire") and len(name) <= 14)
    return np.array([one(c) for c in countries], dtype=bool)


# --- metrics ---------------------------------------------------------------------------------------------------------

def expected_calibration_error(confidence, right, bins=ECE_BINS):
    """Top-label ECE: rows binned by the top probability into equal-width bins on [0, 1] (1.0 goes in the last bin);
    the gap between accuracy and mean confidence in each bin, weighted by the bin's share of rows."""
    confidence, right = np.asarray(confidence, dtype=float), np.asarray(right, dtype=float)
    which = np.minimum((confidence * bins).astype(int), bins - 1)
    n = np.bincount(which, minlength=bins)
    gap = np.abs(np.bincount(which, right, minlength=bins) - np.bincount(which, confidence, minlength=bins))
    return float(gap.sum() / len(confidence))


def metrics(y, proba, classes, majority):
    """Every number we report for one set of rows. proba columns are in the order of classes."""
    y, proba, classes = np.asarray(y), np.asarray(proba, dtype=float), np.asarray(classes)
    pred = classes[proba.argmax(axis=1)]
    k = len(classes)
    precision, recall, f1, support = precision_recall_fscore_support(y, pred, labels=classes, zero_division=0)
    return {
        "n": int(len(y)),
        "accuracy": float(accuracy_score(y, pred)),
        "macro_f1": float(f1_score(y, pred, labels=classes, average="macro", zero_division=0)),
        "top3": float(top_k_accuracy_score(y, proba, k=3, labels=classes)) if k > 3 else 1.0,
        "top5": float(top_k_accuracy_score(y, proba, k=5, labels=classes)) if k > 5 else 1.0,
        "log_loss": float(log_loss(y, proba, labels=classes)),
        "ece": expected_calibration_error(proba.max(axis=1), pred == y),
        "per_class": {str(c): {"precision": float(p), "recall": float(r), "f1": float(f), "support": int(s)}
                      for c, p, r, f, s in zip(classes, precision, recall, f1, support)},
        "majority": str(majority),
        "baseline": float((y == majority).mean()),
    }


def slice_metrics(y, proba, classes, majority):
    """metrics() for a slice, or only its n when it has fewer than MIN_SLICE_ROWS rows."""
    if len(y) < MIN_SLICE_ROWS:
        return {"n": int(len(y))}
    m = metrics(y, proba, classes, majority)
    m.pop("per_class")
    return m


def paired_bootstrap(y, proba_a, proba_b, classes, resamples=BOOTSTRAP_RESAMPLES, seed=SEED):
    """Is model b better than model a on the same rows? Both are scored on the same resamples; returns the point
    difference b - a and its 95% interval for accuracy, macro F1 and top-3."""
    classes = np.asarray(classes)
    code = {c: i for i, c in enumerate(classes)}
    true = np.array([code[v] for v in np.asarray(y)])
    k = len(classes)

    def per_row(proba):
        proba = np.asarray(proba, dtype=float)
        pred = proba.argmax(axis=1)
        hit3 = (np.argsort(-proba, axis=1, kind="stable")[:, :3] == true[:, None]).any(axis=1)
        return pred, pred == true, hit3

    pred_a, hit_a, top_a = per_row(proba_a)
    pred_b, hit_b, top_b = per_row(proba_b)

    def diffs(i):
        return {"accuracy": hit_b[i].mean() - hit_a[i].mean(),
                "macro_f1": macro_f1_from_codes(true[i], pred_b[i], k) - macro_f1_from_codes(true[i], pred_a[i], k),
                "top3": top_b[i].mean() - top_a[i].mean()}

    point = diffs(np.arange(len(true)))
    rng = np.random.default_rng(seed)
    draws = {name: np.empty(resamples) for name in point}
    for r in range(resamples):
        d = diffs(rng.integers(0, len(true), len(true)))
        for name in point:
            draws[name][r] = d[name]
    result = {}
    for name in point:
        low, high = np.percentile(draws[name], [2.5, 97.5])
        result[name] = {"diff": float(point[name]), "low": float(low), "high": float(high)}
    result["resamples"] = resamples
    return result


# --- short profiles ------------------------------------------------------------------------------------------------

def thin(X, k, mode, rng, skill_columns, popularity):
    """A copy of X in which every row keeps at most k of its ticked skills.

    mode "random" keeps k ticks at random; "popular" keeps the row's k most common skills (popularity, one number per
    skill column, e.g. tick counts on the training rows; ties broken at random). Only ticks (1) are turned to 0: a 0
    stays 0, a missing cell (NaN, the question was not asked that year) stays missing, other columns are untouched.
    """
    if mode not in THIN_MODES:
        raise ValueError(f"mode must be one of {THIN_MODES}, not {mode!r}")
    out = X.copy()
    skills = out[list(skill_columns)].to_numpy(dtype=float, copy=True)
    ticked = skills == 1
    noise = rng.random(skills.shape)
    score = noise if mode == "random" else np.asarray(popularity, dtype=float)[None, :] + noise
    score = np.where(ticked, score, -np.inf)
    rank = np.argsort(np.argsort(-score, axis=1, kind="stable"), axis=1, kind="stable")
    skills[ticked & (rank >= k)] = 0.0
    out[list(skill_columns)] = skills
    return with_counts(out)   # a model with count columns sees the thinned profile's own counts


def thinned_sets(X, test_rows, skill_columns, popularity, ks=THIN_KS, modes=THIN_MODES, seed=THIN_SEED,
                 want_columns=()):
    """{(k, mode, year): thinned copy of that year's test rows}, drawn from one generator in a fixed order.

    want_columns: also keep at most the same k of each row's want answers, at random, from a second generator with
    the same seed in the same order, so the thinned skills are exactly those of a model without wants.
    """
    rng = np.random.default_rng(seed)
    rng_want = np.random.default_rng(seed)
    out = {}
    for k in ks:
        for mode in modes:
            for year in test_rows:
                X_thin = thin(X.iloc[test_rows[year]], k, mode, rng, skill_columns, popularity)
                if len(want_columns):
                    X_thin = thin(X_thin, k, "random", rng_want, want_columns, None)
                out[(k, mode, year)] = X_thin
    return out


SKILL_BUCKETS = (("0-2", 0, 2), ("3", 3, 3), ("4-5", 4, 5), ("6-8", 6, 8), ("9-12", 9, 12), ("13+", 13, 10 ** 6))


def short_profile_table(y, proba, n_skills, classes, majority):
    """Accuracy and top-3 by how many of the model's have-skills a row actually ticked. The app needs at least 3, so
    "0-2" is shown apart. Each bucket's baseline is the share of the majority family in it."""
    y, proba, n_skills = np.asarray(y), np.asarray(proba), np.asarray(n_skills)
    out = {}
    for name, low, high in SKILL_BUCKETS:
        inside = (n_skills >= low) & (n_skills <= high)
        m = slice_metrics(y[inside], proba[inside], classes, majority)
        out[name] = {key: m[key] for key in ("n", "accuracy", "top3", "macro_f1", "baseline") if key in m}
    return out


# --- cross-fitting -------------------------------------------------------------------------------------------------

def cross_fit(make_model, data, folds=5, seed=SEED):
    """Out-of-fold class probabilities for every training row (in data.train_rows order).

    The training rows are cut into stratified folds on family; each fold is predicted by make_model(X, y, years)
    fitted on the other folds. Test rows are never part of a fit. Columns follow the sorted family labels.
    """
    train = np.asarray(data.train_rows)
    classes = np.unique(data.y[train])
    proba = np.zeros((len(train), len(classes)))
    splitter = StratifiedKFold(folds, shuffle=True, random_state=seed)
    labels = data.role if getattr(make_model, "target", "family") == "role" else data.y
    for f, (fit_part, held) in enumerate(splitter.split(train, data.y[train])):
        rows = train[fit_part]
        model = make_model(model_input(data.X.iloc[rows], data.questions), labels[rows], data.year[rows])
        p = model.predict_proba(model_input(data.X.iloc[train[held]], data.questions))
        order = np.searchsorted(classes, np.asarray(getattr(model, "classes_", classes)))
        proba[np.ix_(held, order)] = p
        print(f"   cross-fit fold {f + 1}/{folds} done", file=sys.stderr, flush=True)
    return proba


# --- evaluate ------------------------------------------------------------------------------------------------------

def role_scores(true_family, true_role, role_keys, role_p, role_family, common_role):
    """Per family, on its own rows: how often the most likely role inside that family is the true role, against always
    naming the family's most common training role. A family with one role has nothing to choose."""
    role_keys = np.asarray(role_keys)
    out = {}
    for family in sorted(set(role_family.values())):
        inside = np.asarray(true_family) == family
        own = [j for j, r in enumerate(role_keys) if role_family[str(r)] == family]
        if len(own) < 2:
            out[family] = {"n": int(inside.sum()), "single_role": True}
            continue
        pick = role_keys[own][np.asarray(role_p)[inside][:, own].argmax(axis=1)]
        truth = np.asarray(true_role)[inside]
        accuracy, baseline = float((pick == truth).mean()), float((truth == common_role[family]).mean())
        out[family] = {"n": int(inside.sum()), "accuracy": accuracy, "baseline": baseline,
                       "baseline_role": common_role[family], "gain": accuracy - baseline}
    return out


def role_report(data, sets_rows, role_proba):
    """Role-level scores of a role model and the per-family gate for showing roles in the app."""
    from features import ROLE_FAMILY
    train = np.asarray(data.train_rows)
    common = {f: pd.Series(data.role[train][data.y[train] == f]).value_counts().idxmax()
              for f in set(ROLE_FAMILY.values())}
    out = {"margin": ROLE_GATE_MARGIN, "sets": {}}
    print("\nRoles: per family, best role inside the true family vs always naming its most common role")
    for key in [k for k in ("2025", "2024", "2026", "2026_asked") if k in sets_rows]:
        rows, _ = sets_rows[key]
        keys, p = role_proba(model_input(data.X.iloc[rows], data.questions))
        keys = np.asarray(keys)
        truth = data.role[rows]
        order = np.argsort(-np.asarray(p), axis=1, kind="stable")
        top1 = float((keys[order[:, 0]] == truth).mean())
        top3 = float((keys[order[:, :3]] == truth[:, None]).any(axis=1).mean())
        fams = role_scores(data.y[rows], truth, keys, p, ROLE_FAMILY, common)
        out["sets"][key] = {"n": int(len(rows)), "role_top1": top1, "role_top3": top3,
                            "role_majority": float(pd.Series(truth).value_counts(normalize=True).iloc[0]),
                            "families": fams}
        print(f"  {key:<10} role top-1 {top1:.4f}  top-3 {top3:.4f}  majority {out['sets'][key]['role_majority']:.4f}")
        for f, m in fams.items():
            print(f"    {f:<18} " + ("one role" if m.get("single_role") else
                                     f"n {m['n']:>5}  best role {m['accuracy']:.4f}  vs {m['baseline_role']} "
                                     f"{m['baseline']:.4f}  gain {m['gain']:+.4f}"))
    gate = {}
    for f in sorted(set(ROLE_FAMILY.values())):
        by = [out["sets"][k]["families"][f] for k in ("2025", "2024") if k in out["sets"]]
        if any(m.get("single_role") for m in by):
            gate[f] = "single role: keep the static role list"
        else:
            gate[f] = "show roles" if all(m["gain"] >= ROLE_GATE_MARGIN for m in by) else "keep the static role list"
    out["gate"] = gate
    print("  Gate (gain at least 5 points on 2025 and 2024): " + "; ".join(f"{f}: {v}" for f, v in gate.items()))
    return out


def scored_sets(data):
    """{name: (row positions, year whose training majority is the baseline)}: the 2025 and 2024 test rows and, when
    2026 trains the model, its held-out rows ("2026") and those of them asked at least one question ("2026_asked")."""
    out = {str(yr): (data.test_idx[yr], yr) for yr in TEST_YEARS if yr in data.test_idx}
    if YEAR_2026 in data.test_idx:
        rows = data.test_idx[YEAR_2026]
        out[str(YEAR_2026)] = (rows, YEAR_2026)
        out[f"{YEAR_2026}_asked"] = (rows[np.asarray(data.asked_any)[rows]], YEAR_2026)
    return out


def _majority(data, year=None):
    rows = data.train_idx[year] if year is not None else data.train_rows
    return pd.Series(data.y[rows]).value_counts().idxmax()


def _skill_columns(X):
    return [c for c in X.columns if split_column(c)]


def with_interval(m, y, proba, classes):
    """m plus a 95% bootstrap interval (2,000 resamples, seed 42) for accuracy, macro F1 and top-3, when m was scored."""
    if "accuracy" not in m:
        return m
    code = {c: i for i, c in enumerate(classes)}
    low_high = bootstrap_intervals(np.array([code[v] for v in y]), np.asarray(proba), np.random.default_rng(SEED),
                                   resamples=BOOTSTRAP_RESAMPLES)
    return {**m, "interval95": {key: [float(a), float(b)] for key, (a, b) in low_high.items()}}


def print_interval(m, indent=6):
    for key in ("accuracy", "macro_f1", "top3"):
        if "interval95" in m:
            print(f"{' ' * indent}{key:<9} 95% interval {m['interval95'][key][0]:.4f} to {m['interval95'][key][1]:.4f}")


def _fmt(m):
    if "accuracy" not in m:
        return f"n={m['n']:>6,}  (too few rows to score)"
    return (f"n={m['n']:>6,}  acc {m['accuracy']:.4f}  macroF1 {m['macro_f1']:.4f}  top3 {m['top3']:.4f}  "
            f"ece {m['ece']:.4f}  baseline {m['baseline']:.4f}")


def load_2026(path, data):
    """The 2026 survey's usable rows, encoded with the model's columns.

    Same code path as the other years (features.load_survey and build_all_questions_matrix), plus the 2026 rule that a
    technology question a respondent was not asked is missing for them (features.mask_unasked_sections). A blank
    YearsCode takes the training rows' median, as at serve time. Returns (X, frame, asked_any, unused_roles).
    """
    frame, asked = load_survey(path, FORWARD_YEAR)
    X = mask_unasked_sections(
        build_all_questions_matrix(frame, {FORWARD_YEAR: asked}, columns=list(data.X.columns),
                                   years_median=data.years_median), frame)
    four = [ASKED_PREFIX + q for q in YEAR_SECTIONS[FORWARD_YEAR]]
    asked_any = frame[four].any(axis=1).to_numpy()
    roles = pd.read_csv(path, usecols=["Role"], low_memory=False)["Role"]
    unused = roles[roles.map(role_mapper(FORWARD_YEAR)).isna()].fillna("<blank>").value_counts()
    return X, frame, asked_any, unused


def score_2026(path, prob, data, classes):
    """Score a model on the 2026 rows: the headline set (asked at least one technology question) and all usable rows."""
    digest = file_sha256(path)
    if digest != SURVEY_2026_SHA256:
        sys.exit(f"{path} is not the 2026 file this harness was checked against (sha256 {digest}).")
    X, frame, asked_any, unused = load_2026(path, data)
    y = frame["family"].to_numpy()
    country = frame["Country"].to_numpy() if "Country" in frame.columns else np.full(len(frame), "")
    proba = prob(X)
    print(f"\n2026 rows ({os.path.basename(path)}, sha256 {digest[:12]}...): {len(frame):,} usable, "
          f"{int(asked_any.sum()):,} asked at least one technology question")
    print("  Role answers not used (review this list):")
    print("    " + unused.to_string().replace("\n", "\n    "))
    out = {"file": os.path.basename(path), "sha256": digest, "unused_roles": {str(k): int(v) for k, v in unused.items()},
           "note": "2026 respondents chose which technology sections to answer; a section they skipped is missing, "
                   "not 'none'. 2026 has no library question and no game engines, so those columns are missing for "
                   "every 2026 row. Majority baseline = the most common family in the set itself."}
    for set_name, inside in (("asked", asked_any), ("all_usable", np.ones(len(frame), dtype=bool))):
        y_set, p_set = y[inside], proba[inside]
        majority = pd.Series(y_set).value_counts().idxmax()
        m = with_interval(metrics(y_set, p_set, classes, majority), y_set, p_set, classes)
        years = X.loc[inside, YEARS_COL].to_numpy()
        m["bands"] = {}
        for band, low, high in BANDS:
            in_band = (years > low) & (years <= high)
            m["bands"][band] = slice_metrics(y_set[in_band], p_set[in_band], classes, majority)
        # 2026 rows are unseen, so the early-career rows are scored directly (no cross-fitting needed)
        early = years <= EARLY_CAREER_MAX_YEARS
        m["early_career"] = with_interval(slice_metrics(y_set[early], p_set[early], classes, majority),
                                          y_set[early], p_set[early], classes)
        kenya = country[inside] == "Kenya"
        m["kenya"] = slice_metrics(y_set[kenya], p_set[kenya], classes, majority)
        m["family_counts"] = {str(k): int(v) for k, v in pd.Series(y_set).value_counts().items()}
        out[set_name] = m
        label = "asked at least one technology question (headline)" if set_name == "asked" else "all usable rows"
        print(f"  {label}")
        print(f"    {_fmt(m)}")
        print_interval(m)
        for band, bm in m["bands"].items():
            print(f"      {band:>5} yrs  {_fmt(bm)}")
        print(f"      early career (0-2 yrs)  {_fmt(m['early_career'])}")
        print_interval(m["early_career"], indent=10)
        print(f"      Kenya     {_fmt(m['kenya'])}")
    out["options"] = option_fates(path, list(data.X.columns))
    print("  Options per question (model options; offered by 2026; missing for every 2026 row):")
    for question, q in out["options"]["by_question"].items():
        print(f"    {question:<24} {q['model_options']:>3}  {q['offered']:>3}  {q['missing']:>3}")
    print(f"  2026 option names: {len(out['options']['fates'])} ({sum(f['fate'] != 'unmapped' for f in out['options']['fates'])} "
          f"mapped to a model column); the full list is in the report")
    return out


def option_fates(path, columns, year=FORWARD_YEAR):
    """What happened to every option name the year's respondents ticked, and how many model options it offered.

    fates: one row per option name as the survey spells it, with its tick count over all respondents, and the model
    column it lands in or "unmapped". by_question: per model question, the model's option count, how many of them the
    year offered, and how many are therefore missing for every row of that year.
    """
    renames = YEAR_COLUMN_RENAMES.get(year, {})
    option_renames = YEAR_OPTION_RENAMES.get(year, {})
    raw_names = {model: raw for raw, model in renames.items() if model in QUESTION_COLS}
    raw = pd.read_csv(path, usecols=lambda c: c in raw_names.values(), low_memory=False)
    fates, by_question = [], {}
    for question in QUESTION_COLS:
        model_cols = {_option_key(c[len(question) + 1:]): c for c in columns if c.startswith(question + "_")}
        offered = set()
        if raw_names.get(question) in raw.columns:
            ticks = pd.Series([o for a in raw[raw_names[question]] for o in _split_options(a)]).value_counts()
            for name, count in ticks.items():
                column = model_cols.get(_option_key(option_renames.get(name, name)))
                if column:
                    offered.add(column)
                fates.append({"question": raw_names[question], "option": str(name), "ticks": int(count),
                              "fate": column or "unmapped"})
        by_question[question] = {"model_options": len(model_cols), "offered": len(offered),
                                 "missing": len(model_cols) - len(offered)}
    return {"fates": fates, "by_question": by_question}


def evaluate(name, predict_proba, data, sets=ALL_SETS, make_model=None, data_dir=None, extra=None, csv_2026=None,
             against=None, role_proba=None, save_oof=None):
    """Score one model on every set, print a table and write ml/experiments/reports/<name>.json.

    predict_proba: takes a model-input frame and returns probabilities with columns in sorted family order (a fitted
    scikit-learn model's predict_proba). make_model(X, y, years): a recipe that returns a fitted model, used for the
    early-career set; without it that set is "not run". against: (name, predict_proba[, its data[, its make_model]]) of
    a model to compare with on the same rows (paired bootstrap of this model minus that one). Its data, when given, is
    the same rows encoded with that model's own columns; its make_model adds a paired early-career comparison.
    When 2026 trains the model, its held-out rows are the test sets "2026" and "2026_asked" (asked at least one
    technology question).
    """
    classes = np.unique(data.y)
    years = [yr for yr in TEST_YEARS if yr in data.test_idx]   # thinned profiles and slices: 2025 and 2024 only
    test_rows = {yr: data.test_idx[yr] for yr in years}
    sets_rows = scored_sets(data)
    prob = lambda X: np.asarray(predict_proba(model_input(X, data.questions)))
    report = {"name": name, "date": dt.date.today().isoformat(), "classes": [str(c) for c in classes], "sets": {}}
    report.update(extra or {})
    print(f"\n=== {name} ===")

    set_proba = {key: prob(data.X.iloc[rows]) for key, (rows, _) in sets_rows.items()}
    full_proba = {yr: set_proba[str(yr)] for yr in years}
    if "test" in sets:
        print("\nFull profiles (held-out test rows)")
        out = {}
        for key, (rows, majority_year) in sets_rows.items():
            out[key] = metrics(data.y[rows], set_proba[key], classes, _majority(data, majority_year))
            if key not in {str(yr) for yr in TEST_YEARS}:
                out[key] = with_interval(out[key], data.y[rows], set_proba[key], classes)
            print(f"  {key:<10}  {_fmt(out[key])}")
        report["sets"]["test"] = out

    against_name, against_proba, against_data, against_make = (tuple(against or ()) + (None,) * 4)[:4]
    if against is not None:
        against_data = against_data if against_data is not None else data
        print(f"\nPaired against {against_name} on the same test rows (this model minus that one, 95% interval)")
        out = {"against": against_name}
        for key, (rows, _) in sets_rows.items():
            other = np.asarray(against_proba(model_input(against_data.X.iloc[rows], against_data.questions)))
            out[key] = paired_bootstrap(data.y[rows], other, set_proba[key], classes)
            print(f"  {key:<10}  " + "   ".join(f"{m} {out[key][m]['diff']:+.4f} ({out[key][m]['low']:+.4f} to "
                                              f"{out[key][m]['high']:+.4f})" for m in ("accuracy", "macro_f1", "top3")))
        report["sets"]["paired"] = out

    if "2026" in sets and YEAR_2026 in data.train_idx:
        report["sets"]["2026"] = {"status": "not run",
                                  "reason": "2026 trains this model; its held-out rows are scored as test sets"}
        print("\n2026 forward set: not run (2026 trains this model; its held-out rows are scored as test sets)")
    elif "2026" in sets:
        path = csv_2026 or os.path.join(data_dir or ".", "survey_2026.csv")
        if os.path.exists(path):
            report["sets"]["2026"] = score_2026(path, prob, data, classes)
        else:
            report["sets"]["2026"] = {"status": "not run", "reason": "no 2026 survey file (pass --csv-2026)"}
            print("\n2026 rows: not run (no 2026 survey file; pass --csv-2026)")

    if "thinned" in sets:
        skills = _skill_columns(data.X)
        popularity = np.nan_to_num(data.X.iloc[data.train_rows][skills].to_numpy(dtype=float)).sum(axis=0)
        print("\nShort profiles (test rows cut to at most k ticked skills; acc / macro F1 / top-3)")
        print(f"  {'k':>3} {'mode':<8} " + "".join(f"{yr:>26}" for yr in years))
        out = {}
        wants = [c for c in data.X.columns if c.split("_")[0] in WANT_COLS]
        if wants:
            print("  (want answers thinned too, at random to the same k, from their own generator)")
        for (k, mode, yr), X_thin in thinned_sets(data.X, test_rows, skills, popularity, want_columns=wants).items():
            m = metrics(data.y[test_rows[yr]], prob(X_thin), classes, _majority(data, yr))
            m.pop("per_class")
            out.setdefault(f"{k}_{mode}", {})[str(yr)] = m
        for key, by_year in out.items():
            k, mode = key.split("_")
            cells = "".join(f"{by_year[str(yr)]['accuracy']:>10.4f} {by_year[str(yr)]['macro_f1']:.4f} "
                            f"{by_year[str(yr)]['top3']:.4f}" for yr in years)
            print(f"  {k:>3} {mode:<8} {cells}")
        if "test" in report["sets"]:
            cells = "".join(f"{report['sets']['test'][str(yr)]['accuracy']:>10.4f} "
                            f"{report['sets']['test'][str(yr)]['macro_f1']:.4f} "
                            f"{report['sets']['test'][str(yr)]['top3']:.4f}" for yr in years)
            print(f"  {'all':>3} {'full':<8} {cells}")
        report["sets"]["thinned"] = {"ks": list(THIN_KS), "modes": list(THIN_MODES), "seed": THIN_SEED, "by": out}

    if "early_career" in sets:
        if make_model is None:
            report["sets"]["early_career"] = {"status": "not run", "reason": "no recipe (make_model) was given"}
            print("\nEarly career: not run (no recipe was given; pass --recipe)")
        else:
            print("\nEarly career (training rows with at most 2 years of coding, 5-fold out-of-fold predictions)")
            train = np.asarray(data.train_rows)
            oof = cross_fit(make_model, data)
            if save_oof:
                os.makedirs(save_oof, exist_ok=True)
                np.savez_compressed(os.path.join(save_oof, f"{name}.npz"), rows=train, oof=oof,
                                    classes=np.unique(data.y).astype(str))
            early = data.X.iloc[train][YEARS_COL].to_numpy() <= EARLY_CAREER_MAX_YEARS
            y_early, p_early, year_early = data.y[train][early], oof[early], data.year[train][early]
            # Lead with each survey year, newest first: the years' early-career rows differ (2023 has the most rows and
            # the best scores), so the pooled figure is shown after them, labelled, and never quoted alone.
            by_year = {str(yr): with_interval(slice_metrics(y_early[year_early == yr], p_early[year_early == yr],
                                                            classes, _majority(data, yr)),
                                              y_early[year_early == yr], p_early[year_early == yr], classes)
                       for yr in sorted(data.train_idx, reverse=True)}
            pooled = metrics(y_early, p_early, classes, _majority(data))
            pooled.pop("per_class")
            pooled = with_interval(pooled, y_early, p_early, classes)
            largest = max(by_year, key=lambda yr: by_year[yr]["n"])
            pooled["label"] = (f"all years pooled; {by_year[largest]['n'] / max(pooled['n'], 1):.0%} of its rows are "
                               f"{largest} rows")
            oof_all = metrics(data.y[train], oof, classes, _majority(data))
            oof_all.pop("per_class")
            report["sets"]["early_career"] = {"by_year": by_year, "pooled": pooled}
            report["sets"]["out_of_fold_all"] = oof_all
            for yr, m in by_year.items():
                print(f"  {yr}    {_fmt(m)}")
                print_interval(m, indent=10)
            print(f"  pooled  {_fmt(pooled)}   ({pooled['label']})")
            print_interval(pooled, indent=10)
            print(f"  all training rows (out of fold)  {_fmt(oof_all)}")
            if against_make is not None:
                # The other model cross-fitted on the same rows and folds: a paired comparison of early-career rows.
                other_all = cross_fit(against_make, against_data)
                if save_oof:
                    np.savez_compressed(os.path.join(save_oof, f"{name}.against.npz"), rows=train, oof=other_all,
                                        classes=np.unique(data.y).astype(str))
                other = other_all[early]
                other_oof = metrics(data.y[train], other_all, classes, _majority(data))
                other_oof.pop("per_class")
                report["sets"]["out_of_fold_all_against"] = other_oof
                print(f"  {against_name}, all training rows (out of fold)  {_fmt(other_oof)}   "
                      f"log loss {other_oof['log_loss']:.4f} against this model's {oof_all['log_loss']:.4f}")
                paired = {"against": against_name,
                          "pooled": paired_bootstrap(y_early, other, p_early, classes),
                          "pooled_accuracy": {"this": float((classes[p_early.argmax(1)] == y_early).mean()),
                                              "against": float((classes[other.argmax(1)] == y_early).mean())}}
                for yr in by_year:
                    inside = year_early == int(yr)
                    if inside.sum() >= MIN_SLICE_ROWS:
                        paired[yr] = paired_bootstrap(y_early[inside], other[inside], p_early[inside], classes)
                report["sets"]["early_career"]["paired"] = paired
                print(f"  paired against {against_name} (this minus that, 95% interval)")
                for key in [*by_year, "pooled"]:
                    if key in paired:
                        d = paired[key]
                        print(f"    {key:<7} " + "   ".join(f"{m} {d[m]['diff']:+.4f} ({d[m]['low']:+.4f} to "
                                                         f"{d[m]['high']:+.4f})" for m in ("accuracy", "macro_f1", "top3")))

    if "roles" in sets:
        if role_proba is None or getattr(data, "role", None) is None:
            report["sets"]["roles"] = {"status": "not run", "reason": "the model was not trained on roles"}
            print("\nRoles: not run (the model was not trained on roles)")
        else:
            report["sets"]["roles"] = role_report(data, sets_rows, role_proba)

    if "skills" in sets:
        skills = _skill_columns(data.X)
        print("\nBy number of skills ticked (held-out rows as they answered; n / acc / top-3 / baseline)")
        out = {}
        for key, (rows, majority_year) in sets_rows.items():
            n_skills = np.nansum(data.X.iloc[rows][skills].to_numpy(dtype=float), axis=1)
            out[key] = short_profile_table(data.y[rows], set_proba[key], n_skills, classes, _majority(data, majority_year))
            cells = "  ".join(f"{b} {m['n']}" + (f"/{m['accuracy']:.3f}/{m['top3']:.3f}/{m['baseline']:.3f}"
                                                 if "accuracy" in m else "") for b, m in out[key].items())
            print(f"  {key:<10}  {cells}")
        report["sets"]["skills"] = out

    if "slices" in sets:
        print(f"\nSlices of the test rows (fewer than {MIN_SLICE_ROWS} rows: n only)")
        groups = {**{yr: test_rows[yr] for yr in years}, "both": np.concatenate([test_rows[yr] for yr in years])}
        group_proba = {**full_proba, "both": np.vstack([full_proba[yr] for yr in years])}
        edu_cols = [c for c in data.X.columns if c.startswith(EDU_COL + "_")]
        masks = {c[len(EDU_COL) + 1:]: (lambda rows, c=c: data.X.iloc[rows][c].to_numpy() == 1) for c in edu_cols}
        masks["Kenya"] = lambda rows: np.asarray(data.country)[rows] == "Kenya"
        masks["Africa"] = lambda rows: in_africa(np.asarray(data.country)[rows])
        out = {}
        for slice_name, mask_of in masks.items():
            out[slice_name] = {}
            print(f"  {slice_name}")
            for group, rows in groups.items():
                inside = mask_of(rows)
                majority = _majority(data, group) if group != "both" else _majority(data)
                m = slice_metrics(data.y[rows][inside], group_proba[group][inside], classes, majority)
                out[slice_name][str(group)] = m
                print(f"    {str(group):>5}  {_fmt(m)}")
        report["sets"]["slices"] = out

    os.makedirs(REPORT_DIR, exist_ok=True)
    path = os.path.join(REPORT_DIR, f"{name}.json")
    with open(path, "w", encoding="utf-8") as f:
        json.dump(report, f, indent=1, ensure_ascii=False)
    print(f"\nReport written to {path}")
    return report


# --- command line --------------------------------------------------------------------------------------------------

RECIPES = {"shipped": lambda X, y, years: fit_model(X, y, years, 1.0),
           "plain": lambda X, y, years: fit_model(X, y, years, 1.0, "none")}


def scorer(bundle):
    """The bundle's model, passed through its stored prior adjustment when it has one, and through its temperature
    (calibrate.py) when it has a "calibration" entry."""
    pa, cal = bundle.get("prior_adjust"), bundle.get("calibration")
    model = RoleSummed(bundle["model"], bundle["role_family"]) if bundle.get("role_family") else bundle["model"]
    if pa is not None and pa["classes"] != [str(c) for c in model.classes_]:
        sys.exit("The stored prior is not in the model's class order.")
    if cal:
        if cal.get("kind") != "temperature" or bundle.get("role_family"):
            sys.exit("Only a temperature on a family model can be scored.")
        log_prior = pa["log_prior"] if pa else [0.0] * len(model.classes_)
        return Tempered(model, log_prior, pa["tau"] if pa else 0.0, cal["temperature"])
    if pa is None:
        return model
    return PriorAdjusted(model, pa["log_prior"], pa["tau"])
DATA_FILES = {2025: "survey_results_public.csv", 2024: "survey_2024.csv", 2023: "survey_2023.csv"}


def feature_options(meta):
    """The load_dataset options a bundle was trained with, beyond its survey files."""
    return {"counts": bool(meta.get("counts", False)), "wants": bool(meta.get("wants", False))}


def bundle_dataset(bundle, data_dir, csv_2026=None):
    """Rebuild the rows and columns a bundle was trained on, checked against its SHA-256 and column list."""
    meta = bundle["meta"]
    files = {int(yr): f for yr, f in meta["data_files"].items()}
    path_2026 = None
    if YEAR_2026 in files:
        if not csv_2026:
            sys.exit(f"{meta['model_version']} trains on 2026: pass --csv-2026 with the 2026 survey file.")
        path_2026 = csv_2026
    paths = {yr: os.path.join(data_dir, f) for yr, f in files.items() if yr != YEAR_2026}
    data = load_dataset(paths[PRIMARY_YEAR], [p for yr, p in paths.items() if yr != PRIMARY_YEAR], meta["questions"],
                        meta.get("min_positives", 50), verbose=False, csv_2026=path_2026, **feature_options(meta))
    if data.csv_sha256 != meta["csv_sha256"]:
        sys.exit(f"The survey files differ from the ones {meta['model_version']} was trained on:\n"
                 f"  saved {meta['csv_sha256']}\n  found {data.csv_sha256}")
    if list(data.X.columns) != bundle["columns"]:
        sys.exit(f"The rebuilt feature columns differ from {meta['model_version']}'s columns.")
    return data


def bundle_recipe(bundle):
    """make_model for cross-fitting a bundle's own recipe: its class weights and older-year weight, then its stored
    prior adjustment (the bundle's tau and prior, not chosen again per fold)."""
    meta, pa = bundle["meta"], bundle.get("prior_adjust")
    fit = recipe(meta["older_weight"], meta.get("weights", "sqrt"), meta.get("thin_copies", 0),
                 meta.get("target", "family"), meta.get("hgb"), meta.get("skip_wants", 0.0))
    if pa is None:
        return fit

    def make(X, y, years):
        return PriorAdjusted(fit(X, y, years), pa["log_prior"], pa["tau"])
    make.target = fit.target
    return make


def same_rows(a, b):
    """Do two datasets hold the same rows in the same order, split the same way?"""
    return (np.array_equal(a.y, b.y) and np.array_equal(a.year, b.year) and list(a.train_idx) == list(b.train_idx)
            and all(np.array_equal(a.train_idx[k], b.train_idx[k]) for k in a.train_idx)
            and list(a.test_idx) == list(b.test_idx)
            and all(np.array_equal(a.test_idx[k], b.test_idx[k]) for k in a.test_idx))


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    ap.add_argument("--model", help="a saved model bundle to score")
    ap.add_argument("--recipe", choices=sorted(RECIPES) + ["bundle"],
                    help="refit recipe for cross-fitting (early-career set); bundle = the --model bundle's own recipe "
                         "(its weights, thinned copies and stored prior adjustment)")
    ap.add_argument("--data-dir", default=".", help="folder holding the survey CSVs (default: current folder)")
    ap.add_argument("--name", help="report name (default: the model version or the recipe)")
    ap.add_argument("--csv-2026", help="the 2026 survey file (default: survey_2026.csv in --data-dir, if present); "
                                       "required to load a bundle that trains on 2026")
    ap.add_argument("--sets", nargs="+", choices=ALL_SETS, default=list(ALL_SETS))
    ap.add_argument("--save-oof", help="a folder to save the out-of-fold predictions of the early-career set in "
                                        "(<name>.npz, and <name>.against.npz for --against)")
    ap.add_argument("--against", help="a saved bundle to compare with on the same rows (paired bootstrap; with "
                                      "early_career and --recipe, its own recipe is cross-fitted on the same folds)")
    args = ap.parse_args(argv)
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8")   # education labels use a curly apostrophe
    if not args.model and not args.recipe:
        ap.error("give --model, --recipe or both")

    import joblib
    if args.recipe == "bundle" and not args.model:
        ap.error("--recipe bundle needs --model")
    make_model = RECIPES[args.recipe] if args.recipe in RECIPES else None
    extra = {"command": "python evaluate.py " + " ".join(argv if argv is not None else sys.argv[1:])}
    if args.model:
        bundle = joblib.load(args.model)   # a bundle this team trained
        meta = bundle["meta"]
        data = bundle_dataset(bundle, args.data_dir, args.csv_2026)
        model = scorer(bundle)
        pa = bundle.get("prior_adjust")
        if args.recipe == "bundle":
            make_model = bundle_recipe(bundle)
        elif pa is not None and make_model is not None:
            fit = make_model
            make_model = lambda X, y, years: PriorAdjusted(fit(X, y, years), pa["log_prior"], pa["tau"])
        extra.update(model_version=meta["model_version"], csv_sha256=data.csv_sha256,
                     **({"prior_adjust": {"tau": pa["tau"]}} if pa else {}))
        name = args.name or meta["model_version"]
    else:
        paths = {yr: os.path.join(args.data_dir, f) for yr, f in DATA_FILES.items()}
        data = load_dataset(paths[PRIMARY_YEAR], [p for yr, p in paths.items() if yr != PRIMARY_YEAR], verbose=False)
        train = data.train_rows
        model = make_model(model_input(data.X.iloc[train], data.questions), data.y[train], data.year[train])
        extra.update(model_version=f"recipe:{args.recipe}", csv_sha256=data.csv_sha256)
        name = args.name or f"recipe-{args.recipe}"
    if list(model.classes_) != list(np.unique(data.y)):
        sys.exit("The model's classes are not the sorted family labels.")
    against = None
    if args.against:
        other = joblib.load(args.against)   # a bundle this team trained
        # Same columns and options: the other model reads these very rows (it may have trained on fewer of them, for
        # example without 2026; its early-career recipe is then cross-fitted on this model's training rows).
        same_columns = (args.model and other["columns"] == bundle["columns"]
                        and other["meta"]["questions"] == bundle["meta"]["questions"]
                        and feature_options(other["meta"]) == feature_options(bundle["meta"]))
        other_data = data if same_columns else bundle_dataset(other, args.data_dir, args.csv_2026)
        if not same_rows(data, other_data):
            sys.exit("--against was trained on other rows or another split; the paired comparison needs the same rows.")
        other_make = bundle_recipe(other) if make_model is not None and "early_career" in args.sets else None
        against = (other["meta"]["model_version"], scorer(other).predict_proba, other_data, other_make)
        extra.update(against=other["meta"]["model_version"])
    extra.update(recipe=args.recipe, train_rows=int(len(data.train_rows)))
    role_proba = (RoleSummed(bundle["model"], bundle["role_family"]).role_proba
                  if args.model and bundle.get("role_family") else None)
    evaluate(name, model.predict_proba, data, sets=tuple(args.sets), make_model=make_model, data_dir=args.data_dir,
             extra=extra, csv_2026=args.csv_2026, against=against, role_proba=role_proba,
             save_oof=args.save_oof)


if __name__ == "__main__":
    main()
