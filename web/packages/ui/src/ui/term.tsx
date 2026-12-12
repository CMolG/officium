"use client";

import { useState, type ReactNode } from "react";

import { cn } from "../lib/cn";
import { Popover, PopoverContent, PopoverTrigger } from "./popover";

/*
 * Term -- a word in the copy that explains itself (Web-Product, P34, JAVA-2404). It opens on press, and on
 * focus when the focus came from the keyboard (a mouse press already toggles it, and opening on the
 * focus that comes with that press would close it again on the click). Escape closes it and focus
 * stays on the word. It is never hover-only: nothing is reachable only on a pointer.
 */

export interface TermProps {
  /** The word as written in the sentence. */
  children: ReactNode;
  /** One or two sentences, in plain words. */
  explanation: ReactNode;
  className?: string;
}

export function Term({ children, explanation, className }: TermProps) {
  const [open, setOpen] = useState(false);

  return (
    <Popover open={open} onOpenChange={setOpen}>
      <PopoverTrigger asChild>
        <button
          type="button"
          data-jd-component="Term"
          onFocus={(e) => e.currentTarget.matches(":focus-visible") && setOpen(true)}
          className={cn(
            "inline cursor-help border-0 bg-transparent p-0 font-[inherit] text-[inherit] underline decoration-dotted underline-offset-4",
            className,
          )}
        >
          {children}
        </button>
      </PopoverTrigger>
      <PopoverContent
        // Focus stays on the word: the sheet is read, not entered.
        onOpenAutoFocus={(e) => e.preventDefault()}
        className="max-w-80 p-3 text-sm leading-relaxed"
      >
        {explanation}
      </PopoverContent>
    </Popover>
  );
}
