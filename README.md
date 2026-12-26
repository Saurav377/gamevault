# GameVault

GameVault is an ASP.NET Core web app with a separate native Android client in `android/`.

## Native Android app

The Android app uses Jetpack Compose for its mobile interface and Room/SQLite for the personal library. RAWG search and trending requests are made online; adding a game fetches its full RAWG details and saves the metadata and personal collection fields on the device.

1. Open the `android` folder in Android Studio (or use a machine with the Android SDK and Gradle installed).
2. Create `.env` in the repository root and add your RAWG API key:

   ```properties
   RAWG_API_KEY=your_rawg_api_key
   ```

3. Run the website with `dotnet run`, or sync Gradle and run the Android `app` configuration on a device or emulator.

`.env` and `android/local.properties` are ignored by Git. Both the website and Android build read the key from `.env`; RAWG is required for online discovery, while the Android library remains available from Room on the device.
