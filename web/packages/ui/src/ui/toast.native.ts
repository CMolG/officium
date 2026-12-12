import { createToastStore } from "./toast-store";
import type { ToastOptions } from "./toast.shared";

export type { ToastAction, ToastLabels, ToastOptions, ToastVariant } from "./toast.shared";

/*
 * toast on Android (JAVA-1900): the web's call and the web's store (`toast-store.ts` has no DOM in
 * it), minus the `hasDom()` guard: a phone has one JS runtime for one app, never a server render.
 * `ToastViewport` (native) draws it.
 */

const store = createToastStore();

/** The store the viewport reads. Internal: an app uses `toast` and `ToastViewport` only. */
export { store as toastStore };

const raise = (title: string, options: ToastOptions = {}): string => store.enqueue(title, options);

export const toast = Object.assign(raise, {
  success: (title: string, options?: ToastOptions) => raise(title, { ...options, variant: "success" }),
  error: (title: string, options?: ToastOptions) => raise(title, { ...options, variant: "error" }),
  info: (title: string, options?: ToastOptions) => raise(title, { ...options, variant: "info" }),
  warning: (title: string, options?: ToastOptions) => raise(title, { ...options, variant: "warning" }),
  dismiss: (id?: string) => store.dismiss(id),
});
