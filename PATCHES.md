# Patch details

How each patch works, and its settings (under **Settings → rif patches** in the patched app). For a summary, see the [README](README.md).

All patches target **rif is fun 5.6.22**. rif is R8-obfuscated, and the free (`com.andrewshu.android.reddit`) and golden platinum (`com.andrewshu.android.redditdonation`) builds are obfuscated independently: same code, different class and member names. Patches find their targets by shape (signatures, strings, call patterns) or through the per-build symbol table `RIF_BUILDS` in `patches/src/main/kotlin/app/revanced/patches/rif/shared/Rif.kt`.

## Inline comment images

Shows images, GIFs, videos, tables, and polls in comments and text posts inline.

With Patcheddit's *Inline media* patched in too, this patch shows only tables and polls, and leaves images and videos to Patcheddit; its settings then have only *Inline tables*, *Scroll wide tables*, *Hide poll links* and the long press ones. This is decided when patching: switching Patcheddit's Inline media off in its settings doesn't bring this patch's images back.

**Polls**

- rif doesn't know Reddit polls: a poll post showed only its text and a "View Poll" link, which opened rif's browser and bounced straight back to the post. Now the post's page shows the poll under its text: the number of votes, when it ends (or that it has ended) and an empty bar per option. Once Reddit shares the results (the poll has ended, or you voted), each bar fills, with the option's percentage and vote count, and your own vote gets a ✓. Once the poll has ended, the winning option (or options, on a tie) is in bold with a stronger bar. While the poll is open and you haven't voted, a last line reads "Tap to vote (open in browser)".
- Read-only: voting isn't possible from rif. Tap the poll to open it in your default browser (never rif's own, which would bounce back to the post), to vote or see the results there. Back in rif, the poll is loaded again, so your vote shows.
- The browser opens the post at `reddit.com/R/<subreddit>/comments/<id>/`: Reddit's own `/poll/` link redirects to a post address rif claims, and browsers such as Firefox hand that back to rif. This relies on Reddit serving the capitalised `/R/` address (checked November 2026).
- The "View Poll" link is hidden while the poll shows (setting *Hide poll links*). Off: it reads "View Poll in Browser" and opens the poll in the browser too. If the poll can't be loaded, the link stays.
- The poll comes with the post rif loads anyway, so opening one makes no extra request; returning from the browser makes one small request.
- Polls are always shown.

**Tables**

- A markdown table is drawn in place of rif's "[View formatted table]" link and its plain-text cells: thin borders, bold header row, left/center/right alignment, links in cells (tap one to open it like any link). A table wider than the comment scrolls sideways (drag it; a fade shows which side has more): columns keep their width, words are never broken, and one very long cell wraps once its column is about screen wide. With *Scroll wide tables* off, columns shrink to fit instead and long words break. Tap the table anywhere else to open rif's zoomable popup.
- Works with Inline images off. Settings: *Inline tables*, *Scroll wide tables*.

**Images**

- Direct image links (i.redd.it, preview.redd.it, `.jpg` `.png` `.webp` `.gif` …), animated **GIFs and WebP**, **Giphy** (by id), and common hosts resolved through their `og:image` tag (imgur pages, reddit galleries, redgifs, gfycat, Tenor, imgflip).
- Bare links, and Reddit-app `[gif]` markers, are replaced by the image (setting *Hide bare image links*; off: the link text stays and the image goes on the line below). `[text](url)` links keep their text, with the image on the line below.
- Multi-image **imgur albums** (listed through imgur's API with rif's client ID) show an "n/x" badge and ◀ ▶ buttons: tap the left or right third of the image to cycle through the album, or the middle to open it in rif's album viewer.
- Images shrink to fit indented replies.
- Long pressing an image, video or table selects its comment, like tapping the comment's text (only the kinds that are switched on).

**Videos**

- Comment videos (`reddit.com/link/…/video/…/player`), v.redd.it links, and imgur `.gifv`/`.mp4` play inline, muted and looping (or tap-to-play). A bare video link is replaced by the video (setting *Hide bare video links*; off: the link text stays and the video goes on the line below); `[text](url)` links keep their text.
- A thin progress line over the bottom edge of a video that has started shows how far it is, while its controls are hidden (setting *Video progress bar*). With the new controls it is also their seek bar, so it shows whenever they do.
- Reddit videos are read from their DASH manifest: the largest rendition up to 480p plays inline, the smallest supplies the still frame, and the separate sound file plays alongside (kept in sync) once unmuted.
- Tap a video for controls, tap again to hide them. With *New player controls* (on by default) they are round buttons over the video: play/pause (replay at the end) in the middle; mute, loop (on by default) and full screen bottom right; the time bottom left; share, copy and hide top right. Drag anywhere along the bar at the bottom edge to seek: the position moves by the distance dragged. On small videos, what doesn't fit is left out (first the times, then loop; share and copy before hide).
- With *New player controls* off, the controls are like rif's own player's, built from rif's own icons and colors: back to start, play/pause, repeat (on by default), sound, seek, and full screen, plus a hide button at the top right.
- Full screen opens rif's player at the same position, repeat and sound settings.
- The video is drawn by a `TextureView` laid over the space the text reserves for it, in the frame rif wraps comment and post bodies in. Players are released while scrolled away or while rif is hidden (e.g. the phone is locked), and restored where they were.

**Tap to show, and hide**

- With *Tap media links to show them inline* on, tapping an image or video link whose kind is switched off shows it inline, in comments and post bodies (not in feed previews). A link that turns out not to be media opens as usual.
- Buttons on inline media (setting *Inline media buttons*):
  - *Tap media* (default): tapping an inline image or album, in a comment or a post body, shows four round buttons, like those of the new player controls, inside its corners instead of opening rif's link popup: hide (top right), open (bottom right), and share and copy (bottom left). Open, share and copy do what GO, SHARE and COPY do in the popup. The buttons stay until that image or other media is tapped, or the image scrolls off screen. Nothing moves when they appear. An album's arrows keep working, and its counter moves aside for the hide button. An image the four buttons don't fit in opens the popup. A video's share, copy and hide buttons come with its controls (hide only, with the classic controls).
  - *Selected comment*: the images, videos and albums of the selected comment have a hide button inside their top-right corner (not in post bodies), and a tap on an image opens rif's popup. An album's counter moves aside here too. A video's controls show its buttons in post bodies too. With the classic controls, on a video too low to hold both, the hide button is away while the controls show.
  - *Off*: no buttons; a tap on an image opens rif's popup.
  - With *No buttons on small media* (on by default), media shown under about 64 dp wide or high, such as emoji, gets no buttons and opens the popup.
- Hiding media puts its link back; tap the link to show it again, without reloading. Hidden media stays hidden while scrolling, until the comments are reloaded. Hiding a video stops it.

Settings, in order: *Inline images*, *Hide bare image links*, *Inline album navigation* (off: no arrows, an album works like a single image), *Inline videos*, *Autoplay inline videos*, *Hide bare video links*, *Video progress bar*, *New player controls* (on by default; off: rif's style), *Tap media links to show them inline* (off by default; greyed out while images and videos are both on), *Inline media buttons* (*Tap media*, *Selected comment* or *Off*), *No buttons on small media* (greyed out while the buttons are off), *Hide poll links*, *Scale inline media to fit*, *Limit inline media width* and *Limit inline media height* (off by default), each with a *Max width (% of screen)* / *Max height (% of screen)* slider, *Inline tables*, *Scroll wide tables*, *Long press media to select comment* with a *Long press delay (ms)* slider. Images, videos and tables are independent: with images off, video links still play inline and image links stay plain, and an imgur album is only fetched (showing a placeholder) if Inline videos is on. Earlier versions needed Inline images for videos: on the first start after updating, Inline images off also switches Inline videos off, once. The image and video sub-settings are greyed out unless their kind is on, the size settings and *Inline media buttons* unless images or videos is on, and long press unless images, videos or tables is on; tap to show counts as both kinds for all of these (updated live, by `RevancedSettingsFragment`).

How it works: images are fetched and embedded on rif's background thread, when it renders a comment or post body (before it's shown). A hook after each body `setText` then starts GIFs and adds video overlays on the main thread.

## Repair broken gallery images

Shows the images of Reddit galleries that fail to load with "Error loading gallery" because Reddit marks some of their images as failed.

For some galleries Reddit sends `{"status":"failed"}` with no size for every image, and rif rejects the whole gallery when any image has no size. The images themselves are still on `i.redd.it`. This patch finds each failed image there (a quick lookup per file type, the last type that worked first), gives rif a normal entry for it, and drops images that can't be found. A gallery with nothing wrong is not touched and makes no lookups. If no image can be found, rif shows its usual error. Patcheddit repairs failed images first; this patch handles the ones it can't find (e.g. deleted), by leaving them out.

No settings.

How it works: a hook at the start of rif's gallery response parser (which runs on a background thread) reads the JSON, and for a gallery with an image that has neither a source size nor a preview, rewrites it before rif parses it. Any failure hands rif the original response.

## Keep reply box above keyboard

Keeps the text you type in the reply box above the on-screen keyboard.

rif's reply box is a floating dialog as tall as its text. The box doesn't learn that the keyboard is open, so after a few lines it grows down behind the keyboard and the text you are typing disappears (pulling down the notification shade and back sometimes refreshed it). This patch keeps the box in the space above the keyboard, where it scrolls instead of growing. The box looks the same; only the comment reply box is changed (modmail dialogs are not).

No settings.

How it works: a hook right after rif's dialog base class sets the dialog window's soft input mode (in `onStart`) calls the extension, which, for a dialog containing both the `scrollview_frame` and `quote_parent` views (only the comment reply box has both; the modmail dialogs share `scrollview_frame`), sets the window's height to `MATCH_PARENT` (keeping its width) and, on every layout pass, sets the bottom padding of the dialog's content view to the height the keyboard covers (from `getWindowVisibleDisplayFrame`). rif's own layout (the box centred in a full-size root, its contents in a `ScrollView`) then caps and scrolls the box above the keyboard.

## Fix broken markdown links

Repairs markdown links Reddit renders wrongly, like `[name](u/name)` and links with parentheses, and hides stray placeholder characters.

Patcheddit has a patch of the same name that repairs only the `[name](u/name)` kind. The two don't conflict: keep both selected.

Reddit's markdown renderer rejects a link whose target has no scheme and no leading slash, such as `[Spez](u/spez)` or `[the sub](r/AskReddit)`. It sends the source as plain text with only the `u/…` and `r/…` pieces underlined, so rif shows the brackets and parentheses. (New Reddit shows these as links, so authors don't notice.) This patch turns each such link into its label, as one link to the user or subreddit, which opens like rif's other username and subreddit links and appears once in the links list. Only `u/name` and `r/name` targets (with or without a slash in front or behind) get this repair; other targets, such as `[x](example.com)`, and text in code are left alone.

Reddit also cuts a link whose URL contains parentheses, such as `[Mercury](https://en.wikipedia.org/wiki/Mercury_(planet))`, at the first `)`, leaving the rest as a stray `)` after the label. The patch moves that `)` back into the link. It also hides the stray `￼` placeholder character some comments start with. Works in comments, text posts and messages.

No settings.

How it works: a hook in rif's body renderer, after the body's HTML becomes styled text and before rif turns its link spans into tappable links, calls the extension. It first removes stray U+FFFC characters, then finds `[label](target)` where the target is `u/name` or `r/name` and Reddit has underlined the target (which also excludes code), replaces the whole text with the label, drops the underlines inside it and puts one link on the label. For each link whose URL has more `(` than `)`, it moves up to that many `)` from right after the link into the URL. Any failure leaves the body as it was.

## Hide blocked mod comments

Adds a setting to hide distinguished (mod and admin) comments from blocked users.

rif already hides a blocked user's comments, but not a distinguished one such as a moderator bot's pinned comment. With **Hide blocked users' mod comments** on (Settings → rif patches → Blocked users; off by default), those comments disappear too, together with the replies under them, like rif's own blocked-user filter. A comment opened on its own (its permalink) and comments in subreddits you moderate still show.

How it works: Reddit does not mark a blocked mod's comment as a blocked author's; it sends `unrepliable_reason: NEAR_BLOCKED` instead. A hook in rif's blocked-comment filter asks the extension first, passing that flag and the `distinguished` value. When the setting is on and both apply, rif goes straight to its own permalink and moderator checks.

## Reddit image hosting

Uploads images, GIFs and videos for posts to Reddit instead of imgur, and posts them as native image and video posts.

rif's Image tab on the Submit screen uploaded to imgur, which no longer works for everyone. With this patch the tab (renamed "media") works as before (pick, confirm, progress, submit), but the file goes to Reddit's own hosting and the post is a real image post (`i.redd.it`) or video post (`v.redd.it`), not a link. The picker offers images and videos; the confirm dialog and the form's thumbnail show a frame of a video. Images over 20 MB are still shrunk first; GIFs and videos are never resized or re-encoded (Reddit's own size limit applies; videos up to 1 GB). A video's thumbnail is its first frame, uploaded as a second file. The tab's texts no longer mention imgur. One file per post. If the subreddit doesn't allow that kind of post, Reddit's message is shown and the form stays filled.

Comment replies get an image button too: in the formatting bar (when "show formatting" is on), after the link button. It picks a PNG, JPEG, WebP or GIF, and puts a marker like `![img](photo.png)` in the text, as its own paragraph, where you can move or delete it. When the reply is sent the file is uploaded to Reddit (a still image over 20 MB is shrunk; a GIF is never re-encoded, 100 MB at most) and the comment is posted with the image inline; everything else in the text keeps its formatting. Reddit allows one image or GIF per comment, so a second pick is refused. The button is not in private-message replies and edits, and a subreddit that doesn't allow images or GIFs in comments gets a short message instead of the picker. If anything fails the text stays in the dialog.

Post bodies get the same button, in the formatting bar of the Submit screen (on every tab: text, link and image posts, and videos on the media tab) and of the edit dialog of any post. Any number of images and GIFs can go in the body, each as its own paragraph. Reddit only processes images that rif attaches to a post as markdown `![img](<id>)`, and even then they stay on "Processing", so after the post is made rif edits it once: each image becomes a plain `https://i.redd.it/...` link in the body. Rif shows the images inline (with Patcheddit's *Inline media*, or with this bundle's *Inline comment images* if that isn't patched in); other apps and old Reddit show links. If that edit fails after a few tries, the post stays up and a message says its images may show as "Processing" until you edit it. An edit that adds an image sends every image the post has again (an edit that attaches images deletes the ones it leaves out), including every `i.redd.it` link in the body; if Reddit refuses that because a link is somebody else's, the edit is sent again without the links it can't vouch for, and if it is still refused Reddit's message is shown and the dialog stays.

The submit page's hint "text on link posts cannot be edited after submission" and the "Edit anyway?" question before editing a link, image or video post's text are gone: such text can be edited.

No settings.

How it works: the picker and preview decoder get small hooks, then four more. The picker's intent also accepts `video/*`; the preview decoder returns a frame for a video (and rotation is skipped for videos). The body of rif's imgur uploader task is replaced by a call into the extension, which asks Reddit for an upload lease (`/api/media/asset.json`, with rif's own sign-in token), posts the file to it and returns the asset URL for rif's URL field. The 10 MB checks (the confirm branch, the dialog's warning, the size state and the resize target) become 20 MB, and for GIFs and videos "needs resize" is always false. A video is streamed from the device as it is; its bucket comes from the lease. `SubmitTask`'s form parameters turn a link post to one of our asset URLs into `kind=image`, or `kind=video` with `video_poster_url` for a video; an asset that was already posted once (a retry after an error) is uploaded again (video and poster), because a reused asset makes a broken post. Reddit answers an image or video post with no post in it, so the reply is read, the extension listens on the upload's websocket for the new post and, if nothing comes, the user's newest posts are polled for the `i.redd.it` / `v.redd.it` id (up to 30 s, videos 60 s; for a video also the same title posted since) and rif gets a normal reply with the new post's address.

## Fix random subreddit

Makes rif's Random button (the sidebar's subreddit picker) open a random subreddit again. Reddit removed `/r/random` and `/r/randnsfw`, so rif showed "Banned subreddit". The patch asks the redditrand.com API (`api.redditrand.com`, an unofficial third-party service) for a random subreddit and opens that; rif then titles the feed and loads the subreddit as it did when Reddit still redirected.

With Patcheddit's *Fix random subreddit* patched in too, this patch only adds the *Show randnsfw in sidebar* row, which opens `/r/randnsfw` for Patcheddit's patch to resolve; Random and random links are then Patcheddit's (its settings apply). This is decided when patching: switching Patcheddit's Fix random subreddit off in its settings doesn't bring this patch's Random back.

Each tap sends one plain request to redditrand (your IP address, like any web request; no Reddit token, account or cookies). If redditrand is down or its reply can't be read, nothing is replaced and rif shows its usual "Banned subreddit" error. There is no retry. Links to `/r/randnsfw` use redditrand's NSFW pick.

Setting: **Show randnsfw in sidebar** (Settings → rif patches → Random subreddit; off by default) adds a `randnsfw` row to the subreddit picker, right below Random. It hides along with Random when you switch Random off in the picker's own settings. It opens a random NSFW subreddit the same way. The row doesn't follow rif's NSFW filtering setting (Content filters): with filtering on, the subreddit it opens may not load. A change shows the next time the picker refreshes.

How it works: rif's request base class runs every Reddit request's background step on a worker thread and reads the request URI from one field. A hook at the top of that step lets the extension look at the URI; if it is a listing of `r/random` or `r/randnsfw` (any sort), it makes a blocking request to redditrand (10 s timeout), reads the name from `{"url":"/r/<name>/"}`, and rewrites the URI to `r/<name>` before rif builds its request. The field's `final` flag is removed so it can be replaced. rif's own random mode handles the rest, so refreshing Random picks another subreddit, as it used to. For the row, two hooks in the picker's adapter (found by their shape: the row-id list refill and the label setter): the first adds row id 5 to the list when the setting is on, the second gives id 5 the label `randnsfw`. rif opens `/r/<row text>` on a tap, so the request hook above does the rest.

## Explain processing videos

Shows "Video still processing. Try again in a minute." when you tap a Reddit video (`v.redd.it`) that can't play yet, instead of rif's "Error retrieving reddit video metadata." or "Error determining video format." Nothing is retried; tap again later. A video posted from rif with Reddit image hosting is in this state for its first minute or so, and can stay there for a few minutes.

It covers two cases. A video Reddit hasn't produced yet (the post has no video data; a video that never processes stays like this for good), and a video whose streams Reddit still refuses (HTTP 403) while the data is complete. Any other failure keeps rif's own message, and videos that play are unchanged.

No settings.

How it works: rif's video metadata loader parses the post JSON and returns null when the post has no video yet. A hook there keeps the first 256 KB of the response (rif gets an identical copy), and a second hook replaces the error toast in the loader's null branch: if that body is a post with `is_video` true and no `media`, it shows the message above, otherwise rif's toast. For the second case, a hook at the start of the player's error callback notes, per player, whether the DASH and HLS playlists of the v.redd.it video were answered with 403 (other failures are noted too), and a hook on the toast that ends rif's format-metadata fetch shows the message only when both were refused and nothing else failed. rif's mp4 fallback isn't used for playback (rif builds it as DASH and fails), so a refused video stays unplayable until Reddit serves it.

## Subreddit description fallback

Shows the new Reddit description in a subreddit's info (the sidebar) when the subreddit has no Old Reddit sidebar. rif reads the Old Reddit sidebar and otherwise shows "[This subreddit has not provided a description on Old Reddit.]"; many subreddits only fill in the short description that new Reddit shows, so this patch shows that instead, followed by the subreddit's rules: a "Rules" heading and a numbered list, each rule's title in bold with its explanation below. It is shown like a normal sidebar, links and formatting included, with no label. The rules need a logged-in account; logged out, or if they can't be loaded within a few seconds, only the description is shown. If the subreddit has neither sidebar nor description, nothing changes (rif's own message or empty sidebar). Subreddits with an Old Reddit sidebar are unchanged.

Only the short description is used, not the longer "About community" text of new Reddit (Reddit doesn't give it to rif).

No settings.

How it works: rif's sidebar loader requests `/r/<name>/about.json` and parses it on a background thread; when `description_html` is null it shows its own message (an empty one shows nothing). rif doesn't read `public_description_html` (the short new Reddit description) from the same response. A hook at the start of the loader's response parser lets the extension read the body (up to 2 MB, normally a few KB); if `description_html` is null or empty and `public_description_html` is not empty, the extension copies the second into the first and hands rif the changed copy, so rif renders it with its own HTML renderer on every path (first load and re-render). Before that, it requests `/r/<name>/about/rules.json` from oauth.reddit.com with rif's login and user agent (at most 4 s, reused for 10 minutes) and appends the rules as HTML, escaped the same way as the description. Anything else, or any failure, hands rif the unchanged body (or the description without rules).

## Video download date

Gives a video you save from rif (the download action) the download time as its date, so gallery apps list it among your newest files. Without it, videos from some sites (Redgifs, for one) keep the date they were uploaded or encoded, so a gallery sorted by date taken files them under the old date, or far down the list. Videos from v.redd.it already got the download time from rif, and images are untouched: their dates (like a photo's) are left alone.

No settings.

How it works: rif saves every video except v.redd.it by copying the downloaded bytes unchanged into the gallery's storage, then asks Android to scan the file, which reads the date from the creation time inside the MP4. A hook between the copy and the scan sets that creation time (and the modification time next to it) to now: it finds the `mvhd` box inside the file's `moov` box (which may sit at the end) and overwrites a few bytes in place. The video itself is not re-encoded. A file that isn't an MP4-style video (an image, a GIF, WebM) is left as it is, and on any error the file stays exactly as rif saved it.

## Reduce API calls

Cuts repeated or early requests rif makes to Reddit. Each change has its own setting (Settings → rif patches → Reduce API calls).

- **Check mail in app** (every 5, 15, 30 or 60 minutes; default 15; rif: 5). How often rif asks Reddit for new messages while you use it. "Check mail outside app" (rif's Notifications settings) is unchanged.
- **Sync subscriptions hourly** (off by default). rif re-downloads your subscribed subreddits every time you open the sidebar or a feed screen; with this on, it does so at most once an hour. Subscriptions you change in rif update at once; ones changed on another device can take up to an hour to show.
- **Reuse subreddit details** (on). rif reloads a subreddit's details (such as its subscriber count) on every visit and refresh; with this on, details are reused for 30 minutes. Switching accounts, logging out, or removing or resetting subreddits starts over.
- **Load link subreddits on demand** (on). Opening a post from a link no longer loads the subreddit's feed behind it; the ← arrow loads it when you tap it. Has no effect with Dual pane on.
- **Skip duplicate requests** (on). Skips three repeats: the token refresh and retry after Reddit's permanent "blocked" page (403 HTML, no login challenge) for post and comment lookups, the second load of a profile's details and trophies when a profile opens, and re-fetching a gallery's image list when you reopen the same gallery within 10 minutes (refreshing it always asks Reddit again).

Page size: rif never sends a page size, so Reddit uses your account's "links per page" (rif's reddit web preferences, 1–100; set it there for fewer, larger pages; it saves when you leave that screen). This patch has no setting for it.

How it works: each change is a small hook that calls the extension before rif's own code and falls back to rif's behaviour on any error.

- *Mail:* after a listing loads, rif starts its mail check, which skips itself when the last check was under 5 minutes ago. A hook at that call lets the extension decide first: with 15, 30 or 60 selected it allows the call only when rif's own last-check time (the one the 5-minute rule uses) is that old. The background job ("Check mail outside app") calls the check directly and isn't affected.
- *Subscriptions:* the sidebar and feed screens start the sync through one gate; the hook answers "no" if the last sync (remembered per process, started when rif creates the sync task) is under an hour old.
- *Subreddit details:* the loader's start skips the request when the same subreddit was loaded in the last 30 minutes. rif also stores moderator status and its subreddit list from that reply, so hooks where rif changes the account, clears the moderator flags or deletes subreddits forget what was loaded.
- *Link feed:* when rif opens a post from a link it adds the subreddit feed fragment and the thread fragment; the hook adds only the thread. The ← arrow opens the feed as rif does for a normal visit.
- *Duplicates:* the request error handler skips the token refresh when the 403 is Reddit's block page; the profile's two loader sets are started once; the gallery loader returns a cached result (up to 20 galleries, 10 minutes) and stores each fresh one, except one Repair broken gallery images had to cut short because an image lookup got no answer or was skipped.
