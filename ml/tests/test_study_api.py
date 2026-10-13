"""Tests for the Phase 2 study sync: study_db.py (tables, upserts) and study_api.py (POST /study/sync), mounted on
serve.app. Each test gets its own SQLite file (DATABASE_URL) and key (STUDY_API_KEY) through monkeypatch, so nothing
depends on test order and nothing touches ml/study.db.
Run from ml/:  .venv/Scripts/python -m pytest tests/test_study_api.py -v
"""
import logging
import os
import sys
import time
import uuid
from datetime import datetime, timedelta, timezone

import pytest
import sqlalchemy as sa
from fastapi.testclient import TestClient
from sqlalchemy.dialects import postgresql, sqlite

ML_DIR = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, ML_DIR)

import serve
import study_api
import study_db

KEY = "test-study-key"
FAMILIES = ["Web Developer", "Data/AI", "DevOps/Cloud", "Systems/Embedded", "Mobile Developer", "Game/Graphics"]
EDUCATION = "Bachelor’s degree (B.A., B.S., B.Eng., etc.)"      # curly apostrophe, as the survey spells it


def new_uuid():
    return str(uuid.uuid4())


def make_run(**over):
    run = {"uuid": new_uuid(), "created_at": 1760000000000, "model_version": "2026-10-13-hgb-sqrt-2023-25-allq",
           "education": EDUCATION, "years": 2, "skills": ["Python", "SQL"],
           "results": [{"career": "Data/AI", "score": 64}, {"career": "Web Developer", "score": 20.5}]}
    run.update(over)
    return run


def make_feedback(run_uuid=None, **over):
    item = {"uuid": new_uuid(), "run_uuid": run_uuid, "career": "Data/AI", "fits": False,
            "reason": "I would not enjoy this work", "created_at": 1760000100000, "deleted": False}
    item.update(over)
    return item


def body(runs=(), feedback=(), code="P07"):
    return {"participant_code": code, "runs": list(runs), "feedback": list(feedback)}


class Study:
    """A TestClient on serve.app plus helpers to send syncs and read the stored rows back."""

    def __init__(self, client, db_path):
        self.client = client
        self.db_path = db_path

    def sync(self, payload, key=KEY):
        headers = {} if key is None else {"X-PathFinder-Key": key}
        return self.client.post("/study/sync", json=payload, headers=headers)

    def rows(self, table, **where):
        statement = sa.select(table).order_by(table.c.created_at, table.c.uuid)
        for column, value in where.items():
            statement = statement.where(table.c[column] == value)
        with study_api.get_engine().connect() as conn:
            return [dict(row) for row in conn.execute(statement).mappings()]

    def runs(self, **where):
        return self.rows(study_db.study_runs, **where)

    def feedback(self, **where):
        return self.rows(study_db.study_feedback, **where)


@pytest.fixture
def study(tmp_path, monkeypatch):
    db_path = tmp_path / "study.db"
    monkeypatch.setenv("DATABASE_URL", f"sqlite:///{db_path.as_posix()}")
    monkeypatch.setenv("STUDY_API_KEY", KEY)
    yield Study(TestClient(serve.app), db_path)
    study_api.dispose_engines()


def as_utc(moment):
    """SQLite hands datetimes back without a zone; Postgres with one. Both are UTC."""
    return moment if moment.tzinfo else moment.replace(tzinfo=timezone.utc)


# --- the key -------------------------------------------------------------------------------------------------------

def test_sync_requires_key(study):
    payload = body(runs=[make_run()])
    assert study.sync(payload, key=None).status_code == 401
    assert study.sync(payload, key="wrong-key").status_code == 401
    assert study.sync(payload, key="").status_code == 401
    assert study.sync(payload, key=KEY + "x").status_code == 401             # longer than the real key
    assert study.sync(payload, key=KEY[:-1]).status_code == 401              # shorter
    assert study.sync(payload, key=KEY.upper()).status_code == 401           # the key is case-sensitive
    odd = study.client.post("/study/sync", json=payload, headers={"X-PathFinder-Key": "é".encode("utf-8")})
    assert odd.status_code == 401                                            # non-ASCII header: 401, not a crash
    assert study.runs() == []                                                # nothing was written
    assert KEY not in study.sync(payload, key="wrong-key").text
    assert study.sync(payload).status_code == 200                            # the right key works


def test_a_bad_key_gets_401_before_the_body_is_looked_at(study, monkeypatch):
    assert study.sync({"participant_code": "nope", "runs": "x"}, key="wrong-key").status_code == 401
    assert study.sync({"participant_code": "nope", "runs": "x"}, key=None).status_code == 401
    for content in ("{not json", "", "[1,"):                                 # not even JSON: still the key first
        sent = study.client.post("/study/sync", content=content, headers={"Content-Type": "application/json"})
        assert sent.status_code == 401, content
    monkeypatch.delenv("STUDY_API_KEY")
    sent = study.client.post("/study/sync", content="{not json", headers={"Content-Type": "application/json"})
    assert sent.status_code == 503                                           # and with no key set, 503 for anything
    assert not study.db_path.exists()


def test_sync_is_503_when_no_key_is_configured(study, monkeypatch):
    payload = body(runs=[make_run()])
    for configured in (None, ""):
        if configured is None:
            monkeypatch.delenv("STUDY_API_KEY")
        else:
            monkeypatch.setenv("STUDY_API_KEY", configured)
        for key in (None, KEY, ""):                                          # every request, whatever it sends
            response = study.sync(payload, key=key)
            assert response.status_code == 503
            assert response.json() == {"detail": "study sync not configured"}
    assert not study.db_path.exists()                                        # and the database was never touched
    assert study.client.get("/health").status_code == 200                    # /recommend and /health carry on


# --- inserting, idempotency, soft delete -----------------------------------------------------------------------------

def test_sync_inserts_and_is_idempotent(study):
    run = make_run()
    feedback = make_feedback(run["uuid"])
    payload = body(runs=[run], feedback=[feedback])

    first = study.sync(payload)
    assert first.status_code == 200
    assert first.json() == {"accepted_runs": [run["uuid"]], "accepted_feedback": [feedback["uuid"]]}

    (stored_run,) = study.runs()
    assert stored_run["uuid"] == run["uuid"]
    assert stored_run["participant_code"] == "P07"
    assert stored_run["created_at"] == 1760000000000
    assert stored_run["model_version"] == run["model_version"]
    assert stored_run["education"] == EDUCATION
    assert stored_run["years"] == 2
    assert stored_run["skills"] == ["Python", "SQL"]
    assert stored_run["results"] == [{"career": "Data/AI", "score": 64}, {"career": "Web Developer", "score": 20.5}]
    assert as_utc(stored_run["received_at"]) > datetime.now(timezone.utc) - timedelta(minutes=1)

    (stored_feedback,) = study.feedback()
    assert stored_feedback["uuid"] == feedback["uuid"]
    assert stored_feedback["participant_code"] == "P07"
    assert stored_feedback["run_uuid"] == run["uuid"]
    assert stored_feedback["career"] == "Data/AI"
    assert stored_feedback["fits"] is False
    assert stored_feedback["reason"] == "I would not enjoy this work"
    assert stored_feedback["created_at"] == 1760000100000
    assert stored_feedback["deleted"] is False

    again = study.sync(payload)                                              # the same rows again: nothing doubles
    assert again.status_code == 200
    assert again.json() == first.json()
    assert len(study.runs()) == 1 and len(study.feedback()) == 1


def test_resending_a_run_with_changes_replaces_it_and_refreshes_received_at(study):
    run = make_run()
    study.sync(body(runs=[run]))
    run["skills"] = ["Python", "SQL", "Docker"]
    run["years"] = 3
    study.sync(body(runs=[run]))
    (stored,) = study.runs()
    assert stored["skills"] == ["Python", "SQL", "Docker"] and stored["years"] == 3


def test_every_upsert_sets_received_at(tmp_path):
    engine = study_db.make_engine(f"sqlite:///{(tmp_path / 'study.db').as_posix()}")
    study_db.create_tables(engine)
    run = make_run()
    feedback = make_feedback(run["uuid"])
    first = datetime(2026, 10, 13, 9, 0, tzinfo=timezone.utc)
    second = first + timedelta(minutes=5)
    try:
        for moment in (first, second):
            with engine.begin() as conn:
                study_db.upsert_runs(conn, "P07", [run], moment)
                study_db.upsert_feedback(conn, "P07", [feedback], moment)
            with engine.connect() as conn:
                assert as_utc(conn.execute(sa.select(study_db.study_runs.c.received_at)).scalar_one()) == moment
                assert as_utc(conn.execute(sa.select(study_db.study_feedback.c.received_at)).scalar_one()) == moment
    finally:
        engine.dispose()


def test_soft_delete_updates_existing_feedback(study):
    run = make_run()
    old = make_feedback(run["uuid"], fits=True, reason=None)
    study.sync(body(runs=[run], feedback=[old]))
    assert study.feedback()[0]["deleted"] is False

    # The student changes their answer: the old row goes up again as deleted, and the new answer is a new row.
    new = make_feedback(run["uuid"], fits=False, reason="I am missing too many of the skills",
                        created_at=1760000200000)
    response = study.sync(body(feedback=[{**old, "deleted": True}, new]))
    assert response.status_code == 200
    assert response.json() == {"accepted_runs": [], "accepted_feedback": [old["uuid"], new["uuid"]]}

    stored = {row["uuid"]: row for row in study.feedback()}
    assert len(stored) == 2                                                  # the old row was updated, not duplicated
    assert stored[old["uuid"]]["deleted"] is True
    assert stored[old["uuid"]]["fits"] is True                               # its answer is kept for the record
    assert stored[new["uuid"]]["deleted"] is False
    assert stored[new["uuid"]]["fits"] is False
    assert stored[new["uuid"]]["reason"] == "I am missing too many of the skills"
    assert len(study.runs()) == 1                                            # the run was not touched


def test_a_late_older_copy_does_not_undelete_feedback(study):
    """A timed-out request can be processed after a later one: false, then true, then false again must end deleted."""
    run = make_run()
    feedback = make_feedback(run["uuid"], fits=True)
    deleted_so_far = False
    for deleted in (False, True, False, False):
        deleted_so_far = deleted_so_far or deleted
        assert study.sync(body(runs=[run], feedback=[{**feedback, "deleted": deleted}])).status_code == 200
        assert study.feedback()[0]["deleted"] is deleted_so_far              # once true, never back to false
    (stored,) = study.feedback()
    assert stored["deleted"] is True
    assert stored["fits"] is True                                            # the answer itself is untouched

    first_seen_deleted = make_feedback(run["uuid"], deleted=True)            # a row whose first copy is the deleted one
    study.sync(body(feedback=[first_seen_deleted]))
    study.sync(body(feedback=[{**first_seen_deleted, "deleted": False}]))
    assert {row["uuid"]: row["deleted"] for row in study.feedback()}[first_seen_deleted["uuid"]] is True


def test_deleting_one_answer_leaves_the_others_alone(study):
    run = make_run()
    old, new = make_feedback(run["uuid"], fits=True), make_feedback(run["uuid"], fits=False)
    study.sync(body(runs=[run], feedback=[old, new]))
    study.sync(body(feedback=[{**old, "deleted": True}, new]))
    study.sync(body(feedback=[old, new]))                                    # both again, as a retried first request
    stored = {row["uuid"]: row["deleted"] for row in study.feedback()}
    assert stored == {old["uuid"]: True, new["uuid"]: False}


def test_feedback_may_have_no_run_and_no_reason(study):
    item = make_feedback(None, reason=None)
    del item["deleted"]                                                      # deleted defaults to false
    assert study.sync(body(feedback=[item])).status_code == 200
    (stored,) = study.feedback()
    assert stored["run_uuid"] is None and stored["reason"] is None and stored["deleted"] is False
    bare = {key: item[key] for key in ("uuid", "career", "fits", "created_at")}
    bare["uuid"] = new_uuid()
    assert study.sync(body(feedback=[bare])).status_code == 200              # run_uuid and reason may be left out


def test_the_route_is_in_the_api_docs(study):
    paths = study.client.get("/openapi.json").json()["paths"]
    assert "post" in paths["/study/sync"]
    assert {"/recommend", "/health"} <= set(paths)                           # mounting it left the other routes alone


def test_an_empty_sync_is_accepted(study):
    for payload in ({"participant_code": "P07"}, body()):
        response = study.sync(payload)
        assert response.status_code == 200
        assert response.json() == {"accepted_runs": [], "accepted_feedback": []}


def test_runs_and_feedback_are_stored_under_the_right_participant(study):
    a_run, b_run = make_run(), make_run(skills=["Kotlin"])
    a_feedback, b_feedback = make_feedback(a_run["uuid"]), make_feedback(b_run["uuid"], fits=True)
    assert study.sync(body([a_run], [a_feedback], code="P07")).status_code == 200
    assert study.sync(body([b_run], [b_feedback], code="P12")).status_code == 200
    assert [r["uuid"] for r in study.runs(participant_code="P07")] == [a_run["uuid"]]
    assert [r["uuid"] for r in study.runs(participant_code="P12")] == [b_run["uuid"]]
    assert [r["uuid"] for r in study.feedback(participant_code="P07")] == [a_feedback["uuid"]]
    assert [r["uuid"] for r in study.feedback(participant_code="P12")] == [b_feedback["uuid"]]
    assert study.runs(participant_code="P99") == []


def test_one_code_applies_to_every_row_and_the_last_send_wins(study):
    run = make_run()
    study.sync(body([run], [make_feedback(run["uuid"])], code="P07"))
    study.sync(body([run], code="P08"))                                      # a code typed wrongly, then corrected
    assert [r["participant_code"] for r in study.runs()] == ["P08"]
    assert [r["participant_code"] for r in study.feedback()] == ["P07"]      # that row was not re-sent


def test_duplicate_uuids_in_one_request_keep_the_last(study):
    run = make_run()
    again = {**run, "years": 9}
    response = study.sync(body(runs=[run, again]))
    assert response.status_code == 200
    assert response.json()["accepted_runs"] == [run["uuid"], run["uuid"]]    # every row sent is accepted
    (stored,) = study.runs()
    assert stored["years"] == 9


def test_duplicate_feedback_in_one_request_keeps_the_last_and_stays_deleted(study):
    base = make_feedback(None, reason="first")
    later = {**base, "reason": "last", "fits": True}
    for copies in ([base, later], [{**base, "deleted": True}, later], [base, {**later, "deleted": True}],
                   [{**base, "deleted": True}, {**later, "deleted": True}, later]):
        row_uuid = new_uuid()                                                # a fresh row each time round
        copies = [{**c, "uuid": row_uuid} for c in copies]
        response = study.sync(body(feedback=copies))
        assert response.status_code == 200
        assert response.json()["accepted_feedback"] == [row_uuid] * len(copies)    # every copy is acknowledged
        (stored,) = study.feedback(uuid=row_uuid)
        assert stored["reason"] == "last" and stored["fits"] is True         # the last copy's answer
        assert stored["deleted"] is any(c["deleted"] for c in copies)        # deleted anywhere in the request: deleted


class RecordingConnection:
    """Stands in for a connection and keeps the rows each INSERT was given."""
    dialect = sqlite.dialect()

    def __init__(self):
        self.sent = []

    def execute(self, statement, rows):
        self.sent.append(rows)


def test_duplicates_are_merged_before_the_insert():
    """One row per uuid reaches the database, so PostgreSQL never has to touch a row twice in one statement
    (it refuses: "ON CONFLICT DO UPDATE command cannot affect row a second time")."""
    canonical = new_uuid()
    spellings = [canonical, canonical.upper(), canonical.replace("-", "")]
    now = datetime(2026, 10, 13, tzinfo=timezone.utc)
    other = new_uuid()

    conn = RecordingConnection()
    runs = [make_run(uuid=spellings[0], years=1), make_run(uuid=other), make_run(uuid=spellings[1], years=2),
            make_run(uuid=spellings[2], years=3)]
    study_db.upsert_runs(conn, "P07", runs, now)
    (rows,) = conn.sent
    assert [(row["uuid"], row["years"]) for row in rows] == [(canonical, 3), (other, runs[1]["years"])]

    conn = RecordingConnection()
    items = [make_feedback(uuid=spellings[0], deleted=True, reason="a"), make_feedback(uuid=other),
             make_feedback(uuid=spellings[1], deleted=False, reason="b"), make_feedback(uuid=spellings[2], reason="c")]
    study_db.upsert_feedback(conn, "P07", items, now)
    (rows,) = conn.sent
    assert [(row["uuid"], row["deleted"], row["reason"]) for row in rows] == [(canonical, True, "c"), (other, False, items[1]["reason"])]

    conn = RecordingConnection()
    study_db.upsert_runs(conn, "P07", [], now)
    study_db.upsert_feedback(conn, "P07", [], now)
    assert conn.sent == []                                                   # nothing to write: no statement at all


# --- uuid forms ------------------------------------------------------------------------------------------------------

def test_uuid_may_be_hyphenated_or_32_hex_in_any_case_and_is_stored_in_one_form(study):
    canonical = new_uuid()                                                   # 8-4-4-4-12, lower case
    forms = [canonical, canonical.upper(), canonical.replace("-", ""), canonical.replace("-", "").upper()]
    for form in forms:
        response = study.sync(body(runs=[make_run(uuid=form)]))
        assert response.status_code == 200
        assert response.json()["accepted_runs"] == [form]                    # echoed as sent, so the app can match it
    assert [r["uuid"] for r in study.runs()] == [canonical]                  # four sends, one row, canonical form

    feedback = make_feedback(canonical.replace("-", "").upper())             # run_uuid is normalised the same way
    assert study.sync(body(feedback=[feedback])).status_code == 200
    assert study.feedback()[0]["run_uuid"] == canonical


@pytest.mark.parametrize("bad", [
    "", "abc", "not-a-uuid", "{" + new_uuid() + "}", "urn:uuid:" + new_uuid(), new_uuid()[:-1],
    new_uuid() + "0", "g" * 32, new_uuid().replace("-", "", 1),              # braces, urn, 35/37 chars, not hex, 35-char
    "12345678-90ab-cdef-1234-567890abcde-", "1234567-890ab-cdef-1234-567890abcdef",   # hyphens in the wrong place
    "١" * 32, new_uuid() + "\n",                                             # Arabic-Indic digits; trailing newline
])
def test_bad_uuids_are_rejected(study, bad):
    assert study.sync(body(runs=[make_run(uuid=bad)])).status_code == 422
    assert study.sync(body(feedback=[make_feedback(uuid=bad)])).status_code == 422
    assert study.sync(body(feedback=[make_feedback(run_uuid=bad)])).status_code == 422
    assert study.runs() == [] and study.feedback() == []


# --- validation ------------------------------------------------------------------------------------------------------

def bad_bodies():
    """(id, body) pairs that must each get 422."""
    long = "x" * 201
    cases = {
        "code too short": body(code="P1"),
        "code of three digits": body(code="P100"),
        "code too long": body(code="P1234"),
        "code lower case": body(code="p07"),
        "code without P": body(code="07"),
        "code with a letter": body(code="P0A"),
        "code empty": body(code=""),
        "code trailing newline": body(code="P07\n"),
        "code Arabic-Indic digits": body(code="P١٢"),
        "code missing": {"runs": []},
        "code not a string": body(code=7),
        "run unknown family in results": body(runs=[make_run(results=[{"career": "Astronaut", "score": 5}])]),
        "run family wrong case": body(runs=[make_run(results=[{"career": "data/ai", "score": 5}])]),
        "run family missing": body(runs=[make_run(results=[{"score": 5}])]),
        "run score below 0": body(runs=[make_run(results=[{"career": "Data/AI", "score": -0.1}])]),
        "run score above 100": body(runs=[make_run(results=[{"career": "Data/AI", "score": 100.1}])]),
        "run score a string": body(runs=[make_run(results=[{"career": "Data/AI", "score": "64"}])]),
        "run more results than families": body(runs=[make_run(results=[{"career": "Data/AI", "score": 1}] * 7)]),
        "run 301 skills": body(runs=[make_run(skills=[f"Skill {i}" for i in range(301)])]),
        "run skill 201 chars": body(runs=[make_run(skills=[long])]),
        "run skills not a list": body(runs=[make_run(skills="Python")]),
        "run model_version 201 chars": body(runs=[make_run(model_version=long)]),
        "run education 201 chars": body(runs=[make_run(education=long)]),
        "run years -1": body(runs=[make_run(years=-1)]),
        "run years 61": body(runs=[make_run(years=61)]),
        "run years fractional": body(runs=[make_run(years=2.5)]),
        "run years a string": body(runs=[make_run(years="2")]),
        "run created_at negative": body(runs=[make_run(created_at=-1)]),
        "run created_at beyond BIGINT": body(runs=[make_run(created_at=2 ** 63)]),
        "run created_at a string": body(runs=[make_run(created_at="1760000000000")]),
        "run NUL in a skill": body(runs=[make_run(skills=["Py\x00thon"])]),
        "run uuid missing": body(runs=[{k: v for k, v in make_run().items() if k != "uuid"}]),
        "run not an object": body(runs=["nope"]),
        "501 runs": body(runs=[make_run() for _ in range(501)]),
        "feedback unknown family": body(feedback=[make_feedback(career="Astronaut")]),
        "feedback family missing": body(feedback=[{k: v for k, v in make_feedback().items() if k != "career"}]),
        "feedback fits missing": body(feedback=[{k: v for k, v in make_feedback().items() if k != "fits"}]),
        "feedback fits a string": body(feedback=[make_feedback(fits="yes")]),
        "feedback deleted a number": body(feedback=[make_feedback(deleted=1)]),
        "feedback reason 201 chars": body(feedback=[make_feedback(reason=long)]),
        "feedback created_at missing": body(feedback=[{k: v for k, v in make_feedback().items() if k != "created_at"}]),
        "501 feedback": body(feedback=[make_feedback() for _ in range(501)]),
        "runs not a list": {"participant_code": "P07", "runs": "x"},
        "body not an object": ["P07"],
    }
    return list(cases.items())


BAD_BODIES = bad_bodies()


@pytest.mark.parametrize("name,payload", BAD_BODIES, ids=[name for name, _ in BAD_BODIES])
def test_rejects_unknown_family_and_bad_code(study, name, payload):
    response = study.sync(payload)
    assert response.status_code == 422, name
    assert study.runs() == [] and study.feedback() == []


def test_json_the_client_library_cannot_build_is_rejected_too(study):
    """NaN, infinity and lone surrogates are not text a database can store; they must be 422, not a crash."""
    headers = {"X-PathFinder-Key": KEY, "Content-Type": "application/json"}
    run = ('{"uuid": "%s", "created_at": 1, "model_version": "m", "education": "e", "years": 1, "skills": [%s],'
           ' "results": [{"career": "Data/AI", "score": %s}]}')
    for skills, score in (('"Python"', "NaN"), ('"Python"', "Infinity"), ('"Py\\ud800thon"', "5")):
        text = '{"participant_code": "P07", "runs": [' + run % (new_uuid(), skills, score) + ']}'
        assert study.client.post("/study/sync", content=text, headers=headers).status_code == 422, text
    assert study.runs() == []


def test_a_request_with_one_bad_item_stores_nothing(study):
    good_run, good_feedback = make_run(), make_feedback()
    bad = make_feedback(career="Astronaut")
    assert study.sync(body(runs=[good_run], feedback=[good_feedback, bad])).status_code == 422
    assert study.runs() == [] and study.feedback() == []


def test_a_database_failure_rolls_back_the_whole_request(study, monkeypatch):
    def broken(*args, **kwargs):
        raise RuntimeError("database went away")
    monkeypatch.setattr(study_db, "upsert_feedback", broken)
    client = TestClient(serve.app, raise_server_exceptions=False)
    response = client.post("/study/sync", json=body(runs=[make_run()], feedback=[make_feedback()]),
                           headers={"X-PathFinder-Key": KEY})
    assert response.status_code == 500
    assert study.runs() == []                                                # the runs written first were rolled back


def test_an_empty_model_version_and_education_mean_unknown(study):
    """The app sends "" for a run whose model version or education it does not know; that is stored, not refused."""
    run = make_run(model_version="", education="")
    assert study.sync(body(runs=[run])).status_code == 200
    (stored,) = study.runs()
    assert stored["model_version"] == "" and stored["education"] == ""


def test_requests_at_the_limits_are_accepted(study):
    biggest = make_run(skills=["s" * 200] * 300, years=60, model_version="v" * 200, education="e" * 200,
                       results=[{"career": family, "score": score} for family, score in zip(FAMILIES, (0, 100, 50, 1, 99, 0.5))])
    feedback = make_feedback(None, reason="r" * 200)
    assert study.sync(body(runs=[biggest], feedback=[feedback], code="P99")).status_code == 200
    assert study.sync(body(code="P00")).status_code == 200
    zero = make_run(years=0, skills=[], results=[], created_at=0)
    assert study.sync(body(runs=[zero])).status_code == 200
    many = study.sync(body(runs=[make_run() for _ in range(500)], feedback=[make_feedback() for _ in range(500)]))
    assert many.status_code == 200
    assert len(many.json()["accepted_runs"]) == 500 and len(many.json()["accepted_feedback"]) == 500
    assert len(study.runs()) == 502 and len(study.feedback()) == 501         # 500 + biggest + zero; 500 + feedback


def test_every_family_is_accepted_for_career_and_results(study):
    results = [{"career": family, "score": 10} for family in FAMILIES]
    feedback = [make_feedback(career=family) for family in FAMILIES]
    assert study.sync(body(runs=[make_run(results=results)], feedback=feedback)).status_code == 200
    assert sorted(row["career"] for row in study.feedback()) == sorted(FAMILIES)
    assert sorted(study_api.CAREERS) == sorted(serve.CLASSES)                # the validator's list is the model's classes


def test_a_422_does_not_echo_the_input_back(study):
    secret = "SECRET-" + "x" * 300
    response = study.sync(body(runs=[make_run(skills=[secret])]))
    assert response.status_code == 422
    assert "SECRET" not in response.text
    detail = response.json()["detail"]
    assert detail and all(set(d) == {"loc", "msg", "type"} for d in detail)


# --- no logging of keys or bodies --------------------------------------------------------------------------------------

def test_keys_and_bodies_are_never_logged(study, caplog):
    marker = "A-DISTINCTIVE-SKILL-NAME"
    with caplog.at_level(logging.DEBUG):                                     # even with every logger turned all the way up
        study.sync(body(runs=[make_run(skills=[marker])], feedback=[make_feedback(reason=marker)]))      # a 200
        study.sync(body(runs=[make_run(skills=[marker * 30])]))                                          # a 422
        study.sync(body(runs=[make_run(skills=[marker])]), key="WRONG-KEY-MARKER")                       # a 401
    assert marker not in caplog.text
    assert KEY not in caplog.text and "WRONG-KEY-MARKER" not in caplog.text


def test_database_errors_do_not_carry_the_parameters(study):
    """A failed statement's message must not repeat the row (SQLAlchemy shows the first 300 characters of it)."""
    marker = "A-DISTINCTIVE-SKILL-NAME"
    study.sync(body(runs=[make_run()]))                                      # the engine and the tables exist
    row = {"uuid": "u", "participant_code": "P07", "created_at": 1, "model_version": marker, "education": marker,
           "years": 1, "skills": [marker], "results": [], "received_at": "not a date"}    # a date it cannot store
    with study_api.get_engine().begin() as conn:
        with pytest.raises(sa.exc.StatementError) as caught:
            conn.execute(study_db.study_runs.insert(), [row])
    assert "SQL" in str(caught.value) and marker not in str(caught.value)    # hide_parameters is on


# --- the database ------------------------------------------------------------------------------------------------------

def test_tables_are_created_at_startup_when_study_sync_is_configured(study):
    assert not study.db_path.exists()
    with TestClient(serve.app) as client:                                    # entering the context runs the startup
        assert client.get("/health").status_code == 200
    assert study.db_path.exists()
    tables = sa.inspect(study_api.get_engine()).get_table_names()
    assert {"study_runs", "study_feedback"} <= set(tables)


def test_startup_leaves_the_database_alone_without_a_key(study, monkeypatch):
    monkeypatch.delenv("STUDY_API_KEY")
    with TestClient(serve.app) as client:
        assert client.get("/health").status_code == 200
    assert not study.db_path.exists()                                        # a local /recommend run makes no study.db


def test_an_unreachable_database_does_not_stop_the_api_starting(study, monkeypatch, caplog):
    unreachable = study.db_path.parent / "no-such-directory" / "study.db"
    monkeypatch.setenv("DATABASE_URL", f"sqlite:///{unreachable.as_posix()}")
    with caplog.at_level(logging.WARNING):
        with TestClient(serve.app) as client:
            assert client.get("/health").status_code == 200
            assert client.post("/recommend", json={"answers": {}, "years_code": 1}).status_code == 200
    assert "study" in caplog.text.lower()                                    # it says so ...
    assert "no-such-directory" not in caplog.text                            # ... without printing the URL


def test_database_url_defaults_to_study_db_beside_the_code(monkeypatch):
    monkeypatch.delenv("DATABASE_URL", raising=False)
    url = sa.engine.make_url(study_db.database_url())
    assert url.drivername == "sqlite"
    assert os.path.normpath(url.database) == os.path.normpath(os.path.join(ML_DIR, "study.db"))
    monkeypatch.setenv("DATABASE_URL", "sqlite:///elsewhere.db")
    assert study_db.database_url() == "sqlite:///elsewhere.db"
    monkeypatch.setenv("DATABASE_URL", "")                                   # an empty setting is the default too
    assert sa.engine.make_url(study_db.database_url()).database.endswith("study.db")


def test_plain_postgres_urls_use_the_psycopg_3_driver():
    for url in ("postgresql://u:p@localhost:5432/pathfinder?sslmode=require", "postgres://u:p@localhost/pathfinder",
                "postgresql+psycopg://u:p@localhost/pathfinder"):
        engine = study_db.make_engine(url)                                   # lazy: no connection is made
        assert engine.dialect.name == "postgresql" and engine.dialect.driver == "psycopg"
        engine.dispose()


class _StopBeforeConnecting(Exception):
    pass


def _driver_arguments(url):
    """The keyword arguments make_engine(url) hands the database driver, caught before any connection is made."""
    engine = study_db.make_engine(url)
    seen = {}

    @sa.event.listens_for(engine, "do_connect")
    def capture(dialect, connection_record, cargs, cparams):
        seen.update(cparams)
        raise _StopBeforeConnecting

    with pytest.raises(_StopBeforeConnecting):
        engine.connect()
    engine.dispose()
    return seen


def test_only_postgres_connections_get_a_connect_timeout(tmp_path):
    # Azure's firewall drops a blocked client's packets instead of refusing it, and gunicorn kills a worker whose
    # startup takes 30 s. Without a timeout, a blocked database stops the whole API (and /recommend) from starting.
    assert _driver_arguments("postgresql://u:p@localhost:5432/pathfinder?sslmode=require")["connect_timeout"] == 10
    assert "connect_timeout" not in _driver_arguments(f"sqlite:///{(tmp_path / 'study.db').as_posix()}")


@pytest.mark.skipif(not os.environ.get("PATHFINDER_SLOW_TESTS"), reason="slow network test: set PATHFINDER_SLOW_TESTS=1")
def test_a_postgres_server_that_never_answers_gives_up_within_15_seconds():
    engine = study_db.make_engine("postgresql+psycopg://u:p@10.255.255.1:5432/pathfinder")   # non-routable: no reply
    start = time.monotonic()
    with pytest.raises(sa.exc.OperationalError):
        engine.connect()
    engine.dispose()
    assert time.monotonic() - start < 15


def test_upsert_is_on_conflict_do_update_on_both_dialects():
    for dialect in (postgresql.dialect(), sqlite.dialect()):
        for table in (study_db.study_runs, study_db.study_feedback):
            sql = str(study_db.upsert_statement(table, dialect.name).compile(dialect=dialect))
            assert "ON CONFLICT (uuid) DO UPDATE SET" in sql
            assert "received_at = excluded.received_at" in sql
            assert "uuid = excluded.uuid" not in sql                         # the key itself is not rewritten
            if table is study_db.study_feedback:                             # deletion is final: never back to false
                either = {"postgresql": "study_feedback.deleted OR excluded.deleted",
                          "sqlite": "study_feedback.deleted = 1 OR excluded.deleted = 1"}[dialect.name]
                assert f"deleted = ({either})" in sql
            else:
                assert "deleted" not in sql
    with pytest.raises(RuntimeError):
        study_db.upsert_statement(study_db.study_runs, "mysql")


def test_the_tables_have_the_columns_the_contract_names():
    assert [c.name for c in study_db.study_runs.columns] == [
        "uuid", "participant_code", "created_at", "model_version", "education", "years", "skills", "results",
        "received_at"]
    assert [c.name for c in study_db.study_feedback.columns] == [
        "uuid", "participant_code", "run_uuid", "career", "fits", "reason", "created_at", "deleted", "received_at"]
    assert [c.name for c in study_db.study_runs.primary_key] == ["uuid"]
    assert [c.name for c in study_db.study_feedback.primary_key] == ["uuid"]
    assert study_db.study_feedback.c.run_uuid.nullable and study_db.study_feedback.c.reason.nullable
    assert isinstance(study_db.study_runs.c.created_at.type, sa.BigInteger)
    assert isinstance(study_db.study_feedback.c.created_at.type, sa.BigInteger)
