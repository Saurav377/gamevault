# GameVault

GameVault is an ASP.NET Core web app with a separate native Android client in `android/`.

## Native Android app

The Android app uses Jetpack Compose for its mobile interface and Room/SQLite for the personal library. RAWG search and trending requests are made online; adding a game fetches its full RAWG details and saves the metadata and personal collection fields on the device.

1. Open the `android` folder in Android Studio (or use a machine with the Android SDK and Gradle installed).
2. Create `android/local.properties` and add your RAWG API key:

   ```properties
   RAWG_API_KEY=your_rawg_api_key
   ```

3. Sync Gradle and run the `app` configuration on an Android device or emulator.

`local.properties` is ignored by Git. The API key is required for Discover; the local library remains available from Room on the device.
