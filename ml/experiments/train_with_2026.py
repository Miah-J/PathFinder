"""Train the current candidate's recipe on 2023 to 2026 and gate it against that candidate.

Usage (from ml/):
    python experiments/train_with_2026.py --base models/candidates/<candidate>.joblib --data-dir <survey folder> \
        --csv-2026 <path>/survey_2026.csv --version <new version> --out models/candidates/<new>.joblib

Rulings (set by the controller on 11 Nov 2026, before any 2026 row was trained on):
1. The 2026 usable rows get their own stratified 80/20 split on family, seed 42: a third test set. The 2025 and 2024
   test rows stay as train.py splits them (checked by ResponseId).
2. Training rows = the base candidate's training rows + the 2026 training share. 2026 rows keep their per-respondent
   missing sections (features.mask_unasked_sections); model options 2026 never offered stay missing for 2026 rows.
3. Recipe = the base candidate's (its class weights; with "prior_adjust", tau is chosen again by adjust.choose_tau on
   out-of-fold predictions of the new training rows). Same feature columns as the base; no 2026-only options.
4. First the forward number: the base candidate scored on the 2026 test share. Then train with 2026.
5. Gate: the new model against the base on the 2025, 2024 and 2026 test sets (evaluate.paired_bootstrap). Adopted
   only if, on 2025 and on 2024, neither the accuracy nor the macro F1 interval of the difference lies wholly below 0.
Writes the bundle under models/candidates/ and the report to experiments/reports/<name>.json. Never touches the shipped
model.
"""
import argparse
import datetime as dt
import hashlib
import json
import os
import sys

import joblib
import numpy as np
import pandas as pd
from sklearn.model_selection import train_test_split

HERE = os.path.dirname(os.path.abspath(__file__))
ML = os.path.dirname(HERE)
sys.path.insert(0, ML)

from adjust import PriorAdjusted, choose_tau, log_prior_of, tau_table   # noqa: E402
from evaluate import (FORWARD_YEAR, REPORT_DIR, SURVEY_2026_SHA256, _majority, cross_fit, load_2026, metrics,   # noqa: E402
                      paired_bootstrap, scorer, with_interval)
from features import load_survey   # noqa: E402
from train import (DEFAULT_OUT, PRIMARY_YEAR, SEED, TEST_YEARS, Dataset, count_options, file_sha256, fit_model,   # noqa: E402
                   load_dataset, model_input, skill_share_and_lift, split_column)


def response_ids(data):
    """ResponseId of every row of a 2023-2025 Dataset, in its row order (load_dataset concatenates newest first)."""
    ids = [load_survey(data.files[yr], yr)[0]["ResponseId"].to_numpy() for yr in sorted(data.files, reverse=True)]
    return np.concatenate(ids)


def ids_digest(ids):
    return hashlib.sha256(",".join(str(int(i)) for i in sorted(ids)).encode()).hexdigest()


def summary(m):
    return {k: m[k] for k in ("n", "accuracy", "macro_f1", "top3", "top5", "log_loss", "ece", "baseline", "majority")
            if k in m} | ({"interval95": m["interval95"]} if "interval95" in m else {}) | (
           {"f1_by_family": {c: v["f1"] for c, v in m["per_class"].items()}} if "per_class" in m else {})


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    ap.add_argument("--base", required=True, help="the candidate bundle whose recipe and columns are reused")
    ap.add_argument("--data-dir", required=True)
    ap.add_argument("--csv-2026", required=True)
    ap.add_argument("--version", required=True)
    ap.add_argument("--out", required=True)
    ap.add_argument("--name", default=None, help="report name (default: the version)")
    args = ap.parse_args(argv)
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8")
    if os.path.abspath(args.out) == os.path.abspath(os.path.join(ML, DEFAULT_OUT)):
        sys.exit("That is the shipped model; write the candidate under models/candidates/.")
    if file_sha256(args.csv_2026) != SURVEY_2026_SHA256:
        sys.exit(f"{args.csv_2026} is not the checked 2026 file.")

    base = joblib.load(args.base)   # a bundle this team trained
    meta = base["meta"]
    weights = meta.get("weights", "sqrt")
    paths = {int(yr): os.path.join(args.data_dir, f) for yr, f in meta["data_files"].items()}
    data = load_dataset(paths[PRIMARY_YEAR], [p for yr, p in paths.items() if yr != PRIMARY_YEAR], meta["questions"],
                        meta.get("min_positives", 50), verbose=False)
    if data.csv_sha256 != meta["csv_sha256"] or list(data.X.columns) != base["columns"]:
        sys.exit("The base candidate was trained on other files or columns.")
    classes = np.unique(data.y)
    ids = response_ids(data)
    test_ids_before = {yr: ids_digest(ids[data.test_idx[yr]]) for yr in TEST_YEARS}

    # 2026 rows through the same loader as the forward test, then their own 80/20 split (ruling 1).
    X26, frame26, asked_any, _ = load_2026(args.csv_2026, data)
    y26 = frame26["family"].to_numpy()
    tr26, te26 = train_test_split(np.arange(len(y26)), test_size=0.2, stratify=y26, random_state=SEED)
    tr26, te26 = np.sort(tr26), np.sort(te26)   # one row order everywhere below
    print(f"2026 usable rows {len(y26):,}: train {len(tr26):,}, test {len(te26):,} "
          f"({int(asked_any[te26].sum()):,} test rows asked at least one technology question)")

    base_model = scorer(base)
    report = {"name": args.name or args.version, "date": dt.date.today().isoformat(),
              "command": "python experiments/train_with_2026.py " + " ".join(argv if argv is not None else sys.argv[1:]),
              "base": meta["model_version"], "version": args.version, "weights": weights,
              "classes": [str(c) for c in classes]}

    # Ruling 4: the forward number, before anything is trained on 2026.
    def score_2026(model):
        p = np.asarray(model.predict_proba(model_input(X26.iloc[te26], data.questions)))
        y = y26[te26]
        majority = _majority(data, PRIMARY_YEAR)
        out = {"test_share": summary(with_interval(metrics(y, p, classes, majority), y, p, classes))}
        a = asked_any[te26]
        out["test_share_asked"] = summary(with_interval(metrics(y[a], p[a], classes, majority), y[a], p[a], classes))
        return out, p

    report["forward_base_on_2026_test_share"], p_base_26 = score_2026(base_model)
    f = report["forward_base_on_2026_test_share"]
    print(f"Forward: {meta['model_version']} on the 2026 test share  "
          f"acc {f['test_share']['accuracy']:.4f}  macroF1 {f['test_share']['macro_f1']:.4f}  "
          f"top3 {f['test_share']['top3']:.4f}  (asked: {f['test_share_asked']['accuracy']:.4f} / "
          f"{f['test_share_asked']['macro_f1']:.4f} / {f['test_share_asked']['top3']:.4f})")

    # The combined dataset: the base rows unchanged, 2026 appended (ruling 2).
    n0 = len(data.X)
    X = pd.concat([data.X, X26[data.X.columns]], ignore_index=True)
    country26 = frame26["Country"].to_numpy() if "Country" in frame26.columns else np.full(len(frame26), "")
    both = Dataset(X=X, y=np.concatenate([data.y, y26]), year=np.concatenate([data.year, np.full(len(y26), FORWARD_YEAR)]),
                   country=np.concatenate([data.country, country26]), asked={**data.asked},
                   train_idx={FORWARD_YEAR: n0 + tr26, **data.train_idx},
                   test_idx={**data.test_idx, FORWARD_YEAR: n0 + te26},
                   years_median=data.years_median, questions=data.questions, min_positives=data.min_positives,
                   files={**data.files, FORWARD_YEAR: args.csv_2026},
                   csv_sha256={**data.csv_sha256, os.path.basename(args.csv_2026): SURVEY_2026_SHA256})
    test_ids_after = {yr: ids_digest(ids[both.test_idx[yr]]) for yr in TEST_YEARS}
    if test_ids_after != test_ids_before:
        sys.exit("The 2025 or 2024 test rows moved.")
    report["test_responseid_sha256"] = test_ids_after
    train = both.train_rows
    print(f"Training rows {len(train):,} (base {len(data.train_rows):,} + 2026 {len(tr26):,}); "
          f"2025 and 2024 test rows unchanged by ResponseId")

    # Ruling 3: the base recipe; tau chosen again on out-of-fold predictions of the new training rows.
    pa = None
    if "prior_adjust" in base:
        log_prior = log_prior_of(both.y[train], classes)
        oof = cross_fit(lambda Xf, yf, yrs: fit_model(Xf, yf, yrs, meta["older_weight"], weights), both)
        table = tau_table(oof, both.y[train], classes, log_prior)
        tau = choose_tau(oof, both.y[train], classes, log_prior)
        print("Prior adjustment, out-of-fold over the new training rows (tau: accuracy / macro F1)")
        for t, acc, f1 in table:
            print(f"  {t:.2f}  {acc:.4f}  {f1:.4f}{'   <- chosen' if t == tau else ''}")
        pa = {**base["prior_adjust"], "tau": float(tau), "log_prior": [float(v) for v in log_prior],
              "out_of_fold": [{"tau": t, "accuracy": acc, "macro_f1": f1} for t, acc, f1 in table]}
    model = fit_model(model_input(X.iloc[train], both.questions), both.y[train], both.year[train],
                      meta["older_weight"], weights)
    new_model = PriorAdjusted(model, pa["log_prior"], pa["tau"]) if pa else model
    report["tau"] = pa["tau"] if pa else None

    # Ruling 5: the gate, paired on the same rows.
    report["test"], report["paired"] = {}, {}
    for yr in (*TEST_YEARS, FORWARD_YEAR):
        rows = both.test_idx[yr]
        Xt = model_input(X.iloc[rows], both.questions)
        p_new, p_old = np.asarray(new_model.predict_proba(Xt)), np.asarray(base_model.predict_proba(Xt))
        majority = _majority(data, yr if yr in data.train_idx else PRIMARY_YEAR)
        report["test"][str(yr)] = {"new": summary(with_interval(metrics(both.y[rows], p_new, classes, majority),
                                                                both.y[rows], p_new, classes)),
                                   "base": summary(metrics(both.y[rows], p_old, classes, majority))}
        report["paired"][str(yr)] = paired_bootstrap(both.y[rows], p_old, p_new, classes)
        n, b, d = report["test"][str(yr)]["new"], report["test"][str(yr)]["base"], report["paired"][str(yr)]
        print(f"{yr} test (n {n['n']:,})  base {b['accuracy']:.4f} / {b['macro_f1']:.4f} / {b['top3']:.4f}   "
              f"new {n['accuracy']:.4f} / {n['macro_f1']:.4f} / {n['top3']:.4f}")
        print("      paired new - base  " + "   ".join(
            f"{k} {d[k]['diff']:+.4f} ({d[k]['low']:+.4f} to {d[k]['high']:+.4f})" for k in ("accuracy", "macro_f1", "top3")))
    a = asked_any[te26]
    rows = both.test_idx[FORWARD_YEAR][a]
    p_new = np.asarray(new_model.predict_proba(model_input(X.iloc[rows], both.questions)))
    report["test"]["2026_asked"] = {"new": summary(with_interval(metrics(both.y[rows], p_new, classes,
                                                                         _majority(data, PRIMARY_YEAR)),
                                                                 both.y[rows], p_new, classes)),
                                    "base": f["test_share_asked"]}
    report["paired"]["2026_asked"] = paired_bootstrap(both.y[rows], p_base_26[a], p_new, classes)
    worse = {yr: [k for k in ("accuracy", "macro_f1") if report["paired"][str(yr)][k]["high"] < 0] for yr in TEST_YEARS}
    report["gate"] = {"adopted": not any(worse.values()), "wholly_below_zero": {str(k): v for k, v in worse.items()},
                      "rule": "adopted unless, on 2025 or 2024, the accuracy or macro F1 interval of new - base lies "
                              "wholly below 0"}
    print(f"Gate: {'ADOPTED' if report['gate']['adopted'] else 'NOT ADOPTED'}  {report['gate']['wholly_below_zero']}")

    share, lift = skill_share_and_lift(X.iloc[train][[c for c in X.columns if split_column(c)]], both.y[train])
    bundle = {**{k: v for k, v in base.items() if k not in ("model", "prior_adjust", "meta")},
              "model": model, "lift": lift, "family_share": share, "option_counts": count_options(X.iloc[train]),
              "asked": {**base["asked"], FORWARD_YEAR: load_survey(args.csv_2026, FORWARD_YEAR)[1]},
              "meta": {**meta, "model_version": args.version, "train_rows": int(len(train)), "rows": int(len(X)),
                       "data_files": {**meta["data_files"], FORWARD_YEAR: os.path.basename(args.csv_2026)},
                       "csv_sha256": both.csv_sha256,
                       "rows_by_year": {**meta["rows_by_year"], FORWARD_YEAR: int(len(y26))},
                       "train_rows_by_year": {**meta["train_rows_by_year"], FORWARD_YEAR: int(len(tr26))},
                       "test_rows_by_year": {**meta["test_rows_by_year"], FORWARD_YEAR: int(len(te26))},
                       "metrics": {}, "base_model": meta["model_version"],
                       "note": "2026 rows split 80/20 on family (seed 42); their skipped sections are missing"}}
    if pa:
        bundle["prior_adjust"] = pa
    os.makedirs(os.path.dirname(os.path.abspath(args.out)), exist_ok=True)
    joblib.dump(bundle, args.out)
    os.makedirs(REPORT_DIR, exist_ok=True)
    path = os.path.join(REPORT_DIR, f"{report['name']}.json")
    with open(path, "w", encoding="utf-8") as fh:
        json.dump(report, fh, indent=1, ensure_ascii=False)
    print(f"Saved {args.out} and {path}")


if __name__ == "__main__":
    main()
