# Research format for Silent Path

Silent Path is an unofficial, offline Android companion for **Project DeepWeb** (NightCat Studios, 2020, PC).
It covers the first game only (current build: the 2025 Final Update); *Eternal Nightmare* gets its own guide.
The game is a fake PC (ReduxOS) with four Internet levels: a skippable tutorial, Level D, Level C, Level B and
Level A, then one of four endings. Each level ends with an `.rdx` program from a server (c.rdx, level_b.rdx,
searcher.rdx, eee.rdx). The Silent House is an optional side site in Level B, not the goal. The guide ships inside the app, so every
page here is read by players with no network. Pages are written **for this app, in our own words**.

## Sources

1. **The operator's own playthrough notes** (`~/Documents/Obsidian Vault/Project DeepWeb/`: Websites, FTP Servers,
   Files, Usr Names, Ideas). First-hand: addresses, which file or site leads where, logins, solved codes. Cite them
   as `"vault:Websites.md"` etc. Notes marked "no return", "broken" or "?" are open questions, not facts.
2. Public guides (Steam community guides, wikis, walkthrough pages). Cite the page URL.

A row backed by the vault **and** a public source is `"confidence": "high"`; by only one of them `"medium"`;
doubtful rows `"low"` (dropped from the build: use it rather than inventing).

## Rules

1. **Own words.** Never copy sentences from a source. Addresses, codes, usernames, file names and site names are
   facts and may be given exactly. `python3 tools/overlap_check.py <file>` must say `all clear` (no shared 9-word run,
   at most four shared 6-word runs with any URL source).
2. **No guessing.** If sources disagree, say so. Addresses must be copied character for character (case matters in
   the game's addresses as the notes show them); if two spellings exist, give both and say which worked.
3. **Disturbing material.** The game uses suicide, murder-for-hire, self-harm and child-abuse sites as story props,
   and shows invented personal data of fictional people. Name such places neutrally ("a site the game presents as
   child-abuse material"), set `"warning"` on the row, say only what the player needs to progress (often: "nothing
   here, move on"), and **never** repeat the material itself or the invented personal data (names, phone numbers,
   addresses, e-mails of fictional victims). Wallet or forum logins that the game hands out as puzzle pieces are fine.
4. **Spoilers.** `summary` is one sentence that does not reveal answers. Puzzles give help in three steps
   (see below) so the app can reveal them one tap at a time.
5. Keep pages tight: a player reads them on a phone beside the PC.

## Row format (one JSON array per file, UTF-8)

```json
{
  "kind": "SITE",
  "layer": "Level D",
  "category": "Story path",
  "title": "The Passes",
  "address": "https://jrpGzngD284whdXsLNb5.ettdi",
  "summary": "One sentence, no answers.",
  "body": "Markdown, see below",
  "warning": "",
  "confidence": "high",
  "sources": ["vault:Websites.md", "https://..."]
}
```

- `kind`: `STORY` (one step of the main path, in play order), `SITE` (an .ettdi site), `FTP` (an FTP server),
  `FILE` (a file worth a page), `PUZZLE`, `PROGRAM` (desktop programs: browser, fsearcher, rafflesia, decryptor,
  scavenger, s_talk, .rdx installers), `REFERENCE` (users/characters, lore, mechanics, endings, tips).
- `layer`: how deep it is, one of `Tutorial`, `Level D`, `Level C`, `Level B`, `Level A`, `Endings`, or `""` when it
  does not belong to one.
- `category`: `Story path` for anything the main path needs; otherwise `Optional`, `Dead end`, `Secret`, or for
  REFERENCE a topic (`Users`, `Lore`, `Programs`, `Endings`, `Tips`).
- `address`: the address or IP exactly; `""` for things that have none.
- Rows are kept **in file order**. STORY rows are the walkthrough: their order is how the app knows where you are.

### Body layout for STORY, SITE, FTP

```
**How you get here:** which site, file or puzzle gives this address.

**What's here**
1. One thing per line: links, hidden files (fsearcher), logins (rafflesia), what to download.

**Leads to:** the addresses this opens up.

**Where players get stuck**: the common trap.
```

### Body layout for PUZZLE

```
**Where:** the site or file that poses it.

**Nudge:** a hint that points the way without giving it away.

**Hint:** a stronger hint: which program or which pieces to combine.

**Answer:** the solution, with the exact code or password.
```

## Graph (`content/graph/*.json`)

The home screen draws the network. One object per file: `{"nodes": [...], "edges": [...]}`.

```json
{"id": "passes", "title": "The Passes", "type": "SITE|FTP|FILE|PROGRAM|CHAT|PUZZLE", "layer": "Level D",
 "address": "https://...", "summary": "one line", "main": true, "warning": "", "dead": false}
{"from": "deep_dive", "to": "passes", "via": "links.txt"}
```

- The **first node** is where the game starts; rows are laid out by hops from it.
- `title` must equal the `title` of the node's page row when it has one.
- `main: true` for nodes on the main path; `dead: true` for sites that cannot be reached.
- An edge means "something on `from` gives you `to`"; `via` says what (a link, a file, a password, a puzzle).

## Achievements (`content/research/achievements.json`)

`{"name", "requirement", "proves": {"story": "exact STORY title"} | {}, "confidence", "sources"}`.
