# Installing Amiro TV on the TCL 43P7K (Google TV)

About 5 minutes, once. After this, Amiro TV checks for new versions itself and offers to install them.

## 1. Turn on Developer options

1. On the TV, open **Settings > System > About**.
2. Scroll to **Android TV OS build** and press OK on it **7 times**, until the TV says "You are now a developer".

## 2. Install the Downloader app

1. Open the **Google Play Store** on the TV.
2. Search for **Downloader** (by AFTVnews) and install it.

## 3. Allow Downloader to install apps

1. Open **Settings > Apps > Security & restrictions > Unknown sources**.
2. Turn **Downloader** on.

## 4. Download and install Amiro TV

1. Open **Downloader**.
2. In the address box, type the release address you were given (for example the `amiro-tv-1.0.0.apk` link from the GitHub release page) and press **Go**.
3. When the download finishes, choose **Install**, then **Done**.
4. Downloader offers to delete the install file. Choose **Delete**; it is no longer needed.

## 5. Open Amiro TV

Open **Apps** on the Google TV home screen and choose **Amiro TV**. To keep it on the home screen, long-press it and choose **Add to favourites**.

When Amiro TV offers an update and asks for permission to install apps, open the settings page it shows, turn **Amiro TV** on, go back, and choose **Settings > Check for updates** in Amiro TV.

## Optional: keep the video engine up to date

Open the Play Store, search for **Android System WebView**, and choose **Update** if offered. Amiro TV uses it to show websites.

## Troubleshooting

| Problem | What to do |
|---|---|
| "App not installed" | An older Amiro TV signed with a different key is installed. Uninstall it (Settings > Apps > Amiro TV > Uninstall), then install again. Your sites and lists are reset. |
| Downloader says the download failed | Check the TV is online and the address is typed exactly. Release links must be public; a private GitHub link will not download. |
| The remote does nothing on a site | Press **Menu** to show the top bar, then try **Pointer** mode. Press Menu twice quickly to switch Pointer on or off. |
| A site will not play while ad blocking is on | Long-press the site tile, choose **Edit**, set **Ad blocking: Relaxed**, then Save. |
| "Blocked a jump to …" appears | A page tried to send you to another website. If you wanted to go there, press Menu and choose **Allow once** or **Always allow**. |
