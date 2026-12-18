// Prints the built HTML to an A4 PDF with page numbers.
const { chromium } = require('playwright');
(async () => {
  const [src, out] = process.argv.slice(2);
  const browser = await chromium.launch();
  const page = await browser.newPage();
  await page.goto('file://' + src, { waitUntil: 'networkidle' });
  await page.evaluate(() => document.fonts.ready);
  await page.pdf({
    path: out, format: 'A4', printBackground: true, preferCSSPageSize: true,
    displayHeaderFooter: true,
    headerTemplate: '<div></div>',
    footerTemplate: '<div style="width:100%;font:8px Inter,sans-serif;color:#888;padding:0 18mm;display:flex;justify-content:space-between">'
      + '<span>liveQuiz · Tubagus Muhamad Afif · 5025251083</span><span class="pageNumber"></span></div>',
  });
  await browser.close();
})();
