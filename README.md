# Dice Shake Test – Android

A native Android camera-motion demo. It displays a live camera preview, samples image brightness at low resolution during a five-second test, reports a simple frame-difference movement score, and shows an entertainment-only random guess with equal 1/6 baseline probabilities.

## Scientific limitation
A camera cannot see the die face through an opaque cup. Cup movement patterns do not reveal a reliable final face for an ordinary fair die. The displayed guess is random and is not generated from the motion score. Do not use it for betting or decisions.

## Build an APK without Android Studio
1. Create a new empty GitHub repository.
2. Upload the contents of this folder to the repository (keep the `.github/workflows/build-apk.yml` file).
3. Open the repository's **Actions** tab and select **Build Android APK**.
4. Click **Run workflow**. When it finishes, open the run and download the `DiceShakeTest-debug-apk` artifact.
5. Extract the ZIP and install `app-debug.apk` on your Android phone. You may need to allow installation from your browser or file manager.

The generated debug APK is suitable for personal testing, not Play Store publication.
