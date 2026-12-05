import { env, exports } from "cloudflare:workers";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

const ORIGINAL_FETCH = globalThis.fetch;

function resolveFetchUrl(input: RequestInfo | URL): string {
  if (typeof input === "string") return input;
  return input instanceof URL ? input.toString() : input.url;
}

describe("LatKwat Cloudflare download proxy", () => {
  beforeEach(() => {
    vi.restoreAllMocks();
  });

  afterEach(() => {
    vi.restoreAllMocks();
  });

  it("rejects non-GET/HEAD methods with 405 and Allow header without calling upstream", async () => {
    const fetchSpy = vi.spyOn(globalThis, "fetch");

    const response = await exports.default.fetch("https://dl.htetoowai.me/latest", {
      method: "POST",
    });

    expect(response.status).toBe(405);
    expect(response.headers.get("Allow")).toBe("GET, HEAD");
    expect(await response.json()).toEqual({ error: "Method not allowed" });
    expect(fetchSpy).not.toHaveBeenCalled();
  });

  it("rejects unknown paths, traversal, invalid characters, and query overrides locally", async () => {
    const fetchSpy = vi.spyOn(globalThis, "fetch");

    const badRequests: Array<{ url: string; expectedStatus: number }> = [
      { url: "https://dl.htetoowai.me/unknown", expectedStatus: 404 },
      { url: "https://dl.htetoowai.me/latest/", expectedStatus: 404 },
      { url: "https://dl.htetoowai.me/latest?repo=other/repo", expectedStatus: 400 },
      { url: "https://dl.htetoowai.me/download/owner/repo/file.gz", expectedStatus: 400 },
      { url: "https://dl.htetoowai.me/download/../other/file.gz", expectedStatus: 404 },
      { url: "https://dl.htetoowai.me/download/%2e%2e/file.gz", expectedStatus: 404 },
      { url: "https://dl.htetoowai.me/download/v1..v2/file.gz", expectedStatus: 400 },
      { url: "https://dl.htetoowai.me/download/dict-ja-v1/..", expectedStatus: 400 },
      { url: "https://dl.htetoowai.me/download/./file.gz", expectedStatus: 400 },
      { url: "https://dl.htetoowai.me/download/dict%2fja/file.gz", expectedStatus: 400 },
      { url: "https://dl.htetoowai.me/download/dict%5cja/file.gz", expectedStatus: 400 },
      { url: "https://dl.htetoowai.me/download/only-tag", expectedStatus: 400 },
      { url: "https://dl.htetoowai.me/download/v1.0/bad$file.gz", expectedStatus: 400 },
      {
        url: "https://dl.htetoowai.me/download/dict-ja-v1/ja_kanji_v1.db.gz?url=https://evil.test",
        expectedStatus: 400,
      },
    ];

    for (const testCase of badRequests) {
      const response = await exports.default.fetch(testCase.url);
      expect(response.status, testCase.url).toBe(testCase.expectedStatus);
    }

    expect(fetchSpy).not.toHaveBeenCalled();
  });

  it("proxies GET /latest JSON, rewrites asset URLs to request origin, and caches 200 OK for 300s", async () => {
    const releasePayload = {
      tag_name: "v0.4.1",
      name: "LatKwat v0.4.1",
      prerelease: false,
      draft: false,
      body: "Release notes",
      assets: [
        {
          name: "LatKwat-v0.4.1.apk",
          size: 12345678,
          browser_download_url:
            "https://github.com/htetoowai219/LatKwat/releases/download/v0.4.1/LatKwat-v0.4.1.apk",
        },
      ],
    };
    const expectedRewrittenPayload = {
      ...releasePayload,
      assets: [
        {
          name: "LatKwat-v0.4.1.apk",
          size: 12345678,
          browser_download_url: "https://dl.htetoowai.me/download/v0.4.1/LatKwat-v0.4.1.apk",
        },
      ],
    };

    const fetchSpy = vi.spyOn(globalThis, "fetch").mockImplementation(async (input, init) => {
      const targetUrl = resolveFetchUrl(input);
      expect(targetUrl).toBe(
        `https://api.github.com/repos/${env.GITHUB_OWNER}/${env.GITHUB_REPO}/releases/latest`,
      );
      const headers = new Headers(init?.headers);
      expect(headers.get("Accept")).toBe("application/vnd.github+json");
      expect(headers.get("X-GitHub-Api-Version")).toBe("2022-11-28");
      expect(headers.get("User-Agent")).toBe("LatKwat-Proxy/1.0");
      return new Response(JSON.stringify(releasePayload), {
        status: 200,
        headers: { "Content-Type": "application/json", ETag: '"etag-v041"' },
      });
    });

    const first = await exports.default.fetch("https://dl.htetoowai.me/latest");
    expect(first.status).toBe(200);
    expect(first.headers.get("Cache-Control")).toBe("public, max-age=300");
    expect(first.headers.get("Content-Type")).toBe("application/json; charset=utf-8");
    expect(first.headers.get("ETag")).toBeNull();
    expect(await first.json()).toEqual(expectedRewrittenPayload);

    const second = await exports.default.fetch("https://dl.htetoowai.me/latest");
    expect(second.status).toBe(200);
    expect(await second.json()).toEqual(expectedRewrittenPayload);

    const head = await exports.default.fetch("https://dl.htetoowai.me/latest", {
      method: "HEAD",
    });
    expect(head.status).toBe(200);
    expect(await head.text()).toBe("");
    expect(fetchSpy).toHaveBeenCalledTimes(1);
  });

  it("returns clean 404 or 502 JSON on /latest upstream failures and falls back cleanly on API 403 rate limits", async () => {
    vi.spyOn(globalThis, "fetch").mockResolvedValueOnce(
      new Response(JSON.stringify({ message: "Not Found" }), { status: 404 }),
    );
    const notFound = await exports.default.fetch("https://dl-uncached1.htetoowai.me/latest");
    expect(notFound.status).toBe(404);
    expect(await notFound.json()).toEqual({ error: "No published release found" });

    vi.spyOn(globalThis, "fetch").mockRejectedValueOnce(new Error("connect ETIMEDOUT"));
    const networkFailure = await exports.default.fetch("https://dl-uncached2.htetoowai.me/latest");
    expect(networkFailure.status).toBe(502);
    expect(await networkFailure.json()).toEqual({ error: "Upstream GitHub API request failed" });

    vi.spyOn(globalThis, "fetch").mockImplementation(async (input) => {
      const targetUrl = resolveFetchUrl(input);
      if (targetUrl === "https://api.github.com/repos/htetoowai219/LatKwat/releases/latest") {
        return new Response(JSON.stringify({ message: "API rate limit exceeded" }), { status: 403 });
      }
      if (targetUrl === "https://github.com/htetoowai219/LatKwat/releases/latest") {
        return new Response(null, {
          status: 302,
          headers: { Location: "https://github.com/htetoowai219/LatKwat/releases/tag/v0.4.0" },
        });
      }
      if (targetUrl === "https://github.com/htetoowai219/LatKwat/releases/expanded_assets/v0.4.0") {
        return new Response(
          '<a href="/htetoowai219/LatKwat/releases/download/v0.4.0/LatKwat-v0.4.0.apk">APK</a>',
          { status: 200 },
        );
      }
      if (targetUrl === "https://github.com/htetoowai219/LatKwat/releases/tag/v0.4.0") {
        return new Response(
          '<meta property="og:title" content="Release LatKwat v0.4.0 · htetoowai219/LatKwat" />' +
            '<relative-time datetime="2026-12-04T12:12:31Z"></relative-time>' +
            '<div data-test-selector="body-content" class="markdown-body">' +
            '<div class="highlight"><pre>nested div</pre></div>' +
            "<p>Highlights</p></div>",
          { status: 200 },
        );
      }
      return new Response("unexpected", { status: 500 });
    });

    const fallbackOk = await exports.default.fetch("https://dl-uncached3.htetoowai.me/latest");
    expect(fallbackOk.status).toBe(200);
    expect(fallbackOk.headers.get("Cache-Control")).toBe("public, max-age=300");
    expect(await fallbackOk.json()).toEqual({
      tag_name: "v0.4.0",
      name: "LatKwat v0.4.0",
      draft: false,
      prerelease: false,
      published_at: "2026-12-04T12:12:31Z",
      html_url: "https://github.com/htetoowai219/LatKwat/releases/tag/v0.4.0",
      body: "nested div\nHighlights",
      assets: [
        {
          name: "LatKwat-v0.4.0.apk",
          browser_download_url:
            "https://dl-uncached3.htetoowai.me/download/v0.4.0/LatKwat-v0.4.0.apk",
        },
      ],
    });

    vi.spyOn(globalThis, "fetch").mockImplementation(async (input) => {
      const targetUrl = resolveFetchUrl(input);
      if (targetUrl === "https://api.github.com/repos/htetoowai219/LatKwat/releases/latest") {
        return new Response(JSON.stringify({ message: "API rate limit exceeded" }), { status: 403 });
      }
      if (targetUrl === "https://github.com/htetoowai219/LatKwat/releases/latest") {
        return new Response(null, {
          status: 302,
          headers: { Location: "https://github.com/htetoowai219/LatKwat/releases/tag/v0.4.0" },
        });
      }
      throw new Error("assets page network error");
    });

    const fallbackAssetsErr = await exports.default.fetch("https://dl-uncached4.htetoowai.me/latest");
    expect(fallbackAssetsErr.status).toBe(502);
    expect(await fallbackAssetsErr.json()).toEqual({
      error: "Upstream GitHub assets request failed",
    });

    vi.spyOn(globalThis, "fetch").mockImplementationOnce(async () =>
      new Response("{invalid-json", {
        status: 200,
        headers: { "Content-Type": "application/json" },
      }),
    );
    const invalidJson = await exports.default.fetch("https://dl-uncached5.htetoowai.me/latest");
    expect(invalidJson.status).toBe(502);
    expect(await invalidJson.json()).toEqual({
      error: "Invalid upstream GitHub API JSON",
    });
  });

  it("resolves GitHub 302 redirects server-side into a direct 200 stream and supports HEAD & Range", async () => {
    const payloadBytes = new Uint8Array([0x1f, 0x8b, 0x08, 0x00, 0xde, 0xad, 0xbe, 0xef]);

    const fetchSpy = vi.spyOn(globalThis, "fetch").mockImplementation(async (input, init) => {
      const targetUrl = resolveFetchUrl(input);
      expect(init?.redirect).toBe("manual");

      if (targetUrl.startsWith("https://github.com/")) {
        expect(targetUrl).toBe(
          "https://github.com/htetoowai219/LatKwat/releases/download/dict-ja-v1/ja_kanji_v1.db.gz",
        );
        return new Response(null, {
          status: 302,
          headers: {
            Location: "https://release-assets.githubusercontent.com/github-production-release-asset/12345?sig=abc",
          },
        });
      }

      expect(targetUrl).toBe(
        "https://release-assets.githubusercontent.com/github-production-release-asset/12345?sig=abc",
      );
      const reqHeaders = new Headers(init?.headers);
      if (reqHeaders.get("Range") === "bytes=0-3") {
        return new Response(payloadBytes.slice(0, 4), {
          status: 206,
          headers: {
            "Content-Type": "application/gzip",
            "Content-Length": "4",
            "Content-Range": "bytes 0-3/8",
            "Accept-Ranges": "bytes",
          },
        });
      }

      return new Response(init?.method === "HEAD" ? null : payloadBytes, {
        status: 200,
        headers: {
          "Content-Type": "application/gzip",
          "Content-Length": String(payloadBytes.byteLength),
          "Content-Disposition": "attachment; filename=ja_kanji_v1.db.gz",
          ETag: '"ja-v1"',
          "Accept-Ranges": "bytes",
        },
      });
    });

    const getRes = await exports.default.fetch(
      "https://dl.htetoowai.me/download/dict-ja-v1/ja_kanji_v1.db.gz",
    );
    expect(getRes.status).toBe(200);
    expect(getRes.headers.get("Content-Length")).toBe(String(payloadBytes.byteLength));
    expect(getRes.headers.get("Content-Type")).toBe("application/gzip");
    expect(getRes.headers.get("Content-Disposition")).toBe("attachment; filename=ja_kanji_v1.db.gz");
    expect(getRes.headers.get("ETag")).toBe('"ja-v1"');
    expect(new Uint8Array(await getRes.arrayBuffer())).toEqual(payloadBytes);

    const headRes = await exports.default.fetch(
      "https://dl.htetoowai.me/download/dict-ja-v1/ja_kanji_v1.db.gz",
      { method: "HEAD" },
    );
    expect(headRes.status).toBe(200);
    expect(headRes.headers.get("Content-Length")).toBe(String(payloadBytes.byteLength));
    expect(await headRes.text()).toBe("");

    const rangeRes = await exports.default.fetch(
      "https://dl.htetoowai.me/download/dict-ja-v1/ja_kanji_v1.db.gz",
      { headers: { Range: "bytes=0-3" } },
    );
    expect(rangeRes.status).toBe(206);
    expect(rangeRes.headers.get("Content-Range")).toBe("bytes 0-3/8");
    expect(new Uint8Array(await rangeRes.arrayBuffer())).toEqual(payloadBytes.slice(0, 4));
    expect(fetchSpy).toHaveBeenCalledTimes(6);
  });

  it("rejects redirects to disallowed hosts or http:// with 502 Bad Gateway", async () => {
    vi.spyOn(globalThis, "fetch").mockResolvedValueOnce(
      new Response(null, {
        status: 302,
        headers: { Location: "https://evil.example.com/payload.gz" },
      }),
    );

    const evilRedirect = await exports.default.fetch(
      "https://dl.htetoowai.me/download/dict-ja-v1/ja_kanji_v1.db.gz",
    );
    expect(evilRedirect.status).toBe(502);
    expect(await evilRedirect.json()).toEqual({
      error: "Upstream redirect host is not allowlisted",
    });

    vi.spyOn(globalThis, "fetch").mockResolvedValueOnce(
      new Response(null, {
        status: 302,
        headers: { Location: "http://objects.githubusercontent.com/insecure.gz" },
      }),
    );

    const insecureRedirect = await exports.default.fetch(
      "https://dl.htetoowai.me/download/dict-ja-v1/ja_kanji_v1.db.gz",
    );
    expect(insecureRedirect.status).toBe(502);
    expect(await insecureRedirect.json()).toEqual({
      error: "Upstream redirect host is not allowlisted",
    });

    vi.spyOn(globalThis, "fetch").mockResolvedValue(
      new Response(null, {
        status: 302,
        headers: { Location: "https://objects.githubusercontent.com/loop" },
      }),
    );

    const tooManyRedirects = await exports.default.fetch(
      "https://dl.htetoowai.me/download/dict-ja-v1/ja_kanji_v1.db.gz",
    );
    expect(tooManyRedirects.status).toBe(502);
    expect(await tooManyRedirects.json()).toEqual({
      error: "Too many upstream redirects",
    });

    expect(globalThis.fetch).not.toBe(ORIGINAL_FETCH);
  });
});
