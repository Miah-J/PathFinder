"""M6 part B: other learners on the thin1-wants recipe, by out-of-fold log loss. No test row is used here.

Runs in ml/.venv-m6 (LightGBM, CatBoost, XGBoost installed there; base packages pinned to ml/.venv). From ml/:
    .venv-m6/Scripts/python.exe experiments/library_search.py --base models/candidates/hgb-plain-prior-2026-thin1-wants.joblib \
        --data-dir <survey folder> --csv-2026 <path>/survey_2026.csv --stage 1 [--libraries lightgbm xgboost ...]
    ... --stage 2      # the best 2 settings per library on all five folds, out-of-fold predictions saved
    ... --stage 3      # averages of two or three stage-2 models (the current HGB recipe's OOF included)

Plan, fixed before any trial (22 Dec 2026), the same protocol as part A (experiments/hgb_search.py):
- Same rows, columns, thinned copies (wants thinned too) and no class weights as the base recipe. Every fit holds back a
  stratified 10% of its own original rows for early stopping, made before any copies; each part gets its own copies.
- Stage 1: each setting is fitted on folds 2-5 and scored on fold 1 of StratifiedKFold(5, shuffle, seed 42); tau is
  chosen on fold 1 by adjust.choose_tau and the score is fold-1 log loss at that tau. At most 15 settings per library,
  drawn once from SPACES with default_rng(42); logistic regression and the network get 6 each.
- Stage 2: the best 2 settings per library by stage-1 log loss, cross-fitted on all five folds; OOF log loss over every
  training row at its own tau. OOF probabilities are saved (experiments/oof/, not in git).
- Stage 3: plain averages of the probabilities of two or three stage-2 models (and of the current HGB recipe, whose OOF
  comes from evaluate.py --save-oof), tau chosen on the averaged OOF, scored by OOF log loss.
Logistic regression and the network cannot read missing values: missing cells become 0 plus one indicator column per
question block that can be missing, and inputs are scaled. They cannot be exported to PFM1.
Results go to experiments/reports/library-search.json after every trial; a stopped run resumes.
"""
import argparse
import json
import os
import sys
import time

import joblib
import numpy as np
import pandas as pd
from sklearn.metrics import accuracy_score, f1_score, log_loss
from sklearn.model_selection import StratifiedKFold, train_test_split

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.dirname(HERE))

from adjust import adjust, choose_tau, log_prior_of   # noqa: E402
from augment import thinned_copies   # noqa: E402
from evaluate import REPORT_DIR, bundle_dataset   # noqa: E402
from features import QUESTION_COLS, WANT_COLS   # noqa: E402
from train import HGB_INNER_VALIDATION, SEED, model_input   # noqa: E402

OOF_DIR = os.path.join(HERE, "oof")
ROUNDS = 2000
NO_CHANGE = 20
SPACES = {
    "lightgbm": {"learning_rate": [0.03, 0.05, 0.1], "num_leaves": [15, 31, 63, 127], "min_child_samples": [20, 100, 300],
                 "reg_lambda": [0.0, 1.0, 10.0], "colsample_bytree": [0.5, 0.8, 1.0]},
    "xgboost": {"learning_rate": [0.03, 0.05, 0.1], "max_depth": [4, 6, 8], "min_child_weight": [1, 5, 20],
                "reg_lambda": [1.0, 10.0, 30.0], "colsample_bytree": [0.5, 0.8, 1.0]},
    "catboost": {"learning_rate": [0.05, 0.1, 0.2], "depth": [4, 6, 8], "l2_leaf_reg": [1.0, 3.0, 10.0, 30.0]},
    "logreg": {"C": [0.01, 0.03, 0.1, 0.3, 1.0, 3.0]},
    "mlp": {"hidden": [(64,), (128,), (128, 64)], "alpha": [1e-4, 1e-3]},
}
TRIALS = {"lightgbm": 15, "xgboost": 15, "catboost": 15, "logreg": 6, "mlp": 6}


def plan(library):
    rng = np.random.default_rng(SEED)
    space, n = SPACES[library], TRIALS[library]
    total = int(np.prod([len(v) for v in space.values()]))
    seen, out = set(), []
    while len(out) < min(n, total):
        draw = {k: v[rng.integers(len(v))] for k, v in space.items()}
        draw = {k: (v.item() if hasattr(v, "item") else (list(v) if isinstance(v, tuple) else v)) for k, v in draw.items()}
        key = json.dumps(draw, sort_keys=True)
        if key not in seen:
            seen.add(key)
            out.append((f"{library}-{len(out):02d}", draw))
    return out


class Imputed:
    """Missing cells to 0 plus a missing indicator per question block, then scaling: for learners that need it."""

    def __init__(self, columns):
        self.blocks = {q: [i for i, c in enumerate(columns) if c.startswith(q + "_")] for q in QUESTION_COLS + WANT_COLS}
        self.blocks = {q: idx for q, idx in self.blocks.items() if idx}

    def fit(self, X):
        Z = self._raw(X)
        self.mean, self.std = Z.mean(axis=0), Z.std(axis=0) + 1e-9
        return self

    def _raw(self, X):
        A = np.asarray(X, dtype=float)
        miss = np.column_stack([np.isnan(A[:, idx]).all(axis=1) for idx in self.blocks.values()]).astype(float)
        return np.hstack([np.nan_to_num(A, nan=0.0), miss])

    def transform(self, X):
        return (self._raw(X) - self.mean) / self.std


class Fitted:
    """A fitted learner with predict_proba in sorted class order."""

    def __init__(self, model, classes, prep=None, best=None):
        self.model, self.classes_, self.prep, self.n_iter_ = model, classes, prep, best

    def predict_proba(self, X):
        A = self.prep.transform(X) if self.prep is not None else np.asarray(X, dtype=float)
        return np.asarray(self.model.predict_proba(A))


def fit_learner(library, params, X, y):
    """Fit one learner on rows X, y (model input frame), with the inner early-stopping split made before copies."""
    y = np.asarray(y)
    classes = np.unique(y)
    code = {c: i for i, c in enumerate(classes)}
    fit_rows, val_rows = train_test_split(np.arange(len(y)), test_size=HGB_INNER_VALIDATION, stratify=y,
                                          random_state=SEED)
    parts = []
    for rows, seed in ((fit_rows, SEED), (val_rows, SEED + 1)):
        Xp, yp, _ = thinned_copies(X.iloc[rows], y[rows], np.ones(len(rows)), 1, np.random.default_rng(seed))
        parts.append((Xp, np.array([code[v] for v in yp])))
    (Xf, yf), (Xv, yv) = parts
    if library == "lightgbm":
        import lightgbm as lgb
        m = lgb.LGBMClassifier(objective="multiclass", n_estimators=ROUNDS, random_state=SEED, verbose=-1, **params)
        m.fit(Xf.to_numpy(float), yf, eval_set=[(Xv.to_numpy(float), yv)],
              callbacks=[lgb.early_stopping(NO_CHANGE, verbose=False)])
        return Fitted(m, classes, best=m.best_iteration_)
    if library == "xgboost":
        import xgboost as xgb
        m = xgb.XGBClassifier(objective="multi:softprob", n_estimators=ROUNDS, tree_method="hist", random_state=SEED,
                              early_stopping_rounds=NO_CHANGE, eval_metric="mlogloss", **params)
        m.fit(Xf.to_numpy(float), yf, eval_set=[(Xv.to_numpy(float), yv)], verbose=False)
        return Fitted(m, classes, best=m.best_iteration + 1)
    if library == "catboost":
        from catboost import CatBoostClassifier
        m = CatBoostClassifier(loss_function="MultiClass", iterations=ROUNDS, random_seed=SEED, verbose=0,
                               od_type="Iter", od_wait=NO_CHANGE, allow_writing_files=False, **params)
        m.fit(Xf.to_numpy(float), yf, eval_set=(Xv.to_numpy(float), yv), use_best_model=True)
        return Fitted(m, classes, best=m.get_best_iteration() + 1)
    prep = Imputed(list(X.columns)).fit(Xf)
    if library == "logreg":
        from sklearn.linear_model import LogisticRegression
        m = LogisticRegression(C=params["C"], max_iter=2000).fit(prep.transform(Xf), yf)
        return Fitted(m, classes, prep, best=int(np.max(m.n_iter_)))
    if library == "mlp":
        from sklearn.neural_network import MLPClassifier
        # its own early stopping on a 10% split of the copied rows; the validation rows above are not used
        m = MLPClassifier(hidden_layer_sizes=tuple(params["hidden"]), alpha=params["alpha"], early_stopping=True,
                          n_iter_no_change=10, max_iter=200, random_state=SEED).fit(prep.transform(Xf), yf)
        return Fitted(m, classes, prep, best=m.n_iter_)
    raise ValueError(library)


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
    ap.add_argument("--stage", type=int, choices=[1, 2, 3], required=True)
    ap.add_argument("--libraries", nargs="+", default=list(SPACES))
    ap.add_argument("--hgb-oof", help="stage 3: the current HGB recipe's OOF (.npz from evaluate.py --save-oof)")
    args = ap.parse_args(argv)
    base = joblib.load(args.base)   # a bundle this team trained
    data = bundle_dataset(base, args.data_dir, args.csv_2026)
    train = np.asarray(data.train_rows)
    classes = np.unique(data.y[train])
    log_prior = log_prior_of(data.y[train], classes)
    path = os.path.join(REPORT_DIR, "library-search.json")
    results = json.load(open(path, encoding="utf-8")) if os.path.exists(path) else {
        "base": base["meta"]["model_version"], "plan": "see the module docstring", "versions": {}, "stage1": {},
        "stage2": {}, "stage3": {}}
    for lib in ("lightgbm", "xgboost", "catboost"):
        try:
            results["versions"][lib] = __import__(lib).__version__
        except ImportError:
            pass

    def save():
        os.makedirs(REPORT_DIR, exist_ok=True)
        with open(path, "w", encoding="utf-8") as f:
            json.dump(results, f, indent=1)

    folds = list(StratifiedKFold(5, shuffle=True, random_state=SEED).split(train, data.y[train]))
    X_all = model_input(data.X, data.questions)

    if args.stage == 1:
        fit_part, held = folds[0]
        for lib in args.libraries:
            for name, params in plan(lib):
                if name in results["stage1"]:
                    continue
                start = time.time()
                m = fit_learner(lib, params, X_all.iloc[train[fit_part]], data.y[train[fit_part]])
                r = {"library": lib, "params": params, "rounds": None if m.n_iter_ is None else int(m.n_iter_),
                     **scores(data.y[train[held]], m.predict_proba(X_all.iloc[train[held]]), classes, log_prior),
                     "seconds": round(time.time() - start, 1)}
                results["stage1"][name] = r
                save()
                print(f"{name:<12} log loss {r['log_loss']:.4f}  acc {r['accuracy']:.4f}  F1 {r['macro_f1']:.4f}  "
                      f"tau {r['tau']:.2f}  rounds {r['rounds']}  {r['seconds']:.0f} s  {params}", flush=True)
        return

    if args.stage == 2:
        os.makedirs(OOF_DIR, exist_ok=True)
        for lib in args.libraries:
            ranked = sorted((n for n, r in results["stage1"].items() if r["library"] == lib),
                            key=lambda n: results["stage1"][n]["log_loss"])[:2]
            for name in ranked:
                if name in results["stage2"]:
                    continue
                start = time.time()
                oof = np.zeros((len(train), len(classes)))
                rounds = []
                for f, (fit_part, held) in enumerate(folds):
                    m = fit_learner(lib, results["stage1"][name]["params"], X_all.iloc[train[fit_part]],
                                    data.y[train[fit_part]])
                    oof[held] = m.predict_proba(X_all.iloc[train[held]])
                    rounds.append(m.n_iter_)
                    print(f"   {name} fold {f + 1}/5 done", file=sys.stderr, flush=True)
                np.savez_compressed(os.path.join(OOF_DIR, f"{name}.npz"), rows=train, oof=oof, classes=classes.astype(str))
                r = {"library": lib, "params": results["stage1"][name]["params"], "fold_rounds": rounds,
                     **scores(data.y[train], oof, classes, log_prior), "seconds": round(time.time() - start, 1)}
                results["stage2"][name] = r
                save()
                print(f"{name:<12} out of fold: log loss {r['log_loss']:.4f}  acc {r['accuracy']:.4f}  "
                      f"F1 {r['macro_f1']:.4f}  tau {r['tau']:.2f}  {r['seconds']:.0f} s", flush=True)
        return

    # stage 3: averages
    pool = {}
    for name in results["stage2"]:
        z = np.load(os.path.join(OOF_DIR, f"{name}.npz"), allow_pickle=False)
        pool[name] = z["oof"]
    if args.hgb_oof:
        z = np.load(args.hgb_oof, allow_pickle=False)
        if not np.array_equal(z["rows"], train):
            sys.exit("--hgb-oof holds other rows")
        pool["hgb-current"] = z["oof"]
    single = {n: scores(data.y[train], p, classes, log_prior)["log_loss"] for n, p in pool.items()}
    top = sorted(single, key=single.get)[:5]   # averages are drawn from the five best single models
    from itertools import combinations
    for k in (2, 3):
        for combo in combinations(top, k):
            key = "+".join(combo)
            if key in results["stage3"]:
                continue
            r = {"members": list(combo), **scores(data.y[train], np.mean([pool[n] for n in combo], axis=0), classes,
                                                   log_prior)}
            results["stage3"][key] = r
            print(f"{key:<50} OOF log loss {r['log_loss']:.4f}  acc {r['accuracy']:.4f}  F1 {r['macro_f1']:.4f}",
                  flush=True)
    results["stage3_singles"] = single
    save()


if __name__ == "__main__":
    main()
