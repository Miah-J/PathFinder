# Publishing PathFinder on Google Play

Everything Play Console asks for, and the steps in order. Rules checked on 23 Dec 2026.

| File | What it is |
|---|---|
| `listing.md` | Name, descriptions, release notes, category, alt texts |
| `declarations.md` | Draft answers: data safety, content rating, target audience, permissions |
| `privacy-policy.html` | The policy page to publish |
| `graphics/` | Icon, feature graphic, eight phone screenshots |

## 1. Upload key (once)
Google keeps the key that signs the app people install and signs every download with it (Play App Signing). You sign
what you upload with your own upload key, and if you lose it Google can replace it, so the app is never locked out.

Make the folder and the key. `keytool` asks for a password (it shows nothing as you type) and then for a name, which can be yours:

```powershell
New-Item -ItemType Directory -Force "$env:USERPROFILE\.pathfinder"
```

```powershell
& "$env:USERPROFILE\.jdks\jbr-21.0.11\bin\keytool.exe" -genkeypair -v -keystore "$env:USERPROFILE\.pathfinder\upload-key.jks" -alias upload -keyalg RSA -keysize 4096 -validity 10000
```

Then make `upload-key.properties` in the same folder with a text editor. Use forward slashes in the path. The two
passwords are the same one, because `keytool` keeps a single password in this kind of file:

```
storeFile=C:/Users/<you>/.pathfinder/upload-key.jks
storePassword=<your password>
keyAlias=upload
keyPassword=<your password>
```

Keep a copy of the `.jks` file and the password somewhere else, such as a password manager. Neither belongs in the
repository. To keep the properties file elsewhere, set `PATHFINDER_UPLOAD_PROPERTIES` to its path. A build server can use
`PATHFINDER_UPLOAD_STORE_FILE`, `..._STORE_PASSWORD`, `..._KEY_ALIAS` and `..._KEY_PASSWORD` instead.

## 2. The bundle
```powershell
.\gradlew bundlePlayRelease
```

```powershell
python tools/check_play_bundle.py
```

The bundle is `app/build/outputs/bundle/playRelease/app-play-release.aab`, signed when the key is set up and unsigned
otherwise. The check reads it and fails on an unexpected permission, a debug build, study code or a key inside, or a
missing R8 mapping. Raise `versionCode` for every upload: Play refuses a number it has seen.

## 3. Privacy policy address
Play needs a public web page, not a PDF. The simplest way is GitHub Pages: in the repository's settings, open Pages and
publish the `docs` folder of `main`. The address is then
`https://miah-j.github.io/PathFinder/store/privacy-policy.html`. Everything else in `docs` gets a public address too; it
is already public in the repository.

## 4. Play Console
1. Create a personal developer account: a one-time fee of US$25, an identity check, and a contact email and phone. Play
   shows your legal name, country and developer email to everyone
   ([what is shown](https://support.google.com/googleplay/android-developer/answer/13628312)).
2. Create the app and fill in the listing and the declarations.
3. Upload the bundle to a **closed test**. New personal accounts need at least **12 testers who stay opted in for 14 days
   in a row** before they may apply for production
   ([rule](https://support.google.com/googleplay/android-developer/answer/14151465)). Invite about 20, since anyone who
   leaves stops counting, and write down what they say: the application asks how you tested and what you changed.
4. Apply for production. Google usually answers within 7 days.

Also checked: new apps must target Android 16, API 36, and this one does
([rule](https://support.google.com/googleplay/android-developer/answer/11926878)). Android's new developer verification
is done through the same Play Console account, and apps on Play are registered for you
([guide](https://developer.android.com/developer-verification/guides)).
