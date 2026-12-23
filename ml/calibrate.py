"""Scores that mean what they say: one temperature, a check by shown score, and a 90% set of close families.

Everything is chosen on out-of-fold predictions of the training rows (evaluate.py --save-oof); the test sets are read
once, at the gate (`gate`), and nothing is chosen there.

Temperature. One scalar T per prior-adjusted bundle, fitted by minimising the out-of-fold log loss of the scores the
app shows. It divides the adjusted logits, z = (raw - tau * log_prior) / T, so every row keeps its order of families:
the top family, the top 3, and the accuracy and macro F1 the gates measured do not move; only how sure a score sounds
does. In PFM1's terms (export_model) that is temperature T and tau / T. For the record, `fit` also reports the other
placement, z = raw / T - tau * log_prior with T fitted the same way, which reorders close calls.

Check by shown score. The app shows the top family's score as a whole percent, rounded half up (Kotlin roundToInt).
The bands are check_model.SCORE_BANDS (0-40, 40-60, 60-80, 80-90, 90-100; a score belongs to min <= s < max, and 100
to the last band). Target: in every band with at least MIN_BAND_ROWS rows, the mean shown score is within
BAND_TOLERANCE (5 points) of the share of rows whose top family was right.

90% set. The app's close set (MatchEngine.closeSet) takes families in descending score until their scores sum to
set_threshold; the family that reaches it is included. So a row's set holds its true family exactly when the scores
of the families ranked above it sum to less than the threshold. Split conformal: that sum for every out-of-fold row,
and the threshold just above its ceil((n + 1) * 0.9)-th smallest value (half way to the next larger value, so float
rounding on the phone cannot flip a row). Checked at the gate: the set should hold the true family for 88% to 92% of
the rows of each test year and inside each years band.

Population. The app scores a profile with the wants model only when the student picked at least one "want to work
with" option, and with the no-wants model otherwise (a skip, or no pick). So the wants model is calibrated and checked
on rows that ticked at least one want answer (--population wants_answered), the no-wants model on every row.

Usage (from ml/), after evaluate.py --save-oof has written <dir>/<name>.npz for the bundle:
    python calibrate.py fit --model models/candidates/X.joblib --oof <dir>/X.npz --data-dir <surveys> \
        --csv-2026 <path>/survey_2026.csv --version <frozen version> --out models/candidates/<frozen version>.joblib
    python calibrate.py gate --model models/candidates/<frozen version>.joblib --oof <dir>/X.npz --data-dir <surveys> \
        --csv-2026 <path>/survey_2026.csv --name gate-m7-<model> --calibration-out <file>
`fit` writes a copy of the bundle with a "calibration" entry and the new version (touches no test row). `gate` scores
the test sets once, prints and saves the report, and writes calibration.json version 2 for the app.
joblib is pickle: only load a bundle your own team trained.
"""
import argparse
import datetime as dt
import json
import math
import os
import sys

import numpy as np
from scipy.optimize import minimize_scalar

from check_model import SCORE_BANDS

MIN_BAND_ROWS = 200
BAND_TOLERANCE = 0.05
SET_COVERAGE = 0.9
COVERAGE_CHECK = (0.88, 0.92)
EARLY_CAREER_MAX_YEARS = 2
SKILL_BUCKETS = (("3", 3, 3), ("4-5", 4, 5), ("6-8", 6, 8), ("9-12", 9, 12), ("13+", 13, None))   # the app needs 3
CALIBRATION_VERSION = 2
LOG_T_BOUNDS = (-3.0, 3.0)   # T between about 0.05 and 20


# --- temperature -------------------------------------------------------------------------------------------------

def _log(proba):
    return np.log(np.maximum(np.asarray(proba, dtype=np.float64), np.finfo(np.float64).tiny))


def softmax(z):
    z = np.asarray(z, dtype=np.float64)
    z = z - z.max(axis=1, keepdims=True)
    e = np.exp(z)
    return e / e.sum(axis=1, keepdims=True)


def tempered(proba, temperature):
    """Probabilities with their logits divided by temperature (the log of proba is a logit up to a per-row constant,
    which softmax ignores). Every row keeps its order."""
    return softmax(_log(proba) / float(temperature))


def mean_log_loss(proba, true_codes):
    p = np.asarray(proba, dtype=np.float64)[np.arange(len(true_codes)), np.asarray(true_codes)]
    return float(-np.mean(_log(p)))


def fit_temperature(proba, true_codes):
    """The T that minimises the mean log loss of tempered(proba, T), searched on log T (deterministic)."""
    logits = _log(proba)

    def loss(log_t):
        return mean_log_loss(softmax(logits / math.exp(log_t)), true_codes)

    best = minimize_scalar(loss, bounds=LOG_T_BOUNDS, method="bounded", options={"xatol": 1e-6})
    return float(math.exp(best.x))


def fit_temperature_before_prior(proba, true_codes, log_prior, tau):
    """For the record only: T in z = raw / T - tau * log_prior, fitted by the same loss. proba is already adjusted,
    so raw = log(proba) + tau * log_prior up to a per-row constant."""
    raw = _log(proba) + float(tau) * np.asarray(log_prior, dtype=np.float64)[None, :]

    def scores(t):
        return softmax(raw / t - float(tau) * np.asarray(log_prior, dtype=np.float64)[None, :])

    best = minimize_scalar(lambda log_t: mean_log_loss(scores(math.exp(log_t)), true_codes), bounds=LOG_T_BOUNDS,
                           method="bounded", options={"xatol": 1e-6})
    t = float(math.exp(best.x))
    return t, scores(t)


# --- shown score and bands -----------------------------------------------------------------------------------------

def shown_score(top_proba):
    """The whole percent the app shows: 100 p rounded half up, as Kotlin's roundToInt does."""
    return np.floor(np.asarray(top_proba, dtype=np.float64) * 100 + 0.5).astype(int)


def band_table(proba, true_codes, bands=SCORE_BANDS):
    """Per band of the shown top score: n, the mean shown score and the share right (both 0 to 1), their gap
    (right minus shown), whether the band is checked (at least MIN_BAND_ROWS rows) and whether it is within target."""
    proba = np.asarray(proba, dtype=np.float64)
    shown = shown_score(proba.max(axis=1))
    right = proba.argmax(axis=1) == np.asarray(true_codes)
    last_max = bands[-1][1]
    out = []
    for lo, hi in bands:
        inside = (shown >= lo) & ((shown < hi) | ((hi == last_max) & (shown <= last_max)))
        n = int(inside.sum())
        row = {"min": lo, "max": hi, "n": n}
        if n:
            mean_shown, share = float(shown[inside].mean() / 100), float(right[inside].mean())
            row.update(mean_shown=mean_shown, top1_correct=share, gap=share - mean_shown,
                       checked=n >= MIN_BAND_ROWS, within=abs(share - mean_shown) <= BAND_TOLERANCE + 1e-12)
        else:
            row.update(mean_shown=None, top1_correct=None, gap=None, checked=False, within=None)
        out.append(row)
    return out


def target_met(table):
    """True when every checked band is within BAND_TOLERANCE."""
    return all(b["within"] for b in table if b["checked"])


# --- the 90% set ---------------------------------------------------------------------------------------------------

def _order(proba):
    return np.argsort(-np.asarray(proba, dtype=np.float64), axis=1, kind="stable")


def mass_above_true(proba, true_codes):
    """For each row, the sum of the scores of the families ranked above its true family (ties: earlier class first,
    as a stable sort by descending score keeps them)."""
    proba = np.asarray(proba, dtype=np.float64)
    order = _order(proba)
    ranked = np.take_along_axis(proba, order, axis=1)
    before = np.cumsum(ranked, axis=1) - ranked            # mass strictly before each position
    position = np.argmax(order == np.asarray(true_codes)[:, None], axis=1)
    return before[np.arange(len(proba)), position]


def conformal_threshold(proba, true_codes, coverage=SET_COVERAGE):
    """set_threshold from out-of-fold rows (split conformal with the (n + 1) correction), a share in (0, 1]."""
    s = np.sort(mass_above_true(proba, true_codes))
    n = len(s)
    k = math.ceil((n + 1) * coverage)
    if k > n:
        return 1.0
    q = s[k - 1]
    larger = s[s > q]
    threshold = (q + larger[0]) / 2 if len(larger) else min(1.0, q + 1e-9)
    return float(min(max(threshold, np.nextafter(0.0, 1.0)), 1.0))


def close_sets(proba, threshold):
    """Boolean (rows x classes): the families MatchEngine.closeSet keeps, in the class order of proba."""
    proba = np.asarray(proba, dtype=np.float64)
    order = _order(proba)
    ranked = np.take_along_axis(proba, order, axis=1)
    before = np.cumsum(ranked, axis=1) - ranked
    keep_ranked = before < threshold
    keep_ranked[:, 0] = True
    keep = np.zeros_like(keep_ranked)
    np.put_along_axis(keep, order, keep_ranked, axis=1)
    return keep


def set_coverage(proba, true_codes, threshold):
    """(share of rows whose set holds the true family, mean set size, set sizes as {size: rows})."""
    keep = close_sets(proba, threshold)
    covered = keep[np.arange(len(keep)), np.asarray(true_codes)]
    sizes = keep.sum(axis=1)
    return float(covered.mean()), float(sizes.mean()), {int(k): int(v) for k, v in zip(*np.unique(sizes, return_counts=True))}


# --- tables for calibration.json -----------------------------------------------------------------------------------

def skills_table(proba, true_codes, n_skills):
    """Accuracy and top-3 by how many have-skills a row ticked (M4's method), for the app's 3 or more."""
    proba, true_codes, n_skills = np.asarray(proba), np.asarray(true_codes), np.asarray(n_skills)
    order = _order(proba)
    out = []
    for name, lo, hi in SKILL_BUCKETS:
        inside = (n_skills >= lo) & ((n_skills <= hi) if hi is not None else True)
        n = int(inside.sum())
        row = {"skills": name, "min": lo, "max": hi, "n": n}
        if n:
            row["top1_correct"] = float((order[inside, 0] == true_codes[inside]).mean())
            row["top3_correct"] = float((order[inside, :3] == true_codes[inside][:, None]).any(axis=1).mean())
        out.append(row)
    return out


def early_career(proba, true_codes, years_code, year, rng_seed=42, resamples=2000):
    """Out-of-fold accuracy and top-3 of rows with at most 2 years of coding, per survey year (newest first), with n
    and a 95% bootstrap interval for accuracy."""
    proba, true_codes = np.asarray(proba), np.asarray(true_codes)
    early = np.asarray(years_code) <= EARLY_CAREER_MAX_YEARS
    order = _order(proba)
    out = {}
    for yr in sorted(set(np.asarray(year)[early].tolist()), reverse=True):
        inside = early & (np.asarray(year) == yr)
        right = order[inside, 0] == true_codes[inside]
        rng = np.random.default_rng(rng_seed)
        draws = [right[rng.integers(0, len(right), len(right))].mean() for _ in range(resamples)]
        out[str(yr)] = {"max_years": EARLY_CAREER_MAX_YEARS, "n": int(inside.sum()),
                        "top1_correct": float(right.mean()),
                        "top3_correct": float((order[inside, :3] == true_codes[inside][:, None]).any(axis=1).mean()),
                        "top1_interval95": [float(v) for v in np.percentile(draws, [2.5, 97.5])]}
    return out


def skill_count_table(skills):
    """The app's by_skill_count list: [{"min", "max" (None: open-ended), "top1_correct", "n"}], ends inclusive."""
    return [{"min": b["min"], "max": b["max"], "top1_correct": b["top1_correct"], "n": b["n"]} for b in skills]


def early_set_coverage(coverage_by_set, lead_set, max_years=2):
    """The 90% set's coverage among test rows with at most max_years of coding: the lead set's figure, plus every
    set's. coverage_by_set: {set name: {"n", "coverage"}} for the 0-2 years band."""
    lead = coverage_by_set[lead_set]
    return {"max_years": max_years, "coverage": lead["coverage"], "n": lead["n"], "set": lead_set,
            "by_set": {k: {"coverage": v["coverage"], "n": v["n"]} for k, v in coverage_by_set.items()}}


def calibration_file(model_version, temperature, bands, set_threshold, skills, early_by_year, early_lead_year,
                     source, early_coverage=None):
    """calibration.json version 2. Keeps version 1's keys (model_version, bands with min, max, top1_correct and n,
    early_career, set_threshold) so the app's parser reads it unchanged, and adds the rest. skills: {set: skills
    table}; by_skill_count (the app's key) is the 2025 table. early_coverage: early_set_coverage()'s result."""
    lead = early_by_year[str(early_lead_year)]
    content = {
        "version": CALIBRATION_VERSION,
        "model_version": model_version,
        "temperature": temperature,
        "source": source,
        "bands": [{k: b[k] for k in ("min", "max", "top1_correct", "n", "mean_shown")} for b in bands],
        "set_threshold": set_threshold,
        "early_career": {"max_years": lead["max_years"], "top1_correct": lead["top1_correct"], "n": lead["n"],
                         "year": int(early_lead_year)},
        "early_career_by_year": early_by_year,
        "by_skill_count": skill_count_table(skills["2025"]),
        "by_skills": skills,
    }
    if early_coverage is not None:
        content["early_career_set_coverage"] = early_coverage
    return content


def calibration_from_report(report):
    """calibration.json version 2 from a gate report alone (no data, no new scoring of the test rows)."""
    sets = report["sets"]
    skills = {key: sets[key]["skills"] for key in ("2025", "2024", "2026_asked") if key in sets}
    source = {"population": report["population"],
              "bands": "test rows of the 2025 survey (held out), shown score after the temperature",
              "set_threshold": "split conformal on out-of-fold predictions of the training rows, 90%",
              "early_career": "out-of-fold predictions of the training rows with at most 2 years of coding",
              "early_career_set_coverage": "held-out test rows with at most 2 years of coding: share whose family "
                                           "was in the 90% set",
              "by_skill_count": "held-out 2025 test rows by the number of model skills ticked",
              "by_skills": "held-out test rows by the number of model skills ticked"}
    coverage = {key: sets[key]["coverage_by_years"]["0-2"] for key in ("2025", "2024", "2026_asked", "2026")
                if key in sets and sets[key]["coverage_by_years"].get("0-2", {}).get("n")}
    return calibration_file(report["model_version"], report["temperature"], sets["2025"]["bands"],
                            report["set_threshold"], skills, report["early_career"], 2025, source,
                            early_set_coverage(coverage, "2025"))


def write_calibration(content, path):
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(_round(content), f, indent=1, ensure_ascii=False)
        f.write("\n")
    print(f"calibration.json version 2 written to {path}")


def _round(obj, digits=4):
    """Shares to 4 decimals for the app's file (thresholds and temperature stay exact)."""
    if isinstance(obj, float):
        return round(obj, digits)
    if isinstance(obj, list):
        return [_round(v, digits) for v in obj]
    if isinstance(obj, dict):
        return {k: (v if k in ("set_threshold", "temperature") else _round(v, digits)) for k, v in obj.items()}
    return obj


# --- command line --------------------------------------------------------------------------------------------------

def wants_answered(X):
    """Per row: ticked at least one want-to-work-with answer (False for a model with no want columns)."""
    from features import WANT_COLS
    wants = [c for c in X.columns if c.partition("_")[0] in WANT_COLS]
    if not wants:
        return np.zeros(len(X), dtype=bool)
    return (X[wants].to_numpy(dtype=float) == 1).any(axis=1)


def population_mask(X, population):
    if population == "all":
        return np.ones(len(X), dtype=bool)
    if population == "wants_answered":
        mask = wants_answered(X)
        if not mask.any():
            sys.exit("--population wants_answered needs a model with want columns.")
        return mask
    raise ValueError(population)


def _load(args):
    import joblib
    from evaluate import bundle_dataset
    bundle = joblib.load(args.model)   # a bundle this team trained
    data = bundle_dataset(bundle, args.data_dir, args.csv_2026)
    oof = np.load(args.oof)            # numbers only (allow_pickle stays False)
    train = np.asarray(data.train_rows)
    if not np.array_equal(oof["rows"], train):
        sys.exit("The out-of-fold file's rows are not this bundle's training rows.")
    classes = [str(c) for c in bundle["model"].classes_]
    if list(oof["classes"]) != classes:
        sys.exit("The out-of-fold file's classes are not the model's.")
    code = {c: i for i, c in enumerate(classes)}
    true = np.array([code[v] for v in data.y[train]])
    keep = population_mask(data.X.iloc[train], args.population)
    return bundle, data, oof["oof"], true, classes, keep


def _print_bands(label, table):
    print(f"  {label}")
    for b in table:
        if b["n"]:
            flag = "" if not b["checked"] else ("  ok" if b["within"] else "  OUT")
            print(f"    {b['min']:>3}-{b['max']:<3} n {b['n']:>7,}  shown {b['mean_shown']:.4f}  right "
                  f"{b['top1_correct']:.4f}  gap {b['gap']:+.4f}{flag}")
        else:
            print(f"    {b['min']:>3}-{b['max']:<3} n       0")


def run_fit(args):
    bundle, data, oof_all, true_all, classes, keep = _load(args)
    oof, true = oof_all[keep], true_all[keep]
    pa = bundle.get("prior_adjust")
    if pa is None:
        sys.exit("calibrate.py fits a temperature for a prior-adjusted bundle; this one has no prior_adjust.")
    if bundle.get("calibration"):
        sys.exit("This bundle already holds a calibration.")
    acc = float((oof.argmax(1) == true).mean())
    print(f"{bundle['meta']['model_version']}: {len(true):,} of {len(true_all):,} out-of-fold rows "
          f"({args.population}), accuracy {acc:.4f}, "
          f"log loss {mean_log_loss(oof, true):.4f} (tau {pa['tau']})")
    t = fit_temperature(oof, true)
    cal = tempered(oof, t)
    t_before, cal_before = fit_temperature_before_prior(oof, true, pa["log_prior"], pa["tau"])
    threshold = conformal_threshold(cal, true)
    cov, size, sizes = set_coverage(cal, true, threshold)
    out = {"model_version": bundle["meta"]["model_version"], "population": args.population, "rows": int(len(true)),
           "rows_all": int(len(true_all)), "tau": pa["tau"],
           "temperature": t, "log_loss_before": mean_log_loss(oof, true), "log_loss_after": mean_log_loss(cal, true),
           "bands_before": band_table(oof, true), "bands_after": band_table(cal, true),
           "set_threshold": threshold, "oof_coverage": cov, "oof_mean_set_size": size, "oof_set_sizes": sizes,
           "other_placement": {"temperature": t_before, "accuracy": float((cal_before.argmax(1) == true).mean()),
                               "log_loss": mean_log_loss(cal_before, true), "bands": band_table(cal_before, true)}}
    print(f"  temperature {t:.6f}: log loss {out['log_loss_before']:.4f} -> {out['log_loss_after']:.4f}")
    _print_bands("bands, out of fold, before the temperature", out["bands_before"])
    _print_bands("bands, out of fold, after", out["bands_after"])
    print(f"  set_threshold {threshold!r}: out-of-fold coverage {cov:.4f}, mean set size {size:.3f}, sizes {sizes}")
    op = out["other_placement"]
    print(f"  other placement (raw / T - tau * log_prior): T {op['temperature']:.6f}, accuracy {op['accuracy']:.4f} "
          f"(was {acc:.4f}), log loss {op['log_loss']:.4f}")
    _print_bands("bands, out of fold, other placement", op["bands"])

    import joblib
    frozen = {**bundle, "meta": {**bundle["meta"], "model_version": args.version,
                                 "calibrated_from": bundle["meta"]["model_version"]},
              "calibration": {"kind": "temperature", "temperature": t, "applies": "after the prior adjustment",
                              "rule": "z = (raw - tau * log_prior) / temperature",
                              "set_threshold": threshold, "population": args.population,
                              "fitted_on": "out-of-fold predictions of the training rows",
                              "date": dt.date.today().isoformat()}}
    if args.out:
        joblib.dump(frozen, args.out, compress=3)
        print(f"  written {args.out} as {args.version}")
    if args.report:
        with open(args.report, "w", encoding="utf-8") as f:
            json.dump(out, f, indent=1)
    return out


def run_gate(args):
    from evaluate import (BOOTSTRAP_RESAMPLES, _majority, _skill_columns, metrics, scored_sets, scorer,
                          with_interval)
    from train import BANDS, SEED, model_input
    from features import YEARS_COL
    bundle, data, oof_all, true_all, classes, keep_train = _load(args)
    cal = bundle.get("calibration")
    if not cal:
        sys.exit("gate scores a calibrated bundle (calibrate.py fit --out).")
    if cal.get("population", "all") != args.population:
        sys.exit(f"The bundle was calibrated on population {cal.get('population')!r}, not {args.population!r}.")
    t, threshold = cal["temperature"], cal["set_threshold"]
    model = scorer(bundle)
    code = {c: i for i, c in enumerate(classes)}
    skills_cols = _skill_columns(data.X)
    sets = scored_sets(data)
    for yr in (2025, 2024):   # the rows that ticked at least one model skill (ruled 12 Nov)
        rows, majority_year = sets[str(yr)]
        n_skills = np.nansum(data.X.iloc[rows][skills_cols].to_numpy(dtype=float), axis=1)
        sets[f"{yr}_asked"] = (rows[n_skills >= 1], majority_year)
    full_n = {key: int(len(rows)) for key, (rows, _) in sets.items()}
    sets = {key: (rows[population_mask(data.X.iloc[rows], args.population)], yr) for key, (rows, yr) in sets.items()}
    report = {"name": args.name, "date": dt.date.today().isoformat(), "model_version": bundle["meta"]["model_version"],
              "population": args.population, "temperature": t, "set_threshold": threshold, "sets": {}}
    print(f"=== {args.name}: {bundle['meta']['model_version']} (T {t:.6f}, set_threshold {threshold:.6f}) ===")
    for key, (rows, majority_year) in sets.items():
        X = model_input(data.X.iloc[rows], data.questions)
        p = np.asarray(model.predict_proba(X))
        p_before = np.asarray(scorer({k: v for k, v in bundle.items() if k != "calibration"}).predict_proba(X))
        y = data.y[rows]
        y_codes = np.array([code[v] for v in y])
        m = metrics(y, p, classes, _majority(data, majority_year))
        m = with_interval(m, y, p, classes)
        cov, size, sizes = set_coverage(p, y_codes, threshold)
        years = data.X.iloc[rows][YEARS_COL].to_numpy()
        by_band = {}
        for band, lo, hi in BANDS:
            inside = (years > lo) & (years <= hi)
            if inside.any():
                c, s, _ = set_coverage(p[inside], y_codes[inside], threshold)
                by_band[band] = {"n": int(inside.sum()), "coverage": c, "mean_set_size": s,
                                 "in_check": COVERAGE_CHECK[0] <= c <= COVERAGE_CHECK[1]}
        n_skills = np.nansum(data.X.iloc[rows][skills_cols].to_numpy(dtype=float), axis=1)
        entry = {"rows_in_population": int(len(rows)), "rows_in_set": full_n[key], "metrics": m, "bands": band_table(p, y_codes), "bands_before_temperature": band_table(p_before, y_codes),
                 "target_met": None, "coverage": cov, "mean_set_size": size, "set_sizes": sizes,
                 "coverage_in_check": COVERAGE_CHECK[0] <= cov <= COVERAGE_CHECK[1], "coverage_by_years": by_band,
                 "skills": skills_table(p, y_codes, n_skills)}
        entry["target_met"] = target_met(entry["bands"])
        report["sets"][key] = entry
        print(f"\n{key} ({len(rows):,} of {full_n[key]:,} rows): acc {m['accuracy']:.4f}  macro F1 {m['macro_f1']:.4f}  top-3 {m['top3']:.4f}  "
              f"log loss {m['log_loss']:.4f}  ECE {m['ece']:.4f}  baseline {m['baseline']:.4f}")
        _print_bands("bands before the temperature", entry["bands_before_temperature"])
        _print_bands(f"bands after (target {'MET' if entry['target_met'] else 'NOT met'})", entry["bands"])
        print(f"  90% set: coverage {cov:.4f} ({'in' if entry['coverage_in_check'] else 'OUTSIDE'} 0.88-0.92), "
              f"mean size {size:.3f}, sizes {sizes}")
        for band, b in by_band.items():
            print(f"    years {band:>5}: n {b['n']:>6,}  coverage {b['coverage']:.4f}"
                  f"{'' if b['in_check'] else '  OUTSIDE'}  mean size {b['mean_set_size']:.3f}")
        print("  by skills: " + "  ".join(f"{r['skills']} {r['n']}" + (f"/{r['top1_correct']:.3f}/{r['top3_correct']:.3f}"
                                                                       if r['n'] else "") for r in entry["skills"]))

    train = np.asarray(data.train_rows)[keep_train]
    oof_cal, true_oof = tempered(oof_all[keep_train], t), true_all[keep_train]
    report["early_career"] = early_career(oof_cal, true_oof, data.X.iloc[train][YEARS_COL].to_numpy(),
                                          data.year[train], rng_seed=SEED, resamples=BOOTSTRAP_RESAMPLES)
    report["oof_bands"] = band_table(oof_cal, true_oof)
    print("\nEarly career, out of fold (n / accuracy / top-3, 95% interval for accuracy)")
    for yr, e in report["early_career"].items():
        print(f"  {yr}: {e['n']:>5,} / {e['top1_correct']:.4f} / {e['top3_correct']:.4f}  "
              f"({e['top1_interval95'][0]:.4f} to {e['top1_interval95'][1]:.4f})")

    os.makedirs(os.path.dirname(os.path.abspath(args.report)), exist_ok=True)
    with open(args.report, "w", encoding="utf-8") as f:
        json.dump(report, f, indent=1, ensure_ascii=False)
    print(f"\nReport written to {args.report}")
    if args.calibration_out:
        write_calibration(calibration_from_report(report), args.calibration_out)
    return report


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    sub = ap.add_subparsers(dest="command", required=True)
    for name in ("fit", "gate"):
        p = sub.add_parser(name)
        p.add_argument("--model", required=True)
        p.add_argument("--oof", required=True, help="evaluate.py --save-oof output for this bundle's recipe")
        p.add_argument("--data-dir", default=".")
        p.add_argument("--csv-2026")
        p.add_argument("--report", help="where to write the JSON report")
        p.add_argument("--population", choices=("all", "wants_answered"), default="all",
                       help="the rows the model scores in the app (wants_answered: at least one want pick)")
    sub.choices["fit"].add_argument("--version", required=True, help="the calibrated bundle's model version")
    sub.choices["fit"].add_argument("--out", help="where to write the calibrated bundle")
    sub.choices["gate"].add_argument("--name", required=True)
    sub.choices["gate"].add_argument("--calibration-out", help="where to write calibration.json version 2")
    p = sub.add_parser("file", help="write calibration.json version 2 from a gate report (no data, no scoring)")
    p.add_argument("--report", required=True, help="a calibrate.py gate report")
    p.add_argument("--out", required=True)
    args = ap.parse_args(argv)
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8")
    if args.command == "gate" and not args.report:
        from evaluate import REPORT_DIR
        args.report = os.path.join(REPORT_DIR, f"{args.name}.json")
    if args.command == "file":
        with open(args.report, encoding="utf-8") as f:
            content = calibration_from_report(json.load(f))
        write_calibration(content, args.out)
        return content
    return run_fit(args) if args.command == "fit" else run_gate(args)


if __name__ == "__main__":
    main()
