# Privacy policy

_Last updated: 2026-12-29 (added: the QR code scanner of Google Play services)_

TV Favorites keeps a list of shows and movies you saved, on your phone and the TV it is paired
with. The app itself has no account, no analytics, no advertising and no crash reporting.

## What is stored, and where

- **Your favorites** (title, description, picture links, the link you shared, the streaming
  service), **per-service settings** (which TV app opens a service, a link
  pattern) and **the order of the services**:
  - on a phone that isn't paired: in a file on the phone only;
  - on a TV, from its first start (so its pairing code is ready), and on a phone once it is paired
    with a TV: in Google Firebase (Cloud Firestore, region `europe-west1`,
    Belgium), in a "household" that only the paired devices can read or change. Each device signs
    in to Firebase anonymously; no name, e-mail address or Google account is involved.
- **On each device only**: which household it belongs to and the ids of the TV's home screen rows.
- **Backed up by Android** (to your Google account, if you turned that on, and when moving to a new
  phone): only your appearance settings and whether the list is grouped by service.

## Permissions

- **Internet and network state**: to read shared pages and the shared list.
- **TV home screen rows** (`READ_EPG_DATA`, `WRITE_EPG_DATA`, Android TV only): to write the app's
  own rows and tiles on the home screen. The app reads and changes only its own rows, never the TV
  guide or other apps' rows.
- **Run at startup** (`RECEIVE_BOOT_COMPLETED`, used on Android TV only): so the hourly refresh of
  those rows keeps going after the TV restarts. The app reads nothing at startup; it only lets
  Android keep its scheduled refresh.
- **Read Google service configuration** (`READ_GSERVICES`): added by Google's own library for the
  anonymous Firebase sign-in. The app itself doesn't use it.

Anyone who scans the TV's pairing code can see and change the list. Scan it only with your own
phones.

## Which services the app contacts

- **The page you share** (for example `vrt.be` or `netflix.com`), when you add it or tap "Look up
  again", to read its title, description and picture. The app asks for it as a link preview and,
  if that says too little, as a browser would; it follows the site's redirects, and when a cookie
  wall answers it also asks for the page that wall leads back to. At most four requests, 25
  seconds in all, without cookies.
- **Google Firebase**, for the anonymous sign-in and the shared list.
- **Google Play services' code scanner**, on the phone, only while you scan a TV's code. The picture
  is read on the phone and the app only gets the code. Google may collect technical data about the
  use of its scanner (such as the kind of device and errors), under Google's own privacy policy.
- **Picture hosts** of the streaming services, to show their pictures.
- **The Nuvio add-on** (`tvfavorites.wim.to`, Cloudflare), only if you add
  its address in Nuvio. Nuvio then asks the add-on for your list; the add-on reads it from
  Firebase as a member of your household (it joins with the key in the address) and answers with
  the titles, descriptions, pictures and links. It keeps nothing but its own anonymous sign-in.
  To stop misuse, Cloudflare counts the requests per IP address for a minute.
  The address holds the same key as the TV's pairing code, so anyone with the address can see
  and change the list, and the address never changes. The add-on checks that key on every request. The add-on and Nuvio
  are optional; the apps work without them.

## Removing your data

- On a phone that isn't paired: uninstall the app. The list was only on the phone.
- A shared list: Settings › Delete all favorites (on the phone or the TV) removes every favorite
  from Firebase, for all connected devices. Deleting favorites one by one does the same.
  Disconnecting a phone (Settings › Disconnect from TV) or uninstalling the app on the phone or
  the TV does not: the list stays in Firebase for the other devices, and stays there when no
  device uses it anymore.
- What is left of an emptied household (its key, the choice of app per service and the anonymous
  sign-ins of its devices) can be removed by the developer on request. Don't post the pairing code
  or the Nuvio address in the request: they give access to the list.

Questions: open an issue in this repository.
