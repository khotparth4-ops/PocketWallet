"use client";

export default function ErrorPage({ reset }: { reset: () => void }) {
  return <main className="gate" id="main"><h1>This page didn&apos;t load</h1><p>Your money is safe. Try again, and if it keeps happening come back in a few minutes.</p><button className="button" onClick={reset}>Try again</button></main>;
}
