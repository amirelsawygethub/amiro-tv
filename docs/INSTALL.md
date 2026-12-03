# Installing Amiro TV on the TCL 43P7K

This takes about 10 minutes and is done once. After that, Amiro TV updates itself (you only confirm).

You need the TV connected to the internet and the TV remote.

## 1. Turn on Developer Mode

1. On the TV, open **Settings** (gear icon, top right of the Home screen).
2. Go to **System**, then **About**.
3. Scroll down to **Android TV OS build** and press **OK** on it **7 times**.
4. The TV says "You are now a developer". You may be asked for the TV's PIN.

## 2. Install the Downloader app

1. Open the **Google Play Store** on the TV (Home screen, **Apps**, **Search for apps**).
2. Search for **Downloader** (by AFTVnews, orange icon) and install it.

## 3. Allow Downloader to install apps

1. Open **Settings**, then **Apps**, then **Security & restrictions**, then **Unknown sources**.
2. Turn **Downloader** on.

(On some firmware versions the path is **Settings > Privacy > Security & restrictions > Unknown sources**.)

## 4. Download and install Amiro TV

1. Open **Downloader**. Allow it to access files if asked.
2. In the address box, type exactly:

   `https://github.com/amirelsawygethub/amiro-tv/releases/latest/download/amiro-tv.apk`

3. Press **Go**. The download takes under a minute.
4. When Android asks "Do you want to install this application?", choose **Install**.
   If Google Play Protect shows a warning, choose **More details**, then **Install anyway**.
5. Choose **Done** (not Open), then **Delete** in Downloader to remove the installer file.

## 5. Open Amiro TV

Amiro TV now appears in **Apps** (and can be moved to the Favourites row on the Home screen: long-press OK on it, then **Move**).

On first launch you will see **cno.to** and **ok.ru** under **Your Sites**.

## Optional but recommended

- Update **Android System WebView** and **Google Chrome** in the Play Store (search for each, press **Update** if shown). Amiro TV uses this engine to show websites.

## Updates

Amiro TV checks for a new version once a day. When one is available it offers **Install now**.
The first time, Android asks you to allow Amiro TV to install apps: switch it on, press Back, and choose **Check for updates** in Amiro TV's Settings.

## If something goes wrong

| Problem | What to do |
|---|---|
| "App not installed" | An older test copy with a different signature is installed. Uninstall Amiro TV (Settings > Apps > Amiro TV > Uninstall), then install again. |
| Downloader says the download failed | Check the address letter by letter. Try again; GitHub is occasionally slow. |
| The address is too long to type | Use the USB method: copy `amiro-tv.apk` to a USB stick on a computer, plug it into the TV, open it with a file manager app (e.g. **File Commander** from the Play Store) and install. |
| A site shows only a black screen or says to disable the ad blocker | In Amiro TV, hold **OK** (or press **Menu**) on that site's tile, choose **Edit**, set **Ad blocking** to **Relaxed**, and Save. |

## Note on future Android rules

Google has announced that, from 2026 onwards in some countries and later worldwide, apps installed outside the Play Store must come from a developer registered with Google. If that rule reaches TVs in Egypt, Amiro TV's developer account must be registered before new versions can be installed. Versions already installed keep working.
