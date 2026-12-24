"use client";

import { usePathname } from "next/navigation";
import { useEffect } from "react";

/** After moving to another page the button that was pressed is gone, so keyboard users would start from the top again. */
export function KeepFocus() {
  const path = usePathname();
  useEffect(() => {
    if (document.activeElement === document.body) document.getElementById("main")?.focus({ preventScroll: true });
  }, [path]);
  return null;
}
