import { mkdir, writeFile } from 'node:fs/promises';
import { join } from 'node:path';
import { expect, type Locator, type Page, type TestInfo } from '@playwright/test';

interface ShiftEntry extends PerformanceEntry {
  value: number;
  hadRecentInput: boolean;
  sources: { node: Node | null; previousRect: DOMRectReadOnly; currentRect: DOMRectReadOnly }[];
}
declare global {
  interface Window {
    __loadingShifts: { value: number; recentInput: boolean; sources: string[] }[];
    __loadingObserver: PerformanceObserver;
    __loadingInitial: { opacity: string; width: number; height: number }[];
  }
}

/** A narrow real-engine proof: keep input-associated shifts, including displaced neighbors. */
export async function beginStability(page: Page) {
  await page.evaluate(async () => {
    await document.fonts.ready;
    if (!PerformanceObserver.supportedEntryTypes.includes('layout-shift')) throw new Error('layout-shift is unsupported');
    window.__loadingShifts = [];
    window.__loadingObserver?.disconnect();
    window.__loadingObserver = new PerformanceObserver((list) => {
      for (const entry of list.getEntries() as ShiftEntry[]) {
        window.__loadingShifts.push({ value: entry.value, recentInput: entry.hadRecentInput,
          sources: entry.sources.map(({ node }) => node instanceof Element ? node.outerHTML.slice(0, 250) : String(node)) });
      }
    });
    window.__loadingObserver.observe({ type: 'layout-shift', buffered: false });
    await new Promise<void>((resolve) => requestAnimationFrame(() => requestAnimationFrame(() => resolve())));
  });
}

export async function endStability(page: Page, info: TestInfo) {
  await page.evaluate(() => new Promise<void>((resolve) => requestAnimationFrame(() => requestAnimationFrame(() => resolve()))));
  const shifts = await page.evaluate(() => {
    const pending = window.__loadingObserver.takeRecords() as ShiftEntry[];
    window.__loadingObserver.disconnect();
    return [...window.__loadingShifts, ...pending.map((entry) => ({
      value: entry.value, recentInput: entry.hadRecentInput,
      sources: entry.sources.map(({ node }) => node instanceof Element ? node.outerHTML.slice(0, 250) : String(node)),
    }))];
  });
  if (process.env.LOADING_EVIDENCE_DIR) {
    await mkdir(process.env.LOADING_EVIDENCE_DIR, { recursive: true });
    await writeFile(join(process.env.LOADING_EVIDENCE_DIR, `${info.title.replace(/[^a-z0-9]+/gi, '-').toLowerCase()}-shifts.json`), JSON.stringify(shifts, null, 2));
  }
  await info.attach('replacement-layout-shifts', { body: JSON.stringify(shifts, null, 2), contentType: 'application/json' });
  expect(shifts, 'replacement must not displace content, including neighbors after input').toEqual([]);
  return shifts;
}

export async function rectangle(locator: Locator) {
  return locator.evaluate((element) => {
    const { x, y, width, height } = element.getBoundingClientRect();
    return { x, y, width, height };
  });
}

export async function captureState(page: Page, info: TestInfo, label: string, geometry: unknown) {
  const directory = process.env.LOADING_EVIDENCE_DIR ?? info.outputDir;
  await mkdir(directory, { recursive: true });
  const png = join(directory, `${label}.png`);
  const json = join(directory, `${label}.json`);
  await page.screenshot({ path: png });
  await writeFile(json, JSON.stringify(geometry, null, 2));
  await info.attach(label, { path: png, contentType: 'image/png' });
  await info.attach(`${label}-geometry`, { path: json, contentType: 'application/json' });
}

/** Sample insertion before the reveal timer can run, using real computed CSS. */
export async function observeLoadingInsertion(page: Page, selector: string) {
  await page.addInitScript((target) => {
    window.__loadingInitial = [];
    const seen = new WeakSet<Element>();
    const observer = new MutationObserver(() => {
      for (const region of document.querySelectorAll(target)) {
        if (seen.has(region)) continue;
        const fallback = region.lastElementChild;
        if (!fallback) continue;
        seen.add(region);
        // Render-blocking styles can still be streaming at DOM insertion. Sample the first paint.
        requestAnimationFrame(() => {
          const rect = region.getBoundingClientRect();
          window.__loadingInitial.push({ opacity: getComputedStyle(fallback).opacity, width: rect.width, height: rect.height });
        });
      }
    });
    observer.observe(document, { childList: true, subtree: true });
  }, selector);
}

export async function assertInitialHidden(page: Page, info: TestInfo) {
  const samples = await page.evaluate(() => window.__loadingInitial);
  expect(samples.length).toBeGreaterThan(0);
  expect(samples.every((sample) => sample.opacity === '0')).toBe(true);
  if (process.env.LOADING_EVIDENCE_DIR) {
    await mkdir(process.env.LOADING_EVIDENCE_DIR, { recursive: true });
    await writeFile(join(process.env.LOADING_EVIDENCE_DIR, `${info.title.replace(/[^a-z0-9]+/gi, '-').toLowerCase()}-opacity.json`), JSON.stringify(samples, null, 2));
  }
  await info.attach('before-reveal-computed-opacity', { body: JSON.stringify(samples), contentType: 'application/json' });
  return samples;
}
