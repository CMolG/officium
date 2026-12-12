import { act, screen } from "@testing-library/react";
import { vi } from "vitest";

export interface Rect {
  top: number;
  left: number;
  right: number;
}

/** A ResizeObserver that records itself, so a test can fire it and see it disconnect. */
export class FakeObserver {
  static all: FakeObserver[] = [];
  disconnect = vi.fn();
  observe = vi.fn();
  constructor(readonly callback: () => void) {
    FakeObserver.all.push(this);
  }
}

/** What the tray tests share: the box the fake node reports and how often the consumer rendered. */
export const kit = { rect: { top: 700, left: 700, right: 1000 } as Rect, renders: 0, rectSpy: vi.fn() };

export const setViewport = (width: number, height = 800) => {
  Object.defineProperty(window, "innerWidth", { configurable: true, value: width });
  Object.defineProperty(window, "innerHeight", { configurable: true, value: height });
};
export const resize = (width: number) =>
  act(() => {
    setViewport(width);
    window.dispatchEvent(new Event("resize"));
  });

export function installTrayKit() {
  kit.renders = 0;
  kit.rect = { top: 700, left: 700, right: 1000 };
  FakeObserver.all = [];
  kit.rectSpy.mockClear();
  vi.stubGlobal("ResizeObserver", FakeObserver);
  vi.spyOn(Element.prototype, "getBoundingClientRect").mockImplementation(() => {
    kit.rectSpy();
    return { ...kit.rect, bottom: 0, width: 0, height: 0, x: 0, y: 0, toJSON: () => ({}) };
  });
  setViewport(1024);
}

export const clearance = () => Number(screen.getByTestId("clearance").textContent);
