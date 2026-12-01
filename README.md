# Animal-Vet-App
This App will provide information on select animals and include images and details regarding the habbit of each, it will also provide a map provide the location of nearby vets and allow users to gather information regarding that specific vet clinic.

The Vet map lets you manually save vet locations: tap the map to add a pin with
a name, optional description and optional HTTPS image URL. Tap a pin to show
its details in the selected placemark panel; use the panel to edit its details,
move it or remove it. Existing pins without a description or image remain
available. The location picker opens at the
pin's saved position. Pins are stored in the account backup. Map tiles require an
internet connection and are provided by OpenStreetMap; the app does not
automatically discover nearby vets.
Saved vets use green cross pins, while the location being edited uses a blue
target pin and shows the vet's name in the picker.

## Architecture

The animal list uses Model-View-Presenter (MVP): `AnimalListActivity` implements
`AnimalListView` and only binds Android widgets, navigation, and user messages;
`AnimalListPresenter` owns list filtering and delete/undo decisions; and
`AnimalRepository` supplies animal data. The presenter receives its view and
repository through its constructor so its behavior can be tested without an
Android UI.

The Material DayNight theme follows the device's system appearance setting. The
animal placeholder is used for the launcher icon and launch splash screen, and
Activities use matching slide transitions when opening and closing.

## Firebase setup

The app uses Firebase Authentication (email/password, with a separate display
username) and Firebase Cloud Storage. To connect your existing project:

1. Register an Android app with package name `com.example.animals_vet_app` in
   the Firebase console. Download its `google-services.json` and place it at
   `app/google-services.json`. It is ignored by Git. Rebuild the app after
   adding or changing the file.
2. In Authentication > Sign-in method, enable **Email/Password**.
3. Ensure Cloud Storage is enabled and that `google-services.json` specifies
   the bucket you intend to use. Apply the rules in `storage.rules` to that
   bucket using the Firebase console or Firebase CLI. These rules restrict
   `/users/<Firebase UID>/data.json` to the signed-in owner. Configure any
   other bucket rules deliberately; these rules deny all other paths.
4. Use a device or emulator with Google Play services and an internet
   connection. Cloud Storage may require an eligible Firebase billing plan.

No service-account key or password needs to be added to the app or shared.
If the configuration file is absent, the app builds but displays a setup
message instead of presenting a functional login.

## Data and backup behavior

Animal records and manually added vet pins are saved together as JSON in
app-private storage, separately per Firebase account. Changes are uploaded
automatically to the account's Cloud Storage object; the home screen shows
the backup status and offers a retry button. A pending local backup is
retried on sign-in or on returning to the home screen. Existing on-device vet
pins are imported into the first account opened on that device. New accounts
start with the sample animals. Animal and vet images are stored as URLs, not
uploaded image files.

Use **one device at a time** for an account: each upload replaces the entire
cloud snapshot, and concurrent or offline edits on different devices are not
merged and can overwrite one another. Wait for the backup to complete before
switching devices. If an upload is pending, the local data remains available
when the same account signs in again on that device; uninstalling the app or
clearing its data removes that local copy. When no local copy exists, an
internet connection is required to load the account. Previously signed-in
accounts may use a local copy if the cloud cannot be reached, but must
reconnect and retry backup to send changes. Backups have a 5 MiB limit.
