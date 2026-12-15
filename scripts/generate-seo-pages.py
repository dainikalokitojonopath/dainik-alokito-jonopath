#!/usr/bin/env python3
"""Build crawlable static article pages and an XML sitemap from published Supabase news."""
import html
import json
import os
import re
import urllib.parse
import urllib.request
from datetime import datetime, timezone

SUPABASE_URL = os.environ["SUPABASE_URL"].rstrip("/")
SUPABASE_KEY = os.environ["SUPABASE_ANON_KEY"]
SITE = os.environ["SITE_URL"].rstrip("/") + "/"
OUT = "."

def fetch_posts():
    rows = []
    offset = 0
    while True:
        query = urllib.parse.urlencode({
            "select": "id,title,slug,category,summary,content,image_url,published_at,reporter_name,reporter_designation,reporter_location,image_caption",
            "status": "eq.published",
            "order": "published_at.desc",
            "limit": "500",
            "offset": str(offset),
        })
        req = urllib.request.Request(
            f"{SUPABASE_URL}/rest/v1/news_posts?{query}",
            headers={
                "apikey": SUPABASE_KEY,
                "Authorization": f"Bearer {SUPABASE_KEY}",
                "Accept": "application/json",
            },
        )
        with urllib.request.urlopen(req, timeout=30) as response:
            batch = json.loads(response.read().decode("utf-8"))
        rows.extend(batch)
        if len(batch) < 500:
            break
        offset += len(batch)
    return rows

def esc(value):
    return html.escape(str(value or ""), quote=True)

def safe_slug(post):
    slug = str(post.get("slug") or "").strip()
    if not slug:
        slug = re.sub(r"[^\w-]+", "-", str(post.get("id", ""))).strip("-")
    slug = slug.replace("/", "-").replace("\\", "-")
    return slug[:140] or str(post.get("id"))

def build_page(post):
    slug = safe_slug(post)
    url = SITE + urllib.parse.quote(slug, safe="-") + ".html"
    title = esc(post.get("title") or "দৈনিক আলোকিত জনপথ")
    summary = esc(post.get("summary") or post.get("title") or "")
    category = esc(post.get("category") or "সংবাদ")
    body = esc(post.get("content") or "").replace("\r\n", "\n").replace("\n", "<br>") 
    image = post.get("image_url") or ""
    published = post.get("published_at") or ""
    reporter = " | ".join(x for x in [post.get("reporter_name"), post.get("reporter_designation"), post.get("reporter_location")] if x)
    image_html = f'<figure><img src="{esc(image)}" alt="{title}"><figcaption>{esc(post.get("image_caption") or title)}</figcaption></figure>' if image else ""
    reporter_html = f'<p class="reporter">প্রতিবেদক: {esc(reporter)}</p>' if reporter else ""
    structured = {
        "@context": "https://schema.org",
        "@type": "NewsArticle",
        "headline": str(post.get("title") or ""),
        "description": str(post.get("summary") or post.get("title") or ""),
        "datePublished": published,
        "dateModified": published,
        "mainEntityOfPage": {"@type": "WebPage", "@id": url},
        "publisher": {"@type": "Organization", "name": "দৈনিক আলোকিত জনপথ", "url": SITE},
    }
    if image:
        structured["image"] = [image]
    return f'''<!doctype html>
<html lang="bn"><head>
<meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>{title} | দৈনিক আলোকিত জনপথ</title>
<meta name="description" content="{summary}">
<meta name="robots" content="index,follow,max-image-preview:large">
<link rel="canonical" href="{esc(url)}">
<meta property="og:type" content="article"><meta property="og:site_name" content="দৈনিক আলোকিত জনপথ">
<meta property="og:title" content="{title}"><meta property="og:description" content="{summary}">
<meta property="og:url" content="{esc(url)}">
{f'<meta property="og:image" content="{esc(image)}">' if image else ''}
<script type="application/ld+json">{json.dumps(structured, ensure_ascii=False).replace("</", "<\\/")}</script>
<style>
body{{margin:0;color:#222;background:#fff;font:18px/1.9 Arial,"Noto Sans Bengali",sans-serif}}
header,main,footer{{max-width:850px;margin:auto;padding:16px}}
header{{border-bottom:2px solid #a90019;text-align:center}}
.brand{{font-size:30px;font-weight:900;color:#a90019;text-decoration:none}}
.slogan{{font-size:14px;color:#666}}
main{{padding-top:24px}}
.meta{{color:#777;font-size:14px}}
h1{{font-size:clamp(25px,5vw,36px);line-height:1.5}}
.summary{{font-weight:700;color:#444}}
figure{{margin:18px 0}}img{{max-width:100%;height:auto;display:block;margin:auto}}figcaption{{text-align:center;color:#666;font-size:14px}}
.article-body{{white-space:normal}}
.reporter{{color:#666;font-size:14px;border-top:1px solid #eee;padding-top:10px}}
footer{{border-top:1px solid #ddd;margin-top:25px;font-size:14px}}
a{{color:#a90019}}
</style></head><body>
<header><a class="brand" href="{esc(SITE)}">দৈনিক আলোকিত জনপথ</a><div class="slogan">সত্য, নিরপেক্ষ ও বস্তুনিষ্ঠ সংবাদ</div></header>
<main><p class="meta">{category} • {esc(published)}</p><h1>{title}</h1>
<p class="summary">{summary}</p>{image_html}{reporter_html}
<div class="article-body">{body}</div>
<p><a href="{esc(SITE)}">← প্রচ্ছদে ফিরে যান</a></p></main>
<footer>© দৈনিক আলোকিত জনপথ — সত্য, নিরপেক্ষ ও বস্তুনিষ্ঠ সংবাদ</footer>
</body></html>'''

def main():
    posts = fetch_posts()
    urls = [SITE]
    for post in posts:
        slug = safe_slug(post)
        filename = slug + ".html"
        page = build_page(post)
        with open(os.path.join(OUT, filename), "w", encoding="utf-8") as f:
            f.write(page)
        urls.append(SITE + urllib.parse.quote(filename, safe="-_."))
    now = datetime.now(timezone.utc).date().isoformat()
    entries = []
    for url in urls:
        entries.append(f"<url><loc>{html.escape(url)}</loc><lastmod>{now}</lastmod></url>")
    sitemap = '<?xml version="1.0" encoding="UTF-8"?>\n' + '<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">\n' + "\n".join(entries) + "\n</urlset>\n"
    with open("sitemap.xml", "w", encoding="utf-8") as f:
        f.write(sitemap)
    print(f"Generated {len(posts)} article pages and sitemap with {len(urls)} URLs.")

if __name__ == "__main__":
    main()
