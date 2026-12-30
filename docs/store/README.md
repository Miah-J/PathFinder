# Publishing PathFinder

Two routes: a signed APK on GitHub Releases first, which is free, then Google Play. The files below are for Play. Rules
checked on 24 Dec 2026.

| File | What it is |
|---|---|
| `listing.md` | Name, descriptions, release notes, category, alt texts |
| `declarations.md` | Draft answers: data safety, content rating, target audience, permissions |
| `privacy-policy.html` | The policy page to publish |
| `graphics/` | Icon, feature graphic, eight phone screenshots |

## 1. Your signing key (once)
Android installs an update only if it has the **same app id and the same signing key** as the copy on the phone, and a
higher `versionCode`. The app id is `io.github.miah_j.pathfinder`, and the first public version is 1.0.0 (code 4). Never
change the id after that release, and keep the key for good.

This key signs the APK people install from GitHub, so **nobody can replace it, not even Google**. If it is lost, those
copies can never be updated. The build calls it the upload key; until there is a Play account, it is your only key.

Make the folder and the key. `keytool` asks for a password (it shows nothing as you type) and then for a name, which can
be yours and which anyone can read from the APK:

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

## 2. GitHub Releases
1. Build the APK:

   ```powershell
   .\gradlew assemblePlayRelease
   ```

   With the key set up, the file is `app/build/outputs/apk/play/release/app-play-release.apk`. If the name ends in
   `-unsigned.apk`, the key was not found: do not share it, because Android will not install it.
2. Check the signature:

   ```powershell
   & "$env:LOCALAPPDATA\Android\Sdk\build-tools\36.0.0\apksigner.bat" verify --verbose --print-certs app\build\outputs\apk\play\release\app-play-release.apk
   ```

   It must say `Verifies`. Write down the certificate's SHA-256 digest: it must be the same for every release, and it
   must not say `CN=Android Debug`.
3. Make the checksum, so people can check their download:

   ```powershell
   Get-FileHash -Algorithm SHA256 app\build\outputs\apk\play\release\app-play-release.apk
   ```

4. Attach the APK to the GitHub release, and put the checksum and the certificate digest in its notes. Keep the
   `mapping.txt` from `app/build/outputs/mapping/playRelease` for reading crash reports.
5. Install it on a phone from the release page before telling anyone. The debug copy has a different key, so it cannot
   be updated by this one. With the same app id it would have to be uninstalled first, and its data would go. An older
   "PathFinder dev" copy has another id, so the new app installs beside it and does not carry over its data.

Android is adding developer verification for apps from outside Play, worldwide from 2027
([timeline](https://developer.android.com/developer-verification)). Google has a free
[limited distribution account](https://developer.android.com/developer-verification/guides/limited-distribution) for
students and hobbyists, for up to 50 devices with no fee and no government ID.

## 3. Decide now: can Play update the GitHub copy later?
**Yes, if Play signs with this same key.** By default Play makes a new key of its own for a new app. An app signed with
that key cannot update a GitHub copy: people would have to uninstall it and lose what it holds.

So the choice is **Google's "Provide a copy of your app signing key"**, on the Play app signing page under "Change key".
It must be done before the first release to open testing or production
([Play App Signing](https://support.google.com/googleplay/android-developer/answer/9842756)). To keep it possible, use
one key and the final app id from the first GitHub release on, and give every new release, on either route, a higher
`versionCode`. Google then recommends a second, separate key for uploads, which it can reset if you lose it.

## 4. The bundle for Play
```powershell
.\gradlew bundlePlayRelease
```

```powershell
python tools/check_play_bundle.py
```

The bundle is `app/build/outputs/bundle/playRelease/app-play-release.aab`, signed when the key is set up and unsigned
otherwise. The check reads it and fails on an unexpected permission, a debug build, study code or a key inside, or a
missing R8 mapping. Raise `versionCode` for every upload: Play refuses a number it has seen.

## 5. Privacy policy address
Play needs a public web page, not a PDF. The simplest way is GitHub Pages: in the repository's settings, open Pages and
publish the `docs` folder of `main`. The address is then
`https://miah-j.github.io/PathFinder/store/privacy-policy.html`. Everything else in `docs` gets a public address too; it
is already public in the repository.

## 6. Play Console
1. Create a personal developer account: a one-time fee of US$25, an identity check, and a contact email and phone. Play
   shows your legal name, country and developer email to everyone
   ([what is shown](https://support.google.com/googleplay/android-developer/answer/13628312)).
2. Create the app and fill in the listing and the declarations.
3. On the Play app signing page, provide your own key as section 3 says, then upload the bundle to a **closed test**. New personal accounts need at least **12 testers who stay opted in for 14 days
   in a row** before they may apply for production
   ([rule](https://support.google.com/googleplay/android-developer/answer/14151465)). Invite about 20, since anyone who
   leaves stops counting, and write down what they say: the application asks how you tested and what you changed.
4. Apply for production. Google usually answers within 7 days.

Also checked: new apps must target Android 16, API 36, and this one does
([rule](https://support.google.com/googleplay/android-developer/answer/11926878)). Android's new developer verification
is done through the same Play Console account, which registers nearly all Play apps by itself
([guide](https://developer.android.com/developer-verification/guides)).
