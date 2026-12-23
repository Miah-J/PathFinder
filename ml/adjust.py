"""Adjust an unweighted model for family size after training, instead of reweighting the classes while training.

An unweighted model's probabilities carry the training prior: Web Developer is 70% of the rows, so it wins close
calls. adjust() divides each probability by prior**tau and renormalises each row. tau 0 leaves the model as it is;
tau 1 removes the prior completely. One model, one knob, and a different prior (say, local job demand) can be swapped
in later without retraining.

tau is chosen on out-of-fold predictions of the training rows only (choose_tau), never on a test set. The rule was
fixed before looking: the tau on TAU_GRID with the highest out-of-fold macro F1 among those whose out-of-fold accuracy
is within ACCURACY_SLACK (1.5 points) of tau 0. Ties go to the smaller tau.
"""
import numpy as np
from sklearn.metrics import accuracy_score, f1_score

TAU_GRID = np.round(np.arange(0, 0.61, 0.05), 2)
ACCURACY_SLACK = 0.015


def adjust(proba, log_prior, tau):
    """p * prior**(-tau), renormalised per row. Columns of proba follow the order of log_prior."""
    proba = np.asarray(proba, dtype=float)
    scaled = proba * np.exp(-float(tau) * np.asarray(log_prior, dtype=float))[None, :]
    return scaled / scaled.sum(axis=1, keepdims=True)


def log_prior_of(y, classes):
    """Log of each class's share of y, in the order of classes."""
    y = np.asarray(y)
    counts = np.array([(y == c).sum() for c in classes], dtype=float)
    return np.log(counts / counts.sum())


def tau_table(oof_proba, y, classes, log_prior, grid=TAU_GRID):
    """[(tau, accuracy, macro F1)] of the adjusted out-of-fold predictions, one row per grid value."""
    classes = np.asarray(classes)
    rows = []
    for tau in grid:
        pred = classes[adjust(oof_proba, log_prior, tau).argmax(axis=1)]
        rows.append((float(tau), float(accuracy_score(y, pred)),
                     float(f1_score(y, pred, labels=classes, average="macro", zero_division=0))))
    return rows


def choose_tau(oof_proba, y, classes, log_prior, grid=TAU_GRID):
    """The tau with the highest out-of-fold macro F1 among those within ACCURACY_SLACK of tau 0's accuracy."""
    (_, accuracy_at_zero, _), = tau_table(oof_proba, y, classes, log_prior, grid=[0.0])
    eligible = [(tau, f1) for tau, acc, f1 in tau_table(oof_proba, y, classes, log_prior, grid)
                if acc >= accuracy_at_zero - ACCURACY_SLACK - 1e-12]
    best = max(f1 for _, f1 in eligible)
    return min(tau for tau, f1 in eligible if f1 == best)


class PriorAdjusted:
    """A fitted model whose predict_proba is passed through adjust(). Used to score a candidate bundle."""

    def __init__(self, model, log_prior, tau):
        self.model, self.log_prior, self.tau = model, np.asarray(log_prior, dtype=float), float(tau)
        self.classes_ = model.classes_

    def predict_proba(self, X):
        return adjust(self.model.predict_proba(X), self.log_prior, self.tau)


class Tempered:
    """A prior-adjusted model with a temperature (calibrate.py): z = (raw - tau * log_prior) / temperature, worked
    out as raw / temperature - (tau / temperature) * log_prior, then a softmax, in exactly the order PFM1's reader
    uses (export_model.pfm_predict_proba), so the phone can reproduce it to the bit. raw is the model's
    decision_function. Every row keeps the order of families the prior adjustment gives it."""

    def __init__(self, model, log_prior, tau, temperature):
        if not temperature > 0:
            raise ValueError("temperature must be above 0")
        self.model, self.log_prior = model, np.asarray(log_prior, dtype=np.float64)
        self.temperature = float(temperature)
        self.tau_in_file = float(tau) / self.temperature
        self.classes_ = model.classes_

    def predict_proba(self, X):
        z = np.asarray(self.model.decision_function(X), dtype=np.float64) / self.temperature \
            - self.tau_in_file * self.log_prior
        z -= z.max(axis=1, keepdims=True)
        e = np.exp(z)
        return e / e.sum(axis=1, keepdims=True)
