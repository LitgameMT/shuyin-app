// 鼠音 (Shuyin) - 抖音云端解析 Edge Function
// 作者: 白玖
// 支持：抖音分享口令/短链解析、普通视频去水印、图文/图集(多图+BGM)、历史视频按 aweme_id 刷新直链

const MOBILE_UA =
  "Mozilla/5.0 (iPhone; CPU iPhone OS 17_5 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.5 Mobile/15E148 Safari/604.1";

const CORS_HEADERS: Record<string, string> = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, GET, OPTIONS",
  "Content-Type": "application/json; charset=utf-8",
};

interface DouyinParseResult {
  aweme_id: string;
  raw_url: string;
  title: string;
  author: string;
  cover_url: string;
  media_type: "video" | "gallery";
  play_url: string;
  backup_play_urls: string[];
  images: string[];
  music_url: string;
  duration_ms: number;
  play_headers: Record<string, string>;
  parsed_at: string;
}

function extractUrlFromText(input: string): string | null {
  const match = input.match(/https?:\/\/[^\s"'<>]+(?:douyin\.com|iesdouyin\.com)[^\s"'<>]*/i);
  if (!match) return null;
  // 去掉末尾常见的中文标点
  return match[0].replace(/[，。！？、）】》]+$/, "");
}

function extractAwemeIdFromUrl(url: string): string | null {
  const patterns = [
    /\/video\/(\d{15,22})/,
    /\/note\/(\d{15,22})/,
    /\/slides\/(\d{15,22})/,
    /[?&]modal_id=(\d{15,22})/,
    /\/share\/video\/(\d{15,22})/,
    /\/share\/note\/(\d{15,22})/,
  ];
  for (const p of patterns) {
    const m = url.match(p);
    if (m?.[1]) return m[1];
  }
  return null;
}

async function resolveAwemeId(rawUrl: string): Promise<{ awemeId: string; resolvedUrl: string }> {
  const directId = extractAwemeIdFromUrl(rawUrl);
  if (directId) {
    return { awemeId: directId, resolvedUrl: rawUrl };
  }

  let currentUrl = rawUrl;
  for (let i = 0; i < 6; i++) {
    const resp = await fetch(currentUrl, {
      method: "GET",
      redirect: "manual",
      headers: {
        "User-Agent": MOBILE_UA,
        "Accept-Language": "zh-CN,zh;q=0.9",
      },
    });

    const location = resp.headers.get("location");
    if (location) {
      const nextUrl = location.startsWith("http")
        ? location
        : new URL(location, currentUrl).toString();
      const id = extractAwemeIdFromUrl(nextUrl);
      if (id) {
        return { awemeId: id, resolvedUrl: nextUrl };
      }
      currentUrl = nextUrl;
      continue;
    }

    // 如果没有 302，尝试从返回体中匹配
    const text = await resp.text();
    const idFromBody = extractAwemeIdFromUrl(text);
    if (idFromBody) {
      return { awemeId: idFromBody, resolvedUrl: currentUrl };
    }
    break;
  }

  throw new Error("无法从分享链接中提取抖音作品 ID，请确认链接有效且为公开作品");
}

function extractRouterDataJson(html: string): Record<string, unknown> | null {
  const marker = "window._ROUTER_DATA";
  const idx = html.indexOf(marker);
  if (idx === -1) return null;

  const eqIdx = html.indexOf("=", idx);
  if (eqIdx === -1) return null;

  const endIdx = html.indexOf("</script>", eqIdx);
  if (endIdx === -1) return null;

  const raw = html.slice(eqIdx + 1, endIdx).trim().replace(/;$/, "");
  try {
    return JSON.parse(raw);
  } catch {
    return null;
  }
}

// deno-lint-ignore no-explicit-any
function findAwemeItem(routerData: Record<string, any>): Record<string, any> | null {
  const loaderData = routerData?.loaderData;
  if (!loaderData || typeof loaderData !== "object") return null;

  for (const key of Object.keys(loaderData)) {
    const page = loaderData[key];
    const list = page?.videoInfoRes?.item_list;
    if (Array.isArray(list) && list.length > 0) {
      return list[0];
    }
  }
  return null;
}

async function resolveFinalPlayUrl(noWmUrl: string): Promise<string> {
  try {
    const resp = await fetch(noWmUrl, {
      method: "GET",
      redirect: "manual",
      headers: {
        "User-Agent": MOBILE_UA,
        "Referer": "https://www.iesdouyin.com/",
      },
    });
    const loc = resp.headers.get("location");
    if (loc && loc.startsWith("http")) {
      return loc;
    }
  } catch {
    // 忽略重定向探测失败，回退原始去水印地址
  }
  return noWmUrl;
}

async function parseByAwemeId(awemeId: string, rawUrl: string): Promise<DouyinParseResult> {
  const sharePages = [
    `https://www.iesdouyin.com/share/video/${awemeId}/`,
    `https://www.iesdouyin.com/share/note/${awemeId}/`,
  ];

  // deno-lint-ignore no-explicit-any
  let item: Record<string, any> | null = null;

  for (const pageUrl of sharePages) {
    const resp = await fetch(pageUrl, {
      headers: {
        "User-Agent": MOBILE_UA,
        "Accept": "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
        "Accept-Language": "zh-CN,zh;q=0.9",
      },
    });
    if (!resp.ok) continue;

    const html = await resp.text();
    const routerData = extractRouterDataJson(html);
    if (!routerData) continue;

    item = findAwemeItem(routerData);
    if (item) break;
  }

  if (!item) {
    throw new Error("抖音分享页未返回作品数据（可能为私密/已删除作品，或触发了临时风控）");
  }

  const title: string = (item.desc || "无标题作品").toString().trim();
  const author: string = (item.author?.nickname || "未知作者").toString().trim();
  const coverUrl: string =
    item.video?.cover?.url_list?.[0] ||
    item.video?.origin_cover?.url_list?.[0] ||
    item.images?.[0]?.url_list?.[0] ||
    "";

  const durationMs: number = Number(item.video?.duration || 0);
  const musicUrl: string =
    item.music?.play_url?.url_list?.[0] ||
    item.music?.play_url?.uri ||
    "";

  // 判断是否为图文/图集作品
  const rawImages = Array.isArray(item.images) ? item.images : [];
  if (rawImages.length > 0) {
    const images: string[] = rawImages
      // deno-lint-ignore no-explicit-any
      .map((img: any) => img?.url_list?.[0] || img?.download_url_list?.[0] || "")
      .filter((u: string) => u.startsWith("http"));

    return {
      aweme_id: awemeId,
      raw_url: rawUrl || `https://www.iesdouyin.com/share/note/${awemeId}/`,
      title,
      author,
      cover_url: coverUrl || images[0] || "",
      media_type: "gallery",
      play_url: "",
      backup_play_urls: [],
      images,
      music_url: musicUrl,
      duration_ms: durationMs,
      play_headers: {
        "User-Agent": MOBILE_UA,
        "Referer": "https://www.iesdouyin.com/",
      },
      parsed_at: new Date().toISOString(),
    };
  }

  // 普通视频作品：替换 playwm -> play 去除水印
  const rawUrlList: string[] = Array.isArray(item.video?.play_addr?.url_list)
    ? item.video.play_addr.url_list
    : [];
  const noWmUrls = rawUrlList
    .filter((u) => typeof u === "string" && u.startsWith("http"))
    .map((u) => u.replace("/playwm/", "/play/").replace("playwm", "play"));

  if (noWmUrls.length === 0) {
    throw new Error("未能提取到视频播放地址");
  }

  const finalPlayUrl = await resolveFinalPlayUrl(noWmUrls[0]);

  return {
    aweme_id: awemeId,
    raw_url: rawUrl || `https://www.iesdouyin.com/share/video/${awemeId}/`,
    title,
    author,
    cover_url: coverUrl,
    media_type: "video",
    play_url: finalPlayUrl,
    backup_play_urls: noWmUrls,
    images: [],
    music_url: musicUrl,
    duration_ms: durationMs,
    play_headers: {
      "User-Agent": MOBILE_UA,
      "Referer": "https://www.iesdouyin.com/",
    },
    parsed_at: new Date().toISOString(),
  };
}

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: CORS_HEADERS });
  }

  try {
    let urlInput = "";
    let awemeIdInput = "";

    if (req.method === "GET") {
      const u = new URL(req.url);
      urlInput = u.searchParams.get("url") || "";
      awemeIdInput = u.searchParams.get("aweme_id") || "";
    } else {
      const body = await req.json().catch(() => ({}));
      urlInput = (body.url || body.text || "").toString().trim();
      awemeIdInput = (body.aweme_id || "").toString().trim();
    }

    let awemeId = awemeIdInput;
    let rawUrl = urlInput;

    if (!awemeId) {
      if (!urlInput) {
        return new Response(
          JSON.stringify({ ok: false, error: "请提供抖音分享口令、链接或 aweme_id" }),
          { status: 400, headers: CORS_HEADERS },
        );
      }
      const extracted = extractUrlFromText(urlInput);
      if (!extracted) {
        return new Response(
          JSON.stringify({ ok: false, error: "未在输入文本中识别到抖音链接" }),
          { status: 400, headers: CORS_HEADERS },
        );
      }
      rawUrl = extracted;
      const resolved = await resolveAwemeId(extracted);
      awemeId = resolved.awemeId;
    }

    const data = await parseByAwemeId(awemeId, rawUrl);
    return new Response(JSON.stringify({ ok: true, data }), {
      status: 200,
      headers: CORS_HEADERS,
    });
  } catch (err) {
    const message = err instanceof Error ? err.message : "解析失败，请稍后重试";
    return new Response(JSON.stringify({ ok: false, error: message }), {
      status: 500,
      headers: CORS_HEADERS,
    });
  }
});
