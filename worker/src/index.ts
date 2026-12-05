const USER_AGENT = "LatKwat-Proxy/1.0";
const GITHUB_API_VERSION = "2022-11-28";
const SEGMENT_PATTERN = /^[a-zA-Z0-9._-]+$/;
const MAX_SEGMENT_LENGTH = 128;
const MAX_REDIRECTS = 5;
const LATEST_CACHE_TTL_SECONDS = 300;
const DOWNLOAD_CACHE_TTL_SECONDS = 3600;
const REDIRECT_STATUS_CODES = new Set([301, 302, 303, 307, 308]);
const STREAMED_HEADER_NAMES = [
  "Content-Length",
  "Content-Disposition",
  "ETag",
  "Last-Modified",
  "Accept-Ranges",
  "Content-Range",
] as const;

type LogLevel = "info" | "error";

interface ParsedDownloadRoute {
  tag: string;
  filename: string;
}

function logJson(level: LogLevel, fields: Record<string, unknown>): void {
  const payload = JSON.stringify({
    timestamp: new Date().toISOString(),
    ...fields,
  });
  if (level === "error") {
    console.error(payload);
  } else {
    console.log(payload);
  }
}

function jsonResponse(
  status: number,
  body: Record<string, unknown>,
  extraHeaders?: Record<string, string>,
): Response {
  const headers = new Headers({
    "Content-Type": "application/json; charset=utf-8",
    "Cache-Control": "no-store",
  });
  if (extraHeaders) {
    for (const [key, value] of Object.entries(extraHeaders)) {
      headers.set(key, value);
    }
  }
  return new Response(JSON.stringify(body), { status, headers });
}

function parseValidatedSegment(rawSegment: string): string | null {
  if (!rawSegment || rawSegment.length > MAX_SEGMENT_LENGTH) {
    return null;
  }
  if (/%(?:2e|2f|5c)/i.test(rawSegment)) {
    return null;
  }
  let decoded: string;
  try {
    decoded = decodeURIComponent(rawSegment);
  } catch {
    return null;
  }
  if (
    decoded !== rawSegment ||
    decoded.length > MAX_SEGMENT_LENGTH ||
    decoded === "." ||
    decoded === ".." ||
    decoded.includes("..") ||
    decoded.includes("/") ||
    decoded.includes("\\") ||
    !SEGMENT_PATTERN.test(decoded)
  ) {
    return null;
  }
  return decoded;
}

function parseDownloadSegments(pathname: string): ParsedDownloadRoute | { status: 400 | 404; message: string } {
  const trimmed = pathname.startsWith("/") ? pathname.slice(1) : pathname;
  const segments = trimmed.split("/");
  if (segments[0] !== "download") {
    return { status: 404, message: "Not found" };
  }
  if (segments.length !== 3) {
    return { status: 400, message: "Expected /download/<tag>/<filename>" };
  }
  const tag = parseValidatedSegment(segments[1]);
  const filename = parseValidatedSegment(segments[2]);
  if (!tag || !filename) {
    return { status: 400, message: "Invalid release tag or filename" };
  }
  return { tag, filename };
}

function isAllowedUpstreamUrl(url: URL): boolean {
  if (url.protocol !== "https:") {
    return false;
  }
  const host = url.hostname.toLowerCase();
  return host === "github.com" || (host.endsWith(".githubusercontent.com") && host.length > ".githubusercontent.com".length);
}

function getRepoCoordinates(env: Env): { owner: string; repo: string } {
  const owner = env.GITHUB_OWNER.trim();
  const repo = env.GITHUB_REPO.trim();
  if (!owner || !repo || owner.includes("/") || repo.includes("/")) {
    throw new Error("Invalid GITHUB_OWNER or GITHUB_REPO binding");
  }
  return { owner, repo };
}

function decodeHtmlEntities(input: string): string {
  return input
    .replace(/&amp;/g, "&")
    .replace(/&lt;/g, "<")
    .replace(/&gt;/g, ">")
    .replace(/&quot;/g, '"')
    .replace(/&#39;/g, "'")
    .replace(/&middot;/g, "·");
}

function htmlToPlainText(html: string): string {
  return decodeHtmlEntities(
    html
      .replace(/<\/(p|h[1-6]|li|ul|ol|div)>/gi, "\n")
      .replace(/<li[^>]*>/gi, "• ")
      .replace(/<br\s*\/?>/gi, "\n")
      .replace(/<[^>]+>/g, ""),
  )
    .replace(/\n{3,}/g, "\n\n")
    .trim();
}

function extractBodyContentHtml(tagHtml: string): string {
  const openMatch = /<div[^>]*data-test-selector="body-content"[^>]*>/i.exec(tagHtml);
  if (!openMatch) return "";

  const contentStart = openMatch.index + openMatch[0].length;
  const divTagRegex = /<\/?div\b[^>]*>/gi;
  divTagRegex.lastIndex = contentStart;

  let depth = 1;
  let token: RegExpExecArray | null;
  while ((token = divTagRegex.exec(tagHtml)) !== null) {
    if (token[0].startsWith("</")) {
      depth -= 1;
      if (depth === 0) {
        return tagHtml.slice(contentStart, token.index);
      }
    } else if (!token[0].endsWith("/>")) {
      depth += 1;
    }
  }
  return tagHtml.slice(contentStart);
}

function buildProxiedDownloadUrl(origin: string, tag: string, assetName: string): string {
  return `${origin}/download/${encodeURIComponent(tag)}/${encodeURIComponent(assetName)}`;
}

function rewriteReleaseAssetUrls(payload: unknown, origin: string): unknown {
  if (payload === null || typeof payload !== "object" || Array.isArray(payload)) {
    return payload;
  }
  const record = payload as Record<string, unknown>;
  if (typeof record.tag_name !== "string" || record.tag_name.length === 0 || !Array.isArray(record.assets)) {
    return payload;
  }
  const tag = record.tag_name;
  return {
    ...record,
    assets: record.assets.map((asset) => {
      if (asset === null || typeof asset !== "object" || Array.isArray(asset)) {
        return asset;
      }
      const assetRecord = asset as Record<string, unknown>;
      if (typeof assetRecord.name !== "string" || assetRecord.name.length === 0) {
        return asset;
      }
      return {
        ...assetRecord,
        browser_download_url: buildProxiedDownloadUrl(origin, tag, assetRecord.name),
      };
    }),
  };
}

async function fetchLatestViaWebFallback(
  owner: string,
  repo: string,
  origin: string,
): Promise<Response> {
  const latestRedirectUrl = `https://github.com/${encodeURIComponent(owner)}/${encodeURIComponent(repo)}/releases/latest`;
  let redirectRes: Response;
  try {
    redirectRes = await fetch(latestRedirectUrl, {
      method: "GET",
      headers: { "User-Agent": USER_AGENT },
      redirect: "manual",
    });
  } catch (error) {
    logJson("error", {
      event: "latest_web_fallback_fetch_error",
      url: latestRedirectUrl,
      error: error instanceof Error ? error.message : String(error),
    });
    return jsonResponse(502, { error: "Upstream GitHub fallback request failed" });
  }

  const location = redirectRes.headers.get("Location");
  await redirectRes.body?.cancel().catch(() => {});

  if (redirectRes.status === 404) {
    return jsonResponse(404, { error: "No published release found" });
  }

  if (!REDIRECT_STATUS_CODES.has(redirectRes.status) || !location) {
    return jsonResponse(502, {
      error: "Upstream GitHub web release redirect failed",
      upstreamStatus: redirectRes.status,
    });
  }

  let resolvedLocation: URL;
  try {
    resolvedLocation = new URL(location, latestRedirectUrl);
  } catch {
    return jsonResponse(502, { error: "Invalid Location URL in GitHub redirect" });
  }

  const tagMarker = `/${owner}/${repo}/releases/tag/`;
  const markerIndex = resolvedLocation.pathname.indexOf(tagMarker);
  if (!isAllowedUpstreamUrl(resolvedLocation) || markerIndex === -1) {
    return jsonResponse(404, { error: "No published release found" });
  }

  const rawTag = resolvedLocation.pathname.slice(markerIndex + tagMarker.length).split("/")[0];
  let tag: string;
  try {
    tag = decodeURIComponent(rawTag);
  } catch {
    return jsonResponse(502, { error: "Invalid release tag in GitHub redirect" });
  }

  const assetsUrl = `https://github.com/${encodeURIComponent(owner)}/${encodeURIComponent(repo)}/releases/expanded_assets/${encodeURIComponent(tag)}`;
  const tagPageUrl = `https://github.com/${encodeURIComponent(owner)}/${encodeURIComponent(repo)}/releases/tag/${encodeURIComponent(tag)}`;

  let assetsRes: Response;
  let tagPageRes: Response | null;
  try {
    [assetsRes, tagPageRes] = await Promise.all([
      fetch(assetsUrl, { method: "GET", headers: { "User-Agent": USER_AGENT } }),
      fetch(tagPageUrl, { method: "GET", headers: { "User-Agent": USER_AGENT } }).catch(() => null),
    ]);
  } catch (error) {
    logJson("error", {
      event: "latest_web_fallback_assets_fetch_error",
      assetsUrl,
      error: error instanceof Error ? error.message : String(error),
    });
    return jsonResponse(502, { error: "Upstream GitHub assets request failed" });
  }

  if (!assetsRes.ok) {
    await assetsRes.body?.cancel().catch(() => {});
    await tagPageRes?.body?.cancel().catch(() => {});
    return jsonResponse(502, {
      error: "Upstream GitHub assets page failed",
      upstreamStatus: assetsRes.status,
    });
  }

  let assetsHtml: string;
  let tagHtml: string;
  try {
    assetsHtml = await assetsRes.text();
    tagHtml = tagPageRes && tagPageRes.ok ? await tagPageRes.text() : "";
  } catch (error) {
    logJson("error", {
      event: "latest_web_fallback_read_error",
      assetsUrl,
      error: error instanceof Error ? error.message : String(error),
    });
    return jsonResponse(502, { error: "Failed reading upstream GitHub fallback body" });
  } finally {
    if (tagPageRes && !tagPageRes.ok) {
      await tagPageRes.body?.cancel().catch(() => {});
    }
  }

  const assetRegex = new RegExp(
    `href="(/${owner.replace(/[.*+?^${}()|[\]\\]/g, "\\$&")}/${repo.replace(/[.*+?^${}()|[\]\\]/g, "\\$&")}/releases/download/[^"/]+/([^"/]+))"`,
    "gi",
  );
  const assets: Array<{ name: string; browser_download_url: string }> = [];
  const seenNames = new Set<string>();
  for (const match of assetsHtml.matchAll(assetRegex)) {
    let assetName: string;
    try {
      assetName = decodeURIComponent(match[2]);
    } catch {
      continue;
    }
    if (seenNames.has(assetName)) continue;
    seenNames.add(assetName);
    assets.push({
      name: assetName,
      browser_download_url: buildProxiedDownloadUrl(origin, tag, assetName),
    });
  }

  const titleMatch = tagHtml.match(/<meta\s+property="og:title"\s+content="([^"]+)"/i);
  const publishedMatch = tagHtml.match(/<relative-time[^>]*datetime="([^"]+)"/i);
  const rawBodyHtml = extractBodyContentHtml(tagHtml);

  const releasePayload = {
    tag_name: tag,
    name: titleMatch ? decodeHtmlEntities(titleMatch[1]).replace(/^Release\s+/i, "").replace(/\s+·\s+.*$/, "").trim() : tag,
    draft: false,
    prerelease: false,
    published_at: publishedMatch ? publishedMatch[1] : null,
    html_url: tagPageUrl,
    body: rawBodyHtml ? htmlToPlainText(rawBodyHtml) : "",
    assets,
  };

  return new Response(JSON.stringify(releasePayload), {
    status: 200,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": `public, max-age=${LATEST_CACHE_TTL_SECONDS}`,
    },
  });
}

async function handleLatest(
  request: Request,
  requestUrl: URL,
  env: Env,
  ctx: ExecutionContext,
): Promise<Response> {
  const cache = caches.default;
  const cacheKey = new Request(new URL("/latest", requestUrl.origin).toString(), {
    method: "GET",
  });

  const cached = await cache.match(cacheKey);
  if (cached) {
    if (request.method === "HEAD") {
      await cached.body?.cancel().catch(() => {});
      return new Response(null, { status: cached.status, headers: cached.headers });
    }
    return cached;
  }

  const { owner, repo } = getRepoCoordinates(env);
  const upstreamUrl = `https://api.github.com/repos/${encodeURIComponent(owner)}/${encodeURIComponent(repo)}/releases/latest`;

  let upstreamResponse: Response;
  try {
    upstreamResponse = await fetch(upstreamUrl, {
      method: "GET",
      headers: {
        Accept: "application/vnd.github+json",
        "X-GitHub-Api-Version": GITHUB_API_VERSION,
        "User-Agent": USER_AGENT,
      },
    });
  } catch (error) {
    logJson("error", {
      event: "latest_upstream_fetch_error",
      upstreamUrl,
      error: error instanceof Error ? error.message : String(error),
    });
    return jsonResponse(502, { error: "Upstream GitHub API request failed" });
  }

  if (upstreamResponse.status === 404) {
    await upstreamResponse.body?.cancel().catch(() => {});
    return jsonResponse(404, { error: "No published release found" });
  }

  if (!upstreamResponse.ok) {
    const upstreamStatus = upstreamResponse.status;
    await upstreamResponse.body?.cancel().catch(() => {});
    if (upstreamStatus === 403 || upstreamStatus === 429) {
      logJson("info", {
        event: "latest_api_rate_limited_fallback",
        upstreamUrl,
        upstreamStatus,
      });
      const fallbackResponse = await fetchLatestViaWebFallback(owner, repo, requestUrl.origin);
      if (fallbackResponse.status === 200) {
        if (request.method === "HEAD") {
          const fallbackHeaders = new Headers(fallbackResponse.headers);
          ctx.waitUntil(cache.put(cacheKey, fallbackResponse.clone()));
          await fallbackResponse.body?.cancel().catch(() => {});
          return new Response(null, { status: 200, headers: fallbackHeaders });
        }
        ctx.waitUntil(cache.put(cacheKey, fallbackResponse.clone()));
      }
      return fallbackResponse;
    }
    logJson("error", {
      event: "latest_upstream_http_error",
      upstreamUrl,
      upstreamStatus,
    });
    return jsonResponse(502, {
      error: "Upstream GitHub API returned an error",
      upstreamStatus,
    });
  }

  let upstreamPayload: unknown;
  try {
    upstreamPayload = await upstreamResponse.json();
  } catch (error) {
    logJson("error", {
      event: "latest_upstream_json_parse_error",
      upstreamUrl,
      error: error instanceof Error ? error.message : String(error),
    });
    return jsonResponse(502, { error: "Invalid upstream GitHub API JSON" });
  }

  const rewrittenBody = JSON.stringify(rewriteReleaseAssetUrls(upstreamPayload, requestUrl.origin));
  const headers = new Headers({
    "Content-Type": "application/json; charset=utf-8",
    "Cache-Control": `public, max-age=${LATEST_CACHE_TTL_SECONDS}`,
  });
  const lastModified = upstreamResponse.headers.get("Last-Modified");
  if (lastModified) {
    headers.set("Last-Modified", lastModified);
  }

  const cacheableResponse = new Response(rewrittenBody, {
    status: 200,
    headers,
  });

  if (request.method === "HEAD") {
    ctx.waitUntil(cache.put(cacheKey, cacheableResponse));
    return new Response(null, { status: 200, headers });
  }

  ctx.waitUntil(cache.put(cacheKey, cacheableResponse.clone()));
  return cacheableResponse;
}

async function handleDownload(
  request: Request,
  route: ParsedDownloadRoute,
  env: Env,
): Promise<Response> {
  const { owner, repo } = getRepoCoordinates(env);
  let currentUrl = new URL(
    `https://github.com/${encodeURIComponent(owner)}/${encodeURIComponent(repo)}/releases/download/${encodeURIComponent(route.tag)}/${encodeURIComponent(route.filename)}`,
  );

  const forwardHeaders = new Headers({
    "User-Agent": USER_AGENT,
  });
  const rangeHeader = request.headers.get("Range");
  if (rangeHeader) {
    forwardHeaders.set("Range", rangeHeader);
  }
  const ifNoneMatch = request.headers.get("If-None-Match");
  if (ifNoneMatch) {
    forwardHeaders.set("If-None-Match", ifNoneMatch);
  }

  let upstreamResponse: Response | null = null;
  let redirectCount = 0;

  while (true) {
    let candidateResponse: Response;
    try {
      candidateResponse = await fetch(currentUrl.toString(), {
        method: request.method,
        headers: forwardHeaders,
        redirect: "manual",
      });
    } catch (error) {
      logJson("error", {
        event: "download_upstream_fetch_error",
        host: currentUrl.hostname,
        hop: redirectCount,
        error: error instanceof Error ? error.message : String(error),
      });
      return jsonResponse(502, { error: "Upstream release download request failed" });
    }

    if (!REDIRECT_STATUS_CODES.has(candidateResponse.status)) {
      upstreamResponse = candidateResponse;
      break;
    }

    const location = candidateResponse.headers.get("Location");
    await candidateResponse.body?.cancel().catch(() => {});

    if (!location) {
      logJson("error", {
        event: "download_redirect_missing_location",
        host: currentUrl.hostname,
        status: candidateResponse.status,
      });
      return jsonResponse(502, { error: "Upstream redirect missing Location header" });
    }

    redirectCount += 1;
    if (redirectCount > MAX_REDIRECTS) {
      logJson("error", {
        event: "download_too_many_redirects",
        hops: redirectCount,
      });
      return jsonResponse(502, { error: "Too many upstream redirects" });
    }

    let nextUrl: URL;
    try {
      nextUrl = new URL(location, currentUrl);
    } catch {
      logJson("error", {
        event: "download_invalid_redirect_url",
        location,
      });
      return jsonResponse(502, { error: "Upstream redirect returned an invalid URL" });
    }

    if (!isAllowedUpstreamUrl(nextUrl)) {
      logJson("error", {
        event: "download_disallowed_redirect_host",
        redirectHost: nextUrl.hostname,
        protocol: nextUrl.protocol,
      });
      return jsonResponse(502, { error: "Upstream redirect host is not allowlisted" });
    }

    currentUrl = nextUrl;
  }

  if (upstreamResponse.status === 404) {
    await upstreamResponse.body?.cancel().catch(() => {});
    return jsonResponse(404, { error: "Release asset not found" });
  }

  if (upstreamResponse.status === 304) {
    await upstreamResponse.body?.cancel().catch(() => {});
    const notModifiedHeaders = new Headers({
      "Cache-Control": `public, max-age=${DOWNLOAD_CACHE_TTL_SECONDS}`,
    });
    for (const headerName of ["ETag", "Last-Modified"] as const) {
      const value = upstreamResponse.headers.get(headerName);
      if (value) {
        notModifiedHeaders.set(headerName, value);
      }
    }
    return new Response(null, { status: 304, headers: notModifiedHeaders });
  }

  if (upstreamResponse.status !== 200 && upstreamResponse.status !== 206) {
    await upstreamResponse.body?.cancel().catch(() => {});
    logJson("error", {
      event: "download_upstream_http_error",
      upstreamStatus: upstreamResponse.status,
      host: currentUrl.hostname,
    });
    return jsonResponse(502, {
      error: "Upstream release asset server returned an error",
      upstreamStatus: upstreamResponse.status,
    });
  }

  const responseHeaders = new Headers({
    "Content-Type": upstreamResponse.headers.get("Content-Type") || "application/octet-stream",
    "Cache-Control": `public, max-age=${DOWNLOAD_CACHE_TTL_SECONDS}`,
  });

  for (const headerName of STREAMED_HEADER_NAMES) {
    const value = upstreamResponse.headers.get(headerName);
    if (value) {
      responseHeaders.set(headerName, value);
    }
  }

  if (request.method === "HEAD") {
    await upstreamResponse.body?.cancel().catch(() => {});
    return new Response(null, {
      status: upstreamResponse.status,
      headers: responseHeaders,
    });
  }

  return new Response(upstreamResponse.body, {
    status: upstreamResponse.status,
    headers: responseHeaders,
  });
}

export default {
  async fetch(request: Request, env: Env, ctx: ExecutionContext): Promise<Response> {
    const startedAt = Date.now();
    const requestUrl = new URL(request.url);
    let response: Response;

    try {
      if (request.method !== "GET" && request.method !== "HEAD") {
        response = jsonResponse(405, { error: "Method not allowed" }, { Allow: "GET, HEAD" });
      } else if (requestUrl.search.length > 0) {
        response = jsonResponse(400, { error: "Query parameters are not allowed" });
      } else if (requestUrl.pathname === "/latest") {
        response = await handleLatest(request, requestUrl, env, ctx);
      } else {
        const parsedDownload = parseDownloadSegments(requestUrl.pathname);
        if ("status" in parsedDownload) {
          response = jsonResponse(parsedDownload.status, { error: parsedDownload.message });
        } else {
          response = await handleDownload(request, parsedDownload, env);
        }
      }
    } catch (error) {
      logJson("error", {
        event: "unhandled_worker_error",
        method: request.method,
        path: requestUrl.pathname,
        error: error instanceof Error ? error.message : String(error),
      });
      response = jsonResponse(500, { error: "Internal worker error" });
    }

    logJson("info", {
      event: "request_completed",
      method: request.method,
      path: requestUrl.pathname,
      status: response.status,
      durationMs: Date.now() - startedAt,
    });
    return response;
  },
} satisfies ExportedHandler<Env>;
