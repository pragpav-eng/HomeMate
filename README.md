# HomeMate

Shared home management for rented houses, flats and PGs.

- `android/`: Kotlin app (Jetpack Compose)
- `api/`: Fastify + MongoDB server
- `docs/`: [design](docs/design.md) and [launch checklist](docs/launch-checklist.md)

## Run on your phone

1. Start the server (keep this terminal open):

       cd api
       pnpm install
       cp -n .env.example .env
       # first time only: set JWT_SECRET in .env (openssl rand -hex 32)
       pnpm run db
       pnpm run dev

2. On the phone, turn on **Developer options → USB debugging**, connect it by
   USB and tap **Allow**.
3. Let the phone reach the server over the cable (repeat after reconnecting):

       ~/Library/Android/sdk/platform-tools/adb reverse tcp:3000 tcp:3000

4. In Android Studio, open the `android` folder, wait for sync, pick your phone
   and press **Run**.

## Checks

    cd api && pnpm run typecheck && pnpm run lint && pnpm test
    cd android && ./gradlew assembleDebug testDebugUnitTest lintDebug
