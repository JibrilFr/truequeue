# What the patches change

For people who want to know what runs in their app, and for contributors.

## Personal queue

YouTube Music has one list for the queue, and another one for the suggestions of autoplay. The patch does not replace
them. It remembers which entries of the list are yours, and moves them back after the playing song when needed.

| When | What the patch does |
|---|---|
| You add, remove or drag a song | Notes which entries are yours. |
| The queue or the playing song changes | Puts your songs back after the playing one, with the moves the app has for dragging. |
| The app replaces its queue | Inserts your songs in the new one. |
| You add songs | Asks the server for them without telling which queue they are for. Otherwise, turning on shuffle would mix them with the playlist. |
| Your songs change | Saves their ids, and asks the app to save its queue now. The app often waits for the next song, and forgets the last changes if it is closed before. |
| The app opens | Uses the queue saved on this device instead of the one of the server, but only if it has songs of yours. Songs that are missing from it are added again. |
| Music plays again after a long silence | Clears your songs if you chose other music, and keeps them if you go on with the same. |
| Another device plays the music | Leaves the order of the queue alone. The songs that play there leave your queue. |

The titles are drawn between the rows. They are not entries of the list, so the app does not know about them.

The logic is in `PersonalQueue` and `QueueOrder`, which do not depend on the app and are tested alone. `QueueKeeper` links
them to the app.

## Swipe to queue

The app has several kinds of rows, and none of them tells which song it shows. When a swipe starts, the patch asks the app
what a tap on the row would do, and stops the answer before it runs. If it would play a song, the swipe adds that song with
the same command as the *Add to queue* button. If not, the swipe is left to the app.

Only the rows that the app uses for music are asked, inside lists, and never the ones of the queue or the settings.

## Playlist search button

The app draws the top of a playlist from data of its server, which has a list of buttons. The patch changes this list before
it is drawn: the search button takes the place of *Share* or of the comments, or is added if there is room. The button that
was there replaces *Find in playlist* in the menu, when the menu opens.

Only playlists are changed, since the app cannot search in an album. If the data is not as expected, the page stays the same.

## Keep keyboard in playlist search

The app closes the keyboard as soon as the results are touched, which is also how a back gesture starts. The patch makes it
wait: a tap or a scroll of 48 dp closes the keyboard, a back gesture or a swipe to the side does not.

## Playlist shortcut

The bar at the bottom is made from a list of buttons. The patch adds one to this list once the app and the other patches are
done with it, so the order and the hidden buttons of the official *Navigation bar* patch stay as they are. The position is
saved as the button it follows, and not as a number, for the same reason.

The app opens a tab for each button, which only exists for its own pages. The patch makes this button open the playlist as
a normal page instead, so going back works as usual.

Without a network, the button opens the page that the app has for downloaded playlists, if this one is downloaded. With a
network, it opens the usual page, and replaces it with the other one if nothing is shown after 2 seconds.

The app uses the views of the bar again when it changes. The patch resets them first, or a hidden button could hide another.

## Data

- **Saved on the device:** the ids of the songs in your queue, when music last played, your settings, and the id, the name and
  the picture of the playlist in the bottom bar.
- **Sent:** the same request as the *Add to queue* button of the app, with less information. The app also sends it for songs
  that have to be added again when it opens.
- **Downloaded:** the picture of the playlist in the bottom bar, once, from the servers of Google that the app already uses.
- **Copied if you ask for it:** *Copy a diagnostic* in the settings puts in your clipboard the versions and the shape of the last
  page, to paste in a bug report. It has no name of a song, a playlist or a person.
- **Logged:** errors, and nothing about songs. Counts and positions are logged only if you ask for it with
  `adb shell setprop log.tag.TrueQueue DEBUG`.

## Risks

- An update of YouTube Music can break the patches. Each version has to be tried, so only the tested ones are declared.
- If something fails, the error is logged and YouTube Music keeps its own behavior.
