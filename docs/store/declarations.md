# Draft answers for Play Console's declarations

Checked on 23 Dec 2026 against the merged manifest of the play release and Google's help pages. Answer them again if the
app ever gains an internet permission, a library that sends data, ads or accounts. The person who signs in to Play
Console is responsible for the answers, so read them before you submit.

## Data safety
[Google's guide](https://support.google.com/googleplay/android-developer/answer/10787469). The form is required for a
closed test too, even when nothing is collected.

| Question | Answer | Why |
|---|---|---|
| Does your app collect or share any of the required user data types? | No | "Collect" means sending data off the phone. The app has no internet permission; matching runs on the phone |
| Android backup | Not declared | The copy goes to the user's own Google account by their phone's setting, and the developer cannot reach it |
| Guides that open in the browser | Not declared | They leave the app; the browser and the site have their own policies |
| Sharing a summary | Not declared | The user starts it and picks where it goes |
| Account creation | The app has no accounts | |
| Can users ask for their data to be deleted? | If asked: yes, in the app | Profile, Privacy and your data, Delete everything |

Play then shows "No data collected" and "No data shared with third parties".

## App content
| Section | Answer |
|---|---|
| Privacy policy | The public address of `privacy-policy.html` |
| Ads | No, the app has no ads |
| App access | All functionality is available without special access |
| Government app, financial features, health features | None |
| News app | No |
| Advertising ID | No. The merged manifest has no `AD_ID` permission |

## Content rating (IARC)
[Google's guide](https://support.google.com/googleplay/android-developer/answer/9859655). Category: a utility,
productivity or other app, not a game.

| Topic | Answer |
|---|---|
| Violence, fear, sexual content, language, drugs, gambling | No |
| Users can talk to each other or share content inside the app | No |
| Shares the user's location with others | No |
| Digital purchases | No |
| Is it a web browser or search engine? | No |

Expect the lowest rating everywhere ("Everyone", PEGI 3). The rating boards decide it, not this page.

## Target audience
[Google's guide](https://support.google.com/googleplay/android-developer/answer/9867159). Choose **18 and over** only.
The app is for university students and people starting out in tech. Google counts every younger group, 16-17 included, as
children in some countries, which brings the Families policy. Leave "Restrict minor access" off: nothing in the app is
unsafe for a younger student who finds it. "Could the listing appeal to children?" No.

## Permissions in the bundle
| Permission | Why |
|---|---|
| `ACCESS_NETWORK_STATE` | Tells whether the phone has a connection. Granted without asking; it cannot send anything |
| `<id>.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` | Added by AndroidX to protect the app's own messages |

`INTERNET`, and the three that WorkManager would bring, are removed in `app/src/play/AndroidManifest.xml`, and
`PlayFlavourTest` fails if a library adds any other.
