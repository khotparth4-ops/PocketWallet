/** A glass jar that fills to the share of the goal saved so far. */
export function JarFill({ percent, id }: { percent: number; id: string }) {
  return (
    <svg className="jar-fill" viewBox="0 0 64 76" aria-hidden="true" style={{ "--full": percent / 100 } as React.CSSProperties}>
      <clipPath id={`jar-${id}`}><path d="M16 17h32c6 3 9 7 9 13v33a9 9 0 0 1-9 9H16a9 9 0 0 1-9-9V30c0-6 3-10 9-13z" /></clipPath>
      <g clipPath={`url(#jar-${id})`}>
        <rect className="jar-glass" width="64" height="76" />
        <g className="jar-level"><path className="jar-wave" d="M-64 4q8-5 16 0t16 0 16 0 16 0 16 0 16 0 16 0 16 0V80H-64z" transform="translate(0 17)" /></g>
      </g>
      <path className="jar-line" d="M16 17h32c6 3 9 7 9 13v33a9 9 0 0 1-9 9H16a9 9 0 0 1-9-9V30c0-6 3-10 9-13zM15 5h34v9H15z" />
    </svg>
  );
}
