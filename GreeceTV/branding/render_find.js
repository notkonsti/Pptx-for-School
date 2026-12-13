const { chromium } = require('playwright');
const fs = require('fs');
const chans = JSON.parse(fs.readFileSync('channels.json', 'utf8'));
const crypto = require('crypto');
const slug = c => crypto.createHash('md5').update(c.group + '|' + c.name).digest('hex').slice(0, 10);
(async () => {
  const browser = await chromium.launch();
  const ctx = await browser.newContext({ userAgent: 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36', viewport: { width: 1440, height: 900 }, locale: 'el-GR' });
  const out = {};
  const todo = chans.filter(c => c.site);
  let i = 0;
  async function worker() {
    const page = await ctx.newPage();
    while (i < todo.length) {
      const c = todo[i++];
      const key = slug(c);
      try {
        await page.goto(c.site, { waitUntil: 'domcontentloaded', timeout: 20000 });
        await page.waitForTimeout(2500);
        const found = await page.evaluate(() => {
          const res = [];
          const els = Array.from(document.querySelectorAll('img, svg, [class*=logo] , [id*=logo]'));
          for (const el of els) {
            const r = el.getBoundingClientRect();
            if (r.width < 40 || r.height < 16 || r.top > 260 || r.top < -10) continue;
            const hint = ((el.className && el.className.baseVal !== undefined ? el.className.baseVal : el.className) + ' ' + (el.id || '') + ' ' + (el.getAttribute('alt') || '') + ' ' + (el.getAttribute('src') || '') + ' ' + (el.closest('a,div,header') ? (el.closest('a,div,header').className + '') : '')).toLowerCase();
            if (!/logo|brand/.test(hint)) continue;
            let item = null;
            if (el.tagName.toLowerCase() === 'img') item = { kind: 'img', src: el.currentSrc || el.src, w: r.width, h: r.height, nw: el.naturalWidth, nh: el.naturalHeight };
            else if (el.tagName.toLowerCase() === 'svg') item = { kind: 'svg', svg: el.outerHTML, w: r.width, h: r.height };
            else {
              const bg = getComputedStyle(el).backgroundImage;
              const m = bg && bg.match(/url\("?([^")]+)"?\)/);
              if (m) item = { kind: 'img', src: new URL(m[1], location.href).href, w: r.width, h: r.height };
            }
            if (item) { item.top = r.top; item.left = r.left; res.push(item); }
          }
          res.sort((a, b) => (a.top - b.top) || (a.left - b.left));
          return res.slice(0, 3);
        });
        out[key] = { name: c.name, site: c.site, found };
      } catch (e) { out[key] = { name: c.name, site: c.site, error: String(e).slice(0, 80), found: [] }; }
    }
    await page.close();
  }
  await Promise.all([worker(), worker(), worker(), worker(), worker(), worker()]);
  fs.writeFileSync('rendered.json', JSON.stringify(out, null, 1));
  const ok = Object.values(out).filter(x => x.found.length).length;
  console.log('rendered sites:', Object.keys(out).length, 'with logo element:', ok);
  await browser.close();
})();
