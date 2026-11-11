"""PFM1, little-endian.
  4 bytes  magic "PFM1"
  u16 n_classes   u16 n_features   u32 n_trees   u32 n_nodes
  f64 temperature (1.0 = none)     f64 tau (0.0 = none)
  f64[n_classes] baseline          f64[n_classes] log_prior
  u32[n_trees]  root               tree t scores class t % n_classes
  i16[n_nodes]  feature            -1 marks a leaf
  f64[n_nodes]  threshold          go left when x <= threshold
  u8[n_nodes]   missing_left       1 = a missing value goes left
  u32[n_nodes]  left               u32[n_nodes] right
  f64[n_nodes]  value              the leaf's value; 0 for a split
  strings: model_version, n_classes class labels, n_features column names; each u16 byte length + UTF-8
Score: raw[c] = baseline[c] + sum of the leaves of class c's trees; z = raw / temperature - tau * log_prior;
probabilities = softmax(z).
"""
# The docstring above is the single definition of the PFM1 format; the app's TreeModel reads exactly that.
#
# Export a trained PathFinder model for the phone, with the files the app's engine reads beside it. From ml/:
#     python export_model.py --model models/pathfinder_model.joblib --data-dir <survey folder> --app ../app
# Writes app/src/main/assets/model.pfm, family_facts.json and skill_links.json, and the test resources
# app/src/test/resources/engine_golden.json and encoder_golden.json. Every output is deterministic (seed 42): running
# the exporter twice gives byte-identical files. The survey files are needed for the training-row facts, the links and
# the real test rows in the engine golden file; they are checked against the bundle's SHA-256.
# joblib is pickle: only load a bundle your own team trained.
import argparse
import json
import math
import os
import struct
import sys

import numpy as np

MAGIC = b"PFM1"
SEED = 42
ASSETS = os.path.join("src", "main", "assets")
TEST_RESOURCES = os.path.join("src", "test", "resources")
ENGINE_GOLDEN_ROWS = 250        # of each kind: real test rows, app-shaped rows
ENCODER_GOLDEN_PROFILES = 200
LINKS_PER_OPTION = 12
LINK_MIN_LIFT = 1.5
LINK_MIN_ROWS = 200


# --- the model file ---------------------------------------------------------------------------------------------

def model_arrays(model):
    """The flat arrays PFM1 stores, from a fitted HistGradientBoostingClassifier. Refuses what PFM1 cannot hold."""
    predictors = model._predictors                   # [iteration][class] -> TreePredictor
    classes = list(model.classes_)
    if len(classes) < 3 or any(len(it) != len(classes) for it in predictors):
        raise ValueError("PFM1 holds a multi-class model with one tree per class per iteration; "
                         f"this model has {len(classes)} classes")
    roots, feature, threshold, missing_left, left, right, value = [], [], [], [], [], [], []
    for iteration in predictors:
        for tree in iteration:
            nodes = tree.nodes
            if "is_categorical" in nodes.dtype.names and nodes["is_categorical"].any():
                raise ValueError("The model has a categorical split, which PFM1 cannot store: train it without "
                                 "categorical_features")
            offset = len(feature)
            roots.append(offset)
            leaf = nodes["is_leaf"].astype(bool)
            feature.extend(np.where(leaf, -1, nodes["feature_idx"]).tolist())
            threshold.extend(np.where(leaf, 0.0, nodes["num_threshold"]).astype(np.float64).tolist())
            missing_left.extend(np.where(leaf, 0, nodes["missing_go_to_left"]).astype(int).tolist())
            left.extend(np.where(leaf, 0, nodes["left"].astype(np.int64) + offset).tolist())
            right.extend(np.where(leaf, 0, nodes["right"].astype(np.int64) + offset).tolist())
            value.extend(np.where(leaf, nodes["value"], 0.0).astype(np.float64).tolist())
    if max(feature) >= 2 ** 15:
        raise ValueError("PFM1 stores feature indices as i16: too many features")
    baseline = np.asarray(model._baseline_prediction, dtype=np.float64).reshape(-1)
    return {"roots": roots, "feature": feature, "threshold": threshold, "missing_left": missing_left, "left": left,
            "right": right, "value": value, "baseline": baseline.tolist()}


def _string(text):
    raw = text.encode("utf-8")
    if len(raw) >= 2 ** 16:
        raise ValueError(f"string too long for PFM1: {text[:40]!r}...")
    return struct.pack("<H", len(raw)) + raw


def write_pfm(model, columns, model_version, log_prior, temperature=1.0, tau=0.0):
    """The PFM1 bytes for model (see the module docstring). log_prior: one value per class, in model class order."""
    a = model_arrays(model)
    classes = [str(c) for c in model.classes_]
    n_classes, n_features, n_trees, n_nodes = len(classes), len(columns), len(a["roots"]), len(a["feature"])
    if n_features != model.n_features_in_:
        raise ValueError(f"{n_features} column names for a model with {model.n_features_in_} features")
    if len(log_prior) != n_classes:
        raise ValueError("log_prior needs one value per class")
    parts = [MAGIC, struct.pack("<HHII", n_classes, n_features, n_trees, n_nodes),
             struct.pack("<dd", float(temperature), float(tau)),
             struct.pack(f"<{n_classes}d", *a["baseline"]), struct.pack(f"<{n_classes}d", *map(float, log_prior)),
             struct.pack(f"<{n_trees}I", *a["roots"]),
             struct.pack(f"<{n_nodes}h", *a["feature"]),
             struct.pack(f"<{n_nodes}d", *a["threshold"]),
             struct.pack(f"<{n_nodes}B", *a["missing_left"]),
             struct.pack(f"<{n_nodes}I", *a["left"]), struct.pack(f"<{n_nodes}I", *a["right"]),
             struct.pack(f"<{n_nodes}d", *a["value"]),
             _string(model_version), *map(_string, classes), *map(_string, columns)]
    return b"".join(parts)


def read_pfm(data):
    """Parse PFM1 bytes into plain Python lists (no scikit-learn). Raises ValueError on a bad file."""
    if data[:4] != MAGIC:
        raise ValueError("not a PFM1 file (wrong magic)")
    pos = 4

    def take(fmt):
        nonlocal pos
        size = struct.calcsize("<" + fmt)
        if pos + size > len(data):
            raise ValueError("truncated PFM1 file")
        out = struct.unpack_from("<" + fmt, data, pos)
        pos += size
        return list(out)

    n_classes, n_features, n_trees, n_nodes = take("HHII")
    temperature, tau = take("dd")
    m = {"temperature": temperature, "tau": tau, "baseline": take(f"{n_classes}d"),
         "log_prior": take(f"{n_classes}d"), "roots": take(f"{n_trees}I"), "feature": take(f"{n_nodes}h"),
         "threshold": take(f"{n_nodes}d"), "missing_left": take(f"{n_nodes}B"), "left": take(f"{n_nodes}I"),
         "right": take(f"{n_nodes}I"), "value": take(f"{n_nodes}d")}

    def text():
        (length,) = take("H")
        nonlocal pos
        if pos + length > len(data):
            raise ValueError("truncated PFM1 file")
        out = data[pos:pos + length].decode("utf-8")
        pos += length
        return out

    m["model_version"] = text()
    m["classes"] = [text() for _ in range(n_classes)]
    m["columns"] = [text() for _ in range(n_features)]
    if pos != len(data):
        raise ValueError("PFM1 file has trailing bytes")
    for i, f in enumerate(m["feature"]):
        if f >= n_features or (f >= 0 and (m["left"][i] >= n_nodes or m["right"][i] >= n_nodes)):
            raise ValueError(f"node {i} points outside the model")
    if any(r >= n_nodes for r in m["roots"]):
        raise ValueError("a tree root points outside the model")
    return m


def pfm_probabilities(m, x):
    """Six probabilities for one row x (a sequence of floats; NaN = not asked), by the rule in the docstring."""
    k = len(m["classes"])
    raw = list(m["baseline"])
    feature, threshold, missing_left = m["feature"], m["threshold"], m["missing_left"]
    left, right, value = m["left"], m["right"], m["value"]
    for t, node in enumerate(m["roots"]):
        while feature[node] >= 0:
            v = x[feature[node]]
            go_left = missing_left[node] == 1 if v != v else v <= threshold[node]
            node = left[node] if go_left else right[node]
        raw[t % k] += value[node]
    z = np.array([r / m["temperature"] - m["tau"] * lp for r, lp in zip(raw, m["log_prior"])])
    e = np.exp(z - z.max())          # numpy's exp, as scikit-learn uses; math.exp can differ in the last bit
    return (e / e.sum()).tolist()


def pfm_predict_proba(m, X):
    """pfm_probabilities for every row of a 2-D array, vectorised over rows with numpy (same arithmetic order)."""
    X = np.asarray(X, dtype=np.float64)
    k = len(m["classes"])
    feature, threshold = np.asarray(m["feature"]), np.asarray(m["threshold"])
    missing_left, left, right = (np.asarray(m["missing_left"]).astype(bool), np.asarray(m["left"]),
                                 np.asarray(m["right"]))
    value = np.asarray(m["value"])
    raw = np.tile(np.asarray(m["baseline"]), (len(X), 1))
    rows = np.arange(len(X))
    for t, root in enumerate(m["roots"]):
        node = np.full(len(X), root)
        while True:
            split = feature[node] >= 0
            if not split.any():
                break
            v = X[rows, np.where(split, feature[node], 0)]
            go_left = np.where(np.isnan(v), missing_left[node], v <= threshold[node])
            node = np.where(split, np.where(go_left, left[node], right[node]), node)
        raw[:, t % k] += value[node]
    z = raw / m["temperature"] - m["tau"] * np.asarray(m["log_prior"])
    z -= z.max(axis=1, keepdims=True)
    e = np.exp(z)
    return e / e.sum(axis=1, keepdims=True)


# --- facts and links over the training rows ------------------------------------------------------------------------

def _skill_columns(columns):
    from train import split_column
    return [c for c in columns if split_column(c)]


def family_facts(X_train, y_train, years, model_version, classes):
    """Per family: its training n, and for each option its share and lift among the training rows that were asked.

    Key format: options are keyed by model column name, "<Question>_<Option>" (e.g. "LanguageHaveWorkedWith_Python"),
    so an option asked under two questions (Supabase) has two entries; the engine combines an option's columns.
    {"model_version", "survey_years": [2025, ...], "families": {label: {"train_n", "options": {column: {"share" (null
    when the family had no asked row), "lift"}}}}}

    Share is the share of the family's asked rows that ticked the option; lift is that share minus everyone's share
    (train.skill_share_and_lift, the numbers the API's reasons use). A family with no asked row has share null, lift 0.
    """
    from train import skill_share_and_lift
    skills = _skill_columns(X_train.columns)
    share, lift = skill_share_and_lift(X_train[skills], y_train)
    families = {}
    for family in classes:
        families[family] = {
            "train_n": int((np.asarray(y_train) == family).sum()),
            "options": {c: {"share": None if math.isnan(share.loc[family, c]) else float(share.loc[family, c]),
                            "lift": float(lift.loc[family, c])} for c in skills},
        }
    return {"model_version": model_version, "survey_years": sorted({int(y) for y in years}, reverse=True),
            "families": families}


def skill_links(X_train, model_version):
    """For each option, up to 12 others most often ticked with it: lift at least 1.5 and at least 200 rows together,
    strongest (highest lift) first. Counted over training rows whose year asked both questions; the same option under
    a second question (Supabase) is not a link.

    Key format: keys and linked "column" values are model column names, "<Question>_<Option>", as in family_facts.
    {"model_version", "min_lift", "min_rows", "links": {column: [{"column", "lift", "rows"}, ...]}}
    """
    skills = _skill_columns(X_train.columns)
    M = X_train[skills].to_numpy(dtype=np.float64)
    asked = (~np.isnan(M)).astype(np.float64)
    ticked = np.nan_to_num(M).astype(np.float64)
    together = ticked.T @ ticked                    # rows with a and b ticked
    both = asked.T @ asked                          # rows asked a and b
    a_given_both = ticked.T @ asked                 # rows with a ticked and b asked
    with np.errstate(divide="ignore", invalid="ignore"):
        lift = together * both / (a_given_both * a_given_both.T)
    option = [c.partition("_")[2] for c in skills]
    links = {}
    for i, column in enumerate(skills):
        found = [(float(lift[i, j]), int(together[i, j]), skills[j]) for j in range(len(skills))
                 if j != i and option[j] != option[i] and together[i, j] >= LINK_MIN_ROWS
                 and lift[i, j] >= LINK_MIN_LIFT]
        found.sort(key=lambda f: (-f[0], -f[1], f[2]))
        links[column] = [{"column": c, "lift": l, "rows": n} for l, n, c in found[:LINKS_PER_OPTION]]
    return {"model_version": model_version, "min_lift": LINK_MIN_LIFT, "min_rows": LINK_MIN_ROWS, "links": links}


# --- golden files ----------------------------------------------------------------------------------------------

def _json_value(v):
    """A row cell for JSON: null for NaN, an int when the value is whole (lossless), else the float itself."""
    v = float(v)
    if math.isnan(v):
        return None
    return int(v) if v.is_integer() else v


def random_profile(rng, columns):
    """An app-shaped request: 3 to 40 options, one education value, whole years 0 to 50."""
    from features import EDU_COL
    skills = _skill_columns(columns)
    edu = [c[len(EDU_COL) + 1:] for c in columns if c.startswith(EDU_COL + "_") and c != EDU_COL + "_Unknown"]
    answers = {}
    picks = min(int(rng.integers(3, 41)), len(skills))
    for j in sorted(rng.choice(len(skills), size=picks, replace=False).tolist()):
        question, _, name = skills[j].partition("_")
        answers.setdefault(question, []).append(name)
    answers[EDU_COL] = [edu[int(rng.integers(0, len(edu)))]]
    return answers, int(rng.integers(0, 51))


def engine_golden(model, columns, X_test, model_version):
    """250 real test rows (missing cells as null) and 250 app-shaped rows, each with scikit-learn's probabilities."""
    import pandas as pd
    from features import encode_profile
    rng = np.random.default_rng(SEED)
    real = X_test.iloc[np.sort(rng.choice(len(X_test), size=ENGINE_GOLDEN_ROWS, replace=False))]
    app = pd.concat([encode_profile(*random_profile(rng, columns), columns)[0] for _ in range(ENGINE_GOLDEN_ROWS)],
                    ignore_index=True)
    rows = []
    for kind, X in (("test", real), ("app", app)):
        proba = model.predict_proba(X)
        for x, p in zip(X.to_numpy(dtype=np.float64), proba):
            rows.append({"kind": kind, "x": [_json_value(v) for v in x], "p": [float(v) for v in p]})
    return {"model_version": model_version, "classes": [str(c) for c in model.classes_], "columns": list(columns),
            "rows": rows}


def encoder_golden(columns, model_version):
    """200 profiles and the row features.encode_profile gives each, stored as the positions of its ones plus years."""
    from features import EDU_COL, YEARS_COL, encode_profile
    skills = _skill_columns(columns)
    by_option = {}
    for c in skills:
        question, _, name = c.partition("_")
        by_option.setdefault(name, []).append(question)
    twice = sorted(name for name, questions in by_option.items() if len(questions) > 1)
    first_edu = next(c[len(EDU_COL) + 1:] for c in columns if c.startswith(EDU_COL + "_"))
    q1, o1 = skills[0].partition("_")[::2]
    special = [
        ({}, 0),                                                       # an empty profile
        ({q1: [o1, "Not a real skill", "Bash/Shell"]}, 3),             # unknown names, incl. an old spelling
        ({q1: [o1]}, 5),                                               # no education: EdLevel_Unknown
        ({q1: [o1], EDU_COL: [first_edu]}, 0),
        ({q1: [o1], EDU_COL: [first_edu]}, 50),
        ({q1: [o1], EDU_COL: [first_edu]}, 60),                        # clipped to 50
        ({q1: [o1], EDU_COL: ["Not a level", first_edu]}, 2.5),        # first known education wins
        ({q1: [o1, " ", ""]}, 1),                                      # blank names are skipped
        ({"NotAQuestion": ["Python"]}, 4),                             # an unknown question
    ]
    for name in twice:                                                 # an option under two questions
        special.append(({q: [name] for q in by_option[name]}, 7))
        special.append(({by_option[name][0]: [name]}, 7))
    rng = np.random.default_rng(SEED)
    profiles = special + [random_profile(rng, columns) for _ in range(ENCODER_GOLDEN_PROFILES - len(special))]
    years_at = list(columns).index(YEARS_COL)
    out = []
    for answers, years in profiles[:ENCODER_GOLDEN_PROFILES]:
        row, ignored = encode_profile(answers, years, columns)
        x = row.to_numpy(dtype=np.float64)[0]
        out.append({"answers": answers, "years_code": years,
                    "ones": [int(i) for i in np.flatnonzero(x == 1) if i != years_at],
                    "years": _json_value(x[years_at]), "ignored": ignored})
    return {"model_version": model_version, "columns": list(columns), "options_under_two_questions": twice,
            "profiles": out}


# --- writing ----------------------------------------------------------------------------------------------------

def _dump(obj):
    return (json.dumps(obj, ensure_ascii=False, separators=(",", ":"), allow_nan=False) + "\n").encode("utf-8")


def export_all(model, columns, model_version, X_train, y_train, years_train, X_test, app_dir):
    """Write every output under app_dir; returns {path: size in bytes}."""
    classes = [str(c) for c in model.classes_]
    counts = np.array([(np.asarray(y_train) == c).sum() for c in classes], dtype=np.float64)
    log_prior = np.log(counts / counts.sum()).tolist()
    files = {
        os.path.join(app_dir, ASSETS, "model.pfm"): write_pfm(model, columns, model_version, log_prior),
        os.path.join(app_dir, ASSETS, "family_facts.json"):
            _dump(family_facts(X_train, y_train, years_train, model_version, classes)),
        os.path.join(app_dir, ASSETS, "skill_links.json"): _dump(skill_links(X_train, model_version)),
        os.path.join(app_dir, TEST_RESOURCES, "engine_golden.json"):
            _dump(engine_golden(model, columns, X_test, model_version)),
        os.path.join(app_dir, TEST_RESOURCES, "encoder_golden.json"): _dump(encoder_golden(columns, model_version)),
    }
    sizes = {}
    for path, payload in files.items():
        os.makedirs(os.path.dirname(path), exist_ok=True)
        with open(path, "wb") as f:
            f.write(payload)
        sizes[path] = len(payload)
    return sizes


def main(argv=None):
    import joblib
    from train import PRIMARY_YEAR, TEST_YEARS, load_dataset, model_input
    ap = argparse.ArgumentParser(description="Export a model bundle for the phone (PFM1 and its companion files).")
    ap.add_argument("--model", default=os.path.join("models", "pathfinder_model.joblib"))
    ap.add_argument("--data-dir", default=".", help="folder holding the survey CSVs")
    ap.add_argument("--app", default=os.path.join("..", "app"), help="the Android app module folder")
    args = ap.parse_args(argv)

    bundle = joblib.load(args.model)   # a bundle this team trained
    meta, model, columns = bundle["meta"], bundle["model"], list(bundle["columns"])
    paths = {int(yr): os.path.join(args.data_dir, f) for yr, f in meta["data_files"].items()}
    data = load_dataset(paths[PRIMARY_YEAR], [p for yr, p in paths.items() if yr != PRIMARY_YEAR], meta["questions"],
                        meta.get("min_positives", 50), verbose=False)
    if data.csv_sha256 != meta["csv_sha256"]:
        sys.exit("The survey files differ from the ones the model was trained on.")
    if list(data.X.columns) != columns:
        sys.exit("The rebuilt feature columns differ from the saved model's columns.")
    train = data.train_rows
    test = np.concatenate([data.test_idx[yr] for yr in TEST_YEARS if yr in data.test_idx])
    X_train = model_input(data.X.iloc[train], data.questions)
    X_test = model_input(data.X.iloc[test], data.questions)
    sizes = export_all(model, columns, meta["model_version"], X_train, data.y[train], data.year[train], X_test,
                       args.app)
    for path, size in sizes.items():
        print(f"{size:>10,} bytes  {path}")

    # Parity on 2,000 real test rows: the file, read back without scikit-learn, against predict_proba.
    m = read_pfm(open(os.path.join(args.app, ASSETS, "model.pfm"), "rb").read())
    rows = X_test.iloc[np.sort(np.random.default_rng(SEED).choice(len(X_test), size=2000, replace=False))]
    diff = np.abs(pfm_predict_proba(m, rows.to_numpy(dtype=np.float64)) - model.predict_proba(rows)).max()
    print(f"parity on 2,000 test rows: max |difference| {diff:.3g}")
    if diff != 0.0:
        sys.exit("The exported model does not reproduce predict_proba exactly.")


if __name__ == "__main__":
    main()
