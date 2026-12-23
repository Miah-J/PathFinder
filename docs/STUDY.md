# The student study

The study is over and I am not looking for participants. This page records how it was designed and how the study
version of the app shares data. It has no results in it.

<p>
  <img src="readme/study-matches.png" width="200" alt="Study version, Matches with Data and AI as the closest match at 36 percent">
  <img src="readme/study-career-family.png" width="200" alt="Study version, Career family page for Data and AI with its common roles">
  <img src="readme/study-saved.png" width="200" alt="Study version, Saved with one saved family and the timeline of runs">
</p>

The second phase of the project was designed to ask 20 to 30 Strathmore computing students whether their recommendations
feel right.
Only participants share anything. A participant enters a study code (`P01` to `P30`; `P00` is the test code) on the
Profile screen, and from then on their runs and "Does this match feel right?" answers are sent in the background to
the API's `POST /study/sync` and stored under that code. Nothing made before joining, and nothing from anyone without a
code, leaves the phone. Names and contact details are never sent. The contract is in
[ML_PIPELINE.md](ML_PIPELINE.md), section 7, "Study sync". On a phone outside the study, every answer stays
in the Room table `feedback`, which you can read with Android Studio's Database Inspector.

## The study key

Only a study build made with the study key shows the study card on Profile. The key is the `STUDY_API_KEY` environment
variable of the Render web service (Render dashboard, the service's Environment tab). Copy it into `local.properties`
as `pathfinder.studyKey=<key>`. The command below reads the old key from the Azure backup instead (Git Bash, after
`az login`):

```bash
printf '\npathfinder.studyKey=%s\n' "$(az webapp config appsettings list -g pathfinder-rg -n pathfinder-api-ke --query "[?name=='STUDY_API_KEY'].value" -o tsv)" >> local.properties
```

Remove any older `pathfinder.studyKey` line first. Never commit the key or paste it anywhere else, and take the line
out again once the participant APK is built, so later builds don't carry it by accident. To try the sync against a
local server, run the API with `STUDY_API_KEY=local-test-key` and set both `pathfinder.apiBaseUrl` and
`pathfinder.studyKey=local-test-key`.

Be clear about what the key protects. It is compiled into the participant APK, so anyone who has the file can read it
and write rows under any code. It keeps out people who never had the APK, nothing more. So don't share the APK beyond
the sessions, rotate the key after the pilot and after the study (change the Render setting outside a session, then
rebuild; an APK with the old key gets HTTP 401 and stops syncing), and when cleaning the data, set aside any row whose
`received_at` falls outside the session times.

## Running a study session

Before the session, build the participant APK with the key (`./gradlew assembleStudyDebug`, which writes
`app/build/outputs/apk/study/debug/`) and check it end to end. A wrong key fails quietly: the
phone just keeps retrying, so you would not notice during a session. Install that exact APK on a test phone, join with
`P00`, build a profile, open a family and answer the feedback question. Then open the database to your own IP and look
for the `P00` rows with the "who has synced" query (both are in [ml/README.md](../ml/README.md), "Read the study data" and
"Study sync"). Delete the test rows afterwards, one statement per table, reading the code in each `WHERE` before you run
it:

```sql
DELETE FROM study_feedback WHERE participant_code = 'P00';
DELETE FROM study_runs WHERE participant_code = 'P00';
```

With each participant:

1. Join first. On Profile, tap **Enter study code**, type the code and tap **Join study**. Runs and answers made
   before joining are never shared, so a returning user joins before they update anything.
2. Then use the app as normal. Build the profile (or tap **Update my matches** on Profile), look at the matches,
   open families and answer "Does this match feel right?". Each run and answer is saved on the phone and sent in the
   background.
3. Keep the phone online. Answers made offline wait and go out once the phone reconnects. If online attempts keep
   failing, for example during a server outage or behind a Wi-Fi sign-in page, the phone waits longer before each
   retry, up to 5 hours, and reopening the app doesn't shorten that.
4. Check before they leave. Give the phone a minute online. Profile's study card says "Everything is sent to the
   PathFinder team" once nothing is waiting, or something like "1 answer waiting to send". The database is the final
   check: look for their code in the "who has synced" query and their answers in the feedback query. If rows are
   missing, tap **Stop sharing**, then **Enter study code** and join again with the same code. That cancels the waiting
   retry and sends straight away, and the rows made under that code are still on the phone until the server accepts
   them.

After the sessions, read the rows in the Render PostgreSQL database, using the external connection string from the
Render dashboard. Rows from before the move to Render are in the Azure database, which only accepts connections from
Azure, so open its firewall to your own IP for that check and close it again afterwards (commands in
[ml/README.md](../ml/README.md)). Delete any leftover `P00` rows with the statements above. Before analysing, read
"Analysing the feedback" in the same file: a student who stopped sharing right after changing an answer can leave the
earlier answer on the server.
