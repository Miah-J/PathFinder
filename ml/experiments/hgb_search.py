"""A bounded HistGradientBoosting search on a candidate's recipe, by out-of-fold log loss. No test row is ever used.

Usage (from ml/):
    python experiments/hgb_search.py --base models/candidates/hgb-plain-prior-2026-thin1-wants.joblib \
        --data-dir <survey folder> --csv-2026 <path>/survey_2026.csv --trials 40          # stage 1
    python experiments/hgb_search.py ... --confirm 3                                     # stage 2

The search plan was fixed before any trial ran (12 Nov 2026):
- Stage 1 scores each trial on one fold of the training rows: fold 1 of the same StratifiedKFold(5, shuffle, seed 42)
  that cross-fitting uses. The trial is fitted on the other four folds with the base recipe (no class weights,
  thinned copies, wants if the base has them) and the trial's settings; tau is chosen on the held fold's predictions
  by adjust.choose_tau, and the trial's score is the held fold's log loss at that tau.
- Trial "current" is the base recipe exactly (scikit-learn's own early stopping, max_iter 100). Trial "cap" is the
  default settings with max_iter 1000 and early stopping on an inner split of each fit's own rows (train.fit_model).
  The rest are drawn once from SPACE with default_rng(42), always max_iter 1000 with the same early stopping.
- Stage 2 cross-fits the best --confirm trials of stage 1 on all five folds and reports the out-of-fold log loss over
  every training row, each at its own tau (the figure evaluate.py reports for a bundle's recipe).
Results go to experiments/reports/hgb-search.json after every trial, so a stopped run resumes where it was.
"""
import argparse
import json
import os
import sys
import time

import joblib
import numpy as np
from sklearn.metrics import accuracy_score, f1_score, log_loss
from sklearn.model_selection import StratifiedKFold

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.dirname(HERE))

from adjust import adjust, choose_tau, log_prior_of   # noqa: E402
from evaluate import REPORT_DIR, bundle_dataset, cross_fit   # noqa: E402
from train import SEED, model_input, recipe   # noqa: E402

SPACE = {
    "learning_rate": [0.03, 0.05, 0.1, 0.2],
    "max_leaf_nodes": [15, 31, 63, 127],
    "max_depth": [None, 6, 10],
    "l2_regularization": [0.0, 0.1, 1.0, 10.0],
    "min_samples_leaf": [20, 50, 100, 200],
}
MAX_ITER = 1000
DEFAULTS = {"learning_rate": 0.1, "max_leaf_nodes": 31, "max_depth": None, "l2_regularization": 0.0,
            "min_samples_leaf": 20}


def trial_plan(n_trials):
    """[(name, hgb settings or None)]: current, cap, then distinct random draws from SPACE (seed 42)."""
    plan = [("current", None), ("cap", {**DEFAULTS, "max_iter": MAX_ITER})]
    rng = np.random.default_rng(SEED)
    seen = {json.dumps(DEFAULTS, sort_keys=True)}
    while len(plan) < n_trials:
        draw = {k: v[rng.integers(len(v))] for k, v in SPACE.items()}
        draw = {k: (None if v is None else (int(v) if isinstance(v, (np.integer,)) else
                                             float(v) if isinstance(v, np.floating) else v)) for k, v in draw.items()}
        key = json.dumps(draw, sort_keys=True)
        if key in seen:
            continue
        seen.add(key)
        plan.append((f"t{len(plan):02d}", {**draw, "max_iter": MAX_ITER}))
    return plan


def scores(y, proba, classes, log_prior):
    tau = choose_tau(proba, y, classes, log_prior)
    p = adjust(proba, log_prior, tau)
    pred = classes[p.argmax(axis=1)]
    return {"tau": float(tau), "log_loss": float(log_loss(y, p, labels=classes)),
            "accuracy": float(accuracy_score(y, pred)),
            "macro_f1": float(f1_score(y, pred, labels=classes, average="macro", zero_division=0))}


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    ap.add_argument("--base", required=True)
    ap.add_argument("--data-dir", required=True)
    ap.add_argument("--csv-2026", required=True)
    ap.add_argument("--trials", type=int, default=40)
    ap.add_argument("--confirm", type=int, default=0, help="stage 2: cross-fit the best N stage-1 trials")
    ap.add_argument("--name", default="hgb-search")
    args = ap.parse_args(argv)
    if args.trials > 40:
        ap.error("at most 40 trials")
    base = joblib.load(args.base)   # a bundle this team trained
    meta = base["meta"]
    data = bundle_dataset(base, args.data_dir, args.csv_2026)
    train = np.asarray(data.train_rows)
    classes = np.unique(data.y[train])
    log_prior = log_prior_of(data.y[train], classes)
    path = os.path.join(REPORT_DIR, f"{args.name}.json")
    results = json.load(open(path, encoding="utf-8")) if os.path.exists(path) else {
        "base": meta["model_version"], "plan": "see the module docstring", "stage1": {}, "stage2": {}}

    def make_for(hgb):
        return recipe(meta["older_weight"], meta.get("weights", "none"), meta.get("thin_copies", 0),
                      meta.get("target", "family"), hgb, meta.get("skip_wants", 0.0))

    def save():
        os.makedirs(REPORT_DIR, exist_ok=True)
        with open(path, "w", encoding="utf-8") as f:
            json.dump(results, f, indent=1)

    if not args.confirm:
        fit_part, held = next(StratifiedKFold(5, shuffle=True, random_state=SEED).split(train, data.y[train]))
        fit_rows, held_rows = train[fit_part], train[held]
        for name, hgb in trial_plan(args.trials):
            if name in results["stage1"]:
                continue
            start = time.time()
            model = make_for(hgb)(model_input(data.X.iloc[fit_rows], data.questions), data.y[fit_rows],
                                  data.year[fit_rows])
            proba = model.predict_proba(model_input(data.X.iloc[held_rows], data.questions))
            r = {"hgb": hgb, **scores(data.y[held_rows], proba, classes, log_prior),
                 "n_iter": int(model.n_iter_), "seconds": round(time.time() - start, 1)}
            results["stage1"][name] = r
            save()
            print(f"{name:<8} log loss {r['log_loss']:.4f}  acc {r['accuracy']:.4f}  F1 {r['macro_f1']:.4f}  "
                  f"tau {r['tau']:.2f}  rounds {r['n_iter']:>4}  {r['seconds']:>6.0f} s  {hgb}", flush=True)
        return

    ranked = sorted((n for n in results["stage1"] if n != "current"), key=lambda n: results["stage1"][n]["log_loss"])
    for name in ranked[: args.confirm]:
        if name in results["stage2"]:
            continue
        hgb = results["stage1"][name]["hgb"]
        start = time.time()
        oof = cross_fit(make_for(hgb), data)
        r = {"hgb": hgb, **scores(data.y[train], oof, classes, log_prior), "seconds": round(time.time() - start, 1)}
        results["stage2"][name] = r
        save()
        print(f"{name:<8} out of fold: log loss {r['log_loss']:.4f}  acc {r['accuracy']:.4f}  F1 {r['macro_f1']:.4f}  "
              f"tau {r['tau']:.2f}  {r['seconds']:.0f} s", flush=True)


if __name__ == "__main__":
    main()
