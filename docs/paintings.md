# Real paintings: how it works and how to add more

On days that have one, the bot shows a real public domain watercolour. It starts as a pencil sketch, each habit reveals
its share of six regions, and the caption names artist, title and year once the day is done. All other days get the
scene painted by code, and so does a day whose image can't be read.

## State (27 December 2026)

- 1 January to 8 February have a painting. **The next free day is 9 February.**
- The date has no year, so a painting returns on the same day every year. The goal is one for each day of the year.
- Serhii chose the reveal by area. A reveal by layers (pale wash, colour, detail) was tried and dropped: its steps were
  hard to tell apart. It is in the git history, commit `d36f958`.
- Possible later change: name the painting already in the morning message. The data is there; it is a change to the
  caption in `DayBoard.text`.

## Where things are

| What | Where |
| --- | --- |
| Day, artist, title, year, crop and museum record | `src/main/resources/paintings/index.txt` |
| Prepared images, 1028 pixels on the long side, in git | `src/main/resources/paintings/*.jpg` |
| The museums' originals, not in git, can be fetched again | `paintings-originals/` |
| Sketch and reveal | `painting/RealPainting`, helped by `Plane` |
| The split into six regions | `painting/Regions` |
| Reading index and images | `painting/Gallery` |
| Search and download | `tools/paintings.py` |
| Cropping and contact sheets | `tools/prepare-paintings.sh`, which runs `PreparePaintings` |

## Adding a batch

About 20 at a time works well.

1. **Find candidates.** `tools/paintings.py search <word in the title>` lists works from the Met and the Art Institute
   of Chicago that are marked public domain and are not in the index yet, whether used or left out.
2. **Ask Serhii before downloading.** Show him the list with artist and title. Expect about 0.3 MB per image from
   Chicago and 2 to 4 MB from the Met.
3. **Download.** `tools/paintings.py fetch met-12299 aic-16797` checks the public domain mark of each record again.
4. **Look at every original.** Museum photos include the mount or a grey background, so each needs a crop. Work it out
   from the image: left, top, right and bottom as shares of width and height, for example `0.02 0.03 0.98 0.965`.
   Cut slightly into the painting rather than leave a strip of mount.
5. **Add a line per painting to the index**, on free days. Names and titles are in Russian; use the established Russian
   title if there is one. Keep uncertain dates uncertain («около 1845», «1860-е»).
6. **Prepare.** `tools/prepare-paintings.sh` writes the prepared images and, to `target/paintings`, one sheet per
   painting and overviews with six paintings each. It handles only paintings whose original is in
   `paintings-originals/`, so remove older originals first to get overviews of the new batch only.
7. **Look at every sheet** and judge it as described below. For a painting that is left out, delete its prepared image
   and move its line to the end of the index as a comment with the reason, so that nobody tries it again.
8. **Send Serhii the overviews**, say which ones are weak and why, and let him decide.
9. **Close gaps** in the dates, update "State" above, run `./mvnw test` and commit the index with the images. A test
   fails if a line has no image or two paintings share a day.

Then try it with the development bot. `./deploy.sh` takes the images along inside the jar.

## Which paintings work

**Good:** landscapes, coasts, mountains, villages, streets and gardens with clear zones of different colour. A bright
sky, some buildings and a foreground split almost by themselves.

**Look twice:**

- Very dark works. The pale finish at the end of a half-done day turns grey (Homer's *Rapids*).
- Large even surfaces, such as a plain blue sky: the border between two regions looks arbitrary.
- Close-ups and dense foliage: patches instead of things (Sargent's *Olive Trees*).
- People as the main subject: they get cut into several parts (Homer's *The Outlook*).
- Pale or drab works: little changes when a habit is marked (Murray's *Kilkenny Village*).
- Very tall formats, which are awkward in a chat.
- A part of only 1 or 2%, shown on its sheet: that habit changes almost nothing. A slightly different crop gives other
  parts (Cross's *Giudecca*).

Some of the Met's photos are black and white although the painting is not; the record does not say so. Skip those.

Also skip anything unsuited to a cheerful morning, such as wrecks, sharks and battles. Aim for variety in subject and
colour from day to day, and match the season where possible.

## Things to know

- **Be slow with the museums.** 390 quick requests got us blocked by the Met for some minutes. The tool waits a second
  between requests and stops when it is refused. Wait then; don't work around the block. No personal details in
  requests.
- The Art Institute refused images wider than 843 pixels, so its pictures are slightly soft. That is fine on a phone.
- The regions depend on the exact pixels. Preparing an image again with another crop gives other regions, so don't
  touch a painting on the day it is shown.
- One picture takes about 0.2 seconds on Serhii's laptop and about 70 MB of memory. The bot runs with `-Xmx256m`, so
  `Painter` draws real paintings one at a time. The time on the server has not been measured.
- 20 prepared images are about 6 MB. A whole year would add about 100 MB to the repository and to each deploy; think
  about that before the collection gets that large.
