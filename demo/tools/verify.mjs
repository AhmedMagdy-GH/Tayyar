import assert from 'node:assert/strict'
import { createServer } from 'node:http'
import { access, readdir, readFile } from 'node:fs/promises'
import { dirname, extname, join, resolve, sep } from 'node:path'
import { fileURLToPath, pathToFileURL } from 'node:url'
import { chromium } from 'playwright'

const tools = dirname(fileURLToPath(import.meta.url))
const root = resolve(tools, '../..')
const origin = 'http://127.0.0.1:18081'
const diagramRoot = join(tools, 'node_modules/mermaid/dist')
const portfolioDocuments = [
  'README.md',
  'demo/README.md',
  ...(await readdir(join(root, 'docs/portfolio')))
    .filter(name => name.endsWith('.md')).map(name => 'docs/portfolio/' + name),
]
const handbook = 'docs/Tayyar-Software-Engineering-Handbook.md'
const documents = [
  ...portfolioDocuments,
  'docs/README.md',
  'docs/Tayyar-Engineering-Cheat-Sheet.md',
  handbook,
]
const screenshots = new Set()
const readmeVisuals = new Set()
const diagrams = []
let localLinks = 0
for (const file of documents) {
  const path = join(root, file)
  const markdown = await readFile(path, 'utf8')
  const refs = [
    ...markdown.matchAll(/\]\(([^)\s]+)\)/g),
    ...markdown.matchAll(/(?:href|src)="([^"]+)"/g),
  ]
  for (const [, ref] of refs) {
    if (/^https?:\/\//.test(ref)) continue
    const [relative, anchor] = ref.split('#', 2)
    const target = relative ? resolve(dirname(path), decodeURIComponent(relative)) : path
    assert(target.startsWith(root + sep), `${file}: link outside the repository: ${ref}`)
    await access(target)
    if (anchor && extname(target) === '.md') {
      const destination = await readFile(target, 'utf8')
      const headings = [...destination.matchAll(/^#{1,6}\s+(.+)$/gm)].map(([, title]) =>
        title.toLowerCase().replace(/[^\p{L}\p{N}\s_-]/gu, '').replace(/\s+/g, '-'))
      assert(headings.includes(decodeURIComponent(anchor)), `${file}: missing heading anchor ${ref}`)
    }
    localLinks++
    if (extname(target) === '.png') screenshots.add(target)
    if (file === 'README.md' && ['.svg', '.webp'].includes(extname(target))) {
      readmeVisuals.add(target)
    }
  }
  for (const [_, code] of markdown.matchAll(/^\x60{3}mermaid\s*\n([\s\S]*?)^\x60{3}\s*$/gm)) {
    diagrams.push({ file, code })
  }
}
assert(diagrams.filter(({ file }) => portfolioDocuments.includes(file)).length >= 8, 'Expected all eight portfolio Mermaid diagrams')
assert(diagrams.filter(({ file }) => file === handbook).length >= 25, 'Expected all handbook diagrams')
assert.equal(screenshots.size, 5, 'Expected the five portfolio screenshots')
assert.equal(readmeVisuals.size, 3, 'Expected the architecture diagram, cover and workspace gallery')
console.log(`PASS ${localLinks} relative documentation links across ${documents.length} Markdown files`)

// Serve the pinned Mermaid browser bundle over a private ephemeral loopback port.
const server = createServer(async (request, response) => {
  try {
    const pathname = new URL(request.url, 'http://127.0.0.1').pathname
    if (pathname === '/') {
      response.setHeader('Content-Type', 'text/html')
      return response.end('<!doctype html><div id="diagram"></div>')
    }
    const path = resolve(diagramRoot, '.' + pathname)
    assert(path.startsWith(diagramRoot + sep))
    response.setHeader('Content-Type', extname(path) === '.css' ? 'text/css' : 'text/javascript')
    response.end(await readFile(path))
  } catch {
    response.statusCode = 404
    response.end()
  }
})
await new Promise(resolve => server.listen(0, '127.0.0.1', resolve))
let browser
try {
  browser = await chromium.launch({ channel: 'chrome', headless: true })
  const docsPage = await browser.newPage()
  await docsPage.goto(`http://127.0.0.1:${server.address().port}/`)
  for (const [index, { file, code }] of diagrams.entries()) {
    await docsPage.evaluate(async ({ code, index }) => {
      const { default: mermaid } = await import('/mermaid.esm.min.mjs')
      mermaid.initialize({ startOnLoad: false, securityLevel: 'strict' })
      await mermaid.parse(code)
      const { svg } = await mermaid.render('portfolio-' + index, code)
      document.querySelector('#diagram').innerHTML = svg
      const graphic = document.querySelector('#diagram svg')
      if (!graphic || graphic.getBoundingClientRect().width <= 0) throw Error('No rendered SVG')
    }, { code, index })
    console.log(`PASS Mermaid rendered ${file} #${index + 1}`)
  }
  for (const screenshot of screenshots) {
    await docsPage.goto(pathToFileURL(screenshot).href)
    const dimensions = await docsPage.locator('img').evaluate(img => [img.naturalWidth, img.naturalHeight])
    assert(dimensions.every(size => size >= 400), 'Invalid screenshot: ' + screenshot)
    console.log(`PASS screenshot decoded ${screenshot.split(sep).at(-1)} (${dimensions.join('×')})`)
  }
  for (const asset of readmeVisuals) {
    const isSvg = extname(asset) === '.svg'
    await docsPage.goto(pathToFileURL(asset).href)
    const dimensions = await docsPage.locator(isSvg ? 'svg' : 'img').evaluate(image =>
      image instanceof SVGSVGElement
        ? [image.viewBox.baseVal.width, image.viewBox.baseVal.height]
        : [image.naturalWidth, image.naturalHeight])
    assert(dimensions.every(size => size >= 400), 'Invalid README visual: ' + asset)
    console.log(`PASS README visual decoded ${asset.split(sep).at(-1)} (${dimensions.join('×')})`)
  }
  await docsPage.close()

  // The local documentation check can run independently of Docker.
  const order = process.env.PORTFOLIO_ORDER_ID
  if (!order) {
    console.log('Documentation verification complete; no demo order supplied.')
  } else {
    assert.match(order, /^[0-9a-f-]{36}$/)
    const workspaces = [
      ['customer', '/restaurants/d0000000-0000-4000-8000-000000000201', 'Nile Kitchen'],
      ['owner', '/restaurant/orders/' + order, 'Garden Chicken Bowl'],
      ['admin', '/admin/orders/' + order, 'Collectible cash:'],
      ['driver', '/driver/deliveries/' + order, 'Delivery complete'],
    ]
    for (const [role, path, expected] of workspaces) {
      const context = await browser.newContext({
        viewport: role === 'driver' ? { width: 430, height: 860 } : { width: 1440, height: 900 },
      })
      try {
        await context.route('**/*', route => {
          const url = new URL(route.request().url())
          return url.origin === origin ? route.continue() : route.abort()
        })
        const page = await context.newPage()
        const response = await page.goto(origin + '/login')
        assert.equal(response.status(), 200)
        await page.locator('input[type=email]').fill(role + '@portfolio.example.test')
        await page.locator('input[type=password]').fill('Portfolio demo only!')
        await page.getByRole('button', { name: 'Sign in', exact: true }).click()
        await page.waitForURL(url => url.pathname !== '/login', { timeout: 30_000 })
        const view = await page.goto(origin + path)
        assert.equal(view.status(), 200)
        await page.getByText(expected, { exact: false }).first().waitFor({ state: 'visible', timeout: 30_000 })
        if (role === 'customer') {
          const add = page.getByRole('button', { name: 'Add Garden Chicken Bowl to cart' })
          await add.click()
          const increase = page.getByRole('button', { name: 'Increase Garden Chicken Bowl quantity' })
          const decrease = page.getByRole('button', { name: 'Decrease Garden Chicken Bowl quantity' })
          await increase.click()
          await page.locator('[aria-label="Garden Chicken Bowl quantity 2"]').waitFor()
          await decrease.click()
          await page.locator('[aria-label="Garden Chicken Bowl quantity 1"]').waitFor()
          await decrease.click()
          await add.waitFor()
          console.log('PASS restaurant menu pointer controls add, increment, decrement and remove')
          await page.goto(origin + '/orders/' + order)
          await page.getByText('Garden Chicken Bowl', { exact: false }).first().waitFor({ state: 'visible' })
        }
        if (role === 'admin') {
          await page.goto(origin + '/admin/applications/d0000000-0000-4000-8000-000000000101')
          await page.getByRole('heading', { name: 'Decision history' }).waitFor()
          for (const width of [320, 390]) {
            await page.setViewportSize({ width, height: 900 })
            const layout = await page.locator('.admin-page-header > div').evaluate(el => ({
              display: getComputedStyle(el).display,
              overflow: document.documentElement.scrollWidth - document.documentElement.clientWidth,
            }))
            assert.equal(layout.display, 'block', 'The description must not be an action row')
            assert.ok(layout.overflow <= 2, `Application detail overflows at ${width}px`)
          }
        }
        console.log(`PASS authenticated browser workspace: ${role}`)
      } finally {
        await context.close()
      }
    }
  }
} finally {
  await browser?.close()
  server.closeAllConnections()
  server.close()
}
