/** A short sideways shake that says "no". Skipped for people who ask for less motion. */
export function shake(element: Element | null | undefined) {
  if (!element || matchMedia("(prefers-reduced-motion: reduce)").matches) return;
  element.animate([0, -7, 6, -4, 2, 0].map((x) => ({ translate: `${x}px 0` })), { duration: 320, easing: "ease-out" });
}
