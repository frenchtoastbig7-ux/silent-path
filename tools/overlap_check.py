#!/usr/bin/env python3
"""Checks that write-ups are in our own words, not the sources'.

  tools/overlap_check.py content/walkthroughs/wt_out_1.json [more files...]

For every row with a body, fetches its source pages (cached under .cache/pages) and counts word runs the body shares
with them. A row fails when it shares any run of 9 words, or more than 4 runs of 6 words, with a single source.
Names and fixed terms make a few short shared runs unavoidable; long ones mean a sentence was lifted or barely changed.
Prints the shared runs for failing rows so they can be reworded. Exit status 1 if any row fails, 2 if every row
passed but some source could not be fetched (a page that was not compared is not a pass).

Fandom wikis sit behind Cloudflare, which answers plain fetches with a short challenge page, so they are read through
the wiki's own API instead. A failed or too-short fetch is never cached, so the next run tries again; old cache files
that are too short to be a real page are ignored for the same reason.
"""
import hashlib, html, json, re, subprocess, sys, urllib.parse
from pathlib import Path

CACHE = Path(__file__).resolve().parent.parent / ".cache/pages"
MAX_SIX, MAX_NINE = 4, 0
STEAM_APP = "975620"  # Project DeepWeb, for news posts cited by their external-post address (which names no app)
MIN_WORDS = 300  # less than this from a plain fetch is an error page or a challenge, not the article
MIN_API_WORDS = 20  # an API answer is the article itself, so only an empty one is rejected


def words(text: str) -> list[str]:
    return re.findall(r"[a-z0-9']+", text.lower())


def grams(w: list[str], n: int) -> set[str]:
    return {" ".join(w[i:i + n]) for i in range(len(w) - n + 1)}


def fetch_url(url: str) -> str:
    """The address to download: a Fandom article goes through the wiki's parse API, which Cloudflare lets through."""
    m = re.match(r"https?://([a-z0-9-]+\.fandom\.com)/wiki/([^?#]+)", url)
    if m:
        page = urllib.parse.unquote(m.group(2))
        return f"https://{m.group(1)}/api.php?action=parse&format=json&formatversion=2&prop=text&redirects=1&page={urllib.parse.quote(page)}"
    return url


_steam_news: dict[str, dict[str, str]] = {}


def steam_news(url: str) -> str | None:
    """A Steam news post's text. The store page builds it with JavaScript, so it is read from Steam's public news API.
    The app's news index (no post named) is every post together; an external-post address is a post of STEAM_APP."""
    m = re.match(r"https?://store\.steampowered\.com/news/app/(\d+)/view/(\d+)", url)
    if m:
        app, gid = m.groups()
    elif m := re.match(r"https?://store\.steampowered\.com/news/app/(\d+)/?(?:[?#].*)?$", url):
        app, gid = m.group(1), None
    elif m := re.match(r"https?://steamstore-a\.akamaihd\.net/news/externalpost/[a-z_]+/(\d+)", url):
        app, gid = STEAM_APP, m.group(1)
    else:
        return None
    if app not in _steam_news:
        api = f"https://api.steampowered.com/ISteamNews/GetNewsForApp/v2/?appid={app}&count=1000&maxlength=0&format=json"
        done = subprocess.run(["curl", "-sfL", "--max-time", "60", api], capture_output=True, text=True)
        try:
            items = json.loads(done.stdout)["appnews"]["newsitems"]
        except (ValueError, KeyError, TypeError):
            items = []
        _steam_news[app] = {i["gid"]: i.get("title", "") + " " + i.get("contents", "") for i in items}
    if gid is None:
        return " ".join(_steam_news[app].values()) or None
    return _steam_news[app].get(gid)


def page_words(url: str) -> list[str] | None:
    """The page's words, or None when it could not be fetched (the row is then reported as unchecked, not clear)."""
    CACHE.mkdir(parents=True, exist_ok=True)
    path = CACHE / (hashlib.sha256(url.encode()).hexdigest()[:24] + ".txt")
    if path.exists():
        cached = path.read_text().split()
        if len(cached) >= (MIN_API_WORDS if fetch_url(url) != url else MIN_WORDS):
            return cached
    news = steam_news(url)
    if news is not None:
        got = words(html.unescape(re.sub(r"<[^>]+>|\[/?[a-z0-9*]+[^\]]*\]", " ", news)))
        if len(got) < MIN_API_WORDS:
            return None
        path.write_text(" ".join(got))
        return got
    target = fetch_url(url)
    done = subprocess.run(
        ["curl", "-sL", "--max-time", "30", "-A", "Mozilla/5.0", "-w", "\n%{http_code}", target],
        capture_output=True, text=True,
    )
    raw, _, status = done.stdout.rpartition("\n")
    if done.returncode != 0 or status != "200":
        return None
    if target != url:
        try:
            raw = json.loads(raw)["parse"]["text"]
        except (ValueError, KeyError, TypeError):
            return None
    text = html.unescape(re.sub(r"<[^>]+>", " ", re.sub(r"(?s)<(script|style).*?</\1>", " ", raw)))
    got = words(text)
    # A page from a wiki's API is the article itself, so a short one is a short article and still gets compared.
    if len(got) < (MIN_API_WORDS if target != url else MIN_WORDS):
        return None
    path.write_text(" ".join(got))
    return got


def main() -> int:
    failed, unchecked = 0, []
    for file in sys.argv[1:]:
        for row in json.loads(Path(file).read_text()):
            body = row.get("body", "")
            if not body:
                continue
            bw = words(body)
            worst6, worst9 = set(), set()
            for url in [u for u in row.get("sources", []) if isinstance(u, str) and u.startswith("http")][:3]:
                pw = page_words(url)
                if pw is None:
                    unchecked.append((row["title"], url))
                    continue
                six, nine = grams(bw, 6) & grams(pw, 6), grams(bw, 9) & grams(pw, 9)
                if (len(nine), len(six)) > (len(worst9), len(worst6)):
                    worst6, worst9 = six, nine
            if len(worst9) > MAX_NINE or len(worst6) > MAX_SIX:
                failed += 1
                print(f"FAIL {row['title']}: {len(worst9)} nine-word runs, {len(worst6)} six-word runs shared")
                for run in sorted(worst6):
                    print(f"    {run}")
    for title, url in unchecked:
        print(f"UNCHECKED {title}: could not fetch {url}")
    if failed:
        print(f"{failed} failing")
        return 1
    if unchecked:
        print(f"incomplete: {len(unchecked)} source pages could not be fetched, so those comparisons did not run")
        return 2
    print("all clear")
    return 0


if __name__ == "__main__":
    sys.exit(main())
