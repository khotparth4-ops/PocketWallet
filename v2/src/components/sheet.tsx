"use client";

import { createContext, useCallback, useContext, useId, useRef } from "react";
import { Icon, type IconName } from "./icon";

const SheetContext = createContext<(() => void) | null>(null);
/** Forms call this after they succeed, so the sheet around them closes. */
export const useCloseSheet = () => useContext(SheetContext);

/** A tile that opens a sheet. The browser's own dialog keeps the keyboard inside it and closes it on Escape. */
export function SheetTile({ icon, label, title, primary, children }: { icon: IconName; label: string; title: string; primary?: boolean; children: React.ReactNode }) {
  const dialog = useRef<HTMLDialogElement>(null);
  const pressed = useRef<EventTarget | null>(null); // so that dragging a text selection out of the sheet does not close it
  const titleId = useId();
  const close = useCallback(() => dialog.current?.close(), []);
  return <>
    <button type="button" className={primary ? "tile primary" : "tile"} aria-haspopup="dialog" onClick={() => dialog.current?.showModal()}><span><Icon name={icon} /></span>{label}</button>
    <dialog ref={dialog} className="sheet" aria-labelledby={titleId} onPointerDown={(e) => { pressed.current = e.target; }} onClick={(e) => { if (e.target === e.currentTarget && pressed.current === e.target) close(); }}>
      <div className="sheet-body">
        <header><h2 id={titleId}>{title}</h2><button type="button" className="link" onClick={close}>Cancel</button></header>
        <SheetContext value={close}>{children}</SheetContext>
      </div>
    </dialog>
  </>;
}
